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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.Fearless;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Objective;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Peaceful;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.PrisonEscape;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.PrisonController;
import toniarts.openkeeper.game.controller.room.storage.RoomTortureeControl;
import toniarts.openkeeper.game.logic.CreatureTorturingSystem;
import toniarts.openkeeper.game.logic.FreezeSystem;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A prisoner or a torture victim that is knocked down or frozen is out of the
 * room at once and free of its captor when it is idle again, it doesn't go back
 * to its cell or device (DKII.EXE 0x476D30, 0x47B920, 0x47B4A0, 0x4773D0)
 */
class CaptiveReleaseTest {

    private static final short CAPTOR = 3;
    private static final short OTHER_KEEPER = 4;
    private static final double FREEZE_TIME = 10;

    private final EntityData entityData = new DefaultEntityData();
    private final EntityId captive = entityData.createEntity();
    private final PrisonController prison = createPrison();
    private final EntityId chamberId = entityData.createEntity();
    private final EntityId device = entityData.createEntity();
    private final RoomTortureeControl torturees = createTorturees();
    private double gameTime = 0;

    @Test
    void knockedDownPrisonerIsFree() {
        imprison();
        ICreatureController controller = createController(CreatureState.IMPRISONED);

        controller.knockDown();

        assertEquals(CreatureState.FALLEN, controller.getStateMachine().getCurrentState());
        assertOutOfTheRoom();
        assertEquals(0, prison.getUsedCapacity(ObjectType.PRISONER));
        assertFreeOnceIdle(controller);
    }

    @Test
    void knockedDownTortureVictimIsFree() {
        torture();
        ICreatureController controller = createController(CreatureState.TORTURED);

        controller.knockDown();

        assertOutOfTheRoom();
        assertEquals(0, torturees.getCurrentCapacity());
        assertFreeOnceIdle(controller);
    }

    @Test
    void frozenPrisonerIsFreeOnceItThaws() {
        imprison();
        ICreatureController controller = createController(CreatureState.IMPRISONED);

        freezeAndThaw(controller);

        assertEquals(0, prison.getUsedCapacity(ObjectType.PRISONER));
    }

    @Test
    void frozenTortureVictimIsFreeOnceItThaws() {
        torture();
        ICreatureController controller = createController(CreatureState.TORTURED);

        freezeAndThaw(controller);

        assertEquals(0, torturees.getCurrentCapacity());
    }

    @Test
    void frozenTortureVictimStaysFrozenUntilItThaws() {
        torture();
        entityData.setComponent(captive, new CreatureComponent());
        ICreatureController controller = createController(CreatureState.TORTURED);
        ICreaturesController creaturesController = proxy(ICreaturesController.class,
                (method, args) -> method.equals("createController") ? controller : null);
        RoomInstance roomInstance = new RoomInstance(RoomFixtures.room((short) 12, List.of()));
        IRoomController chamber = proxy(IRoomController.class, (method, args) -> switch (method) {
            case "hasObjectControl" -> args[0] == ObjectType.TORTUREE;
            case "getObjectControl" -> torturees;
            case "getRoomInstance" -> roomInstance;
            default -> null;
        });
        CreatureTorturingSystem torturingSystem = new CreatureTorturingSystem(entityData, creaturesController,
                proxy(IMapController.class, (method, args) -> method.equals("getRoomControllerByCoordinates") ? chamber : null), null,
                Map.of(MiscType.TORTURE_CHANCE_OF_DYING_WHEN_CONVERTED,
                        CreatureSleepFixtures.variable(MiscType.TORTURE_CHANCE_OF_DYING_WHEN_CONVERTED, 0)), Map.of(), 4);
        torturingSystem.processTick(0.25f);

        entityData.setComponent(captive, new Frozen(gameTime, FREEZE_TIME));
        new FreezeSystem(entityData, creaturesController, () -> gameTime);
        torturingSystem.processTick(0.25f);

        assertEquals(CreatureState.STUNNED, controller.getStateMachine().getCurrentState());
        assertOutOfTheRoom();
    }

    @Test
    void victimOfACapturedChamberIsFreeOfTheNewOwnerToo() {
        torture();
        torturees.captured(OTHER_KEEPER);
        ICreatureController controller = createController(CreatureState.TORTURED);

        controller.knockDown();

        assertEquals(OTHER_KEEPER, entityData.getComponent(captive, Owner.class).controlId);
        controller.getStateMachine().changeState(CreatureState.IDLE);
        assertEquals(Player.GOOD_PLAYER_ID, entityData.getComponent(captive, Owner.class).controlId);
    }

    @Test
    void captiveThatIsStillHeldStaysWithItsCaptor() {
        imprison();
        ICreatureController controller = createController(CreatureState.IMPRISONED);

        controller.returnToOwner();

        assertEquals(CAPTOR, entityData.getComponent(captive, Owner.class).controlId);
        assertNotNull(entityData.getComponent(captive, Stored.class));
    }

    private void freezeAndThaw(ICreatureController controller) {
        entityData.setComponent(captive, new Frozen(gameTime, FREEZE_TIME));
        FreezeSystem freezeSystem = new FreezeSystem(entityData, proxy(ICreaturesController.class,
                (method, args) -> method.equals("createController") ? controller : null), () -> gameTime);

        assertEquals(CreatureState.STUNNED, controller.getStateMachine().getCurrentState());
        assertOutOfTheRoom();

        gameTime = FREEZE_TIME;
        freezeSystem.processTick(0.25f);

        assertFree(controller);
    }

    private void assertOutOfTheRoom() {
        assertNull(entityData.getComponent(captive, CreatureImprisoned.class));
        assertNull(entityData.getComponent(captive, PrisonEscape.class));
        assertNull(entityData.getComponent(captive, CreatureTortured.class));
        assertNull(entityData.getComponent(captive, Stored.class));

        // The captor can still pick it up
        assertEquals(CAPTOR, entityData.getComponent(captive, Owner.class).controlId);
    }

    private void assertFreeOnceIdle(ICreatureController controller) {
        controller.getStateMachine().changeState(CreatureState.IDLE);
        assertFree(controller);
    }

    private void assertFree(ICreatureController controller) {
        assertEquals(CreatureState.IDLE, controller.getStateMachine().getCurrentState());
        Owner owner = entityData.getComponent(captive, Owner.class);
        assertEquals(Player.GOOD_PLAYER_ID, owner.ownerId);
        assertEquals(Player.GOOD_PLAYER_ID, owner.controlId);
    }

    private void imprison() {
        entityData.setComponents(captive, new Owner(Player.GOOD_PLAYER_ID, CAPTOR), new CreatureImprisoned(0, 0), new PrisonEscape());
        prison.getObjectControl(ObjectType.PRISONER).addItem(captive, new Point(2, 2));
    }

    private void torture() {
        entityData.setComponents(captive, new Owner(Player.GOOD_PLAYER_ID, CAPTOR), new CreatureTortured(5, 0, 0, device));
        torturees.addItem(captive, new Point(2, 2));
    }

    private ICreatureController createController(CreatureState state) {
        EntityComponent[] components = {new Position(0, new Vector3f(2, 1, 2)), new Health(100, 100),
            new CreatureAi(0, state, (short) 9), new Fearless(), new Peaceful(), new Objective(Thing.HeroParty.Objective.WAIT, (short) 0, 0)};
        entityData.setComponents(captive, components);
        IRoomController chamber = proxy(IRoomController.class, (method, args) -> method.equals("getObjectControl") ? torturees : null);
        IMapController mapController = proxy(IMapController.class, (method, args) -> method.equals("getRoomController")
                ? args[0].equals(chamberId) ? chamber : prison : null);
        IKwdFile kwdFile = proxy(IKwdFile.class, (method, args) -> method.equals("getGameLevel") ? CreatureSleepFixtures.level(4) : null);

        return new CreatureController(captive, entityData, CreatureSleepFixtures.sleeper(10), null, null, () -> gameTime, Map.of(), null,
                proxy(IEntityPositionLookup.class, (method, args) -> method.equals("getSensedEntities") ? Set.of() : null), mapController,
                proxy(ILevelInfo.class, (method, args) -> method.equals("getLevelData") ? kwdFile : null), null, null, null);
    }

    /**
     * A 3 x 3 Prison at 1, 1 with the middle tile as its cage
     */
    private PrisonController createPrison() {
        IObjectsController objectsController = proxy(IObjectsController.class,
                (method, args) -> method.equals("loadObject") ? entityData.createEntity() : null);
        RoomInstance roomInstance = new RoomInstance(RoomFixtures.room((short) 11,
                List.of((short) 49, (short) 50, (short) 51, (short) 0, (short) 0, (short) 0)));
        for (int x = 1; x < 4; x++) {
            for (int y = 1; y < 4; y++) {
                roomInstance.addCoordinate(new Point(x, y));
            }
        }
        roomInstance.setOwnerId(CAPTOR);
        PrisonController room = new PrisonController(entityData.createEntity(), entityData, null, roomInstance,
                objectsController, () -> gameTime);
        room.construct();
        return room;
    }

    private RoomTortureeControl createTorturees() {
        entityData.setComponent(device, new Position(0, new Vector3f(2, 1, 2)));
        IRoomController chamber = proxy(IRoomController.class, (method, args) -> switch (method) {
            case "getEntityId" -> chamberId;
            case "getOwnerId" -> CAPTOR;
            case "getFloorFurniture" -> Set.of(device);
            case "getWallFurniture" -> Set.of();
            default -> null;
        });
        return new RoomTortureeControl(null, chamber, entityData, () -> gameTime) {

            @Override
            protected int getNumberOfAccessibleTiles() {
                return 1;
            }
        };
    }

    private static <T> T proxy(Class<T> type, Answer answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> answer.answer(method.getName(), args)));
    }

    @FunctionalInterface
    private interface Answer {

        Object answer(String method, Object[] args);
    }
}
