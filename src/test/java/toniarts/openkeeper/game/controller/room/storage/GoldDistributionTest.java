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
package toniarts.openkeeper.game.controller.room.storage;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests for the even distribution of incoming gold (DKII.EXE 0x4BA420).
 */
class GoldDistributionTest {

    private static List<IntUnaryOperator> stores(int[] free, int[] stored) {
        List<IntUnaryOperator> stores = new ArrayList<>();
        for (int i = 0; i < free.length; i++) {
            int index = i;
            stores.add(offered -> {
                int take = Math.min(offered, free[index] - stored[index]);
                stored[index] += take;
                return offered - take;
            });
        }
        return stores;
    }

    @Test
    void splitsEvenly() {
        int[] stored = new int[3];
        assertEquals(900, GoldDistribution.distributeEvenly(900, stores(new int[]{10000, 10000, 10000}, stored)));
        assertArrayEquals(new int[]{300, 300, 300}, stored);
    }

    @Test
    void fullStoreOverflowsToOthers() {
        int[] stored = new int[3];
        assertEquals(3000, GoldDistribution.distributeEvenly(3000, stores(new int[]{100, 10000, 10000}, stored)));
        assertEquals(100, stored[0]);
        assertEquals(3000, stored[0] + stored[1] + stored[2]);
        assertEquals(stored[1], stored[2], 5);
    }

    @Test
    void allFullStoresNothing() {
        int[] stored = new int[2];
        assertEquals(0, GoldDistribution.distributeEvenly(500, stores(new int[]{0, 0}, stored)));
    }

    @Test
    void tinyAmountGoesToFirstStore() {
        int[] stored = new int[3];
        assertEquals(2, GoldDistribution.distributeEvenly(2, stores(new int[]{10000, 10000, 10000}, stored)));
        assertArrayEquals(new int[]{2, 0, 0}, stored);
    }

    @Test
    void noStoresStoresNothing() {
        assertEquals(0, GoldDistribution.distributeEvenly(500, List.of()));
    }
}
