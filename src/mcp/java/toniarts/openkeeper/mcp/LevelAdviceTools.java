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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.TileWork;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.task.worker.DigTileTask;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * The read only helpers that answer a question before the keeper acts. They only tell what a player can see: what
 * the fog of war hides ({@link Vigil#sees}) is not looked at, the answer says so. They work on a {@link WorldSource},
 * so the headless world and the running game share them.
 */
final class LevelAdviceTools {

    /** The radius of level_compare_strength around its place, in tiles: the area of one fight */
    static final int DEFAULT_RADIUS = Vigil.PLACE_RADIUS;
    static final int MAX_RADIUS = 30;
    /** How much more health and damage make a side clearly stronger */
    static final double STRONGER = 1.25;
    /** How much more health and damage than theirs a proposed group has: above {@link #STRONGER}, to have some reserve */
    static final double RESERVE = 1.5;

    private static final String LEFT_OUT = "Sums of fighters only. Not counted: abilities, spells, ranged attacks, traps, doors, "
            + "walls in between, enemies you do not see.";

    /** The most tiles of one level_can_dig, it does path finding */
    static final int MAX_DIG_AREA = 200;
    private static final String NO_FLOOR = "noFloorBeside";
    private static final String NO_PATH = "noPathForImps";
    private static final Map<String, String> DIG_REASONS = Map.of(
            "notExplored", "not explored, nothing is known about it",
            "alreadyOpen", "already open floor, nothing to dig",
            "notDiggable", "this cannot be dug",
            "foreignWall", "a wall of another keeper that cannot be dug",
            NO_FLOOR, "no open floor beside it, dig the way to it first",
            NO_PATH, "there is floor beside it, but no imp can get there",
            "noImp", "no imp can work (none, all in the hand or down)");

    private final Supplier<WorldSource> source;

    LevelAdviceTools(Supplier<WorldSource> source) {
        this.source = source;
    }

    static void register(ToolRegistry r) {
        compareStrength(r);
        canDig(r);
        LevelPathTools.register(r);
        lineOfSight(r);
        PortalAdvice.register(r);
        LevelAvailable.register(r);
    }

    private static void lineOfSight(ToolRegistry r) {
        r.tool("level_line_of_sight", "Where to drop a ranged fighter: is there a free line from the tile x, y to a target? The target is "
                + "the tile toX, toY or the creature 'id' (one of the two). Returns clear (true, false, or null if the fog hides it), "
                + "distance (tiles) and reason. This is the game's own sight check: rock and walls block it, doors do not, creatures "
                + "do not. Range and whether the fighter has a ranged attack are not checked",
                Map.of("x", Map.of("type", "integer", "minimum", 0, "description", "Tile column the fighter would stand on"),
                        "y", Map.of("type", "integer", "minimum", 0, "description", "Tile row the fighter would stand on"),
                        "toX", Map.of("type", "integer", "minimum", 0, "description", "Target tile column, with toY"),
                        "toY", Map.of("type", "integer", "minimum", 0, "description", "Target tile row, with toX"),
                        "id", Map.of("type", "integer", "description", "Target creature id instead of toX, toY")),
                List.of("x", "y"), ToolRegistry.LEVEL_READ, env -> new LevelAdviceTools(env.source())::sight);
    }

    private static void canDig(ToolRegistry r) {
        Map<String, Object> column = Map.of("type", "integer", "minimum", 0, "description", "Tile column of the tile, or of a corner of the rectangle");
        Map<String, Object> row = Map.of("type", "integer", "minimum", 0, "description", "Tile row of the tile, or of a corner of the rectangle");
        r.tool("level_can_dig", "Before tagging, mostly for something far away: can our imps get there and dig? For the tile x1, y1, or the "
                + "rectangle to x2, y2 (at most " + MAX_DIG_AREA + " tiles). Returns canDig (something can be dug now), summary, now "
                + "[[x, y]] (an imp can dig it now), afterOthers [[x, y]] (only once other tiles of this rectangle are dug: tag them "
                + "together), no {reason: [[x, y]]} and why {reason: meaning}. Reasons: notExplored (fog, nothing is told), alreadyOpen, "
                + "notDiggable, foreignWall, noFloorBeside, noPathForImps, noImp. It asks the game's own dig task, changes nothing",
                Map.of("x1", column, "y1", row,
                        "x2", Map.of("type", "integer", "minimum", 0, "description", "Other corner column, default x1"),
                        "y2", Map.of("type", "integer", "minimum", 0, "description", "Other corner row, default y1")),
                List.of("x1", "y1"), ToolRegistry.LEVEL_READ, env -> new LevelAdviceTools(env.source())::dig);
    }

    private static void compareStrength(ToolRegistry r) {
        r.tool("level_compare_strength", "Before an attack: whom to send, or are the fighters you name strong enough? Without "
                + "'ids' it proposes 'group' [{id, type, level, health}]: the fewest of your available fighters with at least "
                + RESERVE + " times the health and damage of the enemies seen there (of equal sizes the nearer ones); 'us' are "
                + "the sums of the group. No 'group' if nothing is seen, or if all 'available' are not enough ('us' then sums all "
                + "of them). 'leftOut' counts who is not available and why (imp, dead, unconscious, captive, in hand, injured: "
                + LevelActionTools.DEFAULT_MIN_HEALTH + " percent health or less, sleeping, fighting or fleeing, angry, very hungry: the hunger of level_creatures' anger at 100 "
                + "or over). 'text' says so when the group would be enough only with the angry or very hungry ones: feed them first "
                + "or name them by ids. With 'ids': sums "
                + "for both sides, as level_summary's strength: {n, health (now), meleeDamage (one hit of each), levels}. us: your "
                + "creatures in 'ids'; enemies: the enemy fighters you see within 'radius' tiles of x, y. verdict: 'stronger' (health "
                + "and damage at least " + STRONGER + " times theirs), 'weaker' (both lower), 'unclear', 'noEnemySeen', 'unknown' "
                + "(place not explored), 'noFighter'. 'skipped' names the ids that are not counted and why (imp, dead, unconscious, "
                + "captive, in hand, not yours). Only the sums: abilities, spells, ranged attacks, traps, doors, walls between and "
                + "unseen enemies are left out",
                Map.of("ids", Map.of("type", "array", "items", Map.of("type", "integer"), "minItems", 1,
                        "description", "The ids of your creatures that would attack, see level_creatures; leave out to get a group proposed"),
                        "x", Map.of("type", "integer", "minimum", 0, "description", "Tile column of the place to attack"),
                        "y", Map.of("type", "integer", "minimum", 0, "description", "Tile row of the place to attack"),
                        "radius", Map.of("type", "integer", "minimum", 1, "maximum", MAX_RADIUS,
                                "description", "Enemies this many tiles around the place count, default " + DEFAULT_RADIUS)),
                List.of("x", "y"), ToolRegistry.LEVEL_READ, env -> new LevelAdviceTools(env.source())::compare);
    }

    private static Vigil vigil(WorldSource w) {
        return w instanceof Vigil.Watched watched ? watched.vigil() : new Vigil(w);
    }

    /** The keeper's workers that can work now: on the map, alive, not captive and not in the hand */
    static List<ICreatureController> workers(WorldSource w) {
        return w.creatures().stream()
                .filter(id -> w.ownerOf(id) == LevelWorld.KEEPER && w.tileOf(id) != null && Vigil.active(w, id)
                        && w.entityData().getComponent(id, CreatureComponent.class).worker)
                .map(w::creatureController).toList();
    }

    // ---------------------------------------------------------------- digging
    private Object dig(ToolArgs args) {
        WorldSource w = source.get();
        Point a = LevelReadTools.tile(w, args, "x1", "y1");
        if (args.has("x2") != args.has("y2")) {
            throw new ToolException("give x2 and y2 both, or neither");
        }
        Point b = args.has("x2") ? LevelReadTools.tile(w, args, "x2", "y2") : a;
        Point from = new Point(Math.min(a.x, b.x), Math.min(a.y, b.y));
        Point to = new Point(Math.max(a.x, b.x), Math.max(a.y, b.y));
        int area = (to.x - from.x + 1) * (to.y - from.y + 1);
        if (area > MAX_DIG_AREA) {
            throw new ToolException("the rectangle has " + area + " tiles, at most " + MAX_DIG_AREA);
        }
        Vigil vigil = vigil(w);
        return w.read(() -> {
            List<ICreatureController> imps = workers(w);
            List<Point> now = new ArrayList<>();
            List<Point> waiting = new ArrayList<>();
            Map<Point, String> no = new LinkedHashMap<>();
            for (int y = from.y; y <= to.y; y++) {
                for (int x = from.x; x <= to.x; x++) {
                    Point p = new Point(x, y);
                    String why = whyNotNow(w, vigil, p, imps);
                    if (why == null) {
                        now.add(p);
                        continue;
                    }
                    no.put(p, why);
                    if (why.equals(NO_FLOOR) || why.equals(NO_PATH)) {
                        waiting.add(p);
                    }
                }
            }

            // Digging a tile opens a way to the ones next to it, gems never give way
            List<Point> after = new ArrayList<>();
            Set<Point> open = new HashSet<>(now);
            for (boolean found = true; found;) {
                found = false;
                for (Point p : List.copyOf(waiting)) {
                    if (neighbours(w, p).anyMatch(n -> open.contains(n)
                            && !w.map().getTerrain(w.map().getMapData().getTile(n)).getFlags().contains(Terrain.TerrainFlag.IMPENETRABLE))) {
                        waiting.remove(p);
                        no.remove(p);
                        after.add(p);
                        open.add(p);
                        found = true;
                    }
                }
            }
            return describeDig(now, after, no, area);
        });
    }

    private static java.util.stream.Stream<Point> neighbours(WorldSource w, Point p) {
        return Arrays.stream(WorldUtils.getSurroundingTiles(w.map().getMapData(), p, false)).filter(n -> !n.equals(p));
    }

    /** Whether the keeper's dig tool can tag such a tile: the rule of the game's tagging, see MapController.selectTiles */
    static boolean diggable(Terrain terrain, short owner) {
        return terrain.getFlags().contains(Terrain.TerrainFlag.TAGGABLE)
                && TileWork.canDamageTile(terrain, owner, LevelWorld.KEEPER);
    }

    /** Why no imp can dig the tile now, {@code null} if one can */
    private static String whyNotNow(WorldSource w, Vigil vigil, Point p, List<ICreatureController> imps) {
        if (!vigil.sees(p)) {
            return "notExplored";
        }
        IMapTileInformation tile = w.map().getMapData().getTile(p);
        Terrain terrain = w.map().getTerrain(tile);
        if (!diggable(terrain, tile.getOwnerId())) {
            if (!terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
                return "alreadyOpen";
            }
            return terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE) && tile.getOwnerId() != LevelWorld.KEEPER
                    ? "foreignWall" : "notDiggable";
        }
        if (imps.isEmpty()) {
            return "noImp";
        }
        // A spot in the fog is none the player knows of
        if (neighbours(w, p).noneMatch(n -> !w.map().isSolid(n) && vigil.sees(n))) {
            return NO_FLOOR;
        }
        DigTileTask task = new DigTileTask(w.game().getNavigationService(), w.map(), p, LevelWorld.KEEPER, w.entityData(),
                w.game().getEntityLookupService(),
                (int) w.game().getLevelVariable(Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY));
        return imps.stream().anyMatch(task::isReachable) ? null : NO_PATH;
    }

    private static Map<String, Object> describeDig(List<Point> now, List<Point> after, Map<Point, String> no, int area) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("canDig", !now.isEmpty());
        if (area == 1) {
            result.put("summary", now.isEmpty() ? "No: " + DIG_REASONS.get(no.values().iterator().next()) : "Yes, an imp can dig it now.");
        } else {
            result.put("summary", now.size() + " can be dug now, " + after.size() + " only after others of the rectangle, "
                    + no.size() + " not.");
        }
        if (!now.isEmpty()) {
            result.put("now", now.stream().map(p -> List.of(p.x, p.y)).toList());
        }
        if (!after.isEmpty()) {
            result.put("afterOthers", after.stream().map(p -> List.of(p.x, p.y)).toList());
        }
        if (!no.isEmpty()) {
            Map<String, List<List<Integer>>> byReason = new TreeMap<>();
            no.forEach((p, why) -> byReason.computeIfAbsent(why, k -> new ArrayList<>()).add(List.of(p.x, p.y)));
            result.put("no", byReason);
            result.put("why", byReason.keySet().stream().collect(Collectors.toMap(k -> k, DIG_REASONS::get, (x, y) -> x, TreeMap::new)));
        }
        return result;
    }

    // ---------------------------------------------------------------- line of sight
    private Object sight(ToolArgs args) {
        WorldSource w = source.get();
        Point from = LevelReadTools.tile(w, args, "x", "y");
        boolean tile = args.has("toX") || args.has("toY");
        if (tile == args.has("id") || args.has("toX") != args.has("toY")) {
            throw new ToolException("give the target as toX and toY, or as id");
        }
        Point to = tile ? LevelReadTools.tile(w, args, "toX", "toY") : null;
        Long id = tile ? null : args.integer("id", 0, Long.MAX_VALUE);
        Vigil vigil = vigil(w);
        return w.read(() -> {
            Vector3f start = WorldUtils.pointToVector3f(from);
            Vector3f end = to == null ? positionOf(w, vigil, id) : WorldUtils.pointToVector3f(to);
            Point target = WorldUtils.vectorToPoint(end);
            Boolean clear;
            String reason;
            if (!vigil.sees(from) || !vigil.sees(target)) {
                clear = null;
                reason = "one end is not explored";
            } else {
                boolean free = w.game().getEntityLookupService().hasLineOfSight(start, end);
                List<Point> line = tilesOfLine(start, end);
                if (line.stream().allMatch(vigil::sees)) {
                    clear = free;
                    reason = free ? "free" : "rock or a wall is in the way";
                } else if (!free && line.stream().skip(1).anyMatch(p -> vigil.sees(p) && w.map().isSolid(p))) {
                    clear = false;
                    reason = "rock or a wall is in the way";
                } else {
                    clear = null;
                    reason = "the line crosses terrain that is not explored";
                }
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("clear", clear);
            result.put("distance", Math.round(Math.hypot(end.x - start.x, end.z - start.z) / WorldUtils.TILE_WIDTH * 10) / 10.0);
            result.put("reason", reason);
            return result;
        });
    }

    /** Where a creature stands, only for one of the keeper's or one it sees: a hidden one reads like none */
    private static Vector3f positionOf(WorldSource w, Vigil vigil, long id) {
        for (EntityId creature : w.creatures()) {
            if (creature.getId() != id) {
                continue;
            }
            Point tile = w.tileOf(creature);
            boolean own = w.ownerOf(creature) == LevelWorld.KEEPER;
            if (own && (tile == null || w.inHand(creature))) {
                throw new ToolException("creature " + id + " is in your hand");
            }
            if (tile != null && !w.inHand(creature) && (own || vigil.sees(tile))) {
                return w.entityData().getComponent(creature, Position.class).position;
            }
        }
        throw new ToolException("no creature with id " + id + " that you can see");
    }

    /** The tiles the line runs through, both ways at a corner: only to ask the fog about them */
    private static List<Point> tilesOfLine(Vector3f from, Vector3f to) {
        float dx = to.x - from.x;
        float dz = to.z - from.z;
        int steps = (int) Math.ceil(Math.hypot(dx, dz) / WorldUtils.TILE_WIDTH * 50) + 1;
        float side = WorldUtils.TILE_WIDTH / 100;
        Set<Point> result = new LinkedHashSet<>();
        for (int i = 0; i <= steps; i++) {
            float x = from.x + dx * i / steps;
            float z = from.z + dz * i / steps;
            for (float ox : new float[]{-side, side}) {
                for (float oz : new float[]{-side, side}) {
                    result.add(WorldUtils.vectorToPoint(x + ox, z + oz));
                }
            }
        }
        return List.copyOf(result);
    }

    // ---------------------------------------------------------------- strength
    private Object compare(ToolArgs args) {
        WorldSource w = source.get();
        List<Long> ids = args.has("ids") ? args.integers("ids") : null;
        Point place = LevelReadTools.tile(w, args, "x", "y");
        int radius = (int) args.integer("radius", 1, MAX_RADIUS, DEFAULT_RADIUS);
        Vigil vigil = vigil(w);
        return w.read(() -> {
            Map<Long, EntityId> creatures = new HashMap<>();
            w.creatures().forEach(c -> creatures.put(c.getId(), c));
            LevelSummary.Strength theirs = new LevelSummary.Strength();
            for (EntityId id : creatures.values()) {
                Point tile = w.tileOf(id);
                if (Vigil.enemy(w.ownerOf(id)) && tile != null && Vigil.distance(tile, place) <= radius && vigil.sees(tile)
                        && Vigil.active(w, id) && Vigil.fighter(w, id)) {
                    theirs.add(w, id);
                }
            }

            boolean explored = vigil.sees(place);
            boolean dark = false;
            for (int y = Math.max(0, place.y - radius); y <= Math.min(w.height() - 1, place.y + radius) && !dark; y++) {
                for (int x = Math.max(0, place.x - radius); x <= Math.min(w.width() - 1, place.x + radius) && !dark; x++) {
                    dark = !vigil.sees(new Point(x, y));
                }
            }

            String fog = !explored ? " The place is not explored: what is there is unknown."
                    : dark ? " Parts of the area are not explored." : "";

            Map<String, Object> result = new LinkedHashMap<>();
            if (ids == null) {
                propose(w, vigil, place, theirs, explored, fog, result);
                result.put("radius", radius);
                result.put("note", LEFT_OUT);
                return result;
            }
            LevelSummary.Strength ours = new LevelSummary.Strength();
            Map<String, String> skipped = new LinkedHashMap<>();
            for (long id : ids.stream().distinct().toList()) {
                EntityId creature = creatures.get(id);
                String why = whyNotOurs(w, vigil, creature);
                if (why == null) {
                    ours.add(w, creature);
                } else {
                    skipped.put(String.valueOf(id), why);
                }
            }
            String verdict = verdict(ours, theirs, explored);
            result.put("verdict", verdict);
            result.put("text", text(verdict, ours, theirs) + fog);
            result.put("us", ours.describe());
            result.put("enemies", theirs.describe());
            result.put("radius", radius);
            if (!skipped.isEmpty()) {
                result.put("skipped", skipped);
            }
            result.put("note", LEFT_OUT);
            return result;
        });
    }

    /** The answer without ids: the smallest group of the keeper's available fighters that beats them with reserve */
    private static void propose(WorldSource w, Vigil vigil, Point place, LevelSummary.Strength theirs, boolean explored,
            String fog, Map<String, Object> result) {
        List<EntityId> available = new ArrayList<>();
        // Fit but for their mood
        List<EntityId> upset = new ArrayList<>();
        Map<String, Integer> leftOut = new TreeMap<>();
        for (EntityId id : w.creatures()) {
            if (w.ownerOf(id) != LevelWorld.KEEPER) {
                continue;
            }
            String why = whyNotOurs(w, vigil, id);
            if (why == null) {
                why = whyNotAvailable(w, id);
            }
            if (why == null) {
                why = whyTooUpset(w, id);
                if (why == null) {
                    available.add(id);
                } else {
                    upset.add(id);
                }
            }
            if (why != null) {
                leftOut.merge(why, 1, Integer::sum);
            }
        }
        // Nearest first, so of groups of one size the nearer one is taken
        available.sort(Comparator.comparingInt((EntityId id) -> distance(w, id, place))
                .thenComparingInt(id -> -w.entityData().getComponent(id, Health.class).health)
                .thenComparingLong(EntityId::getId));

        int health = (int) Math.ceil(theirs.health * RESERVE);
        int damage = (int) Math.ceil(theirs.damage * RESERVE);
        List<Integer> picked = theirs.n == 0 ? null : smallestGroup(strengths(w, available), health, damage);
        boolean enoughWithUpset = theirs.n > 0 && picked == null && !upset.isEmpty() && smallestGroup(
                strengths(w, java.util.stream.Stream.concat(available.stream(), upset.stream()).toList()), health, damage) != null;

        LevelSummary.Strength ours = new LevelSummary.Strength();
        (picked == null ? available : picked.stream().map(available::get).toList()).forEach(id -> ours.add(w, id));
        String verdict = theirs.n == 0 ? explored ? "noEnemySeen" : "unknown" : verdict(ours, theirs, explored);
        String text;
        if (theirs.n == 0) {
            text = text(verdict, ours, theirs);
        } else if (picked != null) {
            text = "Send these " + ours.n + " of " + available.size() + " available, the rest can stay."
                    + numbers(ours, theirs);
        } else if (available.isEmpty()) {
            text = "None of your fighters is available, see leftOut.";
        } else {
            text = "All " + available.size() + " available are not enough for " + RESERVE + " times their health and damage."
                    + numbers(ours, theirs);
        }
        if (enoughWithUpset) {
            text += " With the " + upset.size() + " angry or very hungry ones they would be enough: feed or calm them first, "
                    + "or name them by ids.";
        }
        result.put("verdict", verdict);
        result.put("text", text + fog);
        if (picked != null) {
            result.put("group", picked.stream().map(i -> member(w, available.get(i))).toList());
        }
        if (theirs.n > 0) {
            result.put("us", ours.describe());
        }
        result.put("enemies", theirs.describe());
        result.put("reserve", RESERVE);
        result.put("available", available.size());
        if (!leftOut.isEmpty()) {
            result.put("leftOut", leftOut);
        }
    }

    /** Why a fighter that could attack is better not sent, {@code null} if it is fit for it */
    private static String whyNotAvailable(WorldSource w, EntityId id) {
        CreatureAi ai = w.entityData().getComponent(id, CreatureAi.class);
        CreatureState state = ai == null ? null : ai.getCreatureState();
        if (state == CreatureState.SLEEPING || state == CreatureState.RECUPERATING) {
            return "sleeping";
        }
        String doing = LevelSummary.doing(w, id);
        if (doing.equals("fighting") || doing.equals("fleeing")) {
            return "fighting or fleeing";
        }
        Health health = w.entityData().getComponent(id, Health.class);
        return health.health * 100L <= (long) health.maxHealth * LevelActionTools.DEFAULT_MIN_HEALTH ? "injured" : null;
    }

    /** Why the mood of a fighter keeps it out of a proposed group, {@code null} if it does not */
    private static String whyTooUpset(WorldSource w, EntityId id) {
        Satisfaction satisfaction = Satisfaction.of(w, id);
        if (satisfaction == null) {
            return null;
        }
        if (satisfaction.state() == 2) {
            return "angry";
        }
        return satisfaction.anger().getOrDefault("hunger", 0) >= 100 ? "very hungry" : null;
    }

    private static List<LevelSummary.Strength> strengths(WorldSource w, List<EntityId> fighters) {
        return fighters.stream().map(id -> {
            LevelSummary.Strength one = new LevelSummary.Strength();
            one.add(w, id);
            return one;
        }).toList();
    }

    /** The distance of a creature to the place in tiles, the farthest for one that stands nowhere */
    private static int distance(WorldSource w, EntityId id, Point place) {
        Point tile = w.tileOf(id);
        return tile == null ? Integer.MAX_VALUE : Vigil.distance(tile, place);
    }

    /**
     * The fewest fighters whose health and damage sums both reach what is needed, as indexes into {@code fighters},
     * {@code null} if all together do not. Of the groups of that size it takes one that ends as early in the list as
     * possible. Exact, not greedy: per group size it keeps every pair of sums that no other group of the size beats.
     */
    static List<Integer> smallestGroup(List<LevelSummary.Strength> fighters, int health, int damage) {
        record Group(int health, int damage, int last, Group before) {
        }
        List<List<Group>> bySize = new ArrayList<>();
        bySize.add(new ArrayList<>(List.of(new Group(0, 0, -1, null))));
        Group[] found = new Group[fighters.size() + 1];
        for (int i = 0; i < fighters.size(); i++) {
            LevelSummary.Strength one = fighters.get(i);
            bySize.add(new ArrayList<>());
            // Larger sizes first, so a fighter is taken once
            for (int size = i + 1; size > 0; size--) {
                List<Group> groups = bySize.get(size);
                for (Group g : bySize.get(size - 1)) {
                    // What is more than needed counts no more
                    int h = Math.min(health, g.health() + one.health);
                    int d = Math.min(damage, g.damage() + one.damage);
                    if (groups.stream().noneMatch(o -> o.health() >= h && o.damage() >= d)) {
                        groups.removeIf(o -> h >= o.health() && d >= o.damage());
                        Group grown = new Group(h, d, i, g);
                        groups.add(grown);
                        if (h == health && d == damage && found[size] == null) {
                            found[size] = grown;
                        }
                    }
                }
            }
        }
        for (Group group : found) {
            if (group != null) {
                List<Integer> result = new ArrayList<>();
                for (Group g = group; g.before() != null; g = g.before()) {
                    result.add(0, g.last());
                }
                return result;
            }
        }
        return null;
    }

    private static Map<String, Object> member(WorldSource w, EntityId id) {
        Creature type = w.level().getCreature(w.entityData().getComponent(id, CreatureComponent.class).creatureId);
        CreatureExperience experience = w.entityData().getComponent(id, CreatureExperience.class);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id.getId());
        result.put("type", type == null ? "unknown" : type.getName());
        result.put("level", experience == null ? 1 : experience.level);
        result.put("health", w.entityData().getComponent(id, Health.class).health);
        return result;
    }

    /** Why the id is not one of the keeper's fighters that could attack, {@code null} if it is */
    private static String whyNotOurs(WorldSource w, Vigil vigil, EntityId id) {
        if (id == null) {
            return "no such creature of yours";
        }
        if (w.ownerOf(id) != LevelWorld.KEEPER) {
            // An id in the fog must not tell that there is something
            Point tile = w.tileOf(id);
            return tile != null && vigil.sees(tile) ? "not your creature" : "no such creature of yours";
        }
        if (w.entityData().getComponent(id, Death.class) != null || w.entityData().getComponent(id, Health.class) == null) {
            return "dead";
        }
        String doing = LevelSummary.doing(w, id);
        if (doing.equals("hand")) {
            return "in your hand, drop it first";
        }
        if (doing.equals("unconscious") || doing.equals("captive")) {
            return doing;
        }
        if (w.entityData().getComponent(id, CreatureComponent.class).worker && !Vigil.fighter(w, id)) {
            return "imp, not a fighter";
        }
        return null;
    }

    private static String verdict(LevelSummary.Strength ours, LevelSummary.Strength theirs, boolean explored) {
        if (ours.n == 0) {
            return "noFighter";
        }
        if (theirs.n == 0) {
            return explored ? "noEnemySeen" : "unknown";
        }
        if (ours.health >= theirs.health * STRONGER && ours.damage >= theirs.damage * STRONGER) {
            return "stronger";
        }
        return ours.health < theirs.health && ours.damage < theirs.damage ? "weaker" : "unclear";
    }

    private static String numbers(LevelSummary.Strength ours, LevelSummary.Strength theirs) {
        return " Fighters " + ours.n + " vs " + theirs.n + ", health " + ours.health + " vs " + theirs.health
                + ", damage " + ours.damage + " vs " + theirs.damage + ".";
    }

    private static String text(String verdict, LevelSummary.Strength ours, LevelSummary.Strength theirs) {
        String numbers = numbers(ours, theirs);
        return switch (verdict) {
            case "noFighter" -> "None of these ids can fight.";
            case "noEnemySeen" -> "No enemy fighter seen there, that does not mean there is none.";
            case "unknown" -> "No enemy can be counted there.";
            case "stronger" -> "You are clearly stronger." + numbers;
            case "weaker" -> "You are weaker, do not attack like this." + numbers;
            default -> "Close or mixed, risky." + numbers;
        };
    }
}
