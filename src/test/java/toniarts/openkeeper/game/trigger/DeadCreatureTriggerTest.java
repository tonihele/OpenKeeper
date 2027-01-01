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
package toniarts.openkeeper.game.trigger;

import com.badlogic.gdx.ai.fsm.StateMachine;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.trigger.creature.CreatureTriggerControl;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.TriggerAction.ActionType;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A creature's script tree stops with the creature, like in DK II where the
 * tree is walked from the creature's own update (0x488930). Level 12 has heroes
 * with "when Flag 1 = 3, Set Objective", a hero that had died before the flag
 * was set broke the whole level script on every tick
 */
class DeadCreatureTriggerTest {

    private boolean dead = false;
    private final List<String> calls = new ArrayList<>();

    @Test
    void setObjectiveIsNotRunForCreatureThatIsGone() {
        CreatureTriggerControl control = createControl();
        TriggerActionData action = new TriggerActionData(2, null, ActionType.SET_OBJECTIVE);
        action.setUserData("playerId", (short) 3);
        action.setUserData("type", (short) Thing.HeroParty.Objective.KILL_PLAYER.getValue());
        action.setUserData("actionPointId", 0);
        control.root.attachChild(action);

        // A dead creature has lost its components, asking for its owner throws
        dead = true;
        control.update(1);
        control.update(1);

        assertEquals(List.of(), calls);
        assertTrue(action.isEnabled());
    }

    @Test
    void setObjectiveIsRunForLivingHero() {
        CreatureTriggerControl control = createControl();
        TriggerActionData action = new TriggerActionData(2, null, ActionType.SET_OBJECTIVE);
        action.setUserData("playerId", (short) 3);
        action.setUserData("type", (short) Thing.HeroParty.Objective.KILL_PLAYER.getValue());
        action.setUserData("actionPointId", 0);
        control.root.attachChild(action);

        control.update(1);

        // It leaves its work, a guard its post, for the objective (DKII.EXE 0x49AC80)
        assertEquals(List.of("setObjectiveTargetPlayerId", "setObjective", "changeState IDLE"), calls);
    }

    private CreatureTriggerControl createControl() {
        IKwdFile kwd = proxy(IKwdFile.class, (p, m, a) -> Map.of(1, new TriggerGeneric(null)));
        ILevelInfo level = proxy(ILevelInfo.class, (p, m, a) -> kwd);
        StateMachine<?, ?> stateMachine = proxy(StateMachine.class, (p, m, a) -> switch (m.getName()) {
            case "getCurrentState" ->
                CreatureState.WORK;
            default -> {
                calls.add(m.getName() + " " + a[0]);
                yield null;
            }
        });
        ICreatureController creature = proxy(ICreatureController.class, (p, m, a) -> switch (m.getName()) {
            case "isDead" ->
                dead;
            case "getOwnerId" -> {
                if (dead) {
                    throw new NullPointerException("owner is null");
                }
                yield Player.GOOD_PLAYER_ID;
            }
            case "isImprisoned", "isUnconscious" ->
                false;
            case "getStateMachine" ->
                stateMachine;
            default -> {
                calls.add(m.getName());
                yield null;
            }
        });
        IGameController game = proxy(IGameController.class, (p, m, a) -> null); // No player controllers
        CreatureTriggerControl control = new CreatureTriggerControl(game, level, null, null, null, 1, Player.GOOD_PLAYER_ID, null, false);
        AbstractThingTriggerControl<ICreatureController> thingControl = control;
        thingControl.setThing(creature);
        return control;
    }

    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
