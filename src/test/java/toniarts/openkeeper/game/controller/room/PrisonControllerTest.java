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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.game.task.worker.CarryEnemyCreatureToPrison;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
    void onlyBarSwitchesPlayPositionalLockAndUnlockFromTheRoomBank() {
        EntityData entityData = new DefaultEntityData();
        try {
            List<GameEvent> sent = new ArrayList<>();
            PlayerService players = (PlayerService) Proxy.newProxyInstance(PlayerService.class.getClassLoader(),
                    new Class<?>[]{PlayerService.class}, (proxy, method, args) -> {
                        if (method.getName().equals("sendEvent")) {
                            assertNull(args[7], "The bar sound is positional, heard by everyone");
                            sent.add(new GameEvent((GameEventType) args[0], (GameEvent.ThingFlag) args[1], (int) args[2],
                                    (GameEvent.ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]));
                        }
                        return null;
                    });
            PrisonController prison = buildPrison(entityData, 3, new ServerGameEventService(entityData, players));
            EntityId bar = entityData.createEntity();
            entityData.setComponents(bar, new ObjectComponent((short) 116, null), new Position(0, new Vector3f(2, 0, 3)));
            EntityId door = entityData.createEntity();
            entityData.setComponents(door, new ObjectComponent((short) 109, null), new Position(0, new Vector3f(2, 0, 3)));
            assertFalse(prison.switchFurniture(door));
            prison.setOpen(false);
            prison.setOpen(false);
            prison.construct();
            prison.setOpen(true);
            assertTrue(sent.isEmpty(), "Initialization, rebuilding and setting intake directly are silent");

            assertTrue(prison.switchFurniture(bar));
            assertTrue(prison.switchFurniture(bar));
            assertEquals(2, sent.size(), "Exactly one cue per successful switch");
            IKwdFile level = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(),
                    new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "getRoomById" -> { assertEquals(11, args[0]); yield SoundFixtures.room("PRISON_ROOM"); }
                        case "getObject" -> SoundFixtures.object("");
                        default -> null;
                    });
            assertEquals(GameEventType.PRISON_INTAKE_CLOSED, sent.get(0).type);
            assertEquals(GameEventType.PRISON_INTAKE_OPENED, sent.get(1).type);
            assertEquals(bar, sent.get(0).entity);
            assertEquals(List.of(new GameEventSounds.Sound("PRISON_ROOM", 0xE9, new Point(2, 3))),
                    GameEventSounds.getSounds(sent.get(0), level));
            assertEquals(List.of(new GameEventSounds.Sound("PRISON_ROOM", 0xEA, new Point(2, 3))),
                    GameEventSounds.getSounds(sent.get(1), level));
        } finally {
            entityData.close();
        }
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

    private static EntityId getDoorBar(EntityData entityData, PrisonController prison) {
        return prison.getFloorFurniture().stream()
                .filter(object -> entityData.getComponent(object, ObjectComponent.class).objectId == 116)
                .findFirst().orElseThrow();
    }

    private static PrisonController buildPrison(int size) {
        return buildPrison(new DefaultEntityData(), size);
    }

    private static PrisonController buildPrison(EntityData entityData, int size) {
        return buildPrison(entityData, size, null);
    }

    private static PrisonController buildPrison(EntityData entityData, int size, GameEventService events) {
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

        PrisonController room = new PrisonController(entityData.createEntity(), entityData, null, roomInstance, objectsController, null, events);
        room.construct();
        return room;
    }
}
