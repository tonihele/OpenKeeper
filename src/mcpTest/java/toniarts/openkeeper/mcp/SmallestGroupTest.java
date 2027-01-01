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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The choice of the group that level_compare_strength proposes, see {@link LevelAdviceTools#smallestGroup} */
class SmallestGroupTest {

    /** Fighters given as {health, damage} */
    private static List<Integer> smallest(int health, int damage, int[]... fighters) {
        return LevelAdviceTools.smallestGroup(Arrays.stream(fighters).map(f -> {
            LevelSummary.Strength one = new LevelSummary.Strength();
            one.n = 1;
            one.health = f[0];
            one.damage = f[1];
            return one;
        }).toList(), health, damage);
    }

    private static int[] f(int health, int damage) {
        return new int[]{health, damage};
    }

    @Test
    void theFirstOfEqualOnesAreTaken() {
        assertEquals(List.of(0, 1), smallest(150, 15, f(100, 10), f(100, 10), f(100, 10)));
    }

    @Test
    void damageCanBeWhatLimits() {
        // Health is reached by one, the damage needs the two hitters
        assertEquals(List.of(1, 2), smallest(100, 60, f(1000, 5), f(100, 30), f(100, 30), f(900, 5)));
    }

    @Test
    void itIsNotGreedy() {
        // Taking the best all rounder first would need three
        assertEquals(List.of(1, 2), smallest(100, 100, f(60, 60), f(100, 0), f(0, 100)));
    }

    @Test
    void allTogetherNotEnough() {
        assertNull(smallest(300, 10, f(100, 10), f(100, 10)));
        assertNull(smallest(10, 30, f(100, 10), f(100, 10)));
        assertNull(smallest(1, 1));
    }
}
