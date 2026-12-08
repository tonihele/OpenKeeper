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

import com.badlogic.gdx.ai.fsm.StateMachine;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CasinoBigWinner;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.GamblingAfterPay;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.task.ITaskManager;
import toniarts.openkeeper.game.task.Task;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.CasinoVariableFixtures;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.game.event.ServerEventFixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An idle creature that could not start a job wants to gamble when it holds
 * more gold than the stake of the Casino's money mode, as in the original
 */
@SuppressWarnings("unchecked")
class CreatureGamblingTest {

    private final EntityData entityData = new DefaultEntityData();
    private final Map<MiscType, MiscVariable> gameSettings = new EnumMap<>(MiscType.class);
    private int drinkAssignments = 0;
    private int gamblingAttempts = 0;
    private final Map<Object, TaskType> taskTypes = new java.util.HashMap<>();

    @Test
    void creatureWithMoreGoldThanTheStakeGoesGambling() {
        assertTrue(creature(Player.KEEPER1_ID, false, 9).goGambling());
        assertEquals(1, drinkAssignments);
    }

    @Test
    void creatureWithTheStakeOrLessStaysAway() {
        assertFalse(creature(Player.KEEPER1_ID, false, 8).goGambling());
        assertEquals(0, drinkAssignments);
    }

    @Test
    void workersAndHeroesDoNotGamble() {
        assertFalse(creature(Player.KEEPER1_ID, true, 500).goGambling());
        assertFalse(creature(Player.GOOD_PLAYER_ID, false, 500).goGambling());
        assertEquals(0, drinkAssignments);
    }

    @Test
    void creatureThatTookItsPayLeavesTrainingToGamble() {
        ICreatureController creature = creature(Player.KEEPER1_ID, false, 500);
        onTask(creature, TaskType.TRAIN);
        entityData.setComponent(creature.getEntityId(), new GamblingAfterPay());

        assertTrue(creature.goGamblingAfterPay());
        assertEquals(1, drinkAssignments);
        assertNull(entityData.getComponent(creature.getEntityId(), GamblingAfterPay.class));
    }

    @Test
    void creatureThatTookItsPayKeepsToWorkItHasToSeeThrough() {
        ICreatureController creature = creature(Player.KEEPER1_ID, false, 500);
        onTask(creature, TaskType.GO_TO_SLEEP);
        entityData.setComponent(creature.getEntityId(), new GamblingAfterPay());

        assertFalse(creature.goGamblingAfterPay());
        assertEquals(0, drinkAssignments);
        assertNull(entityData.getComponent(creature.getEntityId(), GamblingAfterPay.class));
    }

    @Test
    void creatureThatDidNotTakePayDoesNotGambleFromItsTask() {
        ICreatureController creature = creature(Player.KEEPER1_ID, false, 500);
        onTask(creature, TaskType.TRAIN);

        assertFalse(creature.goGamblingAfterPay());
        assertEquals(0, drinkAssignments);
    }

    @Test
    void bigWinnerDoesNotGoGamblingAgain() {
        ICreatureController creature = creature(Player.KEEPER1_ID, false, 500);
        entityData.setComponent(creature.getEntityId(), new CasinoBigWinner(240, 1000, 0));

        assertFalse(creature.goGambling());
        assertEquals(0, drinkAssignments);
    }

    @Test
    void idleCreatureWithoutWorkGoesGambling() {
        assertEquals(CreatureState.WORK, enterIdle(false));
        assertEquals(1, gamblingAttempts);
    }

    @Test
    void idleCreatureWorksBeforeItGambles() {
        assertEquals(CreatureState.WORK, enterIdle(true));
        assertEquals(0, gamblingAttempts);
    }

    private CreatureState enterIdle(boolean workAvailable) {
        AtomicReference<CreatureState> currentState = new AtomicReference<>(CreatureState.IDLE);
        StateMachine<ICreatureController, CreatureState> stateMachine = (StateMachine<ICreatureController, CreatureState>) Proxy.newProxyInstance(
                StateMachine.class.getClassLoader(), new Class<?>[]{StateMachine.class}, (proxy, method, args) -> {
                    if (method.getName().equals("changeState")) {
                        currentState.set((CreatureState) args[0]);
                    }
                    return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
                });
        ICreatureController creature = (ICreatureController) Proxy.newProxyInstance(
                ICreatureController.class.getClassLoader(), new Class<?>[]{ICreatureController.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "findWork" -> {
                        ((Consumer<Boolean>) args[0]).accept(workAvailable);
                        yield null;
                    }
                    case "goGambling" -> {
                        gamblingAttempts++;
                        yield true;
                    }
                    case "getStateMachine" -> stateMachine;
                    default -> method.getReturnType() == boolean.class ? Boolean.FALSE : null;
                });

        CreatureState.IDLE.enter(creature);

        return currentState.get();
    }

    @Test
    void tiredGamblerLeavesTheCasinoForItsLair() {
        Task gamble = (Task) Proxy.newProxyInstance(Task.class.getClassLoader(), new Class<?>[]{Task.class},
                (proxy, method, args) -> method.getName().equals("getTaskType") ? TaskType.GAMBLE : null);
        AtomicBoolean wentToSleep = new AtomicBoolean();
        ICreatureController creature = (ICreatureController) Proxy.newProxyInstance(
                ICreatureController.class.getClassLoader(), new Class<?>[]{ICreatureController.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getAssignedTask" -> gamble;
                    case "hasLair", "isNeedForSleep" -> true;
                    case "goToSleep" -> {
                        wentToSleep.set(true);
                        yield true;
                    }
                    case "executeAssignedTask" -> throw new AssertionError("kept gambling");
                    default -> method.getReturnType() == boolean.class ? Boolean.FALSE : null;
                });

        CreatureState.WORK.update(creature);

        assertTrue(wentToSleep.get());
    }

    private void onTask(ICreatureController creature, TaskType type) {
        taskTypes.put(1L, type);
        entityData.setComponent(creature.getEntityId(), new TaskComponent(1, null, null, type, 0.0f, false));
    }

    private ICreatureController creature(short owner, boolean worker, int gold) {
        gameSettings.put(MiscType.GAMBLING_MODIFY_CREATURE_MONEY_MONEY_PER_SECOND,
                CasinoVariableFixtures.miscVariable(MiscType.GAMBLING_MODIFY_CREATURE_MONEY_MONEY_PER_SECOND, -8));
        EntityId id = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.worker = worker;
        entityData.setComponents(id, creatureComponent, new Owner(owner, owner), new Gold(gold, 1000));
        ITaskManager taskManager = (ITaskManager) Proxy.newProxyInstance(
                ITaskManager.class.getClassLoader(), new Class<?>[]{ITaskManager.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getTaskById")) {
                        return Proxy.newProxyInstance(Task.class.getClassLoader(), new Class<?>[]{Task.class}, (p, m, a) -> m.getName().equals("getTaskType") ? taskTypes.get(args[0]) : null);
                    }
                    if (method.getName().equals("assignTask") && args[1] == Creature.JobType.DRINK) {
                        drinkAssignments++;
                        return true;
                    }
                    return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
                });
        return new CreatureController(id, entityData, null, null, taskManager, null, gameSettings, null, null, null, null, null, null, null, ServerEventFixtures.startedDispatcher());
    }
}
