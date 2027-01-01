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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import toniarts.openkeeper.utils.Point;

/**
 * The cheapest way over a grid for level_dig_path: first as few tiles to dig as possible (a tile with much health
 * counts a little more), then few steps, then few turns, so that the way falls into long straight rectangles.
 * <p>
 * Every cell can be crossed, but an obstacle costs more than any way without one. A way with an obstacle therefore
 * is no way, and its obstacles tell what is in the way. Water and lava are the cheaper obstacles: if they alone block
 * the way, the answer goes through them. Pure grid code, it knows nothing of the game.
 * <p>
 * With {@link Crossings} a water or lava tile that has a bridge is a normal, if dear, part of a way. A bridge has to
 * start at our land: it can't follow floor that is never ours ({@link Cell#FLOOR}).
 */
final class DigPathPlanner {

    /** What a tile is for the planner */
    enum Cell {
        /** Our floor */
        OWN,
        /** Floor that imps walk on and never claim (another keeper's room, a hero path) */
        FLOOR,
        /** Floor that still has to be claimed */
        CLAIM,
        /** Solid, the keeper can dig it */
        DIG,
        WATER,
        LAVA,
        /** Solid and not diggable: rock, gems, a wall of another keeper */
        ROCK,
        DOOR,
        /** Not seen by the keeper */
        UNSEEN;

        boolean obstacle() {
            return ordinal() >= WATER.ordinal();
        }

        boolean liquid() {
            return this == WATER || this == LAVA;
        }
    }

    /** The map as the planner sees it */
    interface Ground {

        Cell at(int x, int y);

        /** The health of a tile to dig, 0 if unknown */
        default int health(int x, int y) {
            return 0;
        }

        /** Why a {@link Cell#DOOR} tile is in the way, {@code null} for the usual door */
        default String obstacle(int x, int y) {
            return null;
        }
    }

    /**
     * A bridge the keeper can build
     *
     * @param name the room type
     * @param goldPerTile what a tile of it costs
     * @param burnSeconds how long it lasts on this liquid, 0 if for ever
     */
    record Bridge(String name, int goldPerTile, int burnSeconds) {
    }

    /** Which bridge goes on a liquid */
    interface Crossings {

        /** The bridge for {@link Cell#WATER} or {@link Cell#LAVA}, {@code null} if there is none */
        Bridge on(Cell liquid);
    }

    /** Whether a bridge can be built on from the tile after this one, given that it could be from the one before */
    static boolean anchors(Cell cell, boolean before) {
        return switch (cell) {
            case OWN -> true;
            case FLOOR -> false;
            default -> before;
        };
    }

    private static final long STEP = 10;
    private static final long TURN = 1;
    private static final long DIG = 10_000;
    /** A bridge tile costs gold: a dry way with up to twice as much to dig is taken instead */
    private static final long BRIDGE = 2 * DIG;
    /** A bridge that burns: the far side has to be taken quickly, and the way back is lost */
    private static final long BURNING_BRIDGE = 10 * DIG;
    private static final long LIQUID = 1_000_000_000L;
    private static final long SOLID = 1_000_000_000_000L;
    private static final int[][] MOVES = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    private DigPathPlanner() {
    }

    private static long cost(Ground ground, int x, int y, Crossings crossings, boolean anchored) {
        Cell cell = ground.at(x, y);
        Bridge bridge = crossings != null && anchored && cell.liquid() ? crossings.on(cell) : null;
        if (bridge != null) {
            return bridge.burnSeconds() > 0 ? BURNING_BRIDGE : BRIDGE;
        }
        return switch (cell) {
            case OWN, FLOOR, CLAIM -> STEP;
            case DIG -> DIG + Math.min(ground.health(x, y) / 100, 999) * STEP;
            case WATER, LAVA -> LIQUID;
            default -> SOLID;
        };
    }

    /**
     * The way from one of the start tiles to the goal, with both ends, over orthogonal neighbours
     *
     * @param from the start tiles, all as good as each other
     * @param startCosts whether a start tile costs what it is (a given place) or nothing (our land)
     */
    static List<Point> path(int width, int height, Ground ground, Collection<Point> from, boolean startCosts, Point to) {
        return path(width, height, ground, from, startCosts, to, null);
    }

    /**
     * As {@link #path(int, int, Ground, Collection, boolean, Point)}, over bridges
     *
     * @param crossings the bridges there are, {@code null} to plan none
     */
    static List<Point> path(int width, int height, Ground ground, Collection<Point> from, boolean startCosts, Point to,
            Crossings crossings) {
        // A state is a tile, the direction it was entered from (4 means none, a start) and whether a bridge can follow
        int states = width * height * 10;
        long[] best = new long[states];
        int[] previous = new int[states];
        Arrays.fill(best, Long.MAX_VALUE);
        PriorityQueue<long[]> queue = new PriorityQueue<>(Comparator.<long[]>comparingLong(e -> e[0]).thenComparingLong(e -> e[1]));
        for (Point p : from) {
            boolean anchored = anchors(ground.at(p.x, p.y), ground.at(p.x, p.y) != Cell.FLOOR);
            int state = (p.y * width + p.x) * 10 + 8 + (anchored ? 1 : 0);
            best[state] = startCosts ? cost(ground, p.x, p.y, crossings, false) : 0;
            previous[state] = -1;
            queue.add(new long[]{best[state], state});
        }
        while (!queue.isEmpty()) {
            long[] entry = queue.poll();
            int state = (int) entry[1];
            if (entry[0] > best[state]) {
                continue;
            }
            int tile = state / 10;
            int direction = state % 10 / 2;
            boolean anchored = state % 2 == 1;
            int x = tile % width;
            int y = tile / width;
            if (x == to.x && y == to.y) {
                List<Point> result = new ArrayList<>();
                for (int at = state; at >= 0; at = previous[at]) {
                    result.add(new Point(at / 10 % width, at / 10 / width));
                }
                Collections.reverse(result);
                return result;
            }
            for (int d = 0; d < MOVES.length; d++) {
                int nx = x + MOVES[d][0];
                int ny = y + MOVES[d][1];
                if (nx < 0 || ny < 0 || nx >= width || ny >= height) {
                    continue;
                }
                int next = (ny * width + nx) * 10 + d * 2 + (anchors(ground.at(nx, ny), anchored) ? 1 : 0);
                long total = entry[0] + cost(ground, nx, ny, crossings, anchored) + (direction == 4 || direction == d ? 0 : TURN);
                if (total < best[next]) {
                    best[next] = total;
                    previous[next] = state;
                    queue.add(new long[]{total, next});
                }
            }
        }
        return List.of();
    }

    /**
     * A straight run of tiles of one cell kind on the way
     *
     * @param cell what the tiles are
     * @param rect x1, y1, x2, y2, inclusive, x1 &lt;= x2 and y1 &lt;= y2
     */
    record Run(Cell cell, List<Integer> rect) {
    }

    /** The way cut into straight runs of the same kind, in the order of the way. A turn starts a new run */
    static List<Run> runs(List<Point> path, Ground ground) {
        List<Run> result = new ArrayList<>();
        Point first = null;
        Point last = null;
        Cell kind = null;
        for (Point p : path) {
            Cell cell = ground.at(p.x, p.y);
            boolean straight = last != null && cell == kind
                    && Math.abs(p.x - last.x) + Math.abs(p.y - last.y) == 1
                    && (p.x == first.x && last.x == first.x || p.y == first.y && last.y == first.y);
            if (!straight) {
                if (first != null) {
                    result.add(run(kind, first, last));
                }
                first = p;
                kind = cell;
            }
            last = p;
        }
        if (first != null) {
            result.add(run(kind, first, last));
        }
        return result;
    }

    private static Run run(Cell kind, Point a, Point b) {
        return new Run(kind, List.of(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.max(a.x, b.x), Math.max(a.y, b.y)));
    }
}
