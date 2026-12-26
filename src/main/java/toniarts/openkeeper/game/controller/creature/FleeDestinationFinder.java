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
package toniarts.openkeeper.game.controller.creature;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.random.RandomGenerator;
import toniarts.openkeeper.utils.Point;

/**
 * Picks where a creature runs to when it flees from a threat, following
 * DKII.EXE's run away (RunAway at 0x4764A0 and 0x476390).
 *
 * @see #findAwayFrom(Point, Point, int, boolean)
 */
public final class FleeDestinationFinder {

    /**
     * Checks a tile, such as whether a creature can walk to it
     */
    @FunctionalInterface
    public interface TileCheck {

        /**
         * Checks a tile that is inside the map
         *
         * @param x the tile x
         * @param y the tile y
         * @return true if the tile passes the check
         */
        boolean test(int x, int y);
    }

    /**
     * Width and height of the area, in tiles, a destination is picked from
     */
    private static final int AREA_SIZE = 5;

    /**
     * How many random tiles the fallbacks try before giving up
     */
    private static final int AROUND_TRIES = 10;
    private static final int AWAY_TRIES = 25;

    private final int mapWidth;
    private final int mapHeight;
    private final TileCheck tileCheck;
    private final TileCheck ownFloor;
    private final RandomGenerator random;

    /**
     * Creates a finder
     *
     * @param mapWidth map width in tiles
     * @param mapHeight map height in tiles
     * @param tileCheck tells the tiles the creature can walk to
     * @param ownFloor tells the tiles of the creature's owner that are not
     * solid
     * @param random the random source
     */
    public FleeDestinationFinder(int mapWidth, int mapHeight, TileCheck tileCheck, TileCheck ownFloor, RandomGenerator random) {
        this.mapWidth = mapWidth;
        this.mapHeight = mapHeight;
        this.tileCheck = tileCheck;
        this.ownFloor = ownFloor;
        this.random = random;
    }

    /**
     * Picks a tile away from the threat. The point on the line from the
     * threat through the creature, the given distance from the threat, is the
     * centre of a 5x5 area. A random reachable tile of the area, other than the
     * creature's own, is the destination. When the area has floor of the
     * creature's owner, only that floor will do, and if none of it can be
     * reached the creature doesn't run this way at all. If the area has no
     * tile for it, the creature runs a random number of tiles on each axis,
     * away from the threat.
     *
     * @param creature the creature's tile
     * @param threat the threat's tile
     * @param distance how far from the threat, in tiles, to aim
     * @param anyFloor whether floor that isn't the creature's owner's will do
     * in an area without the owner's floor. DK II only takes the owner's floor
     * @return the destination, empty if nothing was found
     */
    public Optional<Point> findAwayFrom(Point creature, Point threat, int distance, boolean anyFloor) {
        int dx = creature.x - threat.x;
        int dy = creature.y - threat.y;
        double length = Math.hypot(dx, dy);
        if (length == 0) {
            length = 1;
        }
        int minX = clamp(threat.x + (int) Math.round(dx / length * distance) - AREA_SIZE / 2, mapWidth);
        int minY = clamp(threat.y + (int) Math.round(dy / length * distance) - AREA_SIZE / 2, mapHeight);
        int maxX = clamp(minX + AREA_SIZE - 1, mapWidth);
        int maxY = clamp(minY + AREA_SIZE - 1, mapHeight);

        List<Point> candidates = new ArrayList<>();
        boolean ownFloorFound = false;
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                boolean own = ownFloor.test(x, y);
                if (own && !ownFloorFound) {
                    ownFloorFound = true;
                    candidates.clear();
                }
                if ((own || anyFloor && !ownFloorFound) && tileCheck.test(x, y) && !(x == creature.x && y == creature.y)) {
                    candidates.add(new Point(x, y));
                }
            }
        }
        if (!candidates.isEmpty()) {
            return Optional.of(candidates.get(random.nextInt(candidates.size())));
        }
        return ownFloorFound ? Optional.empty() : findRunningFrom(creature, threat, AWAY_TRIES);
    }

    /**
     * Picks a reachable tile on the far side of the creature from a point, a
     * random number of tiles on each axis, less than four times the distance
     * to the point on that axis. On an axis where the creature is level with
     * the point, a random side counts as the point's.
     *
     * @param creature the creature's tile
     * @param from the tile to run from
     * @param tries how many random tiles to try
     * @return the destination, empty if nothing was found
     */
    public Optional<Point> findRunningFrom(Point creature, Point from, int tries) {
        int dx = nonZero(from.x - creature.x);
        int dy = nonZero(from.y - creature.y);
        for (int i = 0; i < tries; i++) {
            int x = creature.x - Integer.signum(dx) * random.nextInt(Math.abs(dx) * 4);
            int y = creature.y - Integer.signum(dy) * random.nextInt(Math.abs(dy) * 4);
            if (isReachable(x, y)) {
                return Optional.of(new Point(x, y));
            }
        }
        return Optional.empty();
    }

    private int nonZero(int value) {
        return value != 0 ? value : (random.nextBoolean() ? 1 : -1);
    }

    private static int clamp(int value, int size) {
        return Math.max(0, Math.min(value, size - 1));
    }

    private boolean isReachable(int x, int y) {
        return x >= 0 && y >= 0 && x < mapWidth && y < mapHeight && tileCheck.test(x, y);
    }

    /**
     * Picks a random reachable tile within two tiles of the creature, in a
     * 5x5 area, trying ten times
     *
     * @param creature the creature's tile
     * @return the destination, empty if nothing was found
     */
    public Optional<Point> findAround(Point creature) {
        return findAround(creature, AREA_SIZE / 2, AROUND_TRIES);
    }

    /**
     * Picks a random reachable tile at most the given number of tiles from the
     * creature on each axis, the creature's own tile included
     *
     * @param creature the creature's tile
     * @param radius how far from the creature on each axis
     * @param tries how many random tiles to try
     * @return the destination, empty if nothing was found
     */
    public Optional<Point> findAround(Point creature, int radius, int tries) {
        for (int i = 0; i < tries; i++) {
            int x = creature.x + random.nextInt(radius * 2 + 1) - radius;
            int y = creature.y + random.nextInt(radius * 2 + 1) - radius;
            if (isReachable(x, y)) {
                return Optional.of(new Point(x, y));
            }
        }
        return Optional.empty();
    }
}
