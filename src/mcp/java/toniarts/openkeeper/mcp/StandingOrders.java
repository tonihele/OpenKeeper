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

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The standing orders ({@link KeeperOrder}) of one game, one per player and kind. They belong to the game
 * ({@link WorldSource#standingOrders}), not to a connection: a client that connects again finds them. Read and changed
 * inside {@link WorldSource#read}
 */
public final class StandingOrders {

    private record Key(short player, String kind) {
    }

    private final Map<Key, KeeperOrder> orders = new LinkedHashMap<>();

    /** The last order of a kind the player gave, running or ended, {@code null} if there was none */
    KeeperOrder get(short player, String kind) {
        return orders.get(new Key(player, kind));
    }

    /** Keeps an order, it takes the place of the player's last one of the kind */
    void put(short player, String kind, KeeperOrder order) {
        orders.put(new Key(player, kind), order);
    }

    /** The orders of a player by kind, in the order the kinds were first given */
    Map<String, KeeperOrder> of(short player) {
        Map<String, KeeperOrder> result = new LinkedHashMap<>();
        orders.forEach((key, order) -> {
            if (key.player() == player) {
                result.put(key.kind(), order);
            }
        });
        return result;
    }
}
