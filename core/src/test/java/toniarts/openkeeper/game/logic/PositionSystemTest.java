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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.controller.room.CasinoController;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PositionSystemTest {

    private static final short PLAYER = 3;
    private static final short ENEMY = 4;
    private static final short WOODEN_DOOR = 1;
    private static final Point TILE = new Point(2, 2);

    private final EntityData entityData = new DefaultEntityData();
    private PositionSystem positionSystem;
    private EntityId door;
    private EntityId wheel;

    @BeforeEach
    void setUp() {
        FakeMapData mapData = new FakeMapData(5, 5);
        IMapController mapController = (IMapController) Proxy.newProxyInstance(IMapController.class.getClassLoader(),
                new Class<?>[]{IMapController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getMapData" -> mapData;
            default -> throw new UnsupportedOperationException(method.getName());
        });
        door = entityData.createEntity();
        Vector3f position = WorldUtils.pointToVector3f(TILE);
        entityData.setComponents(door, new DoorComponent(WOODEN_DOOR, false, true), new Owner(PLAYER, PLAYER),
                new Position(0, position));
        wheel = entityData.createEntity();
        entityData.setComponents(wheel, new ObjectComponent(CasinoController.ROULETTE_WHEEL_OBJECT_ID, null),
                new Position(0, position));
        IObjectsController objectsController = (IObjectsController) Proxy.newProxyInstance(IObjectsController.class.getClassLoader(),
                new Class<?>[]{IObjectsController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "isValidEntity" -> entityData.getComponent((EntityId) args[0], ObjectComponent.class) != null;
            case "createController" -> createObjectController((EntityId) args[0]);
            default -> throw new UnsupportedOperationException(method.getName());
        });
        positionSystem = new PositionSystem(mapController, entityData, null, null, objectsController);
    }

    private static IObjectController createObjectController(EntityId entityId) {
        return (IObjectController) Proxy.newProxyInstance(IObjectController.class.getClassLoader(),
                new Class<?>[]{IObjectController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getEntityId" -> entityId;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    @Test
    void blueprintDoesntBlockAnybody() {
        assertFalse(positionSystem.isTileBlocked(TILE, ENEMY));
        assertFalse(positionSystem.isTileBlocked(TILE, PLAYER));
    }

    @Test
    void builtDoorBlocksTheEnemyButNotTheOwner() {
        entityData.setComponent(door, new DoorComponent(WOODEN_DOOR, false, false));
        positionSystem.processTick(0.25f);

        assertTrue(positionSystem.isTileBlocked(TILE, ENEMY));
        assertFalse(positionSystem.isTileBlocked(TILE, PLAYER));
    }

    @Test
    void lockedDoorBlocksTheOwnerToo() {
        entityData.setComponent(door, new DoorComponent(WOODEN_DOOR, true, false));
        positionSystem.processTick(0.25f);

        assertTrue(positionSystem.isTileBlocked(TILE, PLAYER));
    }

    private EntityId walker(short owner, Point from) {
        EntityId walker = entityData.createEntity();
        entityData.setComponents(walker, new Owner(owner, owner), new Position(0, WorldUtils.pointToVector3f(from)),
                new Navigation(TILE, null, new ArrayList<>()));
        positionSystem.processTick(0.25f);
        return walker;
    }

    private void walkTo(EntityId walker, Point to) {
        Position position = entityData.getComponent(walker, Position.class);
        entityData.setComponent(walker, new Position(position.rotation, WorldUtils.pointToVector3f(to)));
        positionSystem.processTick(0.25f);
    }

    @Test
    void enemyWalkingOnAnUnlockedDoorIsStoppedBeforeIt() {
        entityData.setComponent(door, new DoorComponent(WOODEN_DOOR, false, false));
        positionSystem.processTick(0.25f);
        EntityId enemy = walker(ENEMY, new Point(1, 2));

        // A path planned before the door was built carries the enemy into the door tile
        walkTo(enemy, TILE);

        assertEquals(new Point(1, 2), WorldUtils.vectorToPoint(entityData.getComponent(enemy, Position.class).position));
        assertNull(entityData.getComponent(enemy, Navigation.class));
    }

    @Test
    void ownerWalksThroughItsUnlockedDoor() {
        entityData.setComponent(door, new DoorComponent(WOODEN_DOOR, false, false));
        positionSystem.processTick(0.25f);
        EntityId own = walker(PLAYER, new Point(1, 2));

        walkTo(own, TILE);

        assertEquals(TILE, WorldUtils.vectorToPoint(entityData.getComponent(own, Position.class).position));
        assertNotNull(entityData.getComponent(own, Navigation.class));
    }

    @Test
    void ownerIsStoppedByItsLockedDoor() {
        entityData.setComponent(door, new DoorComponent(WOODEN_DOOR, true, false));
        positionSystem.processTick(0.25f);
        EntityId own = walker(PLAYER, new Point(1, 2));

        walkTo(own, TILE);

        assertEquals(new Point(1, 2), WorldUtils.vectorToPoint(entityData.getComponent(own, Position.class).position));
    }

    @Test
    void noDoorBlocksTilesOffTheMap() {
        assertNull(positionSystem.getBlockingDoor(-1, 2, ENEMY));
        assertNull(positionSystem.getBlockingDoor(2, -1, ENEMY));
        assertNull(positionSystem.getBlockingDoor(5, 2, ENEMY));
        assertNull(positionSystem.getBlockingDoor(2, 5, ENEMY));
        assertFalse(positionSystem.isTileBlocked(new Point(2, -1), ENEMY));
    }

    @Test
    void findsTheRouletteWheelOnItsTile() {
        List<IObjectController> objects = positionSystem.getEntityTypesInLocation(TILE, IObjectController.class);

        assertEquals(1, objects.size());
        assertEquals(wheel, objects.get(0).getEntityId());
    }

}
