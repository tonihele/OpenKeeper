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
package toniarts.openkeeper.game.controller;

import com.jme3.math.Vector2f;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Shared client/server validation for an entire room-building selection.
 * Rooms and bridges are built on the valid tiles of the selection, invalid
 * tiles are skipped.
 */
public final class RoomPlacementValidator {

    public enum Failure {
        NONE,
        INVALID_ROOM,
        OUT_OF_BOUNDS,
        INVALID_TERRAIN,
        BLOCKED_BY_ENTITY,
        BRIDGE_NOT_ANCHORED,
        NOT_ENOUGH_GOLD
    }

    public record Result(Failure failure, List<Point> plots) {

        public boolean isValid() {
            return failure == Failure.NONE;
        }
    }

    private RoomPlacementValidator() {
    }

    public static Result validate(IKwdFile kwdFile, IMapInformation<?> mapInformation,
                                  Predicate<Point> isBlocked, Vector2f start, Vector2f end, short playerId,
                                  short roomId, int availableGold) {
        Room room = kwdFile.getRoomById(roomId);
        if (!isBuildableRoom(room)) {
            return invalid(Failure.INVALID_ROOM);
        }

        int x1 = (int) Math.min(start.x, end.x);
        int x2 = (int) Math.max(start.x, end.x);
        int y1 = (int) Math.min(start.y, end.y);
        int y2 = (int) Math.max(start.y, end.y);
        if (isOutsideMap(mapInformation, x1, x2, y1, y2)) {
            return invalid(Failure.OUT_OF_BOUNDS);
        }

        List<Point> plots = createPlots(x1, x2, y1, y2);

        Result terrainResult = isBridge(room)
                ? validateBridge(kwdFile, mapInformation, isBlocked, plots, playerId, room)
                : validateLand(mapInformation, isBlocked, plots, playerId, roomId);
        if (!terrainResult.isValid()) {
            return terrainResult;
        }

        // Only the tiles actually built cost gold
        long cost = (long) terrainResult.plots().size() * room.getCost();
        if (cost > availableGold) {
            return invalid(Failure.NOT_ENOUGH_GOLD);
        }

        return terrainResult;
    }

    /**
     * Determines whether an object prevents room construction on its tile.
     * Only obstacles block. Loose items such as gold, spell books and crates
     * don't, they are either stored by the new room or fetched by the workers.
     * Neither do things like wandering chickens or the Call To Arms banner.
     *
     * @param object the object type, {@code null} if unknown
     * @return {@code true} if the object blocks room construction
     */
    public static boolean isConstructionBlockingObject(GameObject object) {
        return object == null || object.getFlags().contains(GameObject.ObjectFlag.OBSTACLE);
    }

    private static boolean isBuildableRoom(Room room) {
        return room != null && room.getFlags().contains(Room.RoomFlag.BUILDABLE);
    }

    private static boolean isOutsideMap(IMapInformation<?> mapInformation,
            int x1, int x2, int y1, int y2) {
        return x1 < 0 || y1 < 0 || x2 >= mapInformation.getMapData().getWidth()
                || y2 >= mapInformation.getMapData().getHeight();
    }

    private static List<Point> createPlots(int x1, int x2, int y1, int y2) {
        List<Point> plots = new ArrayList<>((x2 - x1 + 1) * (y2 - y1 + 1));
        for (int x = x1; x <= x2; x++) {
            for (int y = y1; y <= y2; y++) {
                plots.add(new Point(x, y));
            }
        }
        return plots;
    }

    private static boolean isBridge(Room room) {
        return room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_WATER)
                || room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_LAVA);
    }

    private static Result validateLand(IMapInformation<?> mapInformation,
            Predicate<Point> isBlocked, List<Point> plots, short playerId, short roomId) {
        List<Point> buildablePlots = new ArrayList<>(plots.size());
        boolean blockedByEntity = false;
        for (Point plot : plots) {
            if (!mapInformation.isBuildable(plot, playerId, roomId)) {
                continue;
            }
            if (isBlocked.test(plot)) {
                blockedByEntity = true;
                continue;
            }
            buildablePlots.add(plot);
        }

        // Nothing to build at all
        if (buildablePlots.isEmpty()) {
            return invalid(blockedByEntity ? Failure.BLOCKED_BY_ENTITY : Failure.INVALID_TERRAIN);
        }
        return new Result(Failure.NONE, Collections.unmodifiableList(buildablePlots));
    }

    /**
     * A bridge goes on the water or lava tiles of the selection that are next
     * to the keeper's land, a claimed tile, room or bridge of the keeper, and
     * on the water or lava tiles of the selection joined to those. The other
     * tiles of the selection are skipped, so the drag can start anywhere and
     * can cover a bridge that is already there (DKII.EXE 0x4C57F0, 0x44F630)
     */
    private static Result validateBridge(IKwdFile kwdFile, IMapInformation<?> mapInformation,
            Predicate<Point> isBlocked, List<Point> plots, short playerId, Room room) {
        Set<Point> placeable = new HashSet<>();
        ArrayDeque<Point> open = new ArrayDeque<>();
        boolean blockedByEntity = false;
        for (Point plot : plots) {
            IMapTileInformation tile = mapInformation.getMapData().getTile(plot);
            Terrain terrain = kwdFile.getTerrain(tile.getTerrainId());
            boolean compatible = (room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_WATER)
                    && terrain.getFlags().contains(Terrain.TerrainFlag.WATER))
                    || (room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_LAVA)
                    && terrain.getFlags().contains(Terrain.TerrainFlag.LAVA));
            if (!compatible) {
                continue;
            }
            if (isBlocked.test(plot)) {
                blockedByEntity = true;
                continue;
            }
            placeable.add(plot);
            if (hasAdjacentOwnedTile(kwdFile, mapInformation, plot, playerId)) {
                open.add(plot);
            }
        }

        Set<Point> connected = new HashSet<>(open);
        while (!open.isEmpty()) {
            Point current = open.removeFirst();
            for (Point neighbour : WorldUtils.getSurroundingTiles(mapInformation.getMapData(), current, false)) {
                if (placeable.contains(neighbour) && connected.add(neighbour)) {
                    open.addLast(neighbour);
                }
            }
        }

        if (connected.isEmpty()) {
            if (!placeable.isEmpty()) {
                return invalid(Failure.BRIDGE_NOT_ANCHORED);
            }
            return invalid(blockedByEntity ? Failure.BLOCKED_BY_ENTITY : Failure.INVALID_TERRAIN);
        }
        return new Result(Failure.NONE, plots.stream().filter(connected::contains).toList());
    }

    private static boolean hasAdjacentOwnedTile(IKwdFile kwdFile, IMapInformation<?> mapInformation,
            Point point, short playerId) {
        for (Point neighbour : WorldUtils.getSurroundingTiles(mapInformation.getMapData(), point, false)) {
            IMapTileInformation tile = mapInformation.getMapData().getTile(neighbour);
            if (tile == null || tile.getOwnerId() != playerId) {
                continue;
            }
            Terrain terrain = kwdFile.getTerrain(tile.getTerrainId());
            if (terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE)
                    && !terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
                return true;
            }
        }
        return false;
    }

    private static Result invalid(Failure failure) {
        return new Result(failure, Collections.emptyList());
    }
}
