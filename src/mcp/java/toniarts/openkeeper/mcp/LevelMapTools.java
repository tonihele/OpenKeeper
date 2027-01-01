/*
 * Copyright (C) 2014-2026 OpenKeeper
 *
 * OpenKeeper is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * OpenKeeper is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with OpenKeeper.  If not, see <http://www.gnu.org/licenses/>.
 */
package toniarts.openkeeper.mcp;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.KeeperActions;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.Point;

/**
 * level_map: the map in one call, so that nobody has to ask level_tile tile by tile. Without a filter it draws one
 * character per tile, with filters it lists the matching tiles as groups with the rectangles that cover them exactly,
 * with details it says everything about a small area. What can be built, claimed or dug is asked of the game's own
 * rules. It only reads: nothing of the game or the {@link Vigil} changes.
 * <p>
 * The fog of war is off unless the game was started with it ({@value #FOG_PROPERTY}), no call can change that. With it,
 * what {@link Vigil#sees} does not show is left out.
 */
final class LevelMapTools {

    /** Set when the game starts (runWithMcp -PmcpFog), any value but "false" switches the fog of level_map on */
    static final String FOG_PROPERTY = "mcpWorld.fog";
    /** The most tiles details describes */
    static final int MAX_DETAILS = 100;
    static final int DEFAULT_LIMIT = 20;

    private static final String HIDDEN = "?";
    private static final List<String> HAS = List.of("gold", "gems", "trap", "door", "room");
    static final List<String> OWNERS = List.of("me", "enemy", "neutral");
    /** The character of a room in the overview, by its plain name. Own rooms upper case, the enemy's lower case */
    private static final Map<String, Character> ROOM_CHARS = Map.ofEntries(Map.entry("dungeonheart", 'D'),
            Map.entry("treasury", 'T'), Map.entry("lair", 'L'), Map.entry("hatchery", 'H'), Map.entry("portal", 'O'),
            Map.entry("library", 'Y'), Map.entry("trainingroom", 'R'), Map.entry("workshop", 'K'), Map.entry("prison", 'P'),
            Map.entry("torturechamber", 'C'), Map.entry("graveyard", 'G'), Map.entry("casino", 'A'), Map.entry("temple", 'M'),
            Map.entry("guardroom", 'U'), Map.entry("combatpit", 'F'), Map.entry("woodenbridge", 'B'),
            Map.entry("stonebridge", 'S'), Map.entry("herogate[2x2]", 'I'), Map.entry("herogate[3x1]", 'J'));
    /** Stands in for a character that is taken already */
    private static final String SPARE = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789@&<>{}";

    private final Supplier<WorldSource> source;
    private final boolean fog;

    LevelMapTools(Supplier<WorldSource> source, boolean fog) {
        this.source = source;
        this.fog = fog;
    }

    /** Whether the game was started with the fog for level_map */
    static boolean fogFromStart(String value) {
        return value != null && !value.trim().equalsIgnoreCase("false");
    }

    static void register(ToolRegistry r) {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("x1", number("Left column of the rectangle, with y1, x2, y2; default the whole map"));
        properties.put("y1", number("Top row of the rectangle"));
        properties.put("x2", number("Right column of the rectangle"));
        properties.put("y2", number("Bottom row of the rectangle"));
        properties.put("details", flag("Describe a small rectangle (at most " + MAX_DETAILS + " tiles): equal tiles grouped, with "
                + "terrain, owner, tagged, room, what stands there and whether it is buildable, claimable, diggable"));
        properties.put("terrain", text("Filter: tiles of this terrain, such as rock, gold seam, dirt path, water, lava"));
        properties.put("has", Map.of("type", "string", "enum", HAS, "description", "Filter: tiles with gold (a seam), gems, a trap, a door or a room"));
        properties.put("room", text("Filter: tiles of rooms of this kind, such as lair"));
        properties.put("owner", Map.of("type", "string", "enum", OWNERS, "description", "Filter: tiles of the keeper (me), of an enemy or neutral ones"));
        properties.put("tagged", flag("Filter: tagged for digging"));
        properties.put("flashed", flag("Filter: flashing for the keeper"));
        properties.put("damaged", flag("Filter: owned walls, floor, rooms and doors below full health"));
        properties.put("diggable", flag("Filter: the dig tool can tag it (level_can_dig tells whether an imp gets there)"));
        properties.put("buildable", flag("Filter: own floor without a room and with nothing in the way, a room can be built there now (gold not checked)"));
        properties.put("claimable", flag("Filter: free floor beside ours that the imps can claim"));
        properties.put("near", Map.of("type", "array", "items", Map.of("type", "integer"), "minItems", 2, "maxItems", 2,
                "description", "Filter helper [x, y]: groups sorted by distance from it (steps, diagonals count 1)"));
        properties.put("radius", number("With near: only tiles this close"));
        properties.put("limit", Map.of("type", "integer", "minimum", 1, "description", "The most groups listed, default " + DEFAULT_LIMIT));
        properties.put("countOnly", flag("Only the numbers of groups, tiles and gold"));
        r.tool("level_map", "The map in one call, use it instead of asking level_tile tile by tile. Without a filter: an overview "
                + "of the whole map or a rectangle, one character per tile (x ruler on top, y in front of each row) with a legend. "
                + "With filters (all must hold): only the matching tiles as connected groups (a room is one group each), with the "
                + "tile count, gold, and rects [x1, y1, x2, y2] that cover the group exactly, ready for level_tag_tiles and "
                + "level_build_room. Largest group first, with near the closest first. details: true describes a small rectangle. "
                + "Every answer says fog 'off' or 'on' (only set at the start of the game; then what the keeper does not see is "
                + "left out). It changes nothing. For creatures use level_creatures",
                properties, List.of(), ToolRegistry.LEVEL_READ,
                env -> new LevelMapTools(env.source(), fogFromStart(System.getProperty(FOG_PROPERTY)))::map);
    }

    private static Map<String, Object> number(String description) {
        return Map.of("type", "integer", "minimum", 0, "description", description);
    }

    private static Map<String, Object> flag(String description) {
        return Map.of("type", "boolean", "description", description);
    }

    private static Map<String, Object> text(String description) {
        return Map.of("type", "string", "description", description);
    }

    // ---------------------------------------------------------------- the arguments
    /** The filters of a call, unset ones are {@code null} or {@code false} */
    private record Query(String terrain, String has, String room, String owner, boolean tagged, boolean flashed,
            boolean damaged, boolean diggable, boolean buildable, boolean claimable, Point near, int radius) {

        boolean filters() {
            return terrain != null || has != null || room != null || owner != null || tagged || flashed || damaged || diggable
                    || buildable || claimable || near != null;
        }
    }

    private Query query(WorldSource w, ToolArgs args) {
        String terrain = args.has("terrain") ? plain(args.string("terrain")) : null;
        if (terrain != null && w.level().getTerrainList().stream().noneMatch(t -> plain(String.valueOf(t.getName())).equals(plain(args.string("terrain"))))) {
            throw new ToolException("no terrain '" + args.string("terrain") + "', this level has " + names(w.level().getTerrainList().stream().map(Terrain::getName)));
        }
        String room = args.has("room") ? plain(args.string("room")) : null;
        if (room != null && w.level().getRooms().stream().noneMatch(r -> plain(String.valueOf(r.getName())).equals(plain(args.string("room"))))) {
            throw new ToolException("no room type '" + args.string("room") + "', this level has " + names(w.level().getRooms().stream().map(Room::getName)));
        }
        String has = args.has("has") ? oneOf("has", args.string("has"), HAS) : null;
        String owner = args.has("owner") ? oneOf("owner", args.string("owner"), OWNERS) : null;
        Point near = near(w, args);
        int radius = radius(args, near);
        return new Query(terrain, has, room, owner,
                args.has("tagged") && args.bool("tagged"), args.has("flashed") && args.bool("flashed"),
                args.has("damaged") && args.bool("damaged"), args.has("diggable") && args.bool("diggable"),
                args.has("buildable") && args.bool("buildable"), args.has("claimable") && args.bool("claimable"), near, radius);
    }

    /** The tile of 'near', {@code null} without it */
    static Point near(WorldSource w, ToolArgs args) {
        if (!args.has("near")) {
            return null;
        }
        List<Long> at = args.integers("near");
        if (at.size() != 2 || at.get(0) < 0 || at.get(0) >= w.width() || at.get(1) < 0 || at.get(1) >= w.height()) {
            throw new ToolException("'near' is a tile [x, y] on the map of " + w.width() + "x" + w.height() + ", was " + at);
        }
        return new Point(at.get(0).intValue(), at.get(1).intValue());
    }

    /** The 'radius' around near, -1 without it */
    static int radius(ToolArgs args, Point near) {
        if (!args.has("radius")) {
            return -1;
        }
        if (near == null) {
            throw new ToolException("'radius' goes with near: [x, y]");
        }
        return (int) args.integer("radius", 0, Integer.MAX_VALUE);
    }

    static String oneOf(String name, String value, List<String> allowed) {
        String result = value.toLowerCase(Locale.ROOT);
        if (!allowed.contains(result)) {
            throw new ToolException("'" + name + "' is one of " + String.join(", ", allowed) + ", was '" + value + "'");
        }
        return result;
    }

    private static String names(java.util.stream.Stream<String> names) {
        return String.join(", ", new TreeSet<>(names.filter(n -> n != null && !n.isBlank()).toList()));
    }

    private static String plain(String name) {
        return name.replaceAll("[ _-]", "").toLowerCase(Locale.ROOT);
    }

    // ---------------------------------------------------------------- the tool
    private Object map(ToolArgs args) {
        WorldSource w = source.get();
        boolean area = args.has("x1") || args.has("y1") || args.has("x2") || args.has("y2");
        Point a = area ? LevelReadTools.tile(w, args, "x1", "y1") : new Point(0, 0);
        Point b = area ? LevelReadTools.tile(w, args, "x2", "y2") : new Point(w.width() - 1, w.height() - 1);
        Point from = new Point(Math.min(a.x, b.x), Math.min(a.y, b.y));
        Point to = new Point(Math.max(a.x, b.x), Math.max(a.y, b.y));
        boolean details = args.has("details") && args.bool("details");
        boolean countOnly = args.has("countOnly") && args.bool("countOnly");
        int limit = (int) args.integer("limit", 1, Integer.MAX_VALUE, DEFAULT_LIMIT);
        Query query = query(w, args);
        if (details) {
            int tiles = (to.x - from.x + 1) * (to.y - from.y + 1);
            if (!area || tiles > MAX_DETAILS) {
                throw new ToolException("details needs a rectangle x1, y1, x2, y2 of at most " + MAX_DETAILS + " tiles, "
                        + (area ? "this one has " + tiles : "none was given") + ". Without details you get the overview of any size");
            }
            if (countOnly || args.has("limit")) {
                throw new ToolException("limit and countOnly are for filtered hits, not for details");
            }
        } else if (!query.filters() && (countOnly || args.has("limit"))) {
            throw new ToolException("limit and countOnly need a filter, such as has: \"gold\"");
        }
        Vigil vigil = !fog ? null : w instanceof Vigil.Watched watched ? watched.vigil() : new Vigil(w);
        return w.read(() -> {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("fog", fog ? "on" : "off");
            Reader reader = new Reader(w, vigil);
            if (details) {
                reader.details(query, from, to, result);
            } else if (query.filters()) {
                reader.hits(query, from, to, limit, countOnly, result);
            } else {
                reader.overview(from, to, result);
            }
            return result;
        });
    }

    /** The reading of one call */
    private static final class Reader {

        private final WorldSource w;
        private final IMapController map;
        /** The eyes of the keeper, {@code null} without fog */
        private final Vigil vigil;
        private Predicate<Point> blocked;
        private Short landRoom;

        Reader(WorldSource w, Vigil vigil) {
            this.w = w;
            this.map = w.map();
            this.vigil = vigil;
        }

        private boolean sees(Point p) {
            return vigil == null || vigil.sees(p);
        }

        private IMapTileInformation tile(Point p) {
            return map.getMapData().getTile(p);
        }

        private IRoomController roomAt(Point p) {
            IRoomController room = map.getRoomControllerByCoordinates(p);
            return room == null || room.getRoomInstance().isDestroyed() ? null : room;
        }

        private boolean blocked(Point p) {
            if (blocked == null) {
                blocked = KeeperActions.constructionBlocked(w);
            }
            return blocked.test(p);
        }

        /** Free own floor, as the room placement of the game asks: no room, nothing that stands in the way */
        private boolean buildable(Point p) {
            if (landRoom == null) {
                landRoom = w.buildableRooms().stream().filter(r -> r.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_LAND))
                        .map(Room::getRoomId).findFirst().orElse((short) -1);
            }
            return landRoom >= 0 && map.isBuildable(p, LevelWorld.KEEPER, landRoom) && !blocked(p);
        }

        private boolean claimable(Point p) {
            return map.isClaimableTile(p, LevelWorld.KEEPER);
        }

        private boolean diggable(Point p) {
            IMapTileInformation tile = tile(p);
            return LevelAdviceTools.diggable(map.getTerrain(tile), tile.getOwnerId());
        }

        private static boolean goldSeam(Terrain terrain) {
            return terrain.getGoldValue() != 0 && !terrain.getFlags().contains(Terrain.TerrainFlag.IMPENETRABLE);
        }

        private static boolean gems(Terrain terrain) {
            return terrain.getGoldValue() != 0 && terrain.getFlags().contains(Terrain.TerrainFlag.IMPENETRABLE);
        }

        private boolean damaged(Point p) {
            IMapTileInformation tile = tile(p);
            if (map.getTerrain(tile).getFlags().contains(Terrain.TerrainFlag.OWNABLE) && tile.getOwnerId() != 0
                    && !tile.isAtFullHealth()) {
                return true;
            }
            for (EntityId id : entities(p)) {
                Health health = w.entityData().getComponent(id, Health.class);
                if (health != null && health.health < health.maxHealth && w.entityData().getComponent(id, DoorComponent.class) != null) {
                    return true;
                }
            }
            return false;
        }

        private java.util.Collection<EntityId> entities(Point p) {
            return w.game().getEntityLookupService().getEntitiesInLocation(p);
        }

        private EntityId placed(Point p, Class<? extends com.simsilica.es.EntityComponent> component) {
            for (EntityId id : entities(p)) {
                if (w.entityData().getComponent(id, component) != null) {
                    return id;
                }
            }
            return null;
        }

        private String ownerClass(IMapTileInformation tile) {
            return LevelMapTools.ownerClass(map, tile);
        }

        private boolean matches(Query q, Point p) {
            if (!sees(p)) {
                return false;
            }
            IMapTileInformation tile = tile(p);
            Terrain terrain = map.getTerrain(tile);
            if (q.near() != null && q.radius() >= 0 && Vigil.distance(q.near(), p) > q.radius()) {
                return false;
            }
            if (q.terrain() != null && !plain(String.valueOf(terrain.getName())).equals(q.terrain())) {
                return false;
            }
            if (q.owner() != null && !q.owner().equals(ownerClass(tile))) {
                return false;
            }
            if (q.room() != null) {
                IRoomController room = roomAt(p);
                if (room == null || !plain(room.getRoom().getName()).equals(q.room())) {
                    return false;
                }
            }
            if (q.has() != null && !switch (q.has()) {
                case "gold" -> goldSeam(terrain) && tile.getGold() > 0;
                case "gems" -> gems(terrain);
                case "trap" -> placed(p, TrapComponent.class) != null;
                case "door" -> placed(p, DoorComponent.class) != null;
                default -> roomAt(p) != null;
            }) {
                return false;
            }
            return (!q.tagged() || tile.isSelected(LevelWorld.KEEPER))
                    && (!q.flashed() || tile.isFlashed(LevelWorld.KEEPER))
                    && (!q.damaged() || damaged(p))
                    && (!q.diggable() || diggable(p))
                    && (!q.buildable() || buildable(p))
                    && (!q.claimable() || claimable(p));
        }

        // ------------------------------------------------------------ the overview
        void overview(Point from, Point to, Map<String, Object> result) {
            Map<String, Character> chars = new HashMap<>();
            Map<Character, String> legend = new LinkedHashMap<>();
            List<String> rows = new ArrayList<>();
            int label = String.valueOf(to.y).length();
            int digits = String.valueOf(to.x).length();
            for (int digit = digits - 1; digit >= 0; digit--) {
                StringBuilder line = new StringBuilder(" ".repeat(label + 1));
                for (int x = from.x; x <= to.x; x++) {
                    int scale = (int) Math.pow(10, digit);
                    line.append(digit > 0 && x < scale ? " " : String.valueOf(x / scale % 10));
                }
                rows.add(line.toString());
            }
            for (int y = from.y; y <= to.y; y++) {
                StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "%" + label + "d ", y));
                for (int x = from.x; x <= to.x; x++) {
                    line.append(character(new Point(x, y), chars, legend));
                }
                rows.add(line.toString());
            }
            result.put("area", List.of(from.x, from.y, to.x, to.y));
            result.put("map", rows);
            Map<String, String> sorted = new LinkedHashMap<>();
            legend.entrySet().stream().sorted(Map.Entry.comparingByValue())
                    .forEach(e -> sorted.put(String.valueOf(e.getKey()), e.getValue()));
            result.put("legend", sorted);
        }

        private char character(Point p, Map<String, Character> chars, Map<Character, String> legend) {
            if (!sees(p)) {
                return allocate(chars, legend, "not seen (fog)", HIDDEN.charAt(0));
            }
            IMapTileInformation tile = tile(p);
            EntityId door = placed(p, DoorComponent.class);
            EntityId trap = door == null ? placed(p, TrapComponent.class) : null;
            if (door != null || trap != null) {
                boolean own = w.ownerOf(door != null ? door : trap) == LevelWorld.KEEPER;
                return allocate(chars, legend, (door != null ? "door" : "trap") + (own ? " (mine)" : " (not mine)"),
                        door != null ? own ? '|' : '/' : own ? '^' : 'v');
            }
            if (tile.isSelected(LevelWorld.KEEPER)) {
                return allocate(chars, legend, "tagged for digging", '!');
            }
            Terrain terrain = map.getTerrain(tile);
            IRoomController room = roomAt(p);
            Set<Terrain.TerrainFlag> flags = terrain.getFlags();
            boolean solid = flags.contains(Terrain.TerrainFlag.SOLID);
            boolean ownable = flags.contains(Terrain.TerrainFlag.OWNABLE);
            String owner = room != null || ownable ? ownerClass(tile) : null;
            String name = room != null ? room.getRoom().getName() : String.valueOf(terrain.getName());
            char wanted;
            if (room != null) {
                char first = ROOM_CHARS.getOrDefault(plain(name), Character.toUpperCase(name.charAt(0)));
                wanted = "me".equals(owner) ? first : Character.toLowerCase(first);
            } else if (gems(terrain)) {
                wanted = '*';
            } else if (goldSeam(terrain)) {
                wanted = '$';
            } else if (flags.contains(Terrain.TerrainFlag.WATER)) {
                wanted = '~';
            } else if (flags.contains(Terrain.TerrainFlag.LAVA)) {
                wanted = '%';
            } else if (plain(name).equals("edgeofmap")) {
                wanted = '.';
            } else if (solid && flags.contains(Terrain.TerrainFlag.IMPENETRABLE)) {
                wanted = 'X';
            } else if (solid && ownable) {
                wanted = "me".equals(owner) ? 'W' : "enemy".equals(owner) ? 'V' : 'N';
            } else if (solid) {
                wanted = '#';
            } else if (ownable) {
                wanted = "me".equals(owner) ? '+' : "enemy".equals(owner) ? '-' : ',';
            } else {
                wanted = ':';
            }
            String what = (room != null ? "room " : "") + name
                    + (owner == null ? "" : " (" + (owner.equals("me") ? "mine" : owner) + ")");
            return allocate(chars, legend, what, wanted);
        }

        private static char allocate(Map<String, Character> chars, Map<Character, String> legend, String what, char wanted) {
            Character known = chars.get(what);
            if (known != null) {
                return known;
            }
            char result = wanted;
            for (int i = 0; legend.containsKey(result) && i < SPARE.length(); i++) {
                result = SPARE.charAt(i);
            }
            chars.put(what, result);
            legend.put(result, what);
            return result;
        }

        // ------------------------------------------------------------ the hits
        /** Matching tiles that belong together */
        private record Group(IRoomController room, List<Point> tiles) {
        }

        void hits(Query q, Point from, Point to, int limit, boolean countOnly, Map<String, Object> result) {
            Set<Point> matching = new java.util.LinkedHashSet<>();
            for (int y = from.y; y <= to.y; y++) {
                for (int x = from.x; x <= to.x; x++) {
                    Point p = new Point(x, y);
                    if (matches(q, p)) {
                        matching.add(p);
                    }
                }
            }
            List<Group> groups = groups(matching);
            Comparator<Group> order = Comparator.comparingInt((Group g) -> -g.tiles().size());
            if (q.near() != null) {
                order = Comparator.comparingInt((Group g) -> distance(q.near(), g.tiles())).thenComparing(order);
            }
            groups.sort(order);
            result.put("groups", groups.size());
            result.put("tiles", matching.size());
            int gold = gold(matching);
            if (gold > 0) {
                result.put("gold", gold);
            }
            if (countOnly) {
                return;
            }
            result.put("hits", groups.stream().limit(limit).map(g -> describe(g, q)).toList());
            if (groups.size() > limit) {
                result.put("cut", (groups.size() - limit) + " more groups not listed (limit " + limit + ")");
            }
        }

        /** A room instance is one group, other tiles are joined with their neighbours of the same terrain and owner */
        private List<Group> groups(Set<Point> matching) {
            List<Group> result = new ArrayList<>();
            Map<IRoomController, Group> rooms = new LinkedHashMap<>();
            Set<Point> done = new HashSet<>();
            for (Point start : matching) {
                IRoomController room = roomAt(start);
                if (room != null) {
                    rooms.computeIfAbsent(room, r -> new Group(r, new ArrayList<>())).tiles().add(start);
                    continue;
                }
                if (!done.add(start)) {
                    continue;
                }
                List<Point> tiles = new ArrayList<>();
                ArrayDeque<Point> open = new ArrayDeque<>(List.of(start));
                while (!open.isEmpty()) {
                    Point p = open.removeFirst();
                    tiles.add(p);
                    for (Point n : List.of(new Point(p.x + 1, p.y), new Point(p.x - 1, p.y), new Point(p.x, p.y + 1),
                            new Point(p.x, p.y - 1))) {
                        if (matching.contains(n) && roomAt(n) == null && tile(n).getTerrainId() == tile(start).getTerrainId()
                                && tile(n).getOwnerId() == tile(start).getOwnerId() && done.add(n)) {
                            open.addLast(n);
                        }
                    }
                }
                result.add(new Group(null, tiles));
            }
            result.addAll(rooms.values());
            return result;
        }

        private static int distance(Point from, List<Point> tiles) {
            return tiles.stream().mapToInt(p -> Vigil.distance(from, p)).min().orElse(0);
        }

        private int gold(java.util.Collection<Point> tiles) {
            return tiles.stream().filter(p -> goldSeam(map.getTerrain(tile(p)))).mapToInt(p -> tile(p).getGold()).sum();
        }

        private Map<String, Object> describe(Group group, Query q) {
            Map<String, Object> result = new LinkedHashMap<>();
            Point first = group.tiles().get(0);
            IMapTileInformation tile = tile(first);
            if (group.room() != null) {
                result.put("room", group.room().getRoom().getName());
                result.put("id", WorldTools.roomId(map, group.room()));
                WorldTools.putPrisonState(result, group.room());
            } else {
                result.put("terrain", map.getTerrain(tile).getName());
            }
            if (ownerClass(tile) != null) {
                result.put("owner", tile.getOwnerId());
            }
            result.put("tiles", group.tiles().size());
            int gold = gold(group.tiles());
            if (gold > 0) {
                result.put("gold", gold);
            }
            if (q.near() != null) {
                result.put("distance", distance(q.near(), group.tiles()));
            }
            List<String> placed = new ArrayList<>();
            for (Point p : group.tiles()) {
                for (EntityId id : entities(p)) {
                    if (w.entityData().getComponent(id, DoorComponent.class) != null
                            || w.entityData().getComponent(id, TrapComponent.class) != null) {
                        placed.add(thing(id) + " at " + p.x + "," + p.y);
                    }
                }
            }
            if (!placed.isEmpty()) {
                result.put("things", placed);
            }
            if (group.room() != null && tile.getOwnerId() != LevelWorld.KEEPER
                    && !group.room().getRoomInstance().getCoordinates().stream().allMatch(this::sees)) {
                result.put("partlyHidden", true);
            }
            result.put("rects", rectangles(group.tiles()));
            return result;
        }

        // ------------------------------------------------------------ the details
        void details(Query q, Point from, Point to, Map<String, Object> result) {
            Map<Map<String, Object>, List<Point>> equal = new LinkedHashMap<>();
            for (int y = from.y; y <= to.y; y++) {
                for (int x = from.x; x <= to.x; x++) {
                    Point p = new Point(x, y);
                    if (q.filters() && !matches(q, p)) {
                        continue;
                    }
                    equal.computeIfAbsent(describe(p), k -> new ArrayList<>()).add(p);
                }
            }
            result.put("area", List.of(from.x, from.y, to.x, to.y));
            result.put("groups", equal.entrySet().stream().map(e -> {
                Map<String, Object> group = new LinkedHashMap<>(e.getKey());
                group.put("tiles", e.getValue().size());
                int gold = e.getKey().containsKey("notExplored") ? 0 : gold(e.getValue());
                if (gold > 0) {
                    group.put("gold", gold);
                }
                group.put("rects", rectangles(e.getValue()));
                return group;
            }).toList());
        }

        /** What is true of one tile, equal for tiles that are alike */
        private Map<String, Object> describe(Point p) {
            Map<String, Object> result = new LinkedHashMap<>();
            if (!sees(p)) {
                result.put("notExplored", true);
                return result;
            }
            IMapTileInformation tile = tile(p);
            Terrain terrain = map.getTerrain(tile);
            result.put("terrain", terrain.getName());
            if (ownerClass(tile) != null) {
                result.put("owner", tile.getOwnerId());
            }
            IRoomController room = roomAt(p);
            if (room != null) {
                result.put("room", room.getRoom().getName() + " " + WorldTools.roomId(map, room));
                WorldTools.putPrisonState(result, room);
                if (tile.getOwnerId() != LevelWorld.KEEPER
                        && !room.getRoomInstance().getCoordinates().stream().allMatch(this::sees)) {
                    result.put("partlyHidden", true);
                }
            }
            if (tile.isSelected(LevelWorld.KEEPER)) {
                result.put("tagged", true);
            }
            if (tile.isFlashed(LevelWorld.KEEPER)) {
                result.put("flashed", true);
            }
            if (damaged(p)) {
                result.put("damaged", true);
            }
            if (buildable(p)) {
                result.put("buildable", true);
            }
            if (claimable(p)) {
                result.put("claimable", true);
            }
            if (diggable(p)) {
                result.put("diggable", true);
            }
            if (!terrain.getFlags().contains(Terrain.TerrainFlag.SOLID) && blocked(p)) {
                result.put("blocksBuilding", true);
            }
            Map<String, Integer> things = new java.util.TreeMap<>();
            entities(p).forEach(id -> things.merge(thing(id), 1, Integer::sum));
            if (!things.isEmpty()) {
                result.put("things", things.entrySet().stream()
                        .map(e -> e.getValue() == 1 ? e.getKey() : e.getValue() + "x " + e.getKey()).toList());
            }
            return result;
        }

        private String thing(EntityId id) {
            EntityData data = w.entityData();
            CreatureComponent creature = data.getComponent(id, CreatureComponent.class);
            ObjectComponent object = data.getComponent(id, ObjectComponent.class);
            DoorComponent door = data.getComponent(id, DoorComponent.class);
            TrapComponent trap = data.getComponent(id, TrapComponent.class);
            String name;
            if (creature != null) {
                name = "creature " + w.level().getCreature(creature.creatureId).getName();
            } else if (door != null) {
                name = "door " + w.level().getDoorById(door.doorId).getName() + (door.locked ? " locked" : "");
            } else if (trap != null) {
                name = "trap " + w.level().getTrapById(trap.trapId).getName();
            } else if (object != null) {
                Gold gold = data.getComponent(id, Gold.class);
                name = gold != null ? "loose gold " + gold.gold : "object " + w.level().getObject(object.objectId).getName();
            } else {
                name = "other";
            }
            return w.ownerOf(id) < 0 ? name : name + " (p" + w.ownerOf(id) + ")";
        }
    }

    /** "me", "enemy" or "neutral", {@code null} for a tile that nobody can own */
    static String ownerClass(IMapController map, IMapTileInformation tile) {
        short owner = tile.getOwnerId();
        if (owner == LevelWorld.KEEPER) {
            return "me";
        }
        if (Vigil.enemy(owner)) {
            return "enemy";
        }
        // Rock and water carry the neutral or no owner too, only what can be owned counts as neutral
        return owner == Player.NEUTRAL_PLAYER_ID && map.getTerrain(tile).getFlags().contains(Terrain.TerrainFlag.OWNABLE)
                ? "neutral" : null;
    }

    /**
     * Rectangles [x1, y1, x2, y2] that cover the tiles exactly: every tile once and no other one. From the first free tile
     * row by row, as wide as it goes and then as high
     */
    static List<List<Integer>> rectangles(java.util.Collection<Point> tiles) {
        List<Point> order = new ArrayList<>(tiles);
        order.sort(Comparator.<Point>comparingInt(p -> p.y).thenComparingInt(p -> p.x));
        Set<Point> free = new HashSet<>(order);
        List<List<Integer>> result = new ArrayList<>();
        for (Point start : order) {
            if (!free.contains(start)) {
                continue;
            }
            int x2 = start.x;
            while (free.contains(new Point(x2 + 1, start.y))) {
                x2++;
            }
            int y2 = start.y;
            while (row(free, start.x, x2, y2 + 1)) {
                y2++;
            }
            for (int y = start.y; y <= y2; y++) {
                for (int x = start.x; x <= x2; x++) {
                    free.remove(new Point(x, y));
                }
            }
            result.add(List.of(start.x, start.y, x2, y2));
        }
        return result;
    }

    private static boolean row(Set<Point> free, int x1, int x2, int y) {
        for (int x = x1; x <= x2; x++) {
            if (!free.contains(new Point(x, y))) {
                return false;
            }
        }
        return true;
    }
}
