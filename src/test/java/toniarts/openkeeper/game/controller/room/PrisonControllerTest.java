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
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.task.worker.CarryEnemyCreatureToPrison;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.tools.convert.map.RoomFixtures.roomWithObjects;

class PrisonControllerTest {

    @Test
    void prisonWithOneInsideTileTakesTwoPrisoners() {
        assertEquals(2, buildPrison(3).getMaxCapacity(ObjectType.PRISONER));
    }

    @Test
    void prisonWithNineInsideTilesTakesTenPrisoners() {
        assertEquals(10, buildPrison(5).getMaxCapacity(ObjectType.PRISONER));
    }

    @Test
    void prisonWithoutInsideTilesTakesNoPrisoners() {
        assertEquals(0, buildPrison(2).getMaxCapacity(ObjectType.PRISONER));
    }

    /**
     * A 3x3 Prison built against a 4x4 one makes one room with two cages in it
     */
    @Test
    void everyCageHasItsOwnDoor() {
        PrisonController prison = buildPrison(4);
        for (int x = 5; x <= 7; x++) {
            for (int y = 4; y <= 6; y++) {
                prison.getRoomInstance().addCoordinate(new Point(x, y));
            }
        }
        prison.construct();

        assertEquals(new Point(2, 1), prison.getDoor());
        assertEquals(Set.of(new Point(2, 1)), waysOut(prison, new Point(2, 2), new Point(3, 2), new Point(2, 3), new Point(3, 3)));
        assertEquals(Set.of(new Point(6, 4)), waysOut(prison, new Point(6, 5)));
    }

    @Test
    void newPrisonIsOpen() {
        PrisonController prison = buildPrison(3);

        assertTrue(prison.isPrisonOpen());
        assertFalse(prison.isFullCapacity());
    }

    @Test
    void closedPrisonTakesNoCaptives() {
        PrisonController prison = buildPrison(3);

        prison.setOpen(false);

        assertTrue(prison.isFullCapacity());
        assertTrue(prison.getObjectControl(ObjectType.PRISONER).isFullCapacity());
    }

    @Test
    void doorBarOpensAndClosesThePrison() {
        EntityData entityData = new DefaultEntityData();
        PrisonController prison = buildPrison(entityData, 3);
        EntityId doorBar = entityData.createEntity();
        entityData.setComponent(doorBar, new ObjectComponent((short) 116, null));

        assertTrue(prison.switchFurniture(doorBar));
        assertFalse(prison.isPrisonOpen());
        assertTrue(prison.switchFurniture(doorBar));
        assertTrue(prison.isPrisonOpen());
    }

    @Test
    void doorBarGoesDownAndUpWithThePrison() {
        EntityData entityData = new DefaultEntityData();
        PrisonController prison = buildPrison(entityData, 3);
        EntityId doorBar = getDoorBar(entityData, prison);

        assertEquals(GameObject.State.NONE, entityData.getComponent(doorBar, ObjectViewState.class).state);
        prison.switchFurniture(doorBar);
        assertEquals(GameObject.State.CLOSE_PRISON_DOOR_BAR, entityData.getComponent(doorBar, ObjectViewState.class).state);
        prison.switchFurniture(doorBar);
        assertEquals(GameObject.State.OPEN_PRISON_DOOR_BAR, entityData.getComponent(doorBar, ObjectViewState.class).state);
    }

    @Test
    void doorBarStaysDownWhenAClosedPrisonGrows() {
        EntityData entityData = new DefaultEntityData();
        PrisonController prison = buildPrison(entityData, 3);
        prison.setOpen(false);

        prison.construct();

        assertEquals(GameObject.State.CLOSE_PRISON_DOOR_BAR,
                entityData.getComponent(getDoorBar(entityData, prison), ObjectViewState.class).state);
    }

    @Test
    void doorOpensAndCloses() {
        EntityData entityData = new DefaultEntityData();
        PrisonController prison = buildPrison(entityData, 3);
        EntityId door = getFurniture(entityData, prison, 109);

        assertFalse(prison.setDoorOpen(false));
        assertTrue(prison.setDoorOpen(true));
        assertFalse(prison.setDoorOpen(true));
        ObjectViewState opened = entityData.getComponent(door, ObjectViewState.class);
        assertEquals(GameObject.State.PRISON_DOOR_OPEN, opened.state);
        assertEquals(ObjectViewState.GameObjectAnimState.MESH_RESOURCE, opened.animState);

        assertTrue(prison.setDoorOpen(false));
        ObjectViewState closed = entityData.getComponent(door, ObjectViewState.class);
        assertEquals(GameObject.State.PRISON_DOOR_CLOSE, closed.state);
        assertEquals(ObjectViewState.GameObjectAnimState.ADDITIONAL_RESOURCE_1, closed.animState);
    }

    @Test
    void openingTheDoorOpensAClosedPrison() {
        EntityData entityData = new DefaultEntityData();
        PrisonController prison = buildPrison(entityData, 3);
        EntityId doorBar = getDoorBar(entityData, prison);
        prison.switchFurniture(doorBar);

        prison.setDoorOpen(true);

        assertTrue(prison.isPrisonOpen());
        assertEquals(GameObject.State.OPEN_PRISON_DOOR_BAR, entityData.getComponent(doorBar, ObjectViewState.class).state);

        // The bar closes the door too
        prison.switchFurniture(doorBar);
        assertFalse(prison.isPrisonOpen());
        assertEquals(GameObject.State.PRISON_DOOR_CLOSE,
                entityData.getComponent(getFurniture(entityData, prison, 109), ObjectViewState.class).state);
    }

    @Test
    void otherFurnitureIsNoSwitch() {
        EntityData entityData = new DefaultEntityData();
        PrisonController prison = buildPrison(entityData, 3);
        EntityId skull = entityData.createEntity();
        entityData.setComponent(skull, new ObjectComponent((short) 49, null));

        assertFalse(prison.switchFurniture(skull));
        assertTrue(prison.isPrisonOpen());
    }

    @Test
    void prisonStaysClosedWhenItGrows() {
        PrisonController prison = buildPrison(3);
        prison.setOpen(false);

        prison.construct();

        assertFalse(prison.isPrisonOpen());
    }

    @Test
    void prisonerCarriedInTakesASpace() {
        EntityData entityData = new DefaultEntityData();
        PrisonController prison = buildPrison(entityData, 3);
        EntityId prisonerId = entityData.createEntity();
        ICreatureController prisoner = (ICreatureController) Proxy.newProxyInstance(
                ICreatureController.class.getClassLoader(),
                new Class<?>[]{ICreatureController.class},
                (proxy, method, args) -> method.getName().equals("getEntityId") ? prisonerId : null);

        new CarryEnemyCreatureToPrison(null, null, new Point(2, 2), (short) 3, prison, null, prisoner).executeTask(null, 0);

        assertEquals(1, prison.getUsedCapacity(ObjectType.PRISONER));
    }

    /**
     * The tiles round the cage that lead into the given tiles and out again
     */
    private static Set<Point> waysOut(PrisonController prison, Point... tiles) {
        Set<Point> ways = new HashSet<>();
        for (Point tile : tiles) {
            for (Point edge : prison.getRoomInstance().getCoordinates()) {
                if (!prison.isCageTile(edge) && Math.abs(edge.x - tile.x) + Math.abs(edge.y - tile.y) == 1
                        && prison.isTileAccessible(tile, edge) && prison.isTileAccessible(edge, tile)) {
                    ways.add(edge);
                }
            }
        }
        return ways;
    }

    private static EntityId getDoorBar(EntityData entityData, PrisonController prison) {
        return getFurniture(entityData, prison, 116);
    }

    private static EntityId getFurniture(EntityData entityData, PrisonController prison, int objectId) {
        return prison.getFloorFurniture().stream()
                .filter(object -> entityData.getComponent(object, ObjectComponent.class).objectId == objectId)
                .findFirst().orElseThrow();
    }

    private static PrisonController buildPrison(int size) {
        return buildPrison(new DefaultEntityData(), size);
    }

    private static PrisonController buildPrison(EntityData entityData, int size) {
        IObjectsController objectsController = (IObjectsController) Proxy.newProxyInstance(
                IObjectsController.class.getClassLoader(),
                new Class<?>[]{IObjectsController.class},
                (proxy, method, args) -> {
                    if (!method.getName().equals("loadObject")) {
                        return null;
                    }
                    EntityId object = entityData.createEntity();
                    entityData.setComponent(object, new ObjectComponent((short) args[0], null));
                    entityData.setComponent(object, new ObjectViewState((short) args[0], GameObject.State.NONE,
                            ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true));
                    return object;
                });

        // Prison objects in DK II: Skull, Bone and Lavatory
        RoomInstance roomInstance = new RoomInstance(roomWithObjects((short) 11, (short) 49, (short) 50, (short) 51, (short) 0, (short) 0, (short) 0));
        for (int x = 1; x <= size; x++) {
            for (int y = 1; y <= size; y++) {
                roomInstance.addCoordinate(new Point(x, y));
            }
        }

        PrisonController room = new PrisonController(entityData.createEntity(), entityData, null, roomInstance, objectsController, null);
        room.construct();
        return room;
    }
}
