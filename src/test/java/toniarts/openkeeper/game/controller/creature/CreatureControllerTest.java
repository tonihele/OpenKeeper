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
import com.badlogic.gdx.math.Vector2;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CasinoBigWinner;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureFall;
import toniarts.openkeeper.game.component.CreatureHunger;
import toniarts.openkeeper.game.component.CreatureMeleeAttack;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.CreatureRecuperating;
import toniarts.openkeeper.game.component.CreatureSleep;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.Fearless;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.MeleeHit;
import toniarts.openkeeper.game.component.GuardCall;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Objective;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Senses;
import toniarts.openkeeper.game.component.Slapped;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.component.Threat;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.component.WithdrawnFrom;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.controller.entity.IEntityController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.logic.CasinoSystem;
import toniarts.openkeeper.game.logic.CreatureAiSystem;
import toniarts.openkeeper.game.logic.CreatureFallSystem;
import toniarts.openkeeper.game.logic.CreatureMoodSystem;
import toniarts.openkeeper.game.logic.CreatureSleepSystem;
import toniarts.openkeeper.game.logic.HealthSystem;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.ITaskManager;
import toniarts.openkeeper.game.task.Task;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.game.task.creature.GoToSleep;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureAttractionFixtures;
import toniarts.openkeeper.tools.convert.map.CombatCreatureFixtures;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Material;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreatureControllerTest {

    @Test
    void lowHealthWithoutDebtDoesNotAutonomouslyStartSleep() {
        try (Fixture f = new Fixture(9)) {
            f.controller.getStateMachine().changeState(CreatureState.IDLE);
            for (int i = 0; i < 12; i++) {
                f.tick();
            }
            assertEquals(250, f.health());
            assertEquals(0, f.sleep().sleepNeed);
            assertEquals(0, f.sleepAssignments);
            assertNull(f.data.getComponent(f.entity, CreatureRecuperating.class));
        }
    }

    @Test
    void eatingAChickenClearsOnlyTheNoFoodAnger() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.entity, new CreatureHunger(0, 2));
            f.controller.sate();
            CreatureMood mood = f.data.getComponent(f.entity, CreatureMood.class);
            assertEquals(0, mood.noFood);
            assertEquals(100, mood.general);
            assertEquals(600, mood.other);
            assertEquals(1, f.data.getComponent(f.entity, CreatureHunger.class).amountNeeded);
        }
    }

    @Test
    void fatigueInterruptsRoomWorkAndKeepsTheNewSleepTaskAssigned() {
        // The job groups DK II lets fatigue interrupt (mask 0x800A3C3B, 0x477C20)
        for (TaskType type : List.of(TaskType.RESEARCH, TaskType.MANUFACTURE, TaskType.GUARD, TaskType.PRAY, TaskType.TRAIN,
                TaskType.GAMBLE)) {
            try (Fixture f = new Fixture(9)) {
                f.startWork(type);
                f.data.setComponent(f.entity, new CreatureSleep(f.bed, -20, 0, 0));
                f.tick();
                assertEquals(36, f.sleep().sleepNeed);
                assertEquals(TaskType.GO_TO_SLEEP, f.controller.getAssignedTask().getTaskType());
                assertEquals(CreatureState.WORK, f.state());
                assertEquals(1, f.oldJobUnassignments);
                assertEquals(1, f.controller.getAssignedTask().getAssigneeCount());
                f.tick();
                assertEquals(CreatureState.SLEEPING, f.state());
            }
        }
    }

    @Test
    void slapInterruptsAWorkersWorkOncePerSlap() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.entity, workerComponent());
            f.startWork(TaskType.TRAIN);

            // The slap starts between two ticks, as it does from the keeper's own thread
            f.data.setComponent(f.entity, new Slapped(.1));
            f.tick();
            assertEquals(CreatureState.IDLE, f.state());
            assertTrue(f.data.getComponent(f.entity, Slapped.class).reacted);
            assertEquals(.1, f.data.getComponent(f.entity, Slapped.class).startTime);

            // The same slap doesn't interrupt the next work
            f.startWork(TaskType.TRAIN);
            f.tick();
            assertEquals(CreatureState.WORK, f.state());

            // A new slap does
            f.data.setComponent(f.entity, new Slapped(.3));
            f.tick();
            assertEquals(CreatureState.IDLE, f.state());
        }
    }

    @Test
    void guardWithoutLairLooksForOneNowAndThenButOtherWorkKeepsGoing() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.entity, new CreatureSleep(null, 0, 0, 0));
            f.startWork(TaskType.GUARD);
            for (int i = 0; i < 19; i++) {
                f.tick();
            }
            assertEquals(0, f.lairSearches);
            f.tick();
            assertEquals(1, f.lairSearches);
            for (int i = 0; i < 19; i++) {
                f.tick();
            }
            assertEquals(1, f.lairSearches);
            f.tick();
            assertEquals(2, f.lairSearches);
            assertEquals(CreatureState.WORK, f.state());
        }
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.entity, new CreatureSleep(null, 0, 0, 0));
            f.startWork(TaskType.TRAIN);
            for (int i = 0; i < 40; i++) {
                f.tick();
            }
            assertEquals(0, f.lairSearches);
        }
    }

    @Test
    void workerAlreadyInPlaceTurnsToItsTargetBeforeItStarts() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.entity, workerComponent());
            f.faceTarget = new Point(3, 5);
            f.startWork(TaskType.DIG_TILE);

            // Dropped where it can dig, it turns on the spot first (DK II 0x4654F0)
            Navigation turn = f.data.getComponent(f.entity, Navigation.class);
            assertEquals(new Point(3, 5), turn.faceTarget);
            assertTrue(turn.navigationPath.isEmpty());
            f.tick();
            assertEquals(0, f.executions);

            // The steering ends the turn once it faces the tile, then it digs
            f.data.removeComponent(f.entity, Navigation.class);
            f.tick();
            assertEquals(1, f.executions);
            assertNull(f.data.getComponent(f.entity, Navigation.class));
        }
    }

    @Test
    void workerPicksUpTheLooseGoldAtItsFeet() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.entity, workerComponent());
            f.startWork(TaskType.TRAIN);
            f.data.setComponent(f.entity, new Gold(1060, 1400));
            EntityId pile = f.goldPile(450);

            // A worker that counts as full (the level's margin short of what it carries) leaves it
            f.tick();
            assertEquals(450, f.data.getComponent(pile, Gold.class).gold);

            // Short of that, up to what it carries, the rest stays in the pile
            f.data.setComponent(f.entity, new Gold(1059, 1400));
            f.tick();
            assertEquals(1400, f.data.getComponent(f.entity, Gold.class).gold);
            assertEquals(109, f.data.getComponent(pile, Gold.class).gold);
        }
    }

    @Test
    void creatureLeavesTheLooseGoldInATreasuryAlone() {
        try (Fixture f = new Fixture(9)) {
            f.startWork(TaskType.TRAIN);
            EntityId pile = f.goldPile(60);
            IRoomController lair = f.roomHere;
            f.roomHere = proxy(IRoomController.class, (method, args) -> switch (method) {
                case "getEntityId" -> f.room;
                case "getOwnerId" -> (short) 3;
                case "isDestroyed", "isRemoved", "isDungeonHeart" -> false;
                case "hasObjectControl" -> args[0] == ObjectType.GOLD;
                default -> throw new UnsupportedOperationException(method);
            });
            f.tick();
            assertEquals(0, f.data.getComponent(f.entity, Gold.class).gold);

            // Anywhere else it takes it
            f.roomHere = lair;
            f.tick();
            assertEquals(60, f.data.getComponent(f.entity, Gold.class).gold);
            assertNull(f.data.getComponent(pile, Gold.class));
        }
    }

    @Test
    void slapDoesNotInterruptANonWorker() {
        try (Fixture f = new Fixture(9)) {
            f.startWork(TaskType.TRAIN);
            f.data.setComponent(f.entity, new Slapped(.1));
            f.tick();
            assertEquals(CreatureState.WORK, f.state());
            assertTrue(f.data.getComponent(f.entity, Slapped.class).reacted);
        }
    }

    @Test
    void creatureTakenToTheHandGivesUpItsTask() {
        try (Fixture f = new Fixture(9)) {
            f.startWork(TaskType.GUARD);
            CreatureAiSystem system = new CreatureAiSystem(f.data, proxy(ICreaturesController.class,
                    (method, args) -> f.controller), proxy(ITaskManager.class, (method, args) -> null));
            system.processTick(.25f);
            f.data.removeComponent(f.entity, CreatureAi.class);
            system.processTick(.25f);
            assertEquals(1, f.oldJobUnassignments);
            assertNull(f.data.getComponent(f.entity, TaskComponent.class));
            system.stop();
        }
    }

    @Test
    void fatigueDoesNotInterruptEatingTravelOrLairClaiming() {
        for (TaskType type : List.of(TaskType.GO_TO_EAT, TaskType.CLAIM_LAIR, TaskType.GO_TO_SLEEP)) {
            try (Fixture f = new Fixture(9)) {
                f.startWork(type);
                f.data.setComponent(f.entity, new CreatureSleep(f.bed, 0, 0, 36));
                f.controller.getStateMachine().update();
                assertEquals(type, f.controller.getAssignedTask().getTaskType());
                assertEquals(0, f.sleepAssignments);
            }
        }
    }

    @Test
    void fullHealthStillRequiresDebtCompletionAndNextFatigueCountsFromWake() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.entity, new CreatureSleep(f.bed, -20, 0, 36));
            f.sleepNow();
            for (int i = 0; i < 32; i++) {
                f.tick();
            }
            assertEquals(1000, f.health());
            assertEquals(CreatureState.SLEEPING, f.state());
            assertEquals(4, f.sleep().sleepNeed);
            for (int i = 0; i < 4; i++) {
                f.tick();
            }
            assertEquals(0, f.sleep().sleepNeed);
            assertEquals(CreatureState.IDLE, f.state());
            assertEquals(f.time, f.sleep().lastSleepTime);
            double wakeTime = f.time;
            for (int i = 0; i < 79; i++) {
                f.tick();
            }
            assertEquals(0, f.sleep().sleepNeed);
            assertEquals(wakeTime, f.sleep().lastSleepTime);
            f.tick();
            assertEquals(36, f.sleep().sleepNeed);
        }
    }

    @Test
    void manualLairDropWaitsForGetUpThenHealsWithoutDebt() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.entity, new CreatureAi(0, CreatureState.FALLEN, (short) 6, CreatureState.GO_TO_SLEEP));
            f.data.setComponent(f.entity, new Position(0, new Vector3f(3, WorldUtils.FLOOR_HEIGHT, 4)));
            f.data.setComponent(f.entity, new CreatureFall());
            f.fall.processTick(0);
            assertNull(f.data.getComponent(f.entity, CreatureFall.class));
            assertEquals(List.of(GameEventType.CREATURE_LAND), f.events);
            assertEquals(CreatureState.GO_TO_SLEEP, f.data.getComponent(f.entity, CreatureAi.class).getTargetState());
            f.tick();
            assertEquals(CreatureState.GETTING_UP, f.state());
            assertEquals(CreatureState.GO_TO_SLEEP, f.data.getComponent(f.entity, CreatureAi.class).getTargetState());
            // Rebuild from entity state while getting up, as after loading a save.
            f.controller = f.controllers.get();
            f.tick();
            assertEquals(CreatureState.WORK, f.state());
            assertEquals(TaskType.GO_TO_SLEEP, f.controller.getAssignedTask().getTaskType());
            assertNull(f.data.getComponent(f.entity, CreatureAi.class).getTargetState());
            f.tick();
            assertEquals(CreatureState.SLEEPING, f.state());
            assertEquals(0, f.sleep().sleepNeed);
            while (f.health() < 1000) {
                assertEquals(CreatureState.SLEEPING, f.state());
                f.tick();
                assertEquals(0, f.sleep().sleepNeed);
            }
            assertEquals(CreatureState.IDLE, f.state());
            assertNull(f.data.getComponent(f.entity, CreatureRecuperating.class));
            CreatureMood mood = f.data.getComponent(f.entity, CreatureMood.class);
            assertEquals(100, mood.general);
            assertEquals(200, mood.noFood);
            assertEquals(0, mood.noLair);
            assertEquals(400, mood.noWork);
            assertEquals(500, mood.noPay);
            assertEquals(0, mood.other);
        }
    }

    @Test
    void airborneTargetWaitsForLandingWithoutRunningAiOrAccumulatingFatigue() {
        try (Fixture f = new Fixture(9)) {
            f.time = 50;
            f.data.setComponents(f.entity,
                    new CreatureAi(0, CreatureState.FALLEN, (short) 6, CreatureState.GO_TO_SLEEP),
                    new Position(0, new Vector3f(3, WorldUtils.FLOOR_HEIGHT + 1, 4)),
                    new CreatureFall());
            f.fall.processTick(.25f);
            f.tick();
            assertNotNull(f.data.getComponent(f.entity, CreatureFall.class));
            assertTrue(f.events.isEmpty());
            assertNull(f.state());
            assertEquals(0, f.sleepAssignments);
            assertEquals(0, f.sleep().sleepNeed);
            assertNull(f.data.getComponent(f.entity, TaskComponent.class));
            assertEquals(250, f.health());
            assertEquals(CreatureState.GO_TO_SLEEP, f.data.getComponent(f.entity, CreatureAi.class).getTargetState());
            // A save/load while airborne must keep the target and delay entry as well.
            f.controller = f.controllers.get();
            f.tick();
            assertNull(f.state());
            assertEquals(0, f.sleep().sleepNeed);
            f.fall.processTick(.25f);
            assertNull(f.data.getComponent(f.entity, CreatureFall.class));
            f.tick();
            assertEquals(CreatureState.GETTING_UP, f.state());
            assertEquals(0, f.sleepAssignments);
            f.tick();
            assertEquals(CreatureState.WORK, f.state());
            assertEquals(1, f.sleepAssignments);
            assertNull(f.data.getComponent(f.entity, CreatureAi.class).getTargetState());
        }
    }

    @Test
    void ordinaryLandingWithoutAiDoesNotRequestManualRest() {
        try (Fixture f = new Fixture(9)) {
            f.data.removeComponent(f.entity, CreatureAi.class);
            f.data.setComponent(f.entity, new CreatureFall());
            f.fall.processTick(0);
            assertEquals(CreatureState.FALLEN, f.data.getComponent(f.entity, CreatureAi.class).getCreatureState());
            assertNull(f.data.getComponent(f.entity, CreatureAi.class).getTargetState());
            f.tick();
            f.tick();
            assertEquals(CreatureState.IDLE, f.state());
            assertEquals(0, f.sleepAssignments);
        }
    }

    @Test
    void landingWithoutStunUsesTargetBeforeEnteringIdle() {
        try (Fixture f = new Fixture(9)) {
            f.data.getComponent(f.entity, CreatureComponent.class).stunDuration = 0;
            f.data.setComponent(f.entity, new CreatureAi(0, CreatureState.FALLEN, (short) 6, CreatureState.GO_TO_SLEEP));
            f.data.setComponent(f.entity, new CreatureFall());
            f.fall.processTick(0);
            assertEquals(CreatureState.IDLE, f.data.getComponent(f.entity, CreatureAi.class).getCreatureState());
            assertEquals(CreatureState.GO_TO_SLEEP, f.data.getComponent(f.entity, CreatureAi.class).getTargetState());
            f.tick();
            assertEquals(CreatureState.SLEEPING, f.state());
            assertEquals(1, f.sleepAssignments);
            assertNull(f.data.getComponent(f.entity, CreatureAi.class).getTargetState());
        }
    }

    @Test
    void stunnedCreatureGetsUpAfterItsStunTime() {
        try (Fixture f = new Fixture(9)) {
            f.data.getComponent(f.entity, CreatureComponent.class).stunDuration = .5f;
            f.controller.getStateMachine().changeState(CreatureState.STUNNED);
            f.controller.processTick(0);
            f.tick();
            f.tick();
            assertEquals(CreatureState.STUNNED, f.state());
            f.tick();
            assertEquals(CreatureState.GETTING_UP, f.state());
        }
    }

    @Test
    void frozenCreatureStaysStunnedUntilItThaws() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.entity, new Frozen(0, 10));
            f.controller.getStateMachine().changeState(CreatureState.STUNNED);
            f.controller.processTick(0);
            for (int i = 0; i < 8; i++) {
                f.tick();
            }
            assertEquals(CreatureState.STUNNED, f.state());
        }
    }

    @Test
    void theNeutralCreatureJoinsTheKeeperOfACreatureItSeesAndThatOneKeepsItsLair() {
        try (Fixture f = new Fixture(9)) {
            EntityId neutral = f.neutral(5);

            f.creatures.createController(neutral).checkSurroundings();

            assertEquals(3, f.data.getComponent(neutral, Owner.class).ownerId);
            assertEquals(3, f.data.getComponent(f.entity, Owner.class).ownerId);
            assertEquals(f.bed, f.sleep().lairObjectId);
        }
    }

    @Test
    void theNeutralCreatureOnlySeesInsideItsSightRange() {
        try (Fixture f = new Fixture(9)) {

            // Sight 4 from x = 7 reaches x = 4 at the most, the keeper's creature stands at x = 3
            EntityId neutral = f.neutral(7);

            f.creatures.createController(neutral).checkSurroundings();

            assertEquals(Player.NEUTRAL_PLAYER_ID, f.data.getComponent(neutral, Owner.class).ownerId);
        }
    }

    @Test
    void theNeutralCreatureNeedsAClearLineOfSight() {
        try (Fixture f = new Fixture(9)) {
            EntityId neutral = f.neutral(5);
            f.clearSight = false;

            f.creatures.createController(neutral).checkSurroundings();

            assertEquals(Player.NEUTRAL_PLAYER_ID, f.data.getComponent(neutral, Owner.class).ownerId);
        }
    }

    @Test
    void rejectedTargetFallsBackToIdleWithoutRetryingRequest() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.bed, new Stored(f.data.createEntity(), ObjectType.LAIR));
            f.data.setComponent(f.entity, new CreatureAi(0, CreatureState.IDLE, (short) 6, CreatureState.GO_TO_SLEEP));
            f.tick();
            assertEquals(CreatureState.IDLE, f.state());
            assertNull(f.data.getComponent(f.entity, CreatureAi.class).getTargetState());
            assertEquals(0, f.sleepAssignments);
        }
    }

    @Test
    void manualRequestRejectsAnotherRoomRemovedBedOrNonSleeper() {
        for (int scenario = 0; scenario < 3; scenario++) {
            try (Fixture f = new Fixture(scenario == 2 ? 0 : 9)) {
                if (scenario == 0) {
                    f.data.setComponent(f.bed, new Stored(f.data.createEntity(), ObjectType.LAIR));
                }
                if (scenario == 1) {
                    f.data.removeEntity(f.bed);
                }
                assertFalse(f.controller.goToSleepAfterLairDrop());
                assertEquals(0, f.sleepAssignments);
            }
        }
    }

    @Test
    void sleeperLiesOnItsHiddenBedWithTheBedsFacingAndTheBedShowsAgainWhenItWakes() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponents(f.bed, new Position(1.5f, new Vector3f(3.25f, WorldUtils.FLOOR_HEIGHT, 4.5f)),
                    new ObjectViewState((short) 1, null, ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true));
            f.data.setComponent(f.entity, new Position(0, new Vector3f(3.6f, WorldUtils.FLOOR_HEIGHT, 4.1f)));
            f.sleepNow();

            Position position = f.data.getComponent(f.entity, Position.class);
            assertEquals(1.5f, position.rotation);
            assertEquals(new Vector3f(3.25f, WorldUtils.FLOOR_HEIGHT, 4.5f), position.position);
            assertFalse(f.data.getComponent(f.bed, ObjectViewState.class).visible);

            for (int i = 0; i < 100 && f.state() == CreatureState.SLEEPING; i++) {
                f.tick();
            }
            assertEquals(CreatureState.IDLE, f.state());
            assertTrue(f.data.getComponent(f.bed, ObjectViewState.class).visible);
        }
    }

    @Test
    void heroBedStaysInSightWhileItsOwnerSleeps() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.bed, new ObjectViewState(ObjectsController.OBJECT_HERO_BED_ID, null,
                    ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true));
            f.sleepNow();

            assertEquals(CreatureState.SLEEPING, f.state());
            assertTrue(f.data.getComponent(f.bed, ObjectViewState.class).visible);
        }
    }

    @Test
    void recoveryStartsOnTheNextGlobalSecondAndPreservesBothClocks() {
        try (Fixture f = new Fixture(9)) {
            f.tick();
            f.tick();
            f.tick();
            f.sleepNow(); // entry at .75, native first heal at 1.0
            f.tick();
            assertEquals(350, f.health());
            CreatureRecuperating recovery = f.data.getComponent(f.entity, CreatureRecuperating.class);
            assertEquals(1, recovery.healthCheckTime);
            assertEquals(1, recovery.moodCheckTime);
            assertEquals(50, f.data.getComponent(f.entity, CreatureMood.class).other);
            for (int i = 0; i < 4; i++) {
                f.tick();
            }
            assertEquals(450, f.health());
            recovery = f.data.getComponent(f.entity, CreatureRecuperating.class);
            assertEquals(2, recovery.healthCheckTime);
            assertEquals(2, recovery.moodCheckTime);
            assertEquals(0, f.data.getComponent(f.entity, CreatureMood.class).other);
        }
    }

    @Test
    void creatureGivesUpATaskTheTaskManagerDoesNotKnow() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.entity, new TaskComponent(-3, null, null, TaskType.CARRY_CREATURE_TO_LAIR, 0, false));
            f.controller.unassingCurrentTask();
            assertNull(f.data.getComponent(f.entity, TaskComponent.class));
        }
    }

    @Test
    void needsClockPausesDuringEatingCaptivityAndActiveLairClaiming() {
        try (Fixture f = new Fixture(9)) {
            f.time = 50;
            for (CreatureState state : List.of(CreatureState.EATING, CreatureState.IMPRISONED,
                    CreatureState.TORTURED, CreatureState.UNCONSCIOUS)) {
                f.data.setComponent(f.entity, new CreatureAi(0, state, (short) 6));
                f.sleepSystem.processTick(.25f);
                assertEquals(0, f.sleep().sleepNeed);
                assertEquals(0, f.sleep().lastSleepTime);
            }
            f.data.setComponent(f.entity, new CreatureAi(0, CreatureState.WORK, (short) 6));
            f.data.setComponent(f.entity, new TaskComponent(-1, null, null, TaskType.CLAIM_LAIR, 10, true));
            f.sleepSystem.processTick(.25f);
            assertEquals(0, f.sleep().sleepNeed);
            f.data.setComponent(f.entity, new TaskComponent(-1, null, null, TaskType.TRAIN, 10, true));
            f.sleepSystem.processTick(.25f);
            assertEquals(36, f.sleep().sleepNeed);
        }
    }

    @Test
    void healingAndMoodUseTheSameClockWhenHealthSystemRunsAhead() {
        try (Fixture f = new Fixture(9)) {
            f.time = .75;
            f.sleepNow();
            f.healthSystem.processTick(1); // Its internal timer is ahead of the game clock.
            f.moodSystem.processTick(.25f);
            assertEquals(250, f.health());
            assertEquals(600, f.data.getComponent(f.entity, CreatureMood.class).other);
            f.time = 1;
            f.moodSystem.processTick(.25f);
            f.healthSystem.processTick(.25f);
            assertEquals(350, f.health());
            assertEquals(50, f.data.getComponent(f.entity, CreatureMood.class).other);
        }
    }

    @Test
    void unreachableBedRetriesAtMostOncePerSecond() {
        try (Fixture f = new Fixture(9)) {
            f.reachable.set(false);
            assertFalse(f.controller.goToSleep());
            assertEquals(0, f.sleep().lastSleepAttemptTime);
            f.controller.setCreatureLair(f.bed);
            f.time = .75;
            // Recreating the controller must not reset the entity's retry gate.
            assertFalse(f.controllers.get().goToSleep());
            assertEquals(1, f.sleepAssignments);
            f.time = 1;
            assertFalse(f.controller.goToSleep());
            assertEquals(2, f.sleepAssignments);
        }
    }

    @Test
    void meleeHitLandsAfterTheShotDelayEvenIfTheTargetStepsAway() {
        try (Fixture f = new Fixture(9)) {
            CreatureSleepFixtures.setShotDelay(f.definition, .5f);
            EntityId target = f.meleeTarget();
            f.controller.executeAttack(target);
            assertEquals(CreatureState.MELEE_ATTACK, f.state());

            f.data.setComponent(target, new Position(0, new Vector3f(6, WorldUtils.FLOOR_HEIGHT, 4)));
            f.time = .25;
            f.controller.getStateMachine().update();
            assertNull(f.data.getComponent(target, Damage.class));
            assertEquals(CreatureState.MELEE_ATTACK, f.state());

            f.time = .5;
            f.controller.getStateMachine().update();
            assertEquals(30, f.data.getComponent(target, Damage.class).damage);
            assertTrue(f.events.contains(GameEventType.MELEE_HIT));
            assertEquals(CreatureState.FIGHT, f.state());
        }
    }

    @Test
    void meleeHitShowsItsEffectsAtTheStrikePointOrElseOnTheTarget() {

        // The view finds point 0 on the attacker's model, and takes the target's position when it isn't there (0x498E30)
        try (Fixture f = new Fixture(9)) {
            CreatureSleepFixtures.setMelee(f.definition, Creature.AttackType.MELEE_BLADE, Material.METAL1);
            hitWithMelee(f);
            Vector3f target = new Vector3f(3, WorldUtils.FLOOR_HEIGHT, 4.5f);
            assertEquals(2, f.effects.size());
            assertArrayEquals(new Object[]{237, f.entity, 0, target, 0f}, f.effects.get(0));
            assertArrayEquals(new Object[]{313, f.entity, 0, target, 0f}, f.effects.get(1));
        }
    }

    @Test
    void onlyABladeOrScytheOnMetalMakesSparks() {
        assertEquals(List.of(237), meleeHitEffects(Creature.AttackType.MELEE_BLUNT, Material.METAL2));
        assertEquals(List.of(237), meleeHitEffects(Creature.AttackType.MELEE_BLADE, Material.FLESH));
        assertEquals(List.of(237), meleeHitEffects(Creature.AttackType.MELEE_BODY, Material.METAL1));
        assertEquals(List.of(237, 313), meleeHitEffects(Creature.AttackType.MELEE_SCYTHE, Material.METAL2));
        assertEquals(List.of(), meleeHitEffects(Creature.AttackType.NONE, Material.METAL1));
    }

    @Test
    void hornedReaperHitDripsBloodFromItsScytheTip() {

        // DK II has the scythe tip point (10000) and the blood drip (280) in its data but never starts it
        try (Fixture f = new Fixture(9)) {
            CreatureSleepFixtures.setMelee(f.definition, Creature.AttackType.MELEE_SCYTHE, Material.FLESH);
            f.definition.getFlags().add(Creature.CreatureFlag.IS_HORNY);
            hitWithMelee(f);
            assertEquals(2, f.effects.size());
            assertArrayEquals(new Object[]{280, f.entity, 10000, new Vector3f(3, WorldUtils.FLOOR_HEIGHT, 4.5f), 0f},
                    f.effects.get(1));
        }

        // Only a hit on a creature draws blood, not one on a door, trap or object
        try (Fixture f = new Fixture(9)) {
            CreatureSleepFixtures.setMelee(f.definition, Creature.AttackType.MELEE_SCYTHE, Material.FLESH);
            f.definition.getFlags().add(Creature.CreatureFlag.IS_HORNY);
            f.controller.executeAttack(f.meleeTarget());
            f.controller.getStateMachine().update();
            assertTrue(f.events.contains(GameEventType.MELEE_HIT));
            assertEquals(List.of(237), f.effects.stream().map(effect -> (Integer) effect[0]).toList());
        }
    }

    /**
     * The effect ids of one melee hit by a creature on a creature of its own kind
     */
    private static List<Integer> meleeHitEffects(Creature.AttackType attackType, Material material) {
        try (Fixture f = new Fixture(9)) {
            CreatureSleepFixtures.setMelee(f.definition, attackType, material);
            hitWithMelee(f);
            return f.effects.stream().map(effect -> (Integer) effect[0]).toList();
        }
    }

    private static void hitWithMelee(Fixture f) {
        EntityId target = f.meleeTarget();
        CreatureComponent creature = new CreatureComponent();
        creature.creatureId = 6;
        f.data.setComponent(target, creature);
        f.controller.executeAttack(target);
        f.controller.getStateMachine().update();
        assertTrue(f.events.contains(GameEventType.MELEE_HIT));
    }

    @Test
    void fleesInAnEnemyOrRuinedHeartButStandsInItsOwn() {
        assertEquals(CreatureState.FLEE, stateWhenThreatenedInHeart((short) 4, false));
        assertEquals(CreatureState.FLEE, stateWhenThreatenedInHeart((short) 3, true));
        assertNotEquals(CreatureState.FLEE, stateWhenThreatenedInHeart((short) 3, false));
    }

    @Test
    void workerWithdrawsFromAnEnemyAfterItAndOnlyHitsBackNearItsHeart() {

        // An enemy after it sends it away at once, wherever it is
        assertEquals(CreatureState.FLEE, workerStateWithHeroAt(6, 20, true));
        assertEquals(CreatureState.FLEE, workerStateWithHeroAt(3.5f, 3, true));

        // Near its own heart it hits back at an enemy in reach that is after nobody, 3 tiles from the heart's
        // centre is still near it
        assertNull(workerStateWithHeroAt(6, 3, null)); // Neither fights nor flees, keeps working
        assertEquals(CreatureState.FIGHT, workerStateWithHeroAt(3.5f, 3, null));
        assertEquals(CreatureState.FIGHT, workerStateWithHeroAt(3.5f, 6, null));

        // Elsewhere it keeps working next to an enemy that isn't after it
        assertNull(workerStateWithHeroAt(3.5f, 7, null));
        assertNull(workerStateWithHeroAt(3.5f, 20, null));
        assertNull(workerStateWithHeroAt(3.5f, 20, false));
    }

    @Test
    void workerAwayFromItsHeartOnlyFightsAnEnemyImpInReach() {
        assertEquals(CreatureState.FIGHT, workerStateWithEnemyAt(3.5f, true, false));
        assertEquals(CreatureState.FIGHT, workerStateWithEnemyAt(3.5f, true, true)); // One that runs away too (0x45BDF0)
        assertNull(workerStateWithEnemyAt(3.5f, false, false)); // Another enemy creature, keeps working
        assertNull(workerStateWithEnemyAt(6, true, false)); // Out of reach
    }

    private static CreatureState workerStateWithEnemyAt(float x, boolean imp, boolean fleeing) {
        Creature definition = CreatureSleepFixtures.worker();
        try (Fixture f = new Fixture(definition)) {
            CreatureComponent component = new CreatureComponent();
            component.creatureId = imp ? definition.getCreatureId() : 6;
            EntityId enemy = f.data.createEntity();
            f.data.setComponents(enemy, component, new Owner((short) 4, (short) 4), new Health(500, 500),
                    new Position(0, new Vector3f(x, WorldUtils.FLOOR_HEIGHT, 4)));
            if (fleeing) {
                f.data.setComponent(f.entity, new CreatureMeleeAttack(0, 30, 1.2f, .3f));
                f.data.setComponent(enemy, new CreatureAi(0, CreatureState.FLEE, component.creatureId));
            }
            f.data.removeComponent(f.entity, Fearless.class);
            f.sensed = Set.of(enemy);
            f.keeper.setDungeonHeartLocation(new Point(20, 4));
            f.controller.shouldFleeOrAttack();
            return f.state();
        }
    }

    private static void threatenScout(Fixture f) {
        CreatureComponent scout = new CreatureComponent();
        scout.worker = true;
        scout.creatureId = 1;
        f.data.setComponent(f.entity, scout);
        EntityId attacker = heroNextToWorker(f, 4, 20);
        CreatureComponent fighter = new CreatureComponent();
        fighter.creatureId = 99;
        f.data.setComponents(attacker, fighter, new AttackTarget(f.entity));
        RoomInstance instance = room((short) 9, (short) 3, 8, 4, 1).getRoomInstance();
        f.guardRoom = proxy(IRoomController.class, (method, args) -> switch (method) {
            case "getRoomInstance" -> instance;
            case "getEntityId" -> f.room;
            case "getOwnerId" -> (short) 3;
            case "hasObjectControl" -> args[0] == ObjectType.GUARD;
            case "isDestroyed" -> false;
            default -> throw new UnsupportedOperationException(method);
        });
    }

    private static EntityId postGuard(Fixture f, int health) {
        EntityId guard = f.data.createEntity();
        CreatureComponent fighter = new CreatureComponent();
        fighter.creatureId = 99;
        f.data.setComponents(guard, fighter, new Owner((short) 3, (short) 3), new Threat(150),
                new Health(health, 100), new Position(0, new Vector3f(8, WorldUtils.FLOOR_HEIGHT, 4)),
                new CreatureAi(0, CreatureState.WORK, (short) 99), new Stored(f.room, ObjectType.GUARD));
        f.guards.put(guard, f.guardController.apply(guard));
        return guard;
    }

    @Test
    void scoutReportsOnlyOnArrivalAndSendsEnoughFitGuardsToTheRememberedTile() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.scout())) {
            threatenScout(f);
            EntityId hurt = postGuard(f, 25);
            List<EntityId> fit = List.of(postGuard(f, 100), postGuard(f, 100));
            assertTrue(f.controller.shouldFleeOrAttack());
            assertEquals(CreatureState.GUARD_CALL, f.state());
            assertEquals(new Point(8, 4), f.data.getComponent(f.entity, Navigation.class).target);
            f.controller.getStateMachine().update();
            assertTrue(f.events.isEmpty());
            f.data.setComponent(f.sensed.iterator().next(), new Position(0, new Vector3f(6, 0, 4)));
            f.data.setComponent(f.entity, new Position(0, new Vector3f(8, 0, 4)));
            f.controller.stopCreature();
            f.controller.getStateMachine().update();
            assertEquals(List.of(GameEventType.CREATURE_REPORTED_THREAT), f.events);
            assertEquals(CreatureState.BLOWING_HORN, f.state());
            assertNull(f.data.getComponent(f.entity, GuardCall.class));
            assertNull(f.data.getComponent(hurt, Navigation.class));
            assertEquals(List.of(new Point(4, 4)), fit.stream().map(id -> f.data.getComponent(id, Navigation.class))
                    .filter(java.util.Objects::nonNull).map(n -> n.target).toList());
        }
    }

    @Test
    void impPlaysTheWholeHornSequenceOnceUnlessInterrupted() {
        for (boolean interrupted : List.of(false, true)) {
            try (Fixture f = new Fixture(CreatureSleepFixtures.scout())) {
                threatenScout(f);
                f.controller.shouldFleeOrAttack();
                f.data.setComponent(f.entity, new Position(0, new Vector3f(8, 0, 4)));
                f.controller.stopCreature();
                f.time = 8;
                f.controller.processTick(.25f);
                assertEquals(CreatureState.BLOWING_HORN, f.state());
                EntityId attacker = f.sensed.iterator().next();
                f.data.setComponent(attacker, new CreatureMeleeAttack(0, 30, 1, 1.2f));
                f.time = interrupted ? 10 : 19.75;
                f.controller.processTick(.25f);
                assertEquals(CreatureState.BLOWING_HORN, f.state());
                if (interrupted) {
                    f.data.setComponent(attacker, new Position(0, new Vector3f(7, 0, 4)));
                }
                f.time += .25;
                f.controller.processTick(.25f);
                assertEquals(CreatureState.FLEE, f.state());
                assertEquals(List.of(GameEventType.CREATURE_REPORTED_THREAT), f.events);
                assertNull(f.data.getComponent(f.entity, GuardCall.class));
            }
        }
    }

    @Test
    void scoutReportsInAnEmptyRoomButNotWhenTheRoomWasLost() {
        for (boolean lost : List.of(false, true)) {
            try (Fixture f = new Fixture(CreatureSleepFixtures.scout())) {
                threatenScout(f);
                f.controller.shouldFleeOrAttack();
                if (lost) {
                    f.guardRoom = null;
                }
                f.data.setComponent(f.entity, new Position(0, new Vector3f(8, 0, 4)));
                f.controller.stopCreature();
                f.controller.getStateMachine().update();
                assertEquals(lost ? List.of() : List.of(GameEventType.CREATURE_REPORTED_THREAT), f.events);
                assertNull(f.data.getComponent(f.entity, GuardCall.class));
            }
        }
    }

    @Test
    void scoutReportsAtThreeQuartersOfFriendlyStrengthAndWorksOnBelowIt() {
        for (int enemyStrength : List.of(74, 75)) {
            try (Fixture f = new Fixture(CreatureSleepFixtures.scout())) {
                threatenScout(f);
                EntityId attacker = f.sensed.iterator().next();
                f.data.setComponent(attacker, new Threat(enemyStrength));
                EntityId ally = postGuard(f, 100);
                f.data.setComponents(ally, new Threat(100), new Position(0, new Vector3f(5, 0, 4)));
                f.sensed = Set.of(attacker, ally);
                CreatureState before = f.state();
                assertEquals(enemyStrength == 75, f.controller.shouldFleeOrAttack());
                assertEquals(enemyStrength == 75 ? CreatureState.GUARD_CALL : before, f.state());
            }
        }
    }

    @Test
    void scoutWithdrawsNormallyIfGuardsAreAlreadyComingOrTheRoomIsUnreachable() {
        for (boolean pending : List.of(false, true)) {
            try (Fixture f = new Fixture(CreatureSleepFixtures.scout())) {
                threatenScout(f);
                if (pending) {
                    Point destination = new Point(5, 4);
                    f.data.setComponents(f.data.createEntity(), new GuardCall((short) 3, destination, null, 0),
                            new Navigation(destination, null, List.of()));
                } else {
                    f.walkable = tile -> tile.x != 8;
                }
                f.controller.shouldFleeOrAttack();
                assertEquals(CreatureState.FLEE, f.state());
                assertTrue(f.events.isEmpty());
            }
        }
    }

    @Test
    void scaredFighterGoesIntoTheFightFirst() {
        assertEquals(CreatureState.FIGHT, stateWhenAttackedByAHero(250));
    }

    @Test
    void badlyHurtFighterWithdrawsInsteadOfFighting() {
        assertEquals(CreatureState.FLEE, stateWhenAttackedByAHero(165));
    }

    @Test
    void badlyHurtFighterFightsBackOnceItHasWithdrawnToItsLair() {
        try (Fixture f = new Fixture(9)) {
            attackedByAHero(f, 165);
            f.controller.shouldFleeOrAttack();
            assertEquals(CreatureState.FLEE, f.state());

            // At its lair, still far from its heart, with the hero after it
            f.data.removeComponent(f.entity, Navigation.class);
            f.data.setComponent(f.entity, f.data.getComponent(f.bed, Position.class));
            CreatureState.FLEE.update(f.controller);
            assertEquals(CreatureState.FIGHT, f.state());

            // Not off to the same lair again
            f.controller.getStateMachine().update();
            assertNotEquals(CreatureState.FLEE, f.state());
        }
    }

    @Test
    void badlyHurtFighterWithoutALairRunsOnWhenItIsStillInDanger() {
        try (Fixture f = new Fixture(9)) {
            attackedByAHero(f, 165);
            f.data.removeComponent(f.entity, CreatureSleep.class);
            f.rooms = List.of(room((short) 5, (short) 3, 18, 2, 5));
            f.controller.shouldFleeOrAttack();
            f.data.removeComponent(f.entity, Navigation.class);

            CreatureState.FLEE.update(f.controller);

            assertEquals(CreatureState.FLEE, f.state());
            assertNotNull(f.data.getComponent(f.entity, Navigation.class));
        }
    }

    private static CreatureState stateWhenAttackedByAHero(int health) {
        try (Fixture f = new Fixture(9)) {
            attackedByAHero(f, health);
            f.controller.shouldFleeOrAttack();
            return f.state();
        }
    }

    private static void attackedByAHero(Fixture f, int health) {

        // A hero with a threat well over our fear and no one of ours near, on our way to our lair
        EntityId hero = f.data.createEntity();
        f.data.setComponents(hero, new CreatureComponent(), new Owner((short) 1, (short) 1), new Health(1000, 1000),
                new Threat(100), new AttackTarget(f.entity), new Position(0, new Vector3f(4, WorldUtils.FLOOR_HEIGHT, 4)));
        f.data.setComponents(f.entity, new Health(health, 1000), new CreatureMeleeAttack(0, 30, 1.2f, 1));
        f.data.removeComponent(f.entity, Fearless.class);
        f.data.setComponent(f.bed, new Position(0, new Vector3f(5, WorldUtils.FLOOR_HEIGHT, 4)));
        f.sensed = Set.of(hero);
        f.keeper.setDungeonHeartLocation(new Point(20, 4));
        f.roomHere = null;
        f.time = 2;
    }

    @Test
    void workerWithdrawsWhenTheEnemyTurnsOnItInTheMiddleOfAFight() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            EntityId hero = heroNextToWorker(f, 3.5f, 3);
            f.controller.shouldFleeOrAttack();
            assertEquals(CreatureState.FIGHT, f.state());

            f.data.setComponent(hero, new AttackTarget(f.entity));
            f.controller.getStateMachine().update();

            // It backs off (DK II's 0xCB), which for a worker lasts no time, then withdraws
            assertEquals(CreatureState.BACK_OFF, f.state());
            f.controller.getStateMachine().update();
            assertEquals(CreatureState.FLEE, f.state());
        }
    }

    @Test
    void withdrawsFromAFightToItsLair() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            f.data.setComponent(f.bed, new Position(0, new Vector3f(20, WorldUtils.FLOOR_HEIGHT, 4)));
            assertEquals(new Point(20, 4), withdrawalTile(f));
        }
    }

    @Test
    void withdrawIsRunAndWalkedAgainOnceItIsOver() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            CreatureComponent component = new CreatureComponent(f.data.getComponent(f.entity, CreatureComponent.class));
            component.speed = 0.5f;
            component.runSpeed = 0.9f;
            f.data.setComponents(f.entity, component, new Mobile(false, false, false, 0.5f));
            EntityId hero = heroNextToWorker(f, 3.5f, 3);
            f.data.setComponent(hero, new AttackTarget(f.entity));

            f.controller.shouldFleeOrAttack();
            assertEquals(CreatureState.FLEE, f.state());
            Mobile mobile = f.data.getComponent(f.entity, Mobile.class);
            assertTrue(mobile.running);
            assertEquals(0.9f, mobile.maxSpeed);

            // There, with the enemy on someone else
            f.data.setComponent(hero, new AttackTarget(f.data.createEntity()));
            f.data.setComponent(hero, new Position(0, new Vector3f(8, WorldUtils.FLOOR_HEIGHT, 4)));
            f.data.removeComponent(f.entity, Navigation.class);
            f.controller.getStateMachine().update();
            assertEquals(CreatureState.IDLE, f.state());
            mobile = f.data.getComponent(f.entity, Mobile.class);
            assertFalse(mobile.running);
            assertEquals(0.5f, mobile.maxSpeed);
        }
    }

    @Test
    void workerWithdrawsWhenTheEnemyTurnsOnItDuringItsOwnSwing() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            EntityId hero = heroNextToWorker(f, 3.5f, 3);
            f.controller.getStateMachine().changeState(CreatureState.MELEE_ATTACK);

            f.data.setComponent(hero, new AttackTarget(f.entity));
            f.controller.getStateMachine().update();

            // It backs off (DK II's 0xCB), which for a worker lasts no time, then withdraws
            assertEquals(CreatureState.BACK_OFF, f.state());
            f.controller.getStateMachine().update();
            assertEquals(CreatureState.FLEE, f.state());
        }
    }

    @Test
    void withoutALairWithdrawsFromAFightToACornerOfItsHeartHoweverFarItIs() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            f.data.removeComponent(f.entity, CreatureSleep.class);
            f.rooms = List.of(room((short) 5, (short) 3, 41, 15, 5));

            // The heart's reference tile is its first tile plus three, 44,18, and the corner two off it on both axes
            assertTrue(Set.of(new Point(42, 16), new Point(42, 20), new Point(46, 16), new Point(46, 20)).contains(withdrawalTile(f)));
        }
    }

    @Test
    void workerHitsBackAtAnEnemyATileAwayNearItsHeart() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            heroNextToWorker(f, 4, 3);
            f.data.setComponent(f.entity, new CreatureMeleeAttack(0, 30, 1.2f, .3f));
            f.controller.shouldFleeOrAttack();
            assertEquals(CreatureState.FIGHT, f.state());
        }
    }

    @Test
    void dropsAnAttackTargetThatIsNoLongerOnTheMap() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            EntityId hero = heroNextToWorker(f, 4, 3);
            f.data.setComponent(hero, new CreatureComponent());
            f.data.setComponent(f.entity, new AttackTarget(hero));

            // Its keeper picks the enemy up
            f.data.removeComponent(hero, Position.class);
            f.sensed = Set.of();

            assertFalse(f.controller.isChasing());
            assertNull(f.controller.getAttackTarget());
            assertNull(f.data.getComponent(f.entity, AttackTarget.class));
        }
    }

    @Test
    void workerWithdrawsFromAnEnemyAfterItThatItCantSense() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            EntityId archer = heroNextToWorker(f, 8, 20);
            f.data.setComponent(archer, new AttackTarget(f.entity));

            // An archer shoots from farther than a worker senses
            f.sensed = Set.of();
            f.controller.shouldFleeOrAttack();

            assertEquals(CreatureState.FLEE, f.state());
        }
    }

    @Test
    void workerWithdrawsNextToItsHeartAndGoesBackToWorkOnArrival() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            EntityId hero = heroNextToWorker(f, 3.5f, 3);
            f.data.setComponent(hero, new AttackTarget(f.entity));
            f.controller.shouldFleeOrAttack();
            assertEquals(CreatureState.FLEE, f.state());
            // 2 tiles either way of (4, 5), a tile down and right of the heart's centre
            assertTrue(Set.of(new Point(6, 7), new Point(2, 7), new Point(6, 3), new Point(2, 3))
                    .contains(f.data.getComponent(f.entity, Navigation.class).target));

            // Still wanted when it gets there, so off it goes again
            f.data.removeComponent(f.entity, Navigation.class);
            f.controller.getStateMachine().update();
            assertEquals(CreatureState.FLEE, f.state());
            assertNotNull(f.data.getComponent(f.entity, Navigation.class));

            // The enemy has turned to someone else
            f.data.setComponent(hero, new AttackTarget(f.data.createEntity()));
            f.data.setComponent(hero, new Position(0, new Vector3f(8, WorldUtils.FLOOR_HEIGHT, 4)));
            f.data.removeComponent(f.entity, Navigation.class);
            f.controller.getStateMachine().update();
            assertEquals(CreatureState.IDLE, f.state());
        }
    }

    @Test
    void workerThatCantGetRoundItsHeartWithdrawsToTheRoomPositionOfOneOfItsRooms() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            EntityId hero = heroNextToWorker(f, 3.5f, 3);
            f.data.setComponent(hero, new AttackTarget(f.entity));
            f.rooms = List.of(room((short) 5, (short) 3, 1, 2, 5), room((short) 1, (short) 3, 10, 4, 1),
                    room((short) 1, (short) 4, 12, 4, 1));
            // Only the keeper's Treasury and an enemy's room can be reached
            f.walkable = tile -> tile.equals(new Point(10, 4)) || tile.equals(new Point(12, 4));
            boolean withdrew = false;
            for (int i = 0; i < 20; i++) {
                f.data.removeComponent(f.entity, Navigation.class);
                boolean fled = f.controller.flee();
                Navigation navigation = f.data.getComponent(f.entity, Navigation.class);

                // Picking the heart 3 times running, it finds nowhere to go and doesn't withdraw
                assertEquals(navigation != null, fled);
                if (navigation != null) {
                    assertEquals(new Point(10, 4), navigation.target);
                    withdrew = true;
                }
            }
            assertTrue(withdrew);

            // Only the heart's corners can be walked on, so the room position is the heart's, a tile down and right of
            // its centre, unless the random point 2 tiles off it is the reachable corner
            f.rooms = List.of(room((short) 5, (short) 3, 1, 2, 5));
            f.walkable = tile -> Math.abs(tile.x - 3) <= 2 && Math.abs(tile.y - 4) <= 2
                    && Math.abs(tile.x - 3) + Math.abs(tile.y - 4) > 1;
            for (int i = 0; i < 20; i++) {
                f.data.removeComponent(f.entity, Navigation.class);
                f.controller.flee();
                assertTrue(Set.of(new Point(4, 5), new Point(2, 3))
                        .contains(f.data.getComponent(f.entity, Navigation.class).target));
            }
        }
    }

    @Test
    void workerThatCantGetToAnyRoomWithdrawsAwayFromTheEnemyItFights() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            EntityId hero = heroNextToWorker(f, 5.5f, 10);
            f.data.setComponent(hero, new AttackTarget(f.entity));
            f.data.setComponent(f.entity, new AttackTarget(hero));
            f.rooms = List.of(room((short) 5, (short) 3, 8, 2, 5));
            // Only the tiles west of the worker, away from the hero, can be reached
            f.walkable = tile -> tile.x < 3;
            boolean withdrew = false;
            for (int i = 0; i < 20; i++) {
                f.data.removeComponent(f.entity, Navigation.class);
                f.controller.flee();
                Navigation navigation = f.data.getComponent(f.entity, Navigation.class);
                if (navigation != null) {

                    // Less than 4 times the 2 tiles to the hero, and up to 3 tiles either way as it stands level with it
                    assertTrue(navigation.target.x >= 0 && navigation.target.x < 3, navigation.target.toString());
                    assertTrue(Math.abs(navigation.target.y - 4) <= 3, navigation.target.toString());
                    withdrew = true;
                }
            }
            assertTrue(withdrew);
        }
    }

    @Test
    void workerWithNowhereToWithdrawToKeepsWorking() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            EntityId hero = heroNextToWorker(f, 6, 20);
            f.data.setComponent(hero, new AttackTarget(f.entity));
            f.rooms = List.of(room((short) 5, (short) 3, 18, 2, 5));
            f.walkable = tile -> false;

            // DK II's withdraw finds nowhere to go (0x4611D0), so the worker isn't sent anywhere (0x45BDF0)
            assertFalse(f.controller.shouldFleeOrAttack());
            assertNull(f.state());
            assertNull(f.data.getComponent(f.entity, Navigation.class));

            // Already withdrawing, it goes back to work once it stops
            f.walkable = tile -> true;
            f.controller.shouldFleeOrAttack();
            assertEquals(CreatureState.FLEE, f.state());
            f.walkable = tile -> false;
            f.data.removeComponent(f.entity, Navigation.class);
            f.controller.getStateMachine().update();
            assertEquals(CreatureState.IDLE, f.state());
        }
    }

    @Test
    void creatureGoesBackToWhereItWithdrewFromOnceItIsWellAgain() {
        try (Fixture f = new Fixture(9)) {

            // To its lair
            assertTrue(f.controller.flee());

            // DK II stores the tile as (x, x) (0x4611D0), we keep the intended (x, y)
            assertEquals(new Point(3, 4), f.data.getComponent(f.entity, WithdrawnFrom.class).tile);

            // By its heart with three quarters of its health, it stays (0x4773D0)
            f.data.setComponents(f.entity, new Position(0, new Vector3f(21, WorldUtils.FLOOR_HEIGHT, 5)), new Health(750, 1000));
            f.data.removeComponent(f.entity, Navigation.class);
            assertFalse(f.controller.goBackToWhereWeFought());
            assertNull(f.data.getComponent(f.entity, Navigation.class));

            // With more, the idle creature walks back, once
            f.data.setComponent(f.entity, new Health(751, 1000));
            f.controller.getStateMachine().changeState(CreatureState.IDLE);
            assertEquals(new Point(3, 4), f.data.getComponent(f.entity, Navigation.class).target);
            assertFalse(f.controller.goBackToWhereWeFought());

            // Up to 500 turns after the withdraw, 4 turns a second here
            f.controller.flee();
            f.time = 124.75;
            assertTrue(f.controller.goBackToWhereWeFought());
            f.controller.flee();
            f.time += 125;
            assertFalse(f.controller.goBackToWhereWeFought());
            assertNull(f.data.getComponent(f.entity, WithdrawnFrom.class));
        }

        // An Imp doesn't remember where it withdrew from
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            f.data.removeComponent(f.entity, CreatureSleep.class);
            f.rooms = List.of(room((short) 5, (short) 3, 18, 2, 5));
            assertTrue(f.controller.flee());
            assertNull(f.data.getComponent(f.entity, WithdrawnFrom.class));
        }
    }

    private static CreatureState workerStateWithHeroAt(float x, int heartX, Boolean heroAfterUs) {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            EntityId hero = heroNextToWorker(f, x, heartX);
            if (heroAfterUs != null) {
                f.data.setComponent(hero, new AttackTarget(heroAfterUs ? f.entity : f.data.createEntity()));
            }
            f.controller.shouldFleeOrAttack();
            return f.state();
        }
    }

    private static EntityId heroNextToWorker(Fixture f, float x, int heartX) {
        EntityId hero = f.data.createEntity();
        f.data.setComponents(hero, new Owner((short) 1, (short) 1), new Health(1000, 1000), new Threat(100),
                new Position(0, new Vector3f(x, WorldUtils.FLOOR_HEIGHT, 4)));
        f.data.setComponent(f.entity, new CreatureMeleeAttack(0, 30, 1.2f, 1));
        f.data.removeComponent(f.entity, Fearless.class);
        f.sensed = Set.of(hero);

        // A worker has no lair, so it withdraws to its heart, centred on heartX, 4
        f.data.removeComponent(f.entity, CreatureSleep.class);
        f.keeper.setDungeonHeartLocation(new Point(heartX, 4));
        f.rooms = List.of(room((short) 5, (short) 3, heartX - 2, 2, 5));
        f.roomHere = proxy(IRoomController.class, (method, args) -> switch (method) {
            case "isDestroyed" -> false;
            default -> throw new UnsupportedOperationException(method);
        });
        return hero;
    }

    @Test
    void withdrawsToOneOfItsRoomsButNotABridgeWhenItCanNotWalkToTheHeartCorner() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            f.data.removeComponent(f.entity, CreatureSleep.class);
            f.rooms = List.of(room((short) 5, (short) 3, 41, 15, 5), room((short) 8, (short) 3, 20, 2, 1),
                    room((short) 1, (short) 4, 30, 2, 3), room((short) 1, (short) 3, 30, 10, 3));
            f.walkable = p -> !Set.of(new Point(41, 15), new Point(42, 16), new Point(42, 20), new Point(46, 16), new Point(46, 20)).contains(p);

            // The heart itself or the Treasury, never the bridge or the other keeper's room
            assertTrue(Set.of(new Point(44, 18), new Point(31, 11)).contains(withdrawalTile(f)));
        }
    }

    @Test
    void withdrawsToTheHeartCornerTileNextToTheCornerOfItsMiddleItCanNotWalkOn() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            f.data.removeComponent(f.entity, CreatureSleep.class);
            f.rooms = List.of(room((short) 5, (short) 3, 41, 15, 5));
            // Of the heart only the outer tiles can be walked on, not its middle 3x3, and there is rock round it
            f.walkable = p -> p.x < 40 || Math.max(Math.abs(p.x - 43), Math.abs(p.y - 17)) == 2;

            // DK II's withdraw ends on 42,16, two off the heart's reference tile 44,18, or else on the reference tile
            // itself, the heart being the only room. Both are corners of the middle, so we stop a tile further out
            assertTrue(Set.of(new Point(41, 15), new Point(45, 19)).contains(withdrawalTile(f)));
            for (int i = 0; i < 20; i++) {
                f.data.removeComponent(f.entity, Navigation.class);
                assertTrue(f.controller.flee());
                assertTrue(Set.of(new Point(41, 15), new Point(45, 19))
                        .contains(f.data.getComponent(f.entity, Navigation.class).target));
            }
        }
    }

    @Test
    void withdrawsToItsOwnHeartNotToTheRuinOfAnEnemyHeartItHasClaimed() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            f.data.removeComponent(f.entity, CreatureSleep.class);
            f.rooms = List.of(room((short) 5, (short) 3, 41, 15, 5), room((short) 5, (short) 3, 20, 30, 5, true));

            assertTrue(Set.of(new Point(42, 16), new Point(42, 20), new Point(46, 16), new Point(46, 20)).contains(withdrawalTile(f)));
        }
    }

    @Test
    void withALairItCanNotWalkToDoesNotWithdraw() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            f.data.setComponent(f.bed, new Position(0, new Vector3f(20, WorldUtils.FLOOR_HEIGHT, 4)));
            f.rooms = List.of(room((short) 5, (short) 3, 41, 15, 5));
            f.walkable = p -> !p.equals(new Point(20, 4));

            // DK II's withdraw goes to the lair or nowhere: with no way there it returns 0 without trying the heart
            // (0x4611D0)
            assertNull(withdrawalTile(f));
            assertNull(f.state());
        }
    }

    @Test
    void withoutAHeartOrARoomDoesNotWithdrawOrRunAway() {
        try (Fixture f = new Fixture(CreatureSleepFixtures.worker())) {
            f.data.removeComponent(f.entity, CreatureSleep.class);

            // With no room to pick DK II's withdraw returns 0 before it looks at the tiles round the creature
            // (0x4611D0, 0x4C63D0), and a keeper's creature doesn't run from the threat instead
            assertNull(withdrawalTile(f));
            assertNull(f.state());
            assertNull(f.data.getComponent(f.entity, Navigation.class));
        }
    }

    /**
     * Scares the fixture's worker with an enemy next to it that is after it,
     * away from any heart
     *
     * @return where it withdraws to, null if it doesn't withdraw
     */
    private static Point withdrawalTile(Fixture f) {
        EntityId enemy = f.data.createEntity();
        f.data.setComponents(enemy, new Owner((short) 1, (short) 1), new Health(1000, 1000), new Threat(100),
                new Position(0, new Vector3f(4, WorldUtils.FLOOR_HEIGHT, 4)), new AttackTarget(f.entity));
        f.data.removeComponent(f.entity, Fearless.class);
        f.sensed = Set.of(enemy);
        f.keeper.setDungeonHeartLocation(new Point(60, 60));
        f.roomHere = null;
        f.controller.shouldFleeOrAttack();
        if (f.state() != CreatureState.FLEE) {
            return null;
        }
        return f.data.getComponent(f.entity, Navigation.class).target;
    }

    /**
     * A square room of a keeper, its top left tile at x, y
     */
    private static IRoomController room(short roomId, short ownerId, int x, int y, int size) {
        return room(roomId, ownerId, x, y, size, false);
    }

    private static IRoomController room(short roomId, short ownerId, int x, int y, int size, boolean destroyed) {
        RoomInstance instance = new RoomInstance(CreatureAttractionFixtures.room(roomId));
        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                instance.addCoordinate(new Point(x + i, y + j));
            }
        }
        instance.setOwnerId(ownerId);
        return proxy(IRoomController.class, (method, args) -> switch (method) {
            case "getRoomInstance" -> instance;
            case "isDungeonHeart" -> roomId == 5;
            case "isDestroyed" -> destroyed;
            default -> throw new UnsupportedOperationException(method);
        });
    }

    @Test
    void aCreatureIsScaredTheSameHoweverMuchHealthItHasLeft() {
        for (int health : new int[]{1000, 50}) {
            try (Fixture f = new Fixture(9)) {
                EntityId hero = f.data.createEntity();
                f.data.setComponents(hero, new Owner((short) 1, (short) 1), new Health(1000, 1000), new Threat(100));
                f.data.setComponents(f.entity, new Health(health, 1000), new Threat(150));
                f.data.removeComponent(f.entity, Fearless.class);
                f.sensed = Set.of(hero);
                f.roomHere = null;

                assertTrue(f.controller.shouldFleeOrAttack());
                assertEquals(CreatureState.FLEE, f.state());
            }
        }
    }

    private static CreatureState stateWhenThreatenedInHeart(short heartOwner, boolean destroyed) {
        try (Fixture f = new Fixture(9)) {
            EntityId hero = f.data.createEntity();
            f.data.setComponents(hero, new Owner((short) 1, (short) 1), new Health(1000, 1000), new Threat(100));
            f.data.removeComponent(f.entity, Fearless.class);
            f.sensed = Set.of(hero);
            f.roomHere = proxy(IRoomController.class, (method, args) -> switch (method) {
                case "isDungeonHeart" -> true;
                case "getOwnerId" -> heartOwner;
                case "isDestroyed" -> destroyed;
                default -> throw new UnsupportedOperationException(method);
            });
            f.controller.shouldFleeOrAttack();
            return f.state();
        }
    }

    @Test
    void hungryIdleCreatureRetriesEatingEveryFourTicks() {
        try (Fixture f = new Fixture(9)) {
            f.reachable.set(false);
            f.data.setComponent(f.entity, new CreatureHunger(0, 2));
            for (int i = 0; i < 9; i++) {
                f.tick();
            }
            assertEquals(List.of(.25, 1.25, 2.25), f.eatAttempts);
            assertEquals(2.25, f.data.getComponent(f.entity, CreatureHunger.class).lastEatAttemptTime);
        }
    }

    @Test
    void meleeHitDelayIsRoundedDownToWholeTurns() {
        try (Fixture f = new Fixture(9)) {

            // A Dwarf's 0.47 s is one turn at 4 turns a second
            CreatureSleepFixtures.setShotDelay(f.definition, .47f);
            EntityId target = f.meleeTarget();
            f.controller.executeAttack(target);
            assertNull(f.data.getComponent(target, Damage.class));

            f.time = .25;
            f.controller.getStateMachine().update();
            assertEquals(30, f.data.getComponent(target, Damage.class).damage);
        }
    }

    @Test
    void meleeHitIsLostWhenTheSwingIsInterruptedOrTheTargetLeavesTheMap() {
        try (Fixture f = new Fixture(9)) {
            CreatureSleepFixtures.setShotDelay(f.definition, .5f);
            EntityId target = f.meleeTarget();
            f.controller.executeAttack(target);
            f.controller.getStateMachine().changeState(CreatureState.FIGHT);
            assertNull(f.data.getComponent(f.entity, MeleeHit.class));

            f.time = 2;
            f.controller.executeAttack(target);
            f.data.removeComponent(target, Position.class);
            f.time = 2.5;
            f.controller.getStateMachine().update();
            assertNull(f.data.getComponent(target, Damage.class));
            assertFalse(f.events.contains(GameEventType.MELEE_HIT));
        }
    }

    @Test
    void meleeAttackRechargesInItsRechargeTimeDividedByTheWorkModifier() {
        try (Fixture f = new Fixture(9)) {
            EntityId target = f.meleeTarget();
            f.controller.executeAttack(target);
            f.controller.getStateMachine().changeState(CreatureState.FIGHT);

            // 1.2 s / 0.8 = 1.5 s, and the attack is ready only after that
            f.time = 1.5;
            f.controller.executeAttack(target);
            assertEquals(CreatureState.FIGHT, f.state());

            f.time = 1.75;
            f.controller.executeAttack(target);
            assertEquals(CreatureState.MELEE_ATTACK, f.state());
        }
    }

    @Test
    void swingPlaysItsAnimationPartsOneAfterAnother() {
        Creature definition = CreatureSleepFixtures.sleeper(9);

        // A Knight's swing: 9 + 30 + 11 frames at 18 fps take 11.1 turns at 4 turns a second, so the last frame comes
        // on turn 12, the creature is back in FIGHT on turn 12 and swings again on turn 13, as a Knight does in DK II.
        // Rounding each part up on its own would take 2 + 7 + 3 turns and a turn after each part, 15 turns.
        CreatureSleepFixtures.setSwing(definition, Creature.AnimationType.MELEE_ATTACK, 30, 18, 9, 11);
        try (Fixture f = new Fixture(definition)) {
            f.controller.executeAttack(f.meleeTarget());

            f.time = 2.75;
            f.controller.getStateMachine().update();
            assertEquals(CreatureState.MELEE_ATTACK, f.state());

            f.time = 3;
            f.controller.getStateMachine().update();
            assertEquals(CreatureState.FIGHT, f.state());
        }
    }

    @Test
    void theJackpotIsCelebratedFor10SecondsHoweverLongTheWinnerGambled() {
        try (Fixture f = new Fixture(9)) {
            CasinoSystem casinoSystem = new CasinoSystem(f.data,
                    proxy(ICreaturesController.class, (method, args) -> f.controller),
                    proxy(IMapController.class, (method, args) -> null), null, () -> f.time, f.eventService,
                    Map.of(MiscType.GAMBLING_JACKPOT_PAY_TIME_LIMIT_MISSED_ANGER_PERCENTAGE_MODIFIER,
                            CreatureSleepFixtures.variable(MiscType.GAMBLING_JACKPOT_PAY_TIME_LIMIT_MISSED_ANGER_PERCENTAGE_MODIFIER, 100)));
            f.startWork(TaskType.GAMBLE);
            f.time = 60;
            f.data.setComponent(f.entity, new CasinoBigWinner(240, 1000, 0));

            // Its tick can come before the disco starts, then it is on its way to its winnings already
            f.data.setComponent(f.entity, new Navigation(new Point(8, 4), null, List.of()));
            casinoSystem.processTick(.25f);
            assertEquals(CreatureState.CELEBRATING, f.state());
            assertTrue(f.controller.isStopped());

            f.tick();
            assertEquals(CreatureState.CELEBRATING, f.state());
            f.time += 9.5;
            f.tick();
            assertEquals(CreatureState.CELEBRATING, f.state());
            f.time += .25;
            f.tick();
            assertEquals(CreatureState.WORK, f.state()); // Off to collect the winnings
        }
    }

    @Test
    void aStateGivenBetweenTheTicksLastsItsWholeTime() {
        for (Creature.AnimationType animation : List.of(Creature.AnimationType.MELEE_ATTACK, Creature.AnimationType.EATING)) {
            Creature definition = CreatureSleepFixtures.sleeper(9);
            CreatureSleepFixtures.setSwing(definition, animation, 30, 15, 0, 0);
            try (Fixture f = new Fixture(definition)) {
                f.startWork(TaskType.TRAIN);
                f.time = 60;
                CreatureState state;
                if (animation == Creature.AnimationType.EATING) {

                    // A chicken dropped on it
                    EntityId chicken = f.data.createEntity();
                    f.data.setComponent(chicken, new Health(1, 1));
                    f.controller.eat(proxy(IEntityController.class, (method, args) -> method.equals("getEntityId") ? chicken : null));
                    state = CreatureState.EATING;
                } else {

                    // Disturbed at its work
                    state = CreatureState.TELLING_OFF;
                    f.controller.getStateMachine().changeState(state);
                }

                f.tick();
                assertEquals(state, f.state());
                f.time += 1.5;
                f.tick();
                assertEquals(state, f.state());
                f.time += .25;
                f.tick();
                assertNotEquals(state, f.state());
            }
        }
    }

    @Test
    void hungerInterruptsRoomWorkBeforeFatigue() {
        for (TaskType type : List.of(TaskType.TRAIN, TaskType.RESEARCH)) {
            try (Fixture f = new Fixture(9)) {
                f.startWork(type);
                f.data.setComponent(f.entity, new CreatureHunger(0, 2));
                f.data.setComponent(f.entity, new CreatureSleep(f.bed, -20, 0, 0));
                f.tick();
                assertEquals(TaskType.GO_TO_EAT, f.controller.getAssignedTask().getTaskType());
                assertEquals(CreatureState.WORK, f.state());
                assertEquals(1, f.oldJobUnassignments);
                assertEquals(0, f.sleepAssignments);
            }
        }
    }

    @Test
    void halfOfTheSwingsPlayTheSecondMeleeAnimationWhenTheFirstIsFlaggedForIt() {
        Creature definition = CreatureSleepFixtures.sleeper(9);

        // The Knight's first melee animation is flagged, its second one takes 9 + 29 + 12 frames at 30 fps, 6.7 turns,
        // so a swing with it ends on turn 8
        CreatureSleepFixtures.setSwing(definition, Creature.AnimationType.MELEE_ATTACK, 30, 18, 9, 11,
                ArtResource.ArtResourceFlag.RANDOM_SWIPE);
        CreatureSleepFixtures.setSwing(definition, Creature.AnimationType.SWIPE, 29, 30, 9, 12);
        try (Fixture f = new Fixture(definition)) {
            EntityId target = f.meleeTarget();
            int swipes = 0;
            for (int i = 0; i < 40; i++) {
                f.time = i * 10;
                f.controller.getStateMachine().changeState(CreatureState.FIGHT);
                f.controller.executeAttack(target);
                assertEquals(CreatureState.MELEE_ATTACK, f.state());
                f.data.setComponent(f.entity, new CreatureAi(f.time, CreatureState.MELEE_ATTACK, (short) 6)); // As the AI tick publishes it
                boolean swipe = f.data.getComponent(f.entity, CreatureMeleeAttack.class).swipe;
                if (swipe) {
                    swipes++;
                }

                f.time = i * 10 + 1.5;
                f.controller.getStateMachine().update();
                assertEquals(CreatureState.MELEE_ATTACK, f.state());

                f.time = i * 10 + 1.75;
                f.controller.getStateMachine().update();
                assertEquals(swipe ? CreatureState.FIGHT : CreatureState.MELEE_ATTACK, f.state());
            }
            assertTrue(swipes > 0 && swipes < 40);
        }
    }

    @Test
    void chickenGivenToAPrisonerFeedsItWithoutLettingItOut() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.entity, new CreatureHunger(0, 1));
            f.controller.getStateMachine().changeState(CreatureState.IMPRISONED);
            EntityId chicken = f.data.createEntity();
            f.data.setComponent(chicken, new Health(1000, 1000));

            f.controller.eat(proxy(IEntityController.class, (method, args) -> switch (method) {
                case "getEntityId" -> chicken;
                case "remove" -> {
                    f.data.removeEntity(chicken);
                    yield null;
                }
                default -> throw new UnsupportedOperationException(method);
            }));

            assertEquals(CreatureState.IMPRISONED, f.state());
            assertNull(f.data.getComponent(chicken, Health.class));
            assertEquals(0, f.data.getComponent(f.entity, CreatureHunger.class).amountNeeded);
            assertEquals(-250, f.data.getComponent(f.entity, Damage.class).damage);
        }
    }

    @Test
    void chickenGivesNothingToACreatureThatIsNotHungry() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.entity, new CreatureHunger(0, 0));

            f.controller.sate();

            assertNull(f.data.getComponent(f.entity, Damage.class));
        }
    }

    @Test
    void prisonerKeepsItsDyingTimeAsHealthAndGetsATenthOfItsMaximumOnTop() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponents(f.entity, new Health(0, 1000), new Unconscious(0));
            f.time = 10;

            f.controller.imprison((short) 4, f.room);

            // 50 seconds of dying time left at 4 ticks a second, and 1000 / 10
            assertEquals(300, f.health());
            assertNull(f.data.getComponent(f.entity, Unconscious.class));
        }
    }

    @Test
    void swingKeepsToTheFirstMeleeAnimationWhenItIsNotFlagged() {
        Creature definition = CreatureSleepFixtures.sleeper(9);
        CreatureSleepFixtures.setSwing(definition, Creature.AnimationType.MELEE_ATTACK, 30, 18, 9, 11);
        CreatureSleepFixtures.setSwing(definition, Creature.AnimationType.SWIPE, 29, 30, 9, 12);
        try (Fixture f = new Fixture(definition)) {
            EntityId target = f.meleeTarget();
            for (int i = 0; i < 20; i++) {
                f.time = i * 10;
                f.controller.getStateMachine().changeState(CreatureState.FIGHT);
                f.controller.executeAttack(target);
                assertFalse(f.data.getComponent(f.entity, CreatureMeleeAttack.class).swipe);
            }
        }
    }

    @Test
    void prisonerThatIsAwakeGetsATenthOfItsMaximumHealth() {
        try (Fixture f = new Fixture(9)) {
            f.controller.imprison((short) 4, f.room);

            assertEquals(350, f.health());
        }
    }

    @Test
    void asksTheTaskForItsTargetOnceAndOnlyWhenStopped() {
        try (Fixture f = new Fixture(9)) {
            f.startWork(TaskType.TRAIN);
            f.targetQueries = 0;

            // On its way, a task may search a path for its target
            f.data.setComponent(f.entity, new Navigation(new Point(3, 4), null, List.of()));
            assertFalse(f.controller.isAtAssignedTaskTarget());
            assertEquals(0, f.targetQueries);

            f.data.removeComponent(f.entity, Navigation.class);
            assertTrue(f.controller.isAtAssignedTaskTarget());
            assertEquals(1, f.targetQueries);
        }
    }

    @Test
    void idleHeroTriesItsObjectiveAgainEveryTwelveTicks() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponent(f.entity, new Owner(Player.GOOD_PLAYER_ID, Player.GOOD_PLAYER_ID));
            f.data.setComponent(f.entity, new Objective(Thing.HeroParty.Objective.KILL_PLAYER, (short) 3, 0));
            f.data.removeComponent(f.entity, CreatureSleep.class);
            f.controller.getStateMachine().changeState(CreatureState.IDLE);
            for (int i = 0; i < 24; i++) {
                f.tick();
            }

            // DK II's hero idle state does nothing for 12 ticks when the objective can't start (0x477850)
            assertEquals(List.of(0d, 3d, 6d), f.objectiveAttempts);
        }
    }

    @Test
    void wakingAndImprisoningPreserveASeededDyingBudget() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponents(f.entity, new Health(50, 1000), new Unconscious(-47.5));
            f.controller.wakeUp();
            assertEquals(50, f.health());
            assertNull(f.data.getComponent(f.entity, Unconscious.class));
        }
        try (Fixture f = new Fixture(9)) {
            f.data.setComponents(f.entity, new Health(50, 1000), new Unconscious(-47.5));
            f.controller.imprison((short) 4, f.room);
            assertEquals(150, f.health());
            assertNull(f.data.getComponent(f.entity, Unconscious.class));
        }
    }

    @Test
    void creatureCarriedToItsLairComesRoundWithTheDyingTimeItHadLeft() {
        try (Fixture f = new Fixture(9)) {
            f.data.setComponents(f.entity, new Health(0, 1000), new Unconscious(-47.5));
            f.controller.getStateMachine().changeState(CreatureState.UNCONSCIOUS);
            f.controller.sleep();

            assertEquals(CreatureState.SLEEPING, f.controller.getStateMachine().getCurrentState());
            assertEquals(50, f.health());
            assertNull(f.data.getComponent(f.entity, Unconscious.class));
        }
    }

    private static CreatureComponent workerComponent() {
        CreatureComponent component = new CreatureComponent();
        component.creatureId = 6;
        component.stunDuration = .1f;
        component.worker = true;
        return component;
    }

    @Test
    void isAtTheTaskWhenStandingOnItsWorkPosition() {
        try (Fixture f = new Fixture(9)) {
            f.startWork(TaskType.TRAIN);

            // Away from the middle of the target tile, but where the task wants us
            f.data.setComponent(f.entity, new Position(0, new Vector3f(3.9f, WorldUtils.FLOOR_HEIGHT, 4.6f)));
            assertFalse(f.controller.isAtAssignedTaskTarget());

            f.workPosition = new Vector2f(3.9f, 4.6f);
            assertTrue(f.controller.isAtAssignedTaskTarget());
        }
    }

    @Test
    void droppedOnTheFurnitureWalksToTheSpotNextToIt() {
        try (Fixture f = new Fixture(9)) {

            // A Troll works 0.367 tiles from the middle of an Anvil, half the width of both. It is dropped on the anvil,
            // less than a quarter of a tile from there
            f.workPosition = new Vector2f(3.26f, 4.26f);
            f.faceTarget = new Point(3, 4);
            f.data.setComponent(f.entity, new Position(0, new Vector3f(3.1f, WorldUtils.FLOOR_HEIGHT, 4.1f)));
            f.startWork(TaskType.MANUFACTURE);

            Navigation walk = f.data.getComponent(f.entity, Navigation.class);
            assertEquals(new Vector2(3.26f, 4.26f), walk.navigationPath.getLast());

            // Where such a walk ends it only turns to the anvil
            f.data.removeComponent(f.entity, Navigation.class);
            f.data.setComponent(f.entity, new Position(0, new Vector3f(3.2f, WorldUtils.FLOOR_HEIGHT, 4.2f)));
            f.controller.navigateToAssignedTask();
            assertTrue(f.data.getComponent(f.entity, Navigation.class).navigationPath.isEmpty());
        }
    }

    @Test
    void isAtTheTaskOnTheTickItsWalkReachesItsLastPoint() {
        try (Fixture f = new Fixture(9)) {
            f.startWork(TaskType.TRAIN);
            List<Vector2> path = List.of(new Vector2(1, 4), new Vector2(3, 4));
            f.data.setComponent(f.entity, new Navigation(new Point(3, 4), null, path));

            // Next to the target, but still walking
            f.data.setComponent(f.entity, new Position(0, new Vector3f(2.5f, WorldUtils.FLOOR_HEIGHT, 4)));
            assertFalse(f.controller.isAtAssignedTaskTarget());

            // DK II's walk is done when it reaches its last point, the creature doesn't come to rest first (0x470C80)
            f.data.setComponent(f.entity, new Position(0, new Vector3f(2.95f, WorldUtils.FLOOR_HEIGHT, 4)));
            assertTrue(f.controller.isAtAssignedTaskTarget());
        }
    }

    private static final class Fixture implements AutoCloseable {
        final EntityData data = new DefaultEntityData();
        final EntityId entity = data.createEntity();
        final EntityId bed = data.createEntity();
        final EntityId room = data.createEntity();
        final Map<Long, Task> tasks = new HashMap<>();
        final AtomicBoolean reachable = new AtomicBoolean(true);
        java.util.function.Predicate<Point> walkable = tile -> true;
        List<IRoomController> rooms = List.of();
        final Creature definition;
        final Keeper keeper = new Keeper(false, (short) 3);
        IRoomController roomHere;
        IRoomController guardRoom;
        final Map<EntityId, CreatureController> guards = new HashMap<>();
        Set<EntityId> sensed = Set.of();
        List<EntityId> onTile = List.of();
        CreatureController controller;
        final java.util.function.Supplier<CreatureController> controllers;
        final CreatureSleepSystem sleepSystem;
        final CreatureMoodSystem moodSystem;
        final HealthSystem healthSystem;
        final CreatureFallSystem fall;
        final List<GameEventType> events = new java.util.ArrayList<>();
        final ICreaturesController creatures;
        final java.util.function.Function<EntityId, CreatureController> guardController;
        boolean clearSight = true;
        final List<Object[]> effects = new java.util.ArrayList<>();
        final GameEventService eventService = proxy(GameEventService.class, (method, args) -> {
            if (method.equals("emitEffect")) {
                effects.add(args);
            } else {
                events.add((GameEventType) args[0]);
            }
            return null;
        });
        final List<Double> eatAttempts = new java.util.ArrayList<>();
        final List<Double> objectiveAttempts = new java.util.ArrayList<>();
        int sleepAssignments;
        int lairSearches;
        int oldJobUnassignments;
        int targetQueries;
        int executions;
        Vector2f workPosition;
        Point faceTarget;
        double time;

        Fixture(int timeSleep) {
            this(CreatureSleepFixtures.sleeper(timeSleep));
        }

        Fixture(Creature definition) {
            fall = new CreatureFallSystem(data, () -> time, eventService, null);
            this.definition = definition;
            CreatureComponent component = new CreatureComponent();
            component.creatureId = 6;
            component.stunDuration = .1f;
            data.setComponents(entity, component, new Health(250, 1000), new Owner((short) 3, (short) 3),
                    new Position(0, new Vector3f(3, WorldUtils.FLOOR_HEIGHT, 4)),
                    new CreatureSleep(bed, 0, 0, 0), new CreatureMood(100, 200, 300, 400, 500, 600),
                    new CreatureAi(0, CreatureState.IDLE, (short) 6), new Gold(0, 100), new Fearless());
            data.setComponents(bed, new Position(0, new Vector3f(3, WorldUtils.FLOOR_HEIGHT, 4)),
                    new Stored(room, ObjectType.LAIR));
            IRoomController lair = proxy(IRoomController.class, (method, args) -> switch (method) {
                case "getEntityId" -> room;
                case "getOwnerId" -> (short) 3;
                case "isDestroyed", "isRemoved" -> false;
                case "hasObjectControl" -> args[0] == ObjectType.LAIR;
                default -> throw new UnsupportedOperationException(method);
            });
            IMapDataInformation<?> mapData = proxy(IMapDataInformation.class, (method, args) -> switch (method) {
                case "getWidth", "getHeight" -> 32;
                default -> throw new UnsupportedOperationException(method);
            });
            IMapController map = proxy(IMapController.class, (method, args) -> switch (method) {
                case "getRoomControllerByCoordinates" -> roomHere;
                case "getRoomControllers" -> rooms;
                case "getRoomsByFunction" -> args[0] == ObjectType.GUARD && guardRoom != null ? List.of(guardRoom) : List.of();
                case "getRoomController" -> room.equals(args[0]) ? guardRoom : null;
                case "getMapData" -> mapData;
                default -> throw new UnsupportedOperationException(method);
            });
            ITaskManager taskManager = proxy(ITaskManager.class, (method, args) -> switch (method) {
                case "getTaskById" -> tasks.get((Long) args[0]);
                case "addToUnemployedWorkerQueue" -> null;
                case "assignCollectWinningsTask" -> true;
                case "assignObjectiveTask" -> {
                    objectiveAttempts.add(time);
                    yield false;
                }
                case "isTaskAvailable", "assignGoldToTreasuryTask", "assignDugFloorOnTheWay" -> false;
                case "assignClosestRoomTask" -> {
                    lairSearches++;
                    yield false;
                }
                case "assignSleepTask" -> {
                    sleepAssignments++;
                    if (!reachable.get()) {
                        yield false;
                    }
                    GoToSleep task = new GoToSleep(null, map, (ICreatureController) args[0]);
                    tasks.put(task.getId(), task);
                    task.assign((ICreatureController) args[0], true);
                    yield true;
                }
                case "assignEatTask" -> {
                    eatAttempts.add(time);
                    if (!reachable.get()) {
                        yield false;
                    }
                    Task task = task(-2, TaskType.GO_TO_EAT);
                    tasks.put(-2L, task);
                    ((ICreatureController) args[0]).setAssignedTask(task);
                    yield true;
                }
                default -> throw new UnsupportedOperationException(method);
            });
            roomHere = lair;
            Map<MiscType, MiscVariable> settings = new EnumMap<>(MiscType.class);
            settings.put(MiscType.CREATURE_DYING_STATE_DURATION_SECONDS,
                    CreatureSleepFixtures.variable(MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, 60));
            settings.put(MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND,
                    CreatureSleepFixtures.variable(MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND, -3));
            settings.put(MiscType.GAMBLING_MODIFY_CREATURE_MONEY_MONEY_PER_SECOND,
                    CreatureSleepFixtures.variable(MiscType.GAMBLING_MODIFY_CREATURE_MONEY_MONEY_PER_SECOND, -10));
            settings.put(MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND,
                    CreatureSleepFixtures.variable(MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND, 100));
            settings.put(MiscType.MODIFY_ANGER_OF_CREATURE_IN_LAIR_PER_SECOND,
                    CreatureSleepFixtures.variable(MiscType.MODIFY_ANGER_OF_CREATURE_IN_LAIR_PER_SECOND, -550));
            settings.put(MiscType.MODIFY_ANGER_IN_COMPANY_OF_HATED_CREATURES_PER_SECOND,
                    CreatureSleepFixtures.variable(MiscType.MODIFY_ANGER_IN_COMPANY_OF_HATED_CREATURES_PER_SECOND, 150));
            settings.put(MiscType.CANNOT_SLEEP_MODIFY_CREATURE_HEALTH_PER_SECOND,
                    CreatureSleepFixtures.variable(MiscType.CANNOT_SLEEP_MODIFY_CREATURE_HEALTH_PER_SECOND, 0));
            settings.put(MiscType.GUARD_ROOM_REPORTING_DISTANCE_TILES,
                    CreatureSleepFixtures.variable(MiscType.GUARD_ROOM_REPORTING_DISTANCE_TILES, 7));
            settings.put(MiscType.WORKER_FULL_GOLD_MARGIN, CreatureSleepFixtures.variable(MiscType.WORKER_FULL_GOLD_MARGIN, 340));
            settings.put(MiscType.IMP_IDLE_DELAY_BEFORE_REEVALUATION_SECONDS,
                    CreatureSleepFixtures.variable(MiscType.IMP_IDLE_DELAY_BEFORE_REEVALUATION_SECONDS, 1));
            IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (method, args) -> switch (method) {
                case "getSensedEntities" -> sensed;
                case "hasLineOfSight" -> clearSight;
                case "getEntityLocation" -> null; // Not on a Hero Lair
                case "getBlockingDoor" -> null;
                case "getEntitiesInLocation" -> {
                    List<EntityId> here = new java.util.ArrayList<>(args.length == 1 ? onTile : List.of());
                    Point tile = args.length == 1 ? (Point) args[0] : new Point((int) args[0], (int) args[1]);
                    sensed.stream()
                            .filter(other -> WorldUtils.vectorToPoint(data.getComponent(other, Position.class).position).equals(tile))
                            .forEach(here::add);
                    yield here;
                }
                default -> throw new UnsupportedOperationException(method);
            });
            IKwdFile kwd = proxy(IKwdFile.class, (method, args) -> switch (method) {
                case "getCreature" -> (short) args[0] == 99
                        ? CombatCreatureFixtures.fighter((short) 99, Creature.FightStyle.BLITZER) : definition;
                case "getImp" -> CreatureSleepFixtures.worker();
                case "getGameLevel" -> CreatureSleepFixtures.level(4);
                case "getRoomById" -> new Room();
                case "getVariables" -> settings;
                default -> throw new UnsupportedOperationException(method);
            });
            ILevelInfo levelInfo = proxy(ILevelInfo.class, (method, args) -> switch (method) {
                case "getLevelData" -> kwd;
                case "getPlayer" -> keeper;
                default -> throw new UnsupportedOperationException(method);
            });
            ICreaturesController[] creaturesController = new ICreaturesController[1];
            creaturesController[0] = proxy(ICreaturesController.class, (method, args) -> switch (method) {
                case "isValidEntity" -> data.getComponent((EntityId) args[0], Position.class) != null;
                case "createController" -> guards.containsKey(args[0]) ? guards.get(args[0]) : proxy(ICreatureController.class, (method2, args2) -> switch (method2) {
                    case "getEntityId" -> args[0];
                    case "isWorker" -> false;
                    case "checkSurroundings" -> {
                        new CreatureController((EntityId) args[0], data, definition, null, taskManager, () -> time,
                                settings, creaturesController[0], lookup, map, levelInfo, null, null, eventService).checkSurroundings();
                        yield null;
                    }
                    case "convertCreature" -> {
                        new CreatureController((EntityId) args[0], data, definition, null, taskManager, () -> time,
                                settings, creaturesController[0], lookup, map, levelInfo, null, null, eventService).convertCreature((Short) args2[0]);
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException(method2);
                });
                default -> throw new UnsupportedOperationException(method);
            });
            INavigationService navigation = proxy(INavigationService.class, (method, args) -> switch (method) {
                case "findPath" -> walkable.test((Point) args[1]) ? new DefaultGraphPath<>() : null;
                case "isReachable" -> walkable.test((Point) args[1]);
                case "findRandomAccessibleTile" -> null;
                default -> throw new UnsupportedOperationException(method);
            });
            IObjectsController objects = proxy(IObjectsController.class, (method, args) -> switch (method) {
                case "createController" -> proxy(IObjectController.class, (method2, args2) -> switch (method2) {
                    case "getType" -> ObjectType.GOLD;
                    case "getEntityId" -> args[0];
                    case "remove" -> {
                        data.removeEntity((EntityId) args[0]);
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException(method2);
                });
                default -> throw new UnsupportedOperationException(method);
            });
            creatures = creaturesController[0];
            guardController = id -> new CreatureController(id, data, kwd.getCreature((short) 99), navigation, taskManager,
                    () -> time, settings, creatures, lookup, map, levelInfo, objects, null, eventService);
            controllers = () -> new CreatureController(entity, data, definition, navigation, taskManager, () -> time,
                    settings, creaturesController[0], lookup, map, levelInfo, objects, null, eventService);
            controller = controllers.get();
            sleepSystem = new CreatureSleepSystem(data, kwd, () -> time);
            moodSystem = new CreatureMoodSystem(data, kwd, List.of(), () -> time, settings, null);
            healthSystem = new HealthSystem(data, lookup, settings, null, null, List.of(), map, () -> time, eventService);
        }

        Task task(long id, TaskType type) {
            return proxy(Task.class, (method, args) -> switch (method) {
                case "getId" -> id;
                case "getTaskType" -> type;
                case "isValid" -> true;
                case "moveToOtherSpot" -> false;
                case "getTarget" -> {
                    targetQueries++;
                    yield new Vector2f(3, 4);
                }
                case "getWorkPosition" -> workPosition;
                case "isFaceTarget" -> faceTarget != null;
                case "getFaceLocation" -> faceTarget;
                case "executeTask" -> {
                    executions++;
                    yield null;
                }
                case "getTaskTarget", "getTaskLocation" -> null;
                case "unassign" -> { oldJobUnassignments++; yield null; }
                default -> throw new UnsupportedOperationException(method);
            });
        }

        void startWork(TaskType type) {
            Task job = task(-1, type);
            tasks.put(-1L, job);
            data.setComponent(entity, new TaskComponent(-1, null, null, type, 0, false));
            data.setComponent(entity, new CreatureAi(0, CreatureState.WORK, (short) 6));
            controller.getStateMachine().changeState(CreatureState.WORK);
        }

        EntityId goldPile(int gold) {
            EntityId pile = data.createEntity();
            data.setComponents(pile, new ObjectComponent((short) 1, ObjectType.GOLD), new Gold(gold, 2000));
            onTile = List.of(pile);
            return pile;
        }

        EntityId meleeTarget() {
            EntityId target = data.createEntity();

            // In front of the creature: DK II only swings at a target it faces (0x45F030)
            data.setComponents(target, new Position(0, new Vector3f(3, WorldUtils.FLOOR_HEIGHT, 4.5f)), new Health(500, 500));
            data.setComponent(entity, new CreatureMeleeAttack(0, 30, 1.2f, 1));
            controller.getStateMachine().changeState(CreatureState.FIGHT);
            return target;
        }

        void sleepNow() {
            controller.sleep();
            controller.processTick(0); // Publish the transition as the normal AI tick does.
        }

        void tick() {
            time += .25;
            sleepSystem.processTick(.25f);
            moodSystem.processTick(.25f);
            healthSystem.processTick(.25f);
            controller.processTick(.25f);
        }

        int health() { return data.getComponent(entity, Health.class).health; }
        CreatureSleep sleep() { return data.getComponent(entity, CreatureSleep.class); }

        /**
         * A neutral creature with sight 4 on the keeper's creature's row, that
         * finds the keeper's creature when it looks around
         */
        EntityId neutral(int x) {
            EntityId neutral = data.createEntity();
            CreatureComponent component = new CreatureComponent();
            component.creatureId = 6;
            data.setComponents(neutral, component, new Health(1000, 1000), new Owner(Player.NEUTRAL_PLAYER_ID, Player.NEUTRAL_PLAYER_ID),
                    new Position(0, new Vector3f(x, WorldUtils.FLOOR_HEIGHT, 4)), new CreatureAi(0, CreatureState.IDLE, (short) 6), new Fearless(),
                    new Gold(0, 100), new CreatureMood(0, 0, 0, 0, 0, 0), new Senses(4, 4));
            sensed = Set.of(entity);
            return neutral;
        }
        CreatureState state() { return controller.getStateMachine().getCurrentState(); }

        @Override public void close() {
            sleepSystem.stop();
            moodSystem.stop();
            healthSystem.stop();
            fall.stop();
            data.close();
        }
    }

    @FunctionalInterface
    private interface Invocation { Object call(String method, Object[] args); }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Invocation call) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (object, method, args) -> switch (method.getName()) {
                    case "toString" -> type.getSimpleName();
                    case "hashCode" -> System.identityHashCode(object);
                    case "equals" -> object == args[0];
                    default -> call.call(method.getName(), args);
                });
    }
}
