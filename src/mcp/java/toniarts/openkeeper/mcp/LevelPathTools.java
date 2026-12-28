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

import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.controller.KeeperActions;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;

/**
 * level_dig_path: what has to be dug and claimed to get from our land to a tile. It only reads and tags nothing. What
 * can be dug is the rule of level_can_dig ({@link LevelAdviceTools#diggable}), the fog is the switch of level_map
 * ({@link LevelMapTools#FOG_PROPERTY}).
 * <p>
 * With {@code bridges} the way may cross water and lava on the bridges the keeper has now
 * ({@link KeeperActions#availableRooms}), and the answer is the whole way as steps in order. A bridge has to be next to
 * our land, as {@code RoomPlacementValidator} says.
 */
final class LevelPathTools {

    /** The most obstacle runs a "no route" answer lists */
    static final int MAX_BLOCKED = 8;

    /** The Wooden Bridge, the one that burns on lava, as WoodenBridgeDecaySystem knows it */
    private static final short WOODEN_BRIDGE_ROOM_ID = 8;

    private static final String HOW = "Do the path entries in order. dig: level_tag_tiles the rectangle. claim: the imps do "
            + "it once they can walk there. bridge: level_wait untilBuildable (the type) with the rectangle, it holds as soon "
            + "as one end is next to your claimed land or bridge, then level_build_room, one order for the whole piece";

    private final Supplier<WorldSource> source;
    private final boolean fog;

    LevelPathTools(Supplier<WorldSource> source, boolean fog) {
        this.source = source;
        this.fog = fog;
    }

    static void register(ToolRegistry r) {
        Map<String, Object> column = Map.of("type", "integer", "minimum", 0, "description", "Tile column");
        Map<String, Object> row = Map.of("type", "integer", "minimum", 0, "description", "Tile row");
        r.tool("level_dig_path", "Which tiles to dig and claim to get from our land (or from the tile x, y) to the tile toX, toY, "
                + "with as few tiles to dig as possible. It only names the way and tags nothing. Returns reachable, digTiles (how "
                + "many tiles to dig), claimTiles (floor to claim on the way; dug tiles get claimed too), path [{dig or claim: "
                + "[x1, y1, x2, y2]}] in order from the start, and tag [[x1, y1, x2, y2]] (the dig rectangles, each is a "
                + "level_tag_tiles call as it is). Water, lava, rock, gems, another keeper's walls and doors are in the way: then "
                + "reachable is false, with reason and blocked [{why, rect}]. No bridges are planned unless bridges is true: then "
                + "the way may cross water and lava on the bridges you can build now, path also has {bridge: rect, type, gold} "
                + "and blocked: why entries, and the answer adds bridgeTiles, bridgeGold, gold (yours now), how (how to carry it "
                + "out), warnings (a bridge that burns, gold that is short) and enemyLand [rect] (other keepers' land on the way)",
                Map.of("toX", column, "toY", row,
                        "x", Map.of("type", "integer", "minimum", 0, "description", "Start tile column, with y; default our land"),
                        "y", Map.of("type", "integer", "minimum", 0, "description", "Start tile row, with x; default our land"),
                        "bridges", Map.of("type", "boolean", "description", "Plan bridges over water and lava, default false")),
                List.of("toX", "toY"), ToolRegistry.LEVEL_READ,
                env -> new LevelPathTools(env.source(), LevelMapTools.fogFromStart(System.getProperty(LevelMapTools.FOG_PROPERTY)))::path);
    }

    Object path(ToolArgs args) {
        WorldSource w = source.get();
        Point to = LevelReadTools.tile(w, args, "toX", "toY");
        if (args.has("x") != args.has("y")) {
            throw new ToolException("give x and y both, or neither");
        }
        Point given = args.has("x") ? LevelReadTools.tile(w, args, "x", "y") : null;
        Vigil vigil = !fog ? null : w instanceof Vigil.Watched watched ? watched.vigil() : new Vigil(w);
        boolean bridges = args.declares("bridges") && args.has("bridges") && args.bool("bridges");
        return w.read(() -> {
            DigPathPlanner.Ground ground = ground(w, vigil, bridges);
            DigPathPlanner.Crossings crossings = bridges ? crossings(w) : null;
            List<Point> from = new ArrayList<>();
            if (given != null) {
                from.add(given);
            } else {
                for (int y = 0; y < w.height(); y++) {
                    for (int x = 0; x < w.width(); x++) {
                        if (ground.at(x, y) == DigPathPlanner.Cell.OWN) {
                            from.add(new Point(x, y));
                        }
                    }
                }
                if (from.isEmpty()) {
                    throw new ToolException("there is no floor of ours to start from, give x and y");
                }
            }
            List<Point> way = DigPathPlanner.path(w.width(), w.height(), ground, from, given != null, to, crossings);
            if (!bridges) {
                return describe(way, ground, to);
            }
            Map<String, Object> result = describeBridges(way, ground, to, crossings,
                    w.game().getLevelInfo().getPlayer(LevelWorld.KEEPER).getGold());
            List<List<Integer>> enemy = enemyLand(w, way, ground);
            if (!enemy.isEmpty()) {
                result.put("enemyLand", enemy);
            }
            return result;
        });
    }

    /** The bridges the keeper can build now: on lava one that lasts if there is one, then the cheapest */
    private static DigPathPlanner.Crossings crossings(WorldSource w) {
        List<Room> rooms = KeeperActions.availableRooms(w);
        DigPathPlanner.Bridge water = bridge(w, rooms, Room.RoomFlag.PLACEABLE_ON_WATER, false);
        DigPathPlanner.Bridge lava = bridge(w, rooms, Room.RoomFlag.PLACEABLE_ON_LAVA, true);
        return cell -> cell == DigPathPlanner.Cell.WATER ? water : lava;
    }

    private static DigPathPlanner.Bridge bridge(WorldSource w, List<Room> rooms, Room.RoomFlag flag, boolean lava) {
        return rooms.stream()
                .filter(room -> room.getFlags().contains(flag))
                .map(room -> new DigPathPlanner.Bridge(room.getName(), room.getCost(),
                        lava && room.getRoomId() == WOODEN_BRIDGE_ROOM_ID ? (int) w.level().getVariables()
                        .get(Variable.MiscVariable.MiscType.WOOD_BRIDGE_LIFE_ON_LAVA_SECONDS).getValue() : 0))
                .min(Comparator.<DigPathPlanner.Bridge, Boolean>comparing(b -> b.burnSeconds() > 0)
                        .thenComparingInt(DigPathPlanner.Bridge::goldPerTile))
                .orElse(null);
    }

    /** The straight stretches of the way that are another keeper's land or rooms, as far as the keeper sees them */
    private static List<List<Integer>> enemyLand(WorldSource w, List<Point> way, DigPathPlanner.Ground ground) {
        // The runs of the planner, over a grid that only tells the other keepers' tiles apart
        DigPathPlanner.Ground owners = (x, y) -> {
            if (ground.at(x, y) == DigPathPlanner.Cell.UNSEEN) {
                return DigPathPlanner.Cell.OWN;
            }
            short owner = w.map().getMapData().getTile(new Point(x, y)).getOwnerId();
            return owner != LevelWorld.KEEPER && owner != Player.NEUTRAL_PLAYER_ID
                    ? DigPathPlanner.Cell.DOOR : DigPathPlanner.Cell.OWN;
        };
        return DigPathPlanner.runs(way, owners).stream()
                .filter(r -> r.cell() == DigPathPlanner.Cell.DOOR)
                .map(DigPathPlanner.Run::rect).toList();
    }

    /** The answer for a way the planner found, which may run through obstacles */
    static Map<String, Object> describe(List<Point> way, DigPathPlanner.Ground ground, Point to) {
        Map<String, Object> result = new LinkedHashMap<>();
        List<DigPathPlanner.Run> runs = DigPathPlanner.runs(way, ground);
        List<DigPathPlanner.Run> blocked = runs.stream().filter(r -> r.cell().obstacle()).toList();
        result.put("reachable", blocked.isEmpty());
        result.put("from", List.of(way.get(0).x, way.get(0).y));
        result.put("to", List.of(to.x, to.y));
        if (!blocked.isEmpty()) {
            boolean liquidOnly = blocked.stream().allMatch(r -> r.cell().liquid());
            result.put("reason", liquidOnly
                    ? "water or lava alone blocks the way: it needs a bridge, which is not planned here"
                    : "no way: there is something in every direction that cannot be dug or walked, see blocked");
            result.put("blocked", blocked.stream().limit(MAX_BLOCKED)
                    .map(r -> Map.of("why", why(ground, r), "rect", r.rect())).toList());
            if (liquidOnly) {
                result.put("hint", "call again with bridges true for a way over bridges");
            }
            return result;
        }
        result.put("digTiles", way.stream().filter(p -> ground.at(p.x, p.y) == DigPathPlanner.Cell.DIG).count());
        result.put("claimTiles", way.stream().filter(p -> ground.at(p.x, p.y) == DigPathPlanner.Cell.CLAIM).count());
        List<Map<String, Object>> steps = new ArrayList<>();
        List<List<Integer>> tag = new ArrayList<>();
        for (DigPathPlanner.Run run : runs) {
            if (run.cell() == DigPathPlanner.Cell.DIG) {
                steps.add(Map.of("dig", run.rect()));
                tag.add(run.rect());
            } else if (run.cell() == DigPathPlanner.Cell.CLAIM) {
                steps.add(Map.of("claim", run.rect()));
            }
        }
        result.put("path", steps);
        result.put("tag", tag);
        return result;
    }

    /** The answer of a way that may cross bridges: all of it as steps, what stands in the way among them */
    static Map<String, Object> describeBridges(List<Point> way, DigPathPlanner.Ground ground, Point to,
            DigPathPlanner.Crossings crossings, int gold) {
        List<Map<String, Object>> steps = new ArrayList<>();
        List<Map<String, Object>> blocked = new ArrayList<>();
        List<List<Integer>> tag = new ArrayList<>();
        Set<String> warnings = new LinkedHashSet<>();
        boolean anchored = ground.at(way.get(0).x, way.get(0).y) != DigPathPlanner.Cell.FLOOR;
        long tiles = 0;
        long cost = 0;
        for (DigPathPlanner.Run run : DigPathPlanner.runs(way, ground)) {
            DigPathPlanner.Cell cell = run.cell();
            DigPathPlanner.Bridge bridge = cell.liquid() ? crossings.on(cell) : null;
            if (bridge != null && anchored) {
                int size = (run.rect().get(2) - run.rect().get(0) + 1) * (run.rect().get(3) - run.rect().get(1) + 1);
                tiles += size;
                cost += (long) size * bridge.goldPerTile();
                steps.add(Map.of("bridge", run.rect(), "type", bridge.name(), "gold", size * bridge.goldPerTile()));
                if (bridge.burnSeconds() > 0) {
                    warnings.add("a " + bridge.name() + " on lava burns after about " + bridge.burnSeconds()
                            + " seconds: cross and claim at once, there is no way back over it");
                }
            } else if (cell.obstacle()) {
                String why = !cell.liquid() ? why(ground, run)
                        : bridge == null ? why(cell) + ", and you have no bridge for it"
                                : why(cell) + " that no bridge can reach from your land";
                steps.add(Map.of("blocked", why, "rect", run.rect()));
                blocked.add(Map.of("why", why, "rect", run.rect()));
            } else if (cell == DigPathPlanner.Cell.DIG) {
                steps.add(Map.of("dig", run.rect()));
                tag.add(run.rect());
            } else if (cell == DigPathPlanner.Cell.CLAIM) {
                steps.add(Map.of("claim", run.rect()));
            }
            anchored = DigPathPlanner.anchors(cell, anchored);
        }
        if (cost > gold) {
            warnings.add("the bridges cost " + (cost - gold) + " more gold than you have");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reachable", blocked.isEmpty());
        result.put("from", List.of(way.get(0).x, way.get(0).y));
        result.put("to", List.of(to.x, to.y));
        if (!blocked.isEmpty()) {
            result.put("reason", "something is in the way, see blocked");
            result.put("blocked", blocked.stream().limit(MAX_BLOCKED).toList());
        }
        result.put("digTiles", way.stream().filter(p -> ground.at(p.x, p.y) == DigPathPlanner.Cell.DIG).count());
        result.put("claimTiles", way.stream().filter(p -> ground.at(p.x, p.y) == DigPathPlanner.Cell.CLAIM).count());
        result.put("bridgeTiles", tiles);
        result.put("bridgeGold", cost);
        result.put("gold", gold);
        result.put("path", steps);
        result.put("tag", tag);
        result.put("how", HOW);
        if (!warnings.isEmpty()) {
            result.put("warnings", List.copyOf(warnings));
        }
        return result;
    }

    private static String why(DigPathPlanner.Ground ground, DigPathPlanner.Run run) {
        String special = run.cell() == DigPathPlanner.Cell.DOOR ? ground.obstacle(run.rect().get(0), run.rect().get(1)) : null;
        return special != null ? special : why(run.cell());
    }

    private static String why(DigPathPlanner.Cell cell) {
        return switch (cell) {
            case WATER -> "water";
            case LAVA -> "lava";
            case DOOR -> "a door that is locked or not ours";
            case UNSEEN -> "not explored";
            default -> "rock, gems or a wall that cannot be dug";
        };
    }

    private static DigPathPlanner.Ground ground(WorldSource w, Vigil vigil, boolean bridges) {
        DigPathPlanner.Cell[] cells = new DigPathPlanner.Cell[w.width() * w.height()];
        return new DigPathPlanner.Ground() {
            @Override
            public DigPathPlanner.Cell at(int x, int y) {
                int i = y * w.width() + x;
                if (cells[i] == null) {
                    cells[i] = cell(w, vigil, new Point(x, y), bridges);
                }
                return cells[i];
            }

            @Override
            public int health(int x, int y) {
                return w.map().getMapData().getTile(new Point(x, y)).getHealth();
            }

            @Override
            public String obstacle(int x, int y) {
                return barricade(w, new Point(x, y)) ? "a barricade, it stops everyone until it is destroyed" : null;
            }
        };
    }

    /** Whether a built Barricade stands on the tile: unlike a door it stops its own keeper too */
    private static boolean barricade(WorldSource w, Point p) {
        for (EntityId id : w.game().getEntityLookupService().getEntitiesInLocation(p)) {
            DoorComponent door = w.entityData().getComponent(id, DoorComponent.class);
            if (door != null && !door.blueprint
                    && w.level().getDoorById(door.doorId).getFlags().contains(Door.DoorFlag.IS_BARRICADE)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether claiming takes the room from whoever holds it, which makes it our land. Not a Dungeon Heart of a keeper,
     * that can only be taken once destroyed
     */
    private static boolean capturable(WorldSource w, Terrain terrain, short owner) {
        return terrain.getFlags().contains(Terrain.TerrainFlag.ATTACKABLE)
                && (owner == Player.NEUTRAL_PLAYER_ID
                || !w.level().getDungeonHeart().equals(w.level().getRoomByTerrain(terrain.getTerrainId())));
    }

    private static DigPathPlanner.Cell cell(WorldSource w, Vigil vigil, Point p, boolean bridges) {
        if (vigil != null && !vigil.sees(p)) {
            return DigPathPlanner.Cell.UNSEEN;
        }
        IMapTileInformation tile = w.map().getMapData().getTile(p);
        Terrain terrain = w.map().getTerrain(tile);
        if (terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
            return LevelAdviceTools.diggable(terrain, tile.getOwnerId()) ? DigPathPlanner.Cell.DIG : DigPathPlanner.Cell.ROCK;
        }
        boolean ours = tile.getOwnerId() == LevelWorld.KEEPER;
        for (EntityId id : w.game().getEntityLookupService().getEntitiesInLocation(p)) {
            DoorComponent door = w.entityData().getComponent(id, DoorComponent.class);
            if (door != null && !door.blueprint && (door.locked || w.ownerOf(id) != LevelWorld.KEEPER)) {
                return DigPathPlanner.Cell.DOOR;
            }
        }
        if (barricade(w, p)) {
            return DigPathPlanner.Cell.DOOR;
        }
        IRoomController room = w.map().getRoomControllerByCoordinates(p);
        if (room != null && !room.getRoomInstance().isDestroyed()) {
            if (ours) {
                return DigPathPlanner.Cell.OWN;
            }
            // For bridges it matters what becomes ours: a room that claiming takes is land to start a bridge from
            return bridges && capturable(w, terrain, tile.getOwnerId()) ? DigPathPlanner.Cell.CLAIM : DigPathPlanner.Cell.FLOOR;
        }
        if (terrain.getFlags().contains(Terrain.TerrainFlag.WATER)) {
            return DigPathPlanner.Cell.WATER;
        }
        if (terrain.getFlags().contains(Terrain.TerrainFlag.LAVA)) {
            return DigPathPlanner.Cell.LAVA;
        }
        if (ours) {
            return DigPathPlanner.Cell.OWN;
        }
        // The terrain rule of the game's claiming, without its "beside our land": that changes as the imps work
        boolean claimable = terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE)
                ? terrain.getFlags().contains(Terrain.TerrainFlag.ATTACKABLE)
                : terrain.getMaxHealthTypeTerrainId() != terrain.getTerrainId();
        return claimable ? DigPathPlanner.Cell.CLAIM : DigPathPlanner.Cell.FLOOR;
    }
}
