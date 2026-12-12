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

import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What it costs a creature to dig or smash through the walls, and how it moves
 */
class TunnellerTest {

    @Test
    void diggableWallsCostLessThanReinforcedOnesAndOtherTerrainCantBeTunnelled() {
        Terrain diggable = WorldFixtures.terrain((short) 1, (short) 0, 100, Terrain.TerrainFlag.SOLID, Terrain.TerrainFlag.DWARF_CAN_DIG_THROUGH);
        Terrain reinforced = WorldFixtures.terrain((short) 2, (short) 0, 100, Terrain.TerrainFlag.SOLID, Terrain.TerrainFlag.ATTACKABLE);
        Terrain bedrock = WorldFixtures.terrain((short) 3, (short) 0, 100, Terrain.TerrainFlag.SOLID);
        Terrain floor = WorldFixtures.terrain((short) 4, (short) 0, 100, Terrain.TerrainFlag.ATTACKABLE);

        assertEquals(5f, Tunneller.getTunnelCost(diggable));
        assertEquals(6f, Tunneller.getTunnelCost(reinforced));
        assertNull(Tunneller.getTunnelCost(bedrock));
        assertNull(Tunneller.getTunnelCost(floor));
    }

    @Test
    void movementAbilitiesAreTheCreaturesOwnExceptDiagonals() {
        ICreatureController creature = (ICreatureController) Proxy.newProxyInstance(ICreatureController.class.getClassLoader(),
                new Class<?>[]{ICreatureController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getOwnerId" -> (short) 3;
            case "canFly", "canWalkOnLava" -> true;
            case "canWalkOnWater" -> false;
            default -> throw new UnsupportedOperationException(method.getName());
        });
        Tunneller tunneller = new Tunneller(creature);

        assertEquals(3, tunneller.getOwnerId());
        assertTrue(tunneller.canFly());
        assertTrue(tunneller.canWalkOnLava());
        assertFalse(tunneller.canWalkOnWater());
        assertFalse(tunneller.canMoveDiagonally());
    }
}
