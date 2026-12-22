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
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import sun.reflect.ReflectionFactory;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorPicked;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.GameWorldController;
import toniarts.openkeeper.game.controller.IDoorsController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.door.IDoorController;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.navigation.pathfinding.INavigable;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.DoorFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A Barricade never opens and has no lock: it blocks everybody, its keeper
 * too, until it is destroyed or sold
 */
class BarricadeBlockingTest {

    private static final short OWNER = 3, ENEMY = 5, WOODEN_DOOR = 1, BARRICADE = 6;

    private final DefaultEntityData data = new DefaultEntityData();
    private final FakeMapData map = new FakeMapData(8, 8);
    private IMapController mapController;
    private PositionSystem positions;

    @AfterEach
    void tearDown() {
        if (positions != null) {
            positions.stop();
        }
        data.close();
    }

    @Test
    void barricadeBlocksThePathOfItsKeeper() {
        EntityId barricade = door(BARRICADE);

        assertEquals(barricade, positions.getBlockingDoor(4, 4, OWNER));
        assertNull(cost(OWNER, false));
    }

    @Test
    void pickedBarricadeStillBlocks() {
        EntityId barricade = door(BARRICADE);
        data.setComponents(barricade, new DoorPicked(5), new DoorViewState(BARRICADE, false, false, true));

        assertEquals(barricade, positions.getBlockingDoor(4, 4, OWNER));
        assertEquals(barricade, positions.getBlockingDoor(4, 4, ENEMY));
    }

    @Test
    void clickingABarricadeDoesNotLockIt() throws ReflectiveOperationException {
        EntityId barricade = door(BARRICADE);

        world().interact(barricade, OWNER);

        assertFalse(data.getComponent(barricade, DoorComponent.class).locked);
        assertFalse(data.getComponent(barricade, DoorViewState.class).locked);
    }

    @Test
    void clickingADoorStillLocksIt() throws ReflectiveOperationException {
        EntityId door = door(WOODEN_DOOR);
        assertNull(positions.getBlockingDoor(4, 4, OWNER));

        world().interact(door, OWNER);

        assertTrue(data.getComponent(door, DoorComponent.class).locked);
        assertEquals(door, positions.getBlockingDoor(4, 4, OWNER));
    }

    @Test
    void enemyBreaksThroughABarricadeAndTheWayIsFreeOnceItIsGone() {
        EntityId barricade = door(BARRICADE);

        assertEquals(barricade, positions.getBlockingDoor(4, 4, ENEMY));
        assertEquals(INavigable.DOOR_COST, cost(ENEMY, true));

        data.removeEntity(barricade);
        positions.processTick(0);

        assertNull(positions.getBlockingDoor(4, 4, ENEMY));
        assertEquals(INavigable.DEFAULT_COST, cost(OWNER, false));
    }

    @Test
    void barricadeBlueprintBlocksNobody() {
        EntityId barricade = door(BARRICADE);
        data.setComponent(barricade, new DoorComponent(BARRICADE, false, true));

        assertNull(positions.getBlockingDoor(4, 4, OWNER));
        assertNull(positions.getBlockingDoor(4, 4, ENEMY));
    }

    private EntityId door(short type) {
        EntityId door = data.createEntity();
        data.setComponents(door, new Position(0, new Vector3f(4, 0, 4)), new Owner(OWNER, OWNER),
                new DoorComponent(type, false, false), new DoorViewState(type, false, false, false),
                new Health(100, 100), new Interaction(true, false, false, false, false));

        Terrain floor = TerrainFixtures.terrain((short) 0, TerrainFixtures.flags(), 0, 0, 0, (short) 0);
        mapController = fake(IMapController.class, (name, args) -> switch (name) {
            case "getMapData" -> map;
            case "getTerrain" -> floor;
            default -> throw new AssertionError(name);
        });
        IDoorsController doorsController = fake(IDoorsController.class, (name, args) -> fake(IDoorController.class,
                (method, none) -> switch (method) {
            case "isBarricade" -> data.getComponent((EntityId) args[0], DoorComponent.class).doorId == BARRICADE;
            default -> throw new AssertionError(method);
        }));
        positions = new PositionSystem(mapController, data, null, doorsController, null);
        return door;
    }

    /** Only what a click on a door needs, a whole world is not set up for it */
    private GameWorldController world() throws ReflectiveOperationException {
        Constructor<?> constructor = ReflectionFactory.getReflectionFactory()
                .newConstructorForSerialization(GameWorldController.class, Object.class.getDeclaredConstructor());
        GameWorldController world = (GameWorldController) constructor.newInstance();
        set(world, "entityData", data);
        set(world, "kwdFile", fake(IKwdFile.class, (name, args) -> ((Number) args[0]).shortValue() == BARRICADE
                ? DoorFixtures.door(BARRICADE, 0, Door.DoorFlag.IS_BARRICADE) : DoorFixtures.door(WOODEN_DOOR, 0)));
        return world;
    }

    private static void set(Object target, String name, Object value) throws ReflectiveOperationException {
        Field field = GameWorldController.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private interface Calls {

        Object call(String method, Object[] args);
    }

    private static <T> T fake(Class<T> type, Calls calls) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> calls.call(method.getName(), args)));
    }

    private Float cost(short owner, boolean breaksDoors) {
        INavigable navigable = new INavigable() {
            @Override public short getOwnerId() { return owner; }
            @Override public boolean canFly() { return false; }
            @Override public boolean canWalkOnWater() { return false; }
            @Override public boolean canWalkOnLava() { return false; }
            @Override public boolean canMoveDiagonally() { return false; }
            @Override public boolean canBreakDoor(EntityId id) { return breaksDoors; }
        };
        return navigable.getCost(map.getTile(3, 4), map.getTile(4, 4), mapController, positions);
    }
}
