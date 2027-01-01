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

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CasinoDisco;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * During a disco a creature takes a reachable disco Casino with room, never an ordinary one (DK II 0x4D75F0)
 */
class CasinoDiscoTargetTest {

    private final EntityData entityData = new DefaultEntityData();

    private IRoomController casino(boolean disco, int used, int max) {
        EntityId id = entityData.createEntity();
        if (disco) {
            entityData.setComponent(id, new CasinoDisco(0));
        }
        return (IRoomController) Proxy.newProxyInstance(IRoomController.class.getClassLoader(),
                new Class<?>[]{IRoomController.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getEntityId" -> id;
                    case "isDestroyed" -> false;
                    case "getUsedCapacity" -> used;
                    case "getMaxCapacity" -> max;
                    default -> null;
                });
    }

    @Test
    void takesFirstReachableDiscoCasinoWithRoom() {
        IRoomController a = casino(true, 3, 3);
        IRoomController b = casino(true, 1, 3);
        IRoomController c = casino(false, 0, 3);
        IRoomController d = casino(true, 0, 3);
        assertSame(b, CasinoController.findDiscoCasino(entityData, List.of(a, b, c, d), room -> room != d));
    }

    @Test
    void doesNotFallBackToOrdinaryCasino() {
        IRoomController a = casino(true, 3, 3);
        IRoomController b = casino(true, 3, 3);
        IRoomController c = casino(false, 0, 3);
        assertNull(CasinoController.findDiscoCasino(entityData, List.of(a, b, c), room -> true));
    }

    @Test
    void oldestOfTwoQualifyingCasinosWins() {
        IRoomController a = casino(true, 0, 3);
        IRoomController b = casino(true, 0, 3);
        assertSame(a, CasinoController.findDiscoCasino(entityData, List.of(a, b), room -> true));
    }
}
