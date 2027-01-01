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
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.logic.CreatureViewSystem;
import toniarts.openkeeper.tools.convert.map.CasinoVariableFixtures;
import toniarts.openkeeper.tools.convert.map.Creature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A new Vampire does nothing else until it has played its first idle animation
 * once (DKII.EXE 0x45A200).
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

    @Test
    void risingPlaysTheFirstIdleAnimationOnce() {
        short vampireId = 8;
        double[] time = new double[1];
        EntityData entityData = new DefaultEntityData();
        EntityId vampire = entityData.createEntity();
        entityData.setComponents(vampire, new CreatureAi(0, CreatureState.RISING, vampireId), new Position(0, new Vector3f()),
                new CreatureViewState(vampireId, 0, Creature.AnimationType.WALK));

        new CreatureViewSystem(entityData, null).processTick(0.25f);
        assertEquals(Creature.AnimationType.IDLE_1, entityData.getComponent(vampire, CreatureViewState.class).state);

        // The idle animation lasts a second here, and there is no entrance animation
        CreatureController controller = new CreatureController(vampire, entityData,
                CasinoVariableFixtures.creatureWithAnimations(vampireId, Creature.AnimationType.IDLE_1), null, null, () -> time[0],
                Map.of(), null, null, null, null, null, null, null);
        controller.getStateMachine().setInitialState(CreatureState.RISING);
        time[0] = 1;
        assertFalse(controller.isStateTimeExceeded());
        time[0] = 1.25;
        assertTrue(controller.isStateTimeExceeded());
    }
}
