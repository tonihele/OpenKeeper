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
package toniarts.openkeeper.game.controller.room;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HatcheryCoopLayoutTest {

    private static List<Point> coops(int w, int h, int count) {
        List<Point> tiles = new ArrayList<>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                tiles.add(new Point(x, y));
            }
        }
        List<Point> coops = HatcheryController.chooseCoopTiles(tiles, count);
        for (Point a : coops) {
            for (Point b : coops) {
                assertTrue(a == b || Math.max(Math.abs(a.x - b.x), Math.abs(a.y - b.y)) >= 2);
            }
        }
        return coops;
    }

    private static void assertCoops(List<Point> coops, int... xy) {
        assertEquals(xy.length / 2, coops.size());
        for (int i = 0; i < coops.size(); i++) {
            assertEquals(new Point(xy[i * 2], xy[i * 2 + 1]), coops.get(i));
        }
    }

    @Test
    void threeByThreeHasOneCoop() {
        assertCoops(coops(3, 3, 1), 1, 1);
    }

    @Test
    void fiveByFiveTakesTheFirstTilesInOrder() {
        assertCoops(coops(5, 5, 4), 1, 1, 3, 1, 1, 3, 3, 3);
    }

    @Test
    void walkStopsWhenNoTileQualifies() {
        assertCoops(coops(6, 6, 6), 1, 1, 3, 1, 1, 3, 3, 3);
    }

    @Test
    void coopsAreCapped() {
        assertEquals(36, coops(20, 20, HatcheryController.getCoopCount(400)).size());
    }

    @Test
    void corridorHasNoCoops() {
        assertCoops(coops(1, 12, 2));
    }

    @Test
    void oneCoopForEverySixTiles() {
        assertEquals(0, HatcheryController.getCoopCount(5));
        assertEquals(1, HatcheryController.getCoopCount(6));
        assertEquals(36, HatcheryController.getCoopCount(1000));
    }
}
