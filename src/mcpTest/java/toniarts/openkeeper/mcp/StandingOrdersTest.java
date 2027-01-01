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
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The storage of the standing orders: by player and kind */
class StandingOrdersTest {

    private static final short ONE = 3;
    private static final short TWO = 4;

    private static KeeperOrder order() {
        WorldSource world = (WorldSource) Proxy.newProxyInstance(WorldSource.class.getClassLoader(),
                new Class<?>[]{WorldSource.class}, (proxy, method, args) -> method.getName().equals("time") ? 0d : null);
        return new KeeperOrder(world) {
            @Override
            protected void step() {
            }

            @Override
            Map<String, Object> report() {
                return Map.of();
            }
        };
    }

    @Test
    void theOrdersOfTwoPlayersDoNotMix() {
        StandingOrders orders = new StandingOrders();
        KeeperOrder heal = order();
        KeeperOrder bolt = order();
        KeeperOrder other = order();

        orders.put(ONE, "heal", heal);
        orders.put(TWO, "heal", other);
        orders.put(ONE, "thunderbolt", bolt);

        assertSame(heal, orders.get(ONE, "heal"));
        assertSame(other, orders.get(TWO, "heal"));
        assertNull(orders.get(TWO, "thunderbolt"));
        assertEquals(List.of("heal", "thunderbolt"), List.copyOf(orders.of(ONE).keySet()));
        assertEquals(Map.of("heal", other), orders.of(TWO));
    }
}
