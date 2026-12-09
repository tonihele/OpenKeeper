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
package toniarts.openkeeper.game.controller;

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CasinoBigWinner;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.data.ActionPoint;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.TaskManager;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.ActionPointFixtures;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.HERO;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.RIVAL;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_TERRAIN;

/**
 * The objectives of the heroes, and the winnings the keepers' gamblers collect
 */
class TaskManagerObjectivesWorldTest {

    private static final short KNIGHT = 22;

    private WorldHarness w;
    private GameWorldController world;
    private TaskManager taskManager;

    private void start(boolean treasury) {
        w = new WorldHarness();
        w.addCreature(KNIGHT);
        if (treasury) {
            w.fill(1, 1, 2, 1, TREASURY_TERRAIN, KEEPER);
            w.keepers.get(KEEPER).setDungeonHeartLocation(new Point(1, 1));
            w.playersById.put(KEEPER, WorldFixtures.player(KEEPER, 800));
        }
        w.fill(6, 7, 7, 7, TREASURY_TERRAIN, RIVAL);
        w.keepers.get(RIVAL).setDungeonHeartLocation(new Point(7, 7));
        w.actionPoints.put(4, new ActionPoint(ActionPointFixtures.actionPoint(4, 6, 6, 6, 6)));
        world = w.start();
        INavigationService navigation = WorldHarness.proxy(INavigationService.class, (method, args) -> switch (method.getName()) {
            case "isReachable", "isAccessible" -> true;
            case "findPath" -> new DefaultGraphPath<IMapTileInformation>();
            default -> WorldHarness.NOTHING;
        });
        taskManager = new TaskManager(w.entityData, world, world.getMapController(), world.getObjectsController(),
                world.getCreaturesController(), navigation, w.playerControllers.values(), w.levelInfo, w.positions(), w.settings);
    }

    private ICreatureController hero() {
        EntityId id = world.getCreaturesController().spawnCreature(KNIGHT, HERO, 1, new Vector2f(4, 4), ICreaturesController.SpawnType.ENTRANCE);
        w.positioned.add(id);
        return world.getCreaturesController().createController(id);
    }

    private TaskType taskOf(ICreatureController creature) {
        TaskComponent task = w.entityData.getComponent(creature.getEntityId(), TaskComponent.class);
        return task != null ? task.taskType : null;
    }

    @Test
    void heroesGoAfterTheKeeperTheyAreToKill() {
        start(false);
        ICreatureController hero = hero();
        hero.setObjectiveTargetPlayerId(RIVAL);

        assertTrue(taskManager.assignObjectiveTask(hero, Thing.HeroParty.Objective.KILL_PLAYER));

        assertNotNull(taskOf(hero));
    }

    @Test
    void withoutTheTargetKeeperNothingIsAssigned() {
        start(false);
        ICreatureController hero = hero();
        hero.setObjectiveTargetPlayerId((short) 90);

        assertFalse(taskManager.assignObjectiveTask(hero, Thing.HeroParty.Objective.KILL_PLAYER));
        assertFalse(taskManager.assignObjectiveTask(hero, Thing.HeroParty.Objective.WAIT));
        assertFalse(taskManager.assignObjectiveTask(hero, Thing.HeroParty.Objective.DESTROY_ROOMS));
    }

    @Test
    void heroesAreSentToTheirActionPointUntilThereIsNone() {
        start(false);
        ICreatureController hero = hero();
        assertFalse(taskManager.assignObjectiveTask(hero, Thing.HeroParty.Objective.SEND_TO_ACTION_POINT), "No waypoint set");

        hero.setObjectiveTargetActionPointId(99);
        assertFalse(taskManager.assignObjectiveTask(hero, Thing.HeroParty.Objective.SEND_TO_ACTION_POINT), "The level has no such point");

        hero.setObjectiveTargetActionPointId(4);
        assertTrue(taskManager.assignObjectiveTask(hero, Thing.HeroParty.Objective.SEND_TO_ACTION_POINT));
        assertNotNull(taskOf(hero));
    }

    @Test
    void heroesHuntTheCreaturesOfAKeeperAndStealGold() {
        start(true);
        world.getCreaturesController().spawnCreature(KNIGHT, RIVAL, 1, new Vector2f(5, 5), ICreaturesController.SpawnType.ENTRANCE);
        toniarts.openkeeper.game.logic.PlayerCreatureSystem creatureCounter = new toniarts.openkeeper.game.logic.PlayerCreatureSystem(
                w.entityData, w.kwd, w.playerControllers.values());
        creatureCounter.processTick(0.1f);
        ICreatureController hero = hero();
        hero.setObjectiveTargetPlayerId(RIVAL);

        assertTrue(taskManager.assignObjectiveTask(hero, Thing.HeroParty.Objective.KILL_CREATURES));

        ICreatureController thief = hero();
        thief.setObjectiveTargetPlayerId(KEEPER);
        thief.setObjective(Thing.HeroParty.Objective.STEAL_GOLD);
        assertTrue(taskManager.assignObjectiveTask(thief, Thing.HeroParty.Objective.STEAL_GOLD));
    }

    @Test
    void bigWinnersCollectTheirWinningsFromTheNearestTreasury() {
        start(true);
        ICreatureController gambler = new CreatureHelper().keeper();
        w.entityData.setComponent(gambler.getEntityId(), new CasinoBigWinner(0, 0, 0));

        assertTrue(taskManager.assignCollectWinningsTask(gambler));

        assertEquals(TaskType.COLLECT_WINNINGS, taskOf(gambler));
    }

    @Test
    void withoutAGoldRoomNothingIsCollected() {
        start(false);

        assertFalse(taskManager.assignCollectWinningsTask(new CreatureHelper().keeper()));
    }

    @Test
    void creatureWithAnotherTaskGetsTheNewOneAndTheOldIsLetGo() {
        start(false);
        ICreatureController worker = new CreatureHelper().imp();
        java.util.List<Boolean> results = new java.util.ArrayList<>();
        taskManager.addToUnemployedWorkerQueue(worker, results::add);
        taskManager.processUnemployedWorkerQueue();
        taskManager.processTick(0.1f);
        TaskComponent first = w.entityData.getComponent(worker.getEntityId(), TaskComponent.class);
        assertNotNull(first);

        w.entityData.setComponent(worker.getEntityId(), new TaskComponent(first.taskId + 1000, first.targetEntity, first.targetLocation,
                first.taskType, first.taskDuration, first.taskStarted));
        taskManager.processTick(0.1f);

        assertEquals(first.taskId + 1000, w.entityData.getComponent(worker.getEntityId(), TaskComponent.class).taskId);
    }

    private final class CreatureHelper {

        ICreatureController keeper() {
            EntityId id = world.getCreaturesController().spawnCreature(KNIGHT, KEEPER, 1, new Vector2f(4, 4), ICreaturesController.SpawnType.ENTRANCE);
            w.positioned.add(id);
            return world.getCreaturesController().createController(id);
        }

        ICreatureController imp() {
            EntityId id = world.getCreaturesController().spawnCreature((short) 1, KEEPER, 1, new Vector2f(4, 4), ICreaturesController.SpawnType.ENTRANCE);
            w.positioned.add(id);
            return world.getCreaturesController().createController(id);
        }
    }
}
