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
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A creature rising from its grave does nothing else until its rising animation
 * has played (DKII.EXE 0x45A200).
 */
@SuppressWarnings("unchecked")
class CreatureRisingTest {

    @Test
    void risingEndsWhenTheAnimationHasPlayed() {
        boolean[] timeUp = new boolean[1];
        List<CreatureState> states = new ArrayList<>();
        StateMachine<ICreatureController, CreatureState> stateMachine = (StateMachine<ICreatureController, CreatureState>) Proxy.newProxyInstance(
                StateMachine.class.getClassLoader(), new Class<?>[]{StateMachine.class}, (proxy, method, args) -> {
                    if (method.getName().equals("changeState")) {
                        states.add((CreatureState) args[0]);
                    }
                    return null;
                });
        ICreatureController creature = (ICreatureController) Proxy.newProxyInstance(
                ICreatureController.class.getClassLoader(), new Class<?>[]{ICreatureController.class}, (proxy, method, args) -> {
                    if (method.getName().equals("isStateTimeExceeded")) {
                        return timeUp[0];
                    }
                    return method.getName().equals("getStateMachine") ? stateMachine : null;
                });

        CreatureState.RISING.update(creature);
        assertEquals(List.of(), states);

        timeUp[0] = true;
        CreatureState.RISING.update(creature);
        assertEquals(List.of(CreatureState.IDLE), states);
    }
}
