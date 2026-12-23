/*
 * Copyright (C) 2014-2015 OpenKeeper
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
package toniarts.openkeeper.game.map;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.Point;

/**
 * Single wall section
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public record WallSection(toniarts.openkeeper.game.map.WallSection.WallDirection direction, List<Point> coordinates) {

    public enum WallDirection {

        EAST(-(float) (Math.PI / 2)), NORTH(0), WEST((float) (Math.PI / 2)), SOUTH((float) Math.PI);

        WallDirection(float angle) {
            this.angle = angle;
        }

        public float getAngle() {
            return angle;
        }

        public boolean isNorthOrSouth() {
            return this == NORTH || this == SOUTH;
        }

        private final float angle;
    }

    /**
     * The walls in the order DK II tries them for wall furniture: to the
     * north, east, south and west of the room tile, given as the way they face
     */
    private static final WallDirection[] WALL_FURNITURE_DIRECTIONS = {WallDirection.SOUTH, WallDirection.WEST,
        WallDirection.NORTH, WallDirection.EAST};

    /**
     * Find room wall sections, continuous sections facing the same way
     *
     * @param roomInstance room instance
     * @param mapData the map
     * @param kwdFile the KWD file
     * @return the wall sections of the room
     */
    public static List<WallSection> findWallSections(RoomInstance roomInstance, IMapDataInformation<?> mapData,
            IKwdFile kwdFile) {
        List<WallSection> sections = new ArrayList<>();
        Map<Point, Set<WallDirection>> alreadyWalledPoints = new HashMap<>();
        for (Point p : roomInstance.getCoordinates()) {

            // Traverse in all four directions to find wallable sections facing the same direction
            traverseRoomWalls(p, roomInstance, WallDirection.NORTH, sections, alreadyWalledPoints, mapData, kwdFile);
            traverseRoomWalls(p, roomInstance, WallDirection.EAST, sections, alreadyWalledPoints, mapData, kwdFile);
            traverseRoomWalls(p, roomInstance, WallDirection.SOUTH, sections, alreadyWalledPoints, mapData, kwdFile);
            traverseRoomWalls(p, roomInstance, WallDirection.WEST, sections, alreadyWalledPoints, mapData, kwdFile);
        }
        return sections;
    }

    /**
     * Finds the room tiles that get wall furniture, like DK II
     * (MyRooms_RoomManager_cpp_4EDFC0, 0x4EDFC0, with MyMapElement_sub_454230,
     * 0x454230). Only a room with special walls and wall objects has any. Only
     * the inner tiles of a straight wall get furniture, not its ends, and only
     * every second one, see {@link RoomInstance#getWallAlignment()}. A tile
     * gets one at most, the walls are tried in the order north, east, south
     * and west.
     *
     * @param roomInstance the room, with its wall sections
     * @return the tiles in the room's tile order, with the way the wall
     * behind faces
     */
    public static Map<Point, WallDirection> findWallFurnitureTiles(RoomInstance roomInstance) {
        Map<Point, WallDirection> tiles = new LinkedHashMap<>();
        Room room = roomInstance.getRoom();
        if (room.getObjects().get(3) == 0 || !room.getFlags().contains(Room.RoomFlag.SPECIAL_WALLS)) {
            return tiles;
        }
        for (Map.Entry<Point, WallDirection> tile : findInnerWallTiles(roomInstance)) {
            if (roomInstance.isOrnateWall(tile.getKey(), tile.getValue())) {
                tiles.putIfAbsent(tile.getKey(), tile.getValue());
            }
        }
        return tiles;
    }

    /**
     * Lines up the walls of a room that aren't yet, like DK II
     * (MyRooms_4ECEB0, 0x4ECEB0): the first inner tile of a straight wall
     * lines up all the walls running the same way.
     *
     * @param roomInstance the room, with its wall sections
     * @return the alignment, see {@link RoomInstance#getWallAlignment()}
     */
    public static Point findWallAlignment(RoomInstance roomInstance) {
        Point alignment = roomInstance.getWallAlignment();
        if (alignment.x < 0 || alignment.y < 0) {
            for (Map.Entry<Point, WallDirection> tile : findInnerWallTiles(roomInstance)) {
                Point p = tile.getKey();
                if (tile.getValue().isNorthOrSouth() && alignment.x < 0) {
                    alignment = new Point(p.x & 1, alignment.y);
                } else if (!tile.getValue().isNorthOrSouth() && alignment.y < 0) {
                    alignment = new Point(alignment.x, p.y & 1);
                }
            }
        }
        return alignment;
    }

    /**
     * Lines up the walls of a room at the start of a level. DK II loads the map
     * tile by tile, row by row (0x51EC60), and looks for the first wall after
     * each tile of the room. What isn't loaded yet counts as a wall, so the
     * first three tiles in a row already line up the walls to the north and the
     * south. A room that has no such tiles gets a default (0x50B5B0).
     *
     * @param roomInstance the room
     * @param mapData the map data
     * @param kwdFile the level
     * @return the alignment, see {@link RoomInstance#getWallAlignment()}
     */
    public static Point findStartWallAlignment(RoomInstance roomInstance, IMapDataInformation<?> mapData,
            IKwdFile kwdFile) {
        int x = -1;
        int y = -1;
        for (Point p : roomInstance.getCoordinates()) {
            if (x < 0 && roomInstance.hasCoordinate(new Point(p.x - 1, p.y))
                    && roomInstance.hasCoordinate(new Point(p.x - 2, p.y))) {
                x = (p.x - 1) & 1;
            }
            if (y < 0 && roomInstance.hasCoordinate(new Point(p.x, p.y - 1))
                    && roomInstance.hasCoordinate(new Point(p.x, p.y - 2))
                    && (isWall(p.x - 1, p.y - 2, mapData, kwdFile) && isWall(p.x - 1, p.y - 1, mapData, kwdFile)
                    && isWall(p.x - 1, p.y, mapData, kwdFile)
                    || isWall(p.x + 1, p.y - 2, mapData, kwdFile) && isWall(p.x + 1, p.y - 1, mapData, kwdFile))) {
                y = (p.y - 1) & 1;
            }
        }
        return new Point(Math.max(x, 0), y < 0 ? 1 : y);
    }

    private static boolean isWall(int x, int y, IMapDataInformation<?> mapData, IKwdFile kwdFile) {
        Terrain terrain = kwdFile.getTerrain(mapData.getTile(x, y).getTerrainId());
        return terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)
                && terrain.getFlags().contains(Terrain.TerrainFlag.ALLOW_ROOM_WALLS);
    }

    /**
     * The inner tiles of the straight walls, in the order DK II goes through
     * them
     */
    private static List<Map.Entry<Point, WallDirection>> findInnerWallTiles(RoomInstance roomInstance) {
        List<Map.Entry<Point, WallDirection>> tiles = new ArrayList<>();
        if (roomInstance.getWallSections() == null) {
            return tiles;
        }
        Map<Point, Set<WallDirection>> innerWallTiles = new HashMap<>();
        for (WallSection section : roomInstance.getWallSections()) {
            List<Point> coordinates = section.coordinates();
            for (int i = 1; i < coordinates.size() - 1; i++) {
                innerWallTiles.computeIfAbsent(coordinates.get(i), p -> EnumSet.noneOf(WallDirection.class)).add(section.direction());
            }
        }
        for (Point p : roomInstance.getCoordinates()) {
            Set<WallDirection> walls = innerWallTiles.getOrDefault(p, Set.of());
            for (WallDirection direction : WALL_FURNITURE_DIRECTIONS) {
                if (walls.contains(direction)) {
                    tiles.add(Map.entry(p, direction));
                }
            }
        }
        return tiles;
    }

    /**
     * Traverses room walls facing in certain direction from a room point. Finds
     * a section.
     *
     * @param p starting room point
     * @param roomInstance the room instance of which walls we need to find
     * @param direction the direction of which the want the walls to face
     * @param sections list of already find sections
     * @param alreadyWalledPoints already found wall points
     */
    private static void traverseRoomWalls(Point p, RoomInstance roomInstance, WallDirection direction,
            List<WallSection> sections, Map<Point, Set<WallDirection>> alreadyWalledPoints,
            IMapDataInformation<?> mapData, IKwdFile kwdFile) {

        Set<WallDirection> alreadyTraversedDirections = alreadyWalledPoints.get(p);
        if (alreadyTraversedDirections == null || !alreadyTraversedDirections.contains(direction)) {

            List<Point> section = getRoomWalls(p, roomInstance, direction, mapData, kwdFile);
            if (!section.isEmpty()) {

                // Add section
                sections.add(new WallSection(direction, section));

                // Add to known points
                for (Point sectionPoint : section) {
                    Set<WallDirection> directions = alreadyWalledPoints.get(sectionPoint);
                    if (directions == null) {
                        directions = EnumSet.noneOf(WallDirection.class);
                    }
                    directions.add(direction);
                    alreadyWalledPoints.put(sectionPoint, directions);
                }
            }
        }
    }

    private static List<Point> getRoomWalls(Point p, RoomInstance roomInstance, WallDirection wallDirection,
            IMapDataInformation<?> mapData, IKwdFile kwdFile) {

        // A missing direction is treated as WEST
        WallDirection direction = wallDirection != null ? wallDirection : WallDirection.WEST;

        // See if the starting point has a wall to the given direction
        Point wallPoint = getWallNeighbour(p, direction);
        if (!isWall(wallPoint.x, wallPoint.y, mapData, kwdFile)) {
            return Collections.emptyList();
        }

        // Found wallable
        List<Point> wallPoints = new ArrayList<>();
        wallPoints.add(p);

        // Traverse possible directions, well one direction, "to the right"
        Point nextPoint = getNextWallPoint(p, direction);
        if (roomInstance.hasCoordinate(nextPoint)) {
            wallPoints.addAll(getRoomWalls(nextPoint, roomInstance, wallDirection, mapData, kwdFile));
        }

        return wallPoints;
    }

    /**
     * The tile on the wall side of the room tile
     *
     * @param p the room tile
     * @param direction the direction the wall faces
     * @return the wall tile
     */
    public static Point getWallNeighbour(Point p, WallDirection direction) {
        return switch (direction) {
            case NORTH ->
                new Point(p.x, p.y + 1);
            case EAST ->
                new Point(p.x - 1, p.y);
            case SOUTH ->
                new Point(p.x, p.y - 1);
            default ->
                new Point(p.x + 1, p.y); // West
        };
    }

    /**
     * The next tile along the wall ("to the right", sorting forces the
     * directions to be what they are)
     */
    private static Point getNextWallPoint(Point p, WallDirection direction) {
        return switch (direction) {
            case NORTH, SOUTH ->
                new Point(p.x + 1, p.y); // East
            default ->
                new Point(p.x, p.y + 1); // South
        };
    }

}
