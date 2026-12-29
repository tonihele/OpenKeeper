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
package toniarts.openkeeper.game.logic;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorPicked;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.DoorFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A picked door is held open before the lock is looked at, as in DK II (0x4A55F0)
 */
class DoorViewSystemPickedTest {

    private static final short KEEPER = 3;
    private static final short WOODEN_DOOR = 2;

    private final EntityData entityData = new DefaultEntityData();

    @Test
    void pickedLockedDoorIsOpenUntilTimerRuns() {
        EntityId door = lockedDoor();
        DoorViewSystem system = new DoorViewSystem(entityData, noOne(), levelInfo());
        entityData.setComponent(door, new DoorPicked(5.0));

        system.processTick(1f);
        assertTrue(entityData.getComponent(door, DoorViewState.class).open);

        system.processTick(4.5f);
        assertNull(entityData.getComponent(door, DoorPicked.class));
        assertFalse(entityData.getComponent(door, DoorViewState.class).open);
        system.stop();
    }

    @Test
    void lockedDoorNotPickedStaysClosed() {
        EntityId door = lockedDoor();
        DoorViewSystem system = new DoorViewSystem(entityData, noOne(), levelInfo());

        system.processTick(1f);
        assertFalse(entityData.getComponent(door, DoorViewState.class).open);
        system.stop();
    }

    private EntityId lockedDoor() {
        EntityId door = entityData.createEntity();
        entityData.setComponents(door, new DoorComponent(WOODEN_DOOR, true, false), new DoorViewState(WOODEN_DOOR, true, false, false),
                new Position(0, WorldUtils.pointToVector3f(new Point(5, 5))), new Owner(KEEPER, KEEPER));
        return door;
    }

    private IEntityPositionLookup noOne() {
        return (IEntityPositionLookup) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IEntityPositionLookup.class},
                (proxy, method, args) -> List.of());
    }

    private ILevelInfo levelInfo() {
        Keeper keeper = new Keeper(false, KEEPER);
        Door door = DoorFixtures.door(WOODEN_DOOR, 0);
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> method.getName().equals("getDoorById") ? door : null);
        return (ILevelInfo) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{ILevelInfo.class},
                (proxy, method, args) -> method.getName().equals("getPlayer") ? keeper
                : method.getName().equals("getLevelData") ? kwdFile : null);
    }
}
