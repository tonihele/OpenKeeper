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

import com.jme3.math.Vector2f;
import com.simsilica.es.base.DefaultEntityData;
import java.awt.Rectangle;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.KeeperActions;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.controller.RoomControllerFactory;
import toniarts.openkeeper.game.controller.RoomPlacementValidator;
import toniarts.openkeeper.game.controller.room.GraveyardController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.map.WallSection;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * level_room_forecast: the places a room would have, asked before it is built. The rules are not written here: the
 * game's own validator picks the tiles, and the game's own room controller is set up on them, on an entity data of
 * its own that is thrown away. The game itself is only read.
 */
final class RoomForecast {

    /** The largest rectangle that is answered, the answer is worked out while the game is held */
    static final int MAX_TILES = 400;
    /** How often a room with a random layout (a Graveyard's crypts) is set up, to find the range */
    static final int TRIALS = 64;

    private RoomForecast() {
    }

    static void register(ToolRegistry r) {
        r.tool("level_room_forecast", "What a room of the keeper would hold if level_build_room built it on this rectangle. Builds "
                + "nothing and changes nothing. Places are not tiles: a Training Room holds one trainee per dummy or target plus one, "
                + "and walls, shape and size decide how many there are. Returns room, tiles (that would be built now), tilesLeftOut "
                + "(only if not 0), cost and gold (affordable: false if the gold is short), places {what is counted: number, the names "
                + "of use in level_status}. If the new tiles touch own rooms of this type they become one room: then joins (their ids), "
                + "tilesAfter, placesBefore and newPlaces, and places is the whole joined room. separateRooms: the tiles form several "
                + "rooms, places is their sum. Random layout (Graveyard crypts): a number is a range '21..24'. If not every tile can be "
                + "built now, asDrawn {tiles, cost, places, ...} says what the whole rectangle would give if all of it were claimed floor "
                + "(not checked that it can become floor; walls as they are now). A rectangle of at most " + MAX_TILES + " tiles",
                Map.of("type", Map.of("type", "string", "description", "Room type name, see level_available, spaces and case don't matter"),
                        "x1", coordinate("Tile column"), "y1", coordinate("Tile row"), "x2", coordinate("Tile column"), "y2", coordinate("Tile row")),
                List.of("type", "x1", "y1", "x2", "y2"), ToolRegistry.LEVEL_READ, env -> args -> forecast(env.source().get(), args));
    }

    private static Map<String, Object> coordinate(String description) {
        return Map.of("type", "integer", "minimum", 0, "description", description);
    }

    private static Object forecast(WorldSource w, ToolArgs args) {
        Room room = LevelActionTools.room(w, args.string("type"));
        Point a = LevelReadTools.tile(w, args, "x1", "y1");
        Point b = LevelReadTools.tile(w, args, "x2", "y2");
        Rectangle area = new Rectangle(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.abs(a.x - b.x) + 1, Math.abs(a.y - b.y) + 1);
        if ((long) area.width * area.height > MAX_TILES) {
            throw new ToolException("the rectangle has " + area.width * area.height + " tiles, at most " + MAX_TILES);
        }
        return w.read(() -> {
            List<Room> available = KeeperActions.availableRooms(w);
            if (!available.contains(room)) {
                throw new ToolException(Rejections.roomNotAvailable(room, available));
            }
            RoomPlacementValidator.Result placement = RoomPlacementValidator.validate(w.level(), w.map(),
                    KeeperActions.constructionBlocked(w), new Vector2f(a.x, a.y), new Vector2f(b.x, b.y),
                    LevelWorld.KEEPER, room.getRoomId(), Integer.MAX_VALUE);
            boolean bridge = room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_WATER)
                    || room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_LAVA);
            Set<Point> plots = new LinkedHashSet<>(placement.plots());
            int gold = w.game().getLevelInfo().getPlayer(LevelWorld.KEEPER).getGold();
            int cost = plots.size() * room.getCost();
            int leftOut = area.width * area.height - plots.size();

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("room", room.getName());
            result.put("tiles", plots.size());
            if (leftOut > 0) {
                result.put("tilesLeftOut", leftOut);
            }
            result.put("cost", cost);
            result.put("gold", gold);
            if (cost > gold) {
                result.put("affordable", false);
            }
            if (bridge) {
                result.put("note", "a bridge holds nothing");
                return result;
            }
            if (!plots.isEmpty()) {
                places(w, room, plots, result);
            }
            if (leftOut > 0) {
                result.put("asDrawn", asDrawn(w, room, area));
            }
            return result;
        });
    }

    /** The whole rectangle as if it were all the keeper's claimed floor */
    private static Map<String, Object> asDrawn(WorldSource w, Room room, Rectangle area) {
        Set<Point> plots = new LinkedHashSet<>();
        for (int y = area.y; y < area.y + area.height; y++) {
            for (int x = area.x; x < area.x + area.width; x++) {
                Point p = new Point(x, y);
                // A tile that is this room already is not built again
                if (ownRoomAt(w.map(), room, p) == null) {
                    plots.add(p);
                }
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tiles", plots.size());
        result.put("cost", plots.size() * room.getCost());
        if (!plots.isEmpty()) {
            places(w, room, plots, result);
        }
        return result;
    }

    private static IRoomController ownRoomAt(IMapController map, Room room, Point p) {
        IRoomController controller = map.getRoomControllerByCoordinates(p);
        return controller != null && controller.getRoom().equals(room)
                && map.getMapData().getTile(p).getOwnerId() == LevelWorld.KEEPER ? controller : null;
    }

    /** Adds what the rooms made of the new tiles and the own rooms they touch would hold */
    private static void places(WorldSource w, Room room, Set<Point> plots, Map<String, Object> result) {
        IMapController map = w.map();
        // As in the game's building: rooms of the same type and owner side by side are one room
        Map<IRoomController, Long> joined = new LinkedHashMap<>();
        for (Point plot : plots) {
            for (Point p : WorldUtils.getSurroundingTiles(map.getMapData(), plot, false)) {
                IRoomController neighbour = ownRoomAt(map, room, p);
                if (neighbour != null && !plots.contains(p)) {
                    joined.put(neighbour, WorldTools.roomId(map, neighbour));
                }
            }
        }
        Set<Point> remaining = new LinkedHashSet<>(plots);
        joined.keySet().forEach(neighbour -> remaining.addAll(neighbour.getRoomInstance().getCoordinates()));
        int tilesAfter = remaining.size();

        Map<String, int[]> places = new LinkedHashMap<>();
        int parts = 0;
        while (!remaining.isEmpty()) {
            construct(w, room, connectedPart(map, remaining), plots).forEach((type, range) -> {
                int[] sum = places.computeIfAbsent(type, key -> new int[2]);
                sum[0] += range[0];
                sum[1] += range[1];
            });
            parts++;
        }

        if (parts > 1) {
            result.put("separateRooms", parts);
        }
        Map<String, Object> after = new LinkedHashMap<>();
        places.forEach((type, range) -> after.put(type, number(range[0], range[1])));
        result.put("places", after);
        if (joined.isEmpty()) {
            return;
        }
        Map<String, Integer> before = new LinkedHashMap<>();
        joined.keySet().forEach(neighbour -> WorldTools.maxPlaces(neighbour).forEach((type, max) -> before.merge(type, max, Integer::sum)));
        Map<String, Object> added = new LinkedHashMap<>();
        places.forEach((type, range) -> added.put(type, number(range[0] - before.getOrDefault(type, 0), range[1] - before.getOrDefault(type, 0))));
        result.put("joins", joined.values().stream().sorted().toList());
        result.put("tilesAfter", tilesAfter);
        result.put("placesBefore", before);
        result.put("newPlaces", added);
    }

    private static Object number(int min, int max) {
        return min == max ? (Object) min : min + ".." + max;
    }

    /** Takes one part of tiles that are side by side out of the set, a room is never joined diagonally */
    private static Set<Point> connectedPart(IMapController map, Set<Point> remaining) {
        Set<Point> part = new LinkedHashSet<>();
        ArrayDeque<Point> open = new ArrayDeque<>();
        open.add(remaining.iterator().next());
        remaining.remove(open.getFirst());
        while (!open.isEmpty()) {
            Point current = open.removeFirst();
            part.add(current);
            for (Point neighbour : WorldUtils.getSurroundingTiles(map.getMapData(), current, false)) {
                if (remaining.remove(neighbour)) {
                    open.add(neighbour);
                }
            }
        }
        return part;
    }

    /**
     * Sets the game's room controller up on the tiles and reads its places, {min, max} by what is counted. A room
     * with a random layout is set up {@link #TRIALS} times, with random numbers of its own
     */
    private static Map<String, int[]> construct(WorldSource w, Room room, Set<Point> tiles, Set<Point> plots) {
        IKwdFile level = w.level();
        RoomInstance instance = new RoomInstance(room);
        instance.setOwnerId(LevelWorld.KEEPER);
        instance.addCoordinates(tiles);
        instance.setWallSections(WallSection.findWallSections(instance, floorAt(w.map().getMapData(), plots, room), level));

        Map<String, int[]> places = new LinkedHashMap<>();
        for (int trial = 0; trial < TRIALS; trial++) {
            DefaultEntityData entities = new DefaultEntityData();
            try {
                // No player: the objects of the level file are not loaded
                ILevelInfo nobody = proxy(ILevelInfo.class, () -> null);
                ObjectsController objects = new ObjectsController(level, entities, level.getVariables(), () -> 0, null, nobody);
                IRoomController controller = RoomControllerFactory.constructRoom(entities, level,
                        instance, objects, level.getVariables(), () -> 0, null);
                if (controller instanceof GraveyardController graveyard) {
                    graveyard.setCryptRandom(new Random(trial));
                }
                controller.construct();
                WorldTools.maxPlaces(controller).forEach((type, max) -> {
                    int[] range = places.computeIfAbsent(type, key -> new int[]{max, max});
                    range[0] = Math.min(range[0], max);
                    range[1] = Math.max(range[1], max);
                });
                if (!(controller instanceof GraveyardController)) {
                    break;
                }
            } finally {
                entities.close();
            }
        }
        return places;
    }

    /** The map as it is, except that the planned tiles are floor of the room, not a wall */
    private static IMapDataInformation<?> floorAt(IMapDataInformation<?> map, Set<Point> plots, Room room) {
        IMapTileInformation floor = proxy(IMapTileInformation.class, room::getTerrainId);
        return (IMapDataInformation<?>) Proxy.newProxyInstance(RoomForecast.class.getClassLoader(),
                new Class<?>[]{IMapDataInformation.class}, (self, method, arguments) -> {
                    if ("getTile".equals(method.getName())) {
                        Point p = arguments.length == 1 ? (Point) arguments[0] : new Point((int) arguments[0], (int) arguments[1]);
                        if (plots.contains(p)) {
                            return floor;
                        }
                    }
                    try {
                        return method.invoke(map, arguments);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    /** An object of the interface that answers every call with the value */
    private static <T> T proxy(Class<T> type, Supplier<Object> value) {
        return type.cast(Proxy.newProxyInstance(RoomForecast.class.getClassLoader(), new Class<?>[]{type},
                (self, method, arguments) -> value.get()));
    }
}
