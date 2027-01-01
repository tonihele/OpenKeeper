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

import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import toniarts.openkeeper.utils.Point;

/**
 * Where fleeing creatures run to
 */
public class FleeDestinationFinderTest {

    private static final int SIZE = 40;

    private static FleeDestinationFinder finder(FleeDestinationFinder.TileCheck check, long seed) {
        return new FleeDestinationFinder(SIZE, SIZE, check, (x, y) -> false, new Random(seed));
    }

    @Test
    void runsAwayFromTheThreatAlongTheLineThroughTheCreature() {
        for (long seed = 0; seed < 50; seed++) {
            Point dest = finder((x, y) -> true, seed).findAwayFrom(new Point(22, 20), new Point(20, 20), 6, true).orElseThrow();

            // Aimed at (26, 20), the area is 24..28 by 18..22
            assertTrue(dest.x >= 24 && dest.x <= 28, "x " + dest);
            assertTrue(dest.y >= 18 && dest.y <= 22, "y " + dest);
        }
    }

    @Test
    void runsAwayInTheOtherDirectionsToo() {
        Point west = finder((x, y) -> true, 1).findAwayFrom(new Point(18, 20), new Point(20, 20), 6, true).orElseThrow();
        assertTrue(west.x <= 16 && west.x >= 12, "west " + west);

        Point south = finder((x, y) -> true, 1).findAwayFrom(new Point(20, 22), new Point(20, 20), 6, true).orElseThrow();
        assertTrue(south.y >= 24 && south.y <= 28, "south " + south);

        Point diagonal = finder((x, y) -> true, 1).findAwayFrom(new Point(23, 23), new Point(20, 20), 8, true).orElseThrow();
        assertTrue(diagonal.x > 23 && diagonal.y > 23, "diagonal " + diagonal);
    }

    @Test
    void staysInsideTheMapAtTheEdge() {
        for (long seed = 0; seed < 50; seed++) {
            Point dest = finder((x, y) -> true, seed).findAwayFrom(new Point(37, 20), new Point(35, 20), 8, true).orElseThrow();
            assertTrue(dest.x <= SIZE - 1 && dest.x >= 0 && dest.y >= 0 && dest.y < SIZE, "edge " + dest);
        }
    }

    @Test
    void skipsTilesTheCreatureCantReach() {
        // Only one tile of the area, (26, 20), is reachable
        FleeDestinationFinder.TileCheck check = (x, y) -> x == 26 && y == 20;
        for (long seed = 0; seed < 20; seed++) {
            assertEquals(Optional.of(new Point(26, 20)), finder(check, seed).findAwayFrom(new Point(22, 20), new Point(20, 20), 6, true));
        }
    }

    @Test
    void withNothingReachableInTheAreaRunsAnywhereAwayFromTheThreat() {
        // The area is walled off, the creature can get to the tiles before it
        FleeDestinationFinder.TileCheck check = (x, y) -> x <= 23;
        for (long seed = 0; seed < 50; seed++) {
            Point dest = finder(check, seed).findAwayFrom(new Point(22, 20), new Point(20, 20), 6, true).orElseThrow();
            assertTrue(dest.x == 22 || dest.x == 23, "not towards the threat " + dest);
            assertTrue(Math.abs(dest.y - 20) <= 3, "to either side when level with the threat " + dest);
        }
    }

    @Test
    void withoutOwnFloorInTheAreaRunsAnywhereAwayFromTheThreatWhenOnlyThatWillDo() {
        for (long seed = 0; seed < 50; seed++) {
            Point dest = finder((x, y) -> true, seed).findAwayFrom(new Point(22, 23), new Point(20, 20), 6, false).orElseThrow();
            assertTrue(dest.x >= 22 && dest.x < 22 + 2 * 4, "less than 4 times the distance " + dest);
            assertTrue(dest.y >= 23 && dest.y < 23 + 3 * 4, "less than 4 times the distance " + dest);
        }
    }

    @Test
    void runsOnlyToTheFloorOfItsOwnerWhenTheAreaHasSome() {
        // Of the area 24..28 by 18..22 only the column x = 28 is the owner's floor
        for (long seed = 0; seed < 50; seed++) {
            Point dest = new FleeDestinationFinder(SIZE, SIZE, (x, y) -> true, (x, y) -> x == 28, new Random(seed))
                    .findAwayFrom(new Point(22, 20), new Point(20, 20), 6, true).orElseThrow();
            assertEquals(28, dest.x, "own floor " + dest);
        }

        // None of it can be reached, so the creature doesn't run this way
        assertTrue(new FleeDestinationFinder(SIZE, SIZE, (x, y) -> x != 28, (x, y) -> x == 28, new Random(1))
                .findAwayFrom(new Point(22, 20), new Point(20, 20), 6, true).isEmpty());
    }

    @Test
    void givesUpWhenNothingIsReachable() {
        FleeDestinationFinder finder = finder((x, y) -> false, 3);

        assertTrue(finder.findAwayFrom(new Point(22, 20), new Point(20, 20), 6, true).isEmpty());
        assertTrue(finder.findAround(new Point(22, 20)).isEmpty());
    }

    @Test
    void findsATileWithinTwoTilesOfTheCreature() {
        for (long seed = 0; seed < 50; seed++) {
            Point dest = finder((x, y) -> true, seed).findAround(new Point(10, 10)).orElseThrow();
            assertTrue(Math.abs(dest.x - 10) <= 2 && Math.abs(dest.y - 10) <= 2, "around " + dest);
        }
    }
}
