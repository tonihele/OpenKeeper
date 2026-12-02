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

import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * Spreads incoming gold evenly over the gold stores, like DKII.EXE's
 * CPlayer_loadRooms_4BA420 does.
 */
public final class GoldDistribution {

    private GoldDistribution() {
    }

    /**
     * Offer the gold to the stores in rounds, each store getting an equal share
     * per round, until it is all stored or nothing fits anymore. Like in the
     * original, a share can be larger than what is left, so slightly more than
     * the amount can get stored.
     *
     * @param amount the gold to store
     * @param stores the stores, each takes an offered amount and returns what did not fit
     * @return the amount actually stored
     */
    public static int distributeEvenly(int amount, List<IntUnaryOperator> stores) {
        int remaining = amount;
        boolean stored = !stores.isEmpty();
        while (stored && remaining >= 1) {
            stored = false;
            int share = remaining / stores.size();
            if (share == 0) {
                share = remaining;
            }
            for (IntUnaryOperator store : stores) {
                int taken = share - store.applyAsInt(share);
                remaining -= taken;
                stored |= taken > 0;
                if (remaining < 1) {
                    break;
                }
            }
        }
        return amount - remaining;
    }
}
