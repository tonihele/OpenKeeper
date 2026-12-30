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

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.Fearless;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.JailBreaker;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.PrisonEscape;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.PrisonController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.logic.PrisonOvercrowdingSystem;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.ITaskManager;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The jail break as DK II does it: a hero with the flag that stands in an
 * enemy Prison with friends inside goes for it when it picks what to do next
 * (DKII.EXE 0x4E8660), walks to the door of the Prison and sets its friends off from there (DKII.EXE 0x473C60, 0x4E2E70), and each
 * of them walks to the tile of the cage below the door, onto the door, and is
 * free once on it (0x4739E0). A Skeleton that rose in the Prison goes the same
 * way (0x473DF0)
 */
class JailBreakTest {

    private static final short GOOD = 1;
    private static final short KEEPER = 4;
    private static final short OTHER_KEEPER = 5;
    private static final short ALLY = 6;
    private static final Point DOOR = new Point(2, 1);
    private static final Point BELOW_DOOR = new Point(2, 2);

    // What an idle creature reads on its way to finding nothing else to do
    private static final Map<MiscType, MiscVariable> SETTINGS = Map.of(
            MiscType.WORKER_FULL_GOLD_MARGIN, VariableFixtures.miscVariable(MiscType.WORKER_FULL_GOLD_MARGIN, 0),
            MiscType.GAMBLING_MODIFY_CREATURE_MONEY_MONEY_PER_SECOND,
            VariableFixtures.miscVariable(MiscType.GAMBLING_MODIFY_CREATURE_MONEY_MONEY_PER_SECOND, 0));

    private final EntityData entityData = new DefaultEntityData();
    private final Map<EntityId, CreatureController> controllers = new HashMap<>();
    private final List<List<Object>> events = new ArrayList<>();
    private final PrisonController prison = createPrison();

    @Test
    void theDoorIsAboveTheFirstTileOfTheCage() {
        assertEquals(DOOR, prison.getDoor());
    }

    @Test
    void heroInEnemyPrisonStartsTheJailBreak() {
        CreatureController hero = createJailBreaker(GOOD, new Point(5, 5));
        imprison(OTHER_KEEPER, new Point(3, 3));
        EntityId friend = imprison(GOOD, new Point(4, 4));

        assertTrue(startsJailBreak(hero));

        // The prisoners are let out by the hero, from the door
        assertNotNull(entityData.getComponent(friend, CreatureImprisoned.class));
        assertNull(entityData.getComponent(friend, PrisonEscape.class));
    }

    @Test
    void prisonerOfAnAllyStartsTheJailBreak() {
        CreatureController hero = createJailBreaker(GOOD, new Point(5, 5));
        imprison(ALLY, new Point(3, 3));

        assertTrue(startsJailBreak(hero));
    }

    @Test
    void enemyPrisonersAreLeftInside() {
        CreatureController hero = createJailBreaker(GOOD, new Point(5, 5));
        imprison(OTHER_KEEPER, new Point(3, 3));

        assertFalse(startsJailBreak(hero));
    }

    @Test
    void heroWithoutTheFlagDoesNothing() {
        CreatureController hero = createJailBreaker(GOOD, new Point(5, 5));
        entityData.removeComponent(hero.getEntityId(), JailBreaker.class);
        imprison(GOOD, new Point(3, 3));

        assertFalse(startsJailBreak(hero));
    }

    @Test
    void workersDoNothing() {
        CreatureController hero = createJailBreaker(GOOD, new Point(5, 5));
        CreatureComponent worker = new CreatureComponent();
        worker.worker = true;
        entityData.setComponent(hero.getEntityId(), worker);
        imprison(GOOD, new Point(3, 3));

        assertFalse(startsJailBreak(hero));
    }

    @Test
    void heroOutsideThePrisonDoesNothing() {
        CreatureController hero = createJailBreaker(GOOD, new Point(9, 9));
        imprison(GOOD, new Point(3, 3));

        assertFalse(startsJailBreak(hero));
    }

    @Test
    void heroInAPrisonThatIsNotAnEnemysDoesNothing() {
        CreatureController hero = createJailBreaker(KEEPER, new Point(5, 5));
        imprison(OTHER_KEEPER, new Point(3, 3));

        assertFalse(startsJailBreak(hero));
    }

    @Test
    void heroBusyWithSomethingElseIsNotAsked() {
        CreatureController hero = createJailBreaker(GOOD, new Point(5, 5));
        imprison(GOOD, new Point(3, 3));

        // Only when it picks what to do next, not on every tick
        hero.processTick(0.25f);

        assertEquals(CreatureState.SLAPPED, hero.getStateMachine().getCurrentState());
        assertNull(entityData.getComponent(hero.getEntityId(), CreatureAi.class).getTargetState());
    }

    @Test
    void imprisonedHeroDoesNothing() {
        imprison(GOOD, new Point(3, 3));
        EntityId hero = imprison(GOOD, new Point(4, 4));
        entityData.setComponent(hero, new JailBreaker());

        controllers.get(hero).processTick(0.25f);

        assertEquals(CreatureState.IMPRISONED, controllers.get(hero).getStateMachine().getCurrentState());
    }

    @Test
    void prisonerThatIsNoLongerImprisonedIsSkipped() {
        CreatureController hero = createJailBreaker(GOOD, new Point(5, 5));
        entityData.removeComponent(imprison(GOOD, new Point(3, 3)), CreatureImprisoned.class);

        assertFalse(startsJailBreak(hero));
    }

    @Test
    void friendAlreadyOnItsWayOutIsSkipped() {
        CreatureController hero = createJailBreaker(GOOD, new Point(5, 5));
        entityData.setComponent(imprison(GOOD, new Point(3, 3)), new PrisonEscape());

        assertFalse(startsJailBreak(hero));
    }

    @Test
    void heroWalksToTheDoorOfThePrison() {
        CreatureController hero = createCreature(GOOD, GOOD, new Point(5, 5), CreatureState.JAIL_BREAK);
        EntityId friend = imprison(GOOD, new Point(3, 3));

        hero.freePrisoners();

        assertEquals(DOOR, entityData.getComponent(hero.getEntityId(), Navigation.class).target);
        assertEquals(CreatureState.JAIL_BREAK, hero.getStateMachine().getCurrentState());
        assertNull(entityData.getComponent(friend, PrisonEscape.class));
    }

    @Test
    void heroAtTheDoorSetsItsFriendsOff() {
        CreatureController hero = createCreature(GOOD, GOOD, DOOR, CreatureState.JAIL_BREAK);
        EntityId first = imprison(GOOD, new Point(3, 3));
        EntityId enemy = imprison(OTHER_KEEPER, new Point(4, 3));
        EntityId second = imprison(GOOD, new Point(4, 4));
        EntityId gone = imprison(GOOD, new Point(2, 4));
        entityData.removeComponent(gone, CreatureImprisoned.class);

        hero.freePrisoners();

        assertNotNull(entityData.getComponent(first, PrisonEscape.class));
        assertNotNull(entityData.getComponent(second, PrisonEscape.class));
        assertNull(entityData.getComponent(enemy, PrisonEscape.class));
        assertNull(entityData.getComponent(gone, PrisonEscape.class));
        assertNotNull(entityData.getComponent(first, CreatureImprisoned.class)); // not free before the door
        assertFalse(hero.getStateMachine().isInState(CreatureState.JAIL_BREAK));
    }

    @Test
    void possessedCreatureLetsEveryPrisonerOutOfThePrisonItStandsIn() {
        CreatureController possessed = createCreature(OTHER_KEEPER, OTHER_KEEPER, new Point(5, 5), CreatureState.SLAPPED);
        EntityId hero = imprison(GOOD, new Point(3, 3));
        EntityId enemy = imprison(OTHER_KEEPER, new Point(4, 3));
        EntityId own = imprison(KEEPER, new Point(4, 4));
        EntityId gone = imprison(GOOD, new Point(2, 4));
        entityData.removeComponent(gone, CreatureImprisoned.class);

        possessed.breakPrisonOpen();

        assertNotNull(entityData.getComponent(hero, PrisonEscape.class));
        assertNotNull(entityData.getComponent(enemy, PrisonEscape.class));
        assertNotNull(entityData.getComponent(own, PrisonEscape.class));
        assertNull(entityData.getComponent(gone, PrisonEscape.class));
        assertNotNull(entityData.getComponent(hero, CreatureImprisoned.class)); // not free before the door
        assertEquals(List.of(List.of(GameEventType.PRISON_GATE_OPENED, ThingFlag.ROOM, 11, DOOR),
                List.of(GameEventType.PRISONERS_ESCAPING, KEEPER)), events);

        // Once more changes nothing
        possessed.breakPrisonOpen();
        assertEquals(2, events.size());
    }

    @Test
    void theDoorAPossessedCreatureOpensSoundsOnceAndStaysOpen() {
        List<GameEventSounds.Sound> sounds = new ArrayList<>();
        PrisonOvercrowdingSystem system = gateSystem(sounds, 0);
        EntityId prisoner = imprison(GOOD, BELOW_DOOR);
        system.processTick(0.1f);

        createCreature(KEEPER, KEEPER, new Point(5, 5), CreatureState.SLAPPED).breakPrisonOpen();
        system.processTick(0.1f);
        entityData.setComponent(prisoner, new Position(0, new Vector3f(DOOR.x, 0, DOOR.y)));
        assertTrue(controllers.get(prisoner).escapePrison());
        system.processTick(0.1f);

        // The creature's own event is the only one
        assertEquals(1, events.stream().filter(event -> event.contains(GameEventType.PRISON_GATE_OPENED)).count());
        assertTrue(sounds.isEmpty());
        assertTrue(prison.isDoorOpen());
        system.stop();
    }

    @Test
    void possessedCreatureInItsOwnEmptyPrisonOnlyOpensTheDoor() {
        CreatureController possessed = createCreature(KEEPER, KEEPER, new Point(1, 1), CreatureState.SLAPPED);

        possessed.breakPrisonOpen();

        assertEquals(List.of(List.of(GameEventType.PRISON_GATE_OPENED, ThingFlag.ROOM, 11, DOOR)), events);
    }

    @Test
    void possessedCreatureOutsideAPrisonDoesNothing() {
        CreatureController possessed = createCreature(KEEPER, KEEPER, new Point(9, 9), CreatureState.SLAPPED);
        EntityId hero = imprison(GOOD, new Point(3, 3));

        possessed.breakPrisonOpen();

        assertNull(entityData.getComponent(hero, PrisonEscape.class));
        assertTrue(events.isEmpty());
    }

    @Test
    void theGateSoundsOnceEachWayForTheWholeJailBreak() {
        List<GameEventSounds.Sound> sounds = new ArrayList<>();
        PrisonOvercrowdingSystem system = gateSystem(sounds, 0);
        EntityId first = imprison(GOOD, BELOW_DOOR);
        EntityId second = imprison(GOOD, new Point(3, 3));
        imprison(OTHER_KEEPER, new Point(4, 3));
        system.processTick(0.1f);
        assertTrue(sounds.isEmpty());

        createCreature(GOOD, GOOD, DOOR, CreatureState.JAIL_BREAK).freePrisoners();
        system.processTick(0.1f);
        GameEventSounds.Sound opening = new GameEventSounds.Sound("PRISON_BANK", 231, DOOR);
        assertEquals(List.of(opening), sounds);
        for (EntityId prisoner : List.of(first, second)) {
            assertEquals(List.of(opening), sounds);
            entityData.setComponent(prisoner, new Position(0, new Vector3f(DOOR.x, 0, DOOR.y)));
            assertTrue(controllers.get(prisoner).escapePrison());
            system.processTick(0.1f);
        }
        system.processTick(0.1f);
        assertEquals(List.of(opening, new GameEventSounds.Sound("PRISON_BANK", 232, DOOR)), sounds);
        system.stop();
    }

    @Test
    void overcrowdingOpensTheGateAndInterruptedEscapesCloseIt() {
        List<GameEventSounds.Sound> sounds = new ArrayList<>();
        PrisonOvercrowdingSystem system = gateSystem(sounds, 100);
        List<EntityId> prisoners = new ArrayList<>();
        int capacity = prison.getObjectControl(ObjectType.PRISONER).getMaxCapacity();
        for (int i = 0; i <= capacity; i++) {
            prisoners.add(imprison(GOOD, BELOW_DOOR));
        }
        system.processTick(0.1f);
        system.processTick(0.1f);
        GameEventSounds.Sound opening = new GameEventSounds.Sound("PRISON_BANK", 231, DOOR);
        assertEquals(List.of(opening), sounds);

        for (EntityId prisoner : prisoners) {
            entityData.removeComponent(prisoner, PrisonEscape.class);
        }
        system.processTick(0.1f);
        assertEquals(List.of(opening, new GameEventSounds.Sound("PRISON_BANK", 232, DOOR)), sounds);
        system.stop();
    }

    private PrisonOvercrowdingSystem gateSystem(List<GameEventSounds.Sound> sounds, int percentage) {
        IKwdFile level = stub(IKwdFile.class, (name, args) -> "getRoomById".equals(name) && (int) args[0] == 11
                ? SoundFixtures.room("PRISON_BANK") : null);
        PlayerService players = stub(PlayerService.class, (name, args) -> {
            if ("sendEvent".equals(name)) {
                GameEvent event = new GameEvent((GameEventType) args[0], (GameEvent.ThingFlag) args[1], (int) args[2],
                        null, 0, null, (Point) args[6]);
                sounds.addAll(GameEventSounds.getSounds(event, level));
            }
            return null;
        });
        MiscType chance = MiscType.OVERCROWDING_JAIL_BREAK_PERCENTAGE_PER_EXTRA_CREATURE;
        return new PrisonOvercrowdingSystem(entityData,
                stub(IMapController.class, (name, args) -> "getRoomController".equals(name)
                        && prison.getEntityId().equals(args[0]) ? prison : null),
                Map.of(chance, VariableFixtures.miscVariable(chance, percentage)), new ServerGameEventService(entityData, players));
    }

    @Test
    void heroOutsideAPrisonGivesUp() {
        CreatureController hero = createCreature(GOOD, GOOD, new Point(9, 9), CreatureState.JAIL_BREAK);

        hero.freePrisoners();

        assertNull(entityData.getComponent(hero.getEntityId(), Navigation.class));
        assertFalse(hero.getStateMachine().isInState(CreatureState.JAIL_BREAK));
    }

    @Test
    void prisonerWalksToTheTileBelowTheDoorThenOntoTheDoor() {
        EntityId prisoner = imprison(GOOD, new Point(4, 4));
        CreatureController controller = controllers.get(prisoner);

        // Not before it is let out. An idle prisoner may step about in its cage, it just does not head for the door
        CreatureState.IMPRISONED.update(controller);
        Navigation wander = entityData.getComponent(prisoner, Navigation.class);
        assertTrue(wander == null || !BELOW_DOOR.equals(wander.target));
        entityData.removeComponent(prisoner, Navigation.class);
        assertFalse(controller.isEscapingPrison());

        // The door of the cage lets it through now
        entityData.setComponent(prisoner, new PrisonEscape());
        assertTrue(controller.isEscapingPrison());
        CreatureState.IMPRISONED.update(controller);
        assertEquals(BELOW_DOOR, entityData.getComponent(prisoner, Navigation.class).target);

        // There
        entityData.removeComponent(prisoner, Navigation.class);
        entityData.setComponent(prisoner, new Position(0, new Vector3f(BELOW_DOOR.x, 0, BELOW_DOOR.y)));
        CreatureState.IMPRISONED.update(controller);
        assertEquals(DOOR, entityData.getComponent(prisoner, Navigation.class).target);
        assertNotNull(entityData.getComponent(prisoner, CreatureImprisoned.class));
        assertEquals(CreatureState.IMPRISONED, controller.getStateMachine().getCurrentState());
    }

    /**
     * A 3 x 3 Prison built against the 5 x 5 one makes one room with two
     * cages, the prisoner in the second one goes out through the door of that
     */
    @Test
    void prisonerOfTheSecondCageGoesOutThroughTheDoorOfItsOwn() {
        addSecondCage();
        EntityId prisoner = imprison(GOOD, new Point(7, 6));
        CreatureController controller = controllers.get(prisoner);
        entityData.setComponent(prisoner, new PrisonEscape());

        CreatureState.IMPRISONED.update(controller);
        assertEquals(new Point(7, 5), entityData.getComponent(prisoner, Navigation.class).target);

        entityData.removeComponent(prisoner, Navigation.class);
        entityData.setComponent(prisoner, new Position(0, new Vector3f(7, 0, 5)));
        CreatureState.IMPRISONED.update(controller);
        assertNull(entityData.getComponent(prisoner, CreatureImprisoned.class));
        assertEquals(DOOR, prison.getDoor());
    }

    @Test
    void prisonerIsFreeOnceOnTheDoor() {
        EntityId prisoner = imprison(GOOD, BELOW_DOOR);
        CreatureController controller = controllers.get(prisoner);
        entityData.setComponent(prisoner, new PrisonEscape());
        entityData.setComponent(prisoner, new Position(0, new Vector3f(DOOR.x, 0, DOOR.y)));

        CreatureState.IMPRISONED.update(controller);

        assertNull(entityData.getComponent(prisoner, CreatureImprisoned.class));
        assertNull(entityData.getComponent(prisoner, PrisonEscape.class));
        assertNull(entityData.getComponent(prisoner, Stored.class));
        assertEquals(GOOD, entityData.getComponent(prisoner, Owner.class).controlId);
        assertFalse(prison.getObjectControl(ObjectType.PRISONER).getItems(BELOW_DOOR).contains(prisoner));
        assertFalse(controller.getStateMachine().isInState(CreatureState.IMPRISONED));
    }

    @Test
    void skeletonThatRoseOpensTheDoorAndClosesItBehindIt() {
        CreatureController skeleton = createCreature(KEEPER, KEEPER, new Point(4, 4), CreatureState.LEAVING_PRISON);
        EntityId entity = skeleton.getEntityId();

        CreatureState.LEAVING_PRISON.update(skeleton);
        assertEquals(BELOW_DOOR, entityData.getComponent(entity, Navigation.class).target);
        assertTrue(events.isEmpty());

        // It opens the door once it stands at it
        entityData.setComponent(entity, new Position(0, new Vector3f(BELOW_DOOR.x, 0, BELOW_DOOR.y)));
        CreatureState.LEAVING_PRISON.update(skeleton);
        assertTrue(events.isEmpty());
        entityData.removeComponent(entity, Navigation.class);
        CreatureState.LEAVING_PRISON.update(skeleton);
        assertEquals(DOOR, entityData.getComponent(entity, Navigation.class).target);
        assertEquals(List.of(List.of(GameEventType.PRISON_GATE_OPENED, ThingFlag.ROOM, 11, DOOR)), events);
        assertEquals(CreatureState.LEAVING_PRISON, skeleton.getStateMachine().getCurrentState());

        entityData.removeComponent(entity, Navigation.class);
        entityData.setComponent(entity, new Position(0, new Vector3f(DOOR.x, 0, DOOR.y)));
        CreatureState.LEAVING_PRISON.update(skeleton);
        assertEquals(List.of(GameEventType.PRISON_GATE_CLOSED, ThingFlag.ROOM, 11, DOOR), events.getLast());
        assertFalse(skeleton.getStateMachine().isInState(CreatureState.LEAVING_PRISON));
    }

    @Test
    void skeletonOfTheSecondCageGoesOutThroughTheDoorOfItsOwn() {
        addSecondCage();
        CreatureController skeleton = createCreature(KEEPER, KEEPER, new Point(7, 6), CreatureState.LEAVING_PRISON);
        EntityId entity = skeleton.getEntityId();

        CreatureState.LEAVING_PRISON.update(skeleton);
        assertEquals(new Point(7, 5), entityData.getComponent(entity, Navigation.class).target);

        entityData.removeComponent(entity, Navigation.class);
        entityData.setComponent(entity, new Position(0, new Vector3f(7, 0, 5)));
        CreatureState.LEAVING_PRISON.update(skeleton);
        assertFalse(skeleton.getStateMachine().isInState(CreatureState.LEAVING_PRISON));

        // The door that shows is the one of the first cage, it stays shut
        assertTrue(events.isEmpty());
    }

    @Test
    void skeletonWithoutAPrisonAroundItIsIdle() {
        CreatureController skeleton = createCreature(KEEPER, KEEPER, new Point(9, 9), CreatureState.LEAVING_PRISON);

        CreatureState.LEAVING_PRISON.update(skeleton);

        assertFalse(skeleton.getStateMachine().isInState(CreatureState.LEAVING_PRISON));
        assertTrue(events.isEmpty());
    }

    private void addSecondCage() {
        for (int y = 5; y <= 7; y++) {
            for (int x = 6; x <= 8; x++) {
                prison.getRoomInstance().addCoordinate(new Point(x, y));
            }
        }
        prison.construct();
    }

    private CreatureController createJailBreaker(short owner, Point tile) {

        // In a state that does nothing by itself
        CreatureController hero = createCreature(owner, owner, tile, CreatureState.SLAPPED);
        entityData.setComponent(hero.getEntityId(), new JailBreaker());
        return hero;
    }

    private boolean startsJailBreak(CreatureController hero) {

        // Done with what it was doing, the hero picks what to do next
        hero.getStateMachine().changeState(CreatureState.IDLE);
        return hero.getStateMachine().isInState(CreatureState.JAIL_BREAK);
    }

    private EntityId imprison(short owner, Point tile) {
        CreatureController prisoner = createCreature(owner, KEEPER, tile, CreatureState.IMPRISONED);
        entityData.setComponent(prisoner.getEntityId(), new CreatureImprisoned(0, 0));
        prison.getObjectControl(ObjectType.PRISONER).addItem(prisoner.getEntityId(), tile);
        return prisoner.getEntityId();
    }

    private CreatureController createCreature(short owner, short control, Point tile, CreatureState state) {
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, new Owner(owner, control), new Position(0, new Vector3f(tile.x, 0, tile.y)),
                new CreatureAi(0, state, (short) 1), new CreatureComponent(), new Fearless(), new Gold(0, 0));
        Creature creature = ShotFixtures.creature((short) 1, EnumSet.noneOf(Creature.CreatureFlag.class),
                EnumSet.noneOf(Creature.CreatureFlag3.class));
        CreatureController controller = new CreatureController(entity, entityData, creature,
                stub(INavigationService.class, (name, args) -> "findPath".equals(name) ? new DefaultGraphPath<>() : null),
                stub(ITaskManager.class, (name, args) -> null), () -> 0, SETTINGS,
                stub(ICreaturesController.class, (name, args) -> "createController".equals(name) ? controllers.get((EntityId) args[0]) : null),
                stub(IEntityPositionLookup.class, (name, args) -> "getSensedEntities".equals(name) ? Set.of() : null),
                stub(IMapController.class, (name, args) -> "getRoomControllerByCoordinates".equals(name)
                        && prison.getRoomInstance().hasCoordinate((Point) args[0]) ? prison : null),
                levelInfo(), null, null, stub(GameEventService.class, (name, args) -> {
                    events.add(List.of(args));
                    return null;
                }));
        controller.getStateMachine().setInitialState(state);
        controllers.put(entity, controller);
        return controller;
    }

    private PrisonController createPrison() {
        IObjectsController objectsController = stub(IObjectsController.class,
                (name, args) -> {
                    if (!"loadObject".equals(name)) {
                        return null;
                    }
                    EntityId object = entityData.createEntity();
                    entityData.setComponent(object, new ObjectViewState((short) args[0], GameObject.State.NONE,
                            ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true));
                    return object;
                });

        // A 5 x 5 Prison at 1, 1 with the cage of 3 x 3 in its middle
        RoomInstance roomInstance = new RoomInstance(RoomFixtures.room((short) 11,
                List.of((short) 49, (short) 50, (short) 51, (short) 0, (short) 0, (short) 0)));
        roomInstance.setOwnerId(KEEPER);
        for (int y = 1; y <= 5; y++) {
            for (int x = 1; x <= 5; x++) {
                roomInstance.addCoordinate(new Point(x, y));
            }
        }
        PrisonController room = new PrisonController(entityData.createEntity(), entityData, null, roomInstance,
                objectsController, () -> 0);
        room.construct();
        return room;
    }

    private static ILevelInfo levelInfo() {
        Keeper good = new Keeper(false, GOOD);
        Keeper keeper = new Keeper(false, KEEPER);
        Keeper other = new Keeper(false, OTHER_KEEPER);
        Keeper ally = new Keeper(false, ALLY);
        keeper.createAlliance(OTHER_KEEPER);
        good.createAlliance(ALLY);
        return stub(ILevelInfo.class, (name, args) -> {
            if (!"getPlayer".equals(name)) {
                return null;
            }
            short id = (short) args[0];
            return id == GOOD ? good : id == KEEPER ? keeper : id == ALLY ? ally : other;
        });
    }

    @FunctionalInterface
    private interface Answer {

        Object answer(String name, Object[] args);
    }

    private static <T> T stub(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Object result = answer.answer(method.getName(), args);
            if (result == null && method.getReturnType() == boolean.class) {
                return false;
            }
            return result;
        });
    }

}
