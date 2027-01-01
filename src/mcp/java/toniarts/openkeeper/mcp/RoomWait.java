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
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.controller.KeeperActions;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.RoomPlacementValidator;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.map.MapInformation;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * The condition {@code untilBuildable} of level_wait: can the keeper build a room on every tile of a rectangle, and
 * if not, why not. Which tiles can be built on is what the game's own {@link RoomPlacementValidator} says, the one
 * level_build_room asks. This class only says why the other tiles are not among them, and whether they ever can be.
 * Ask it inside {@link WorldSource#read}
 */
final class RoomWait {

    private static final String NOT_CLAIMED = "not claimed yet";
    private static final String NOT_DUG = "still to be dug";
    private static final String BLOCKED = "blocked";
    private static final String NOT_CONNECTED = "not connected to your land";

    /**
     * How the rectangle is now
     *
     * @param waiting the tiles that can't be built on yet, by why
     * @param never the tiles that can't ever be built on, by why
     * @param unavailable whether the keeper may not build the room type
     * @param cost the gold for the whole rectangle
     * @param gold the gold of the keeper
     */
    record State(Map<String, List<Point>> waiting, Map<String, List<Point>> never, boolean unavailable, long cost, int gold) {

        boolean hopeless() {
            return unavailable || !never.isEmpty();
        }

        long goldMissing() {
            return Math.max(0, cost - gold);
        }

        boolean holds(boolean waitForGold) {
            return !hopeless() && waiting.isEmpty() && (!waitForGold || goldMissing() == 0);
        }
    }

    private final WorldSource w;
    private final Room room;
    private final Point from;
    private final Point to;
    private final boolean waitForGold;

    RoomWait(WorldSource w, Room room, Point a, Point b, boolean waitForGold) {
        this.w = w;
        this.room = room;
        this.from = new Point(Math.min(a.x, b.x), Math.min(a.y, b.y));
        this.to = new Point(Math.max(a.x, b.x), Math.max(a.y, b.y));
        this.waitForGold = waitForGold;
    }

    private int area() {
        return (to.x - from.x + 1) * (to.y - from.y + 1);
    }

    State check() {
        Keeper keeper = w.game().getLevelInfo().getPlayer(LevelWorld.KEEPER);
        // All the gold in the world: the tiles are asked here, the gold below
        Set<Point> buildable = new HashSet<>(RoomPlacementValidator.validate(w.level(), w.map(),
                KeeperActions.constructionBlocked(w), new Vector2f(from.x, from.y), new Vector2f(to.x, to.y),
                LevelWorld.KEEPER, room.getRoomId(), Integer.MAX_VALUE).plots());
        Map<String, List<Point>> waiting = new LinkedHashMap<>();
        Map<String, List<Point>> never = new LinkedHashMap<>();
        for (int y = from.y; y <= to.y; y++) {
            for (int x = from.x; x <= to.x; x++) {
                Point p = new Point(x, y);
                if (!buildable.contains(p)) {
                    classify(p, keeper, waiting, never);
                }
            }
        }
        boolean unavailable = !KeeperActions.availableRooms(w).contains(room);
        return new State(waiting, never, unavailable, (long) area() * room.getCost(), keeper.getGold());
    }

    /** Why a tile that the validator left out is not buildable */
    private void classify(Point p, Keeper keeper, Map<String, List<Point>> waiting, Map<String, List<Point>> never) {
        IMapTileInformation tile = w.map().getMapData().getTile(p);
        Terrain terrain = w.level().getTerrain(tile.getTerrainId());
        boolean bridge = room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_WATER)
                || room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_LAVA);
        String why;
        Map<String, List<Point>> into = waiting;
        if (terrain.getFlags().contains(Terrain.TerrainFlag.ROOM)) {
            Room there = w.level().getRoomByTerrain(tile.getTerrainId());
            why = "already a room" + (there == null ? "" : " (" + there.getName() + ")");
            into = never;
        } else if (terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
            if (terrain.getFlags().contains(Terrain.TerrainFlag.IMPENETRABLE)) {
                why = "impenetrable " + terrain.getName();
                into = never;
            } else if (!tile.isSelected(LevelWorld.KEEPER)) {
                why = "solid (" + terrain.getName() + ") and not tagged for digging";
                into = never;
            } else {
                Terrain dug = dugOut(terrain);
                if (bridge ? fitsBridge(dug) : canBecomeLand(dug)) {
                    why = NOT_DUG;
                } else {
                    why = "become " + dug.getName() + " when dug, no " + room.getName() + " goes there";
                    into = never;
                }
            }
        } else if (bridge) {
            if (fitsBridge(terrain)) {
                why = KeeperActions.constructionBlocked(w).test(p) ? BLOCKED : NOT_CONNECTED;
            } else {
                why = "not water or lava that takes a " + room.getName() + " (" + terrain.getName() + ")";
                into = never;
            }
        } else if (MapInformation.isBuildableLand(terrain) && tile.getOwnerId() == LevelWorld.KEEPER) {
            why = BLOCKED;
        } else if (canBecomeLand(terrain) && !notToBeTaken(terrain, tile.getOwnerId(), keeper)) {
            why = NOT_CLAIMED;
        } else {
            why = "can't be claimed for a " + room.getName() + " (" + terrain.getName() + ")";
            into = never;
        }
        into.computeIfAbsent(why, k -> new ArrayList<>()).add(p);
    }

    /** Claimed floor that another keeper holds and that can't be taken from it */
    private static boolean notToBeTaken(Terrain terrain, short owner, Keeper keeper) {
        return terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE) && owner != LevelWorld.KEEPER
                && (!terrain.getFlags().contains(Terrain.TerrainFlag.ATTACKABLE) || (owner != 0 && keeper.isAlly(owner)));
    }

    /** What is left of a solid tile when it has been dug out */
    private Terrain dugOut(Terrain terrain) {
        Terrain result = terrain;
        for (int i = 0; i < 4 && result.getFlags().contains(Terrain.TerrainFlag.SOLID); i++) {
            Terrain next = w.level().getTerrain(result.getDestroyedTypeTerrainId());
            if (next == null) {
                break;
            }
            result = next;
        }
        return result;
    }

    /** Floor that is claimed floor already, or that claiming turns into it */
    private boolean canBecomeLand(Terrain terrain) {
        if (MapInformation.isBuildableLand(terrain)) {
            return true;
        }
        Terrain claimed = terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE) ? null
                : w.level().getTerrain(terrain.getMaxHealthTypeTerrainId());
        return claimed != null && MapInformation.isBuildableLand(claimed);
    }

    private boolean fitsBridge(Terrain terrain) {
        return (room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_WATER) && terrain.getFlags().contains(Terrain.TerrainFlag.WATER))
                || (room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_LAVA) && terrain.getFlags().contains(Terrain.TerrainFlag.LAVA));
    }

    /** Why the room can never be built there, as one sentence, for a refusal */
    String refusal(State state) {
        if (state.unavailable()) {
            return "the " + room.getName() + " is not available to the keeper yet, level_wait does not wait for that: it can come "
                    + "later in the level, see level_available";
        }
        List<String> reasons = new ArrayList<>();
        state.never().forEach((why, tiles) -> reasons.add(count(why, tiles) + " at " + LevelMapTools.rectangles(tiles)));
        return "a " + room.getName() + " can never be built on the whole rectangle, waiting can't help: "
                + String.join("; ", reasons) + " (rectangles as [x1, y1, x2, y2])";
    }

    private String count(String why, List<Point> tiles) {
        String subject = tiles.size() + " of " + area() + " tiles ";
        return subject + (why.equals(BLOCKED) ? blockedBy(tiles) : why);
    }

    private String blockedBy(List<Point> tiles) {
        Set<Point> wanted = new HashSet<>(tiles);
        EntityData data = w.entityData();
        Set<String> names = new TreeSet<>();
        for (EntityId id : data.findEntities(null, DoorComponent.class, Position.class)) {
            if (wanted.contains(tileOf(data, id))) {
                names.add("door " + w.level().getDoorById(data.getComponent(id, DoorComponent.class).doorId).getName());
            }
        }
        for (EntityId id : data.findEntities(null, TrapComponent.class, Position.class)) {
            if (wanted.contains(tileOf(data, id))) {
                names.add("trap " + w.level().getTrapById(data.getComponent(id, TrapComponent.class).trapId).getName());
            }
        }
        for (EntityId id : data.findEntities(null, ObjectComponent.class, Position.class)) {
            short object = data.getComponent(id, ObjectComponent.class).objectId;
            if (wanted.contains(tileOf(data, id))
                    && RoomPlacementValidator.isConstructionBlockingObject(w.level().getObject(object))) {
                names.add("object " + w.level().getObject(object).getName());
            }
        }
        return names.isEmpty() ? BLOCKED : BLOCKED + " (" + String.join(", ", names) + ")";
    }

    private static Point tileOf(EntityData data, EntityId id) {
        return WorldUtils.vectorToPoint(data.getComponent(id, Position.class).position);
    }

    /** What level_wait says about the rectangle when it ends */
    Map<String, Object> report() {
        State state = check();
        List<String> missing = new ArrayList<>();
        List<Object> missingTiles = new ArrayList<>();
        if (state.unavailable()) {
            missing.add("the " + room.getName() + " is not available to the keeper");
        }
        for (Map<String, List<Point>> part : List.of(state.never(), state.waiting())) {
            part.forEach((why, tiles) -> {
                missing.add(count(why, tiles));
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("why", why.equals(BLOCKED) ? blockedBy(tiles) : why);
                entry.put("tiles", tiles.size());
                entry.put("rects", LevelMapTools.rectangles(tiles));
                missingTiles.add(entry);
            });
        }
        if (state.goldMissing() > 0) {
            missing.add(state.goldMissing() + " gold missing");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("room", room.getName());
        result.put("rectangle", List.of(from.x, from.y, to.x, to.y));
        result.put("tiles", area());
        result.put("cost", state.cost());
        result.put("gold", state.gold());
        result.put("ready", state.holds(waitForGold));
        result.put("missing", missing);
        if (!missingTiles.isEmpty()) {
            result.put("missingTiles", missingTiles);
        }
        return result;
    }
}
