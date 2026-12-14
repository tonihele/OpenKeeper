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
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureRising;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A creature rising from its grave makes a sound every 3 seconds from the
 * start of the state, the first one at 3 seconds (DKII.EXE 0x45A200), and
 * does nothing else until its rising animation has played.
 */
@SuppressWarnings("unchecked")
class CreatureRisingTest {

    private static final double START = 100;

    private double now = START;

    private final EntityData entityData = new DefaultEntityData();
    private final EntityId entity = entityData.createEntity();

    @Test
    void risingCreatureMakesASoundEvery3SecondsStartingAt3Seconds() {
        entityData.setComponent(entity, new CreatureAi(START, CreatureState.RISING, (short) 1));
        entityData.setComponent(entity, new Position(0f,new Vector3f(5, 0, 5)));
        entityData.setComponent(entity, new CreatureRising(0));
        CreatureController controller = controller();

        List<Integer> played = new ArrayList<>();
        for (int step = 0; step <= 75; step++) {
            now = START + step / 10.0;
            controller.playRisingSound();
            played.add(entityData.getComponent(entity, CreatureRising.class).soundsPlayed);
        }

        assertEquals(0, played.get(29)); // 2.9 s
        assertEquals(1, played.get(30)); // 3.0 s
        assertEquals(1, played.get(59)); // 5.9 s
        assertEquals(2, played.get(60)); // 6.0 s
        assertEquals(2, played.get(75)); // 7.5 s
    }

    @Test
    void risingEndsWhenTheAnimationHasPlayed() {
        boolean[] timeUp = new boolean[1];
        List<String> calls = new ArrayList<>();
        StateMachine<ICreatureController, CreatureState> stateMachine = (StateMachine<ICreatureController, CreatureState>) Proxy.newProxyInstance(
                StateMachine.class.getClassLoader(), new Class<?>[]{StateMachine.class}, (proxy, method, args) -> {
                    if (method.getName().equals("changeState")) {
                        calls.add("changeState " + args[0]);
                    }
                    return null;
                });
        ICreatureController creature = (ICreatureController) Proxy.newProxyInstance(
                ICreatureController.class.getClassLoader(), new Class<?>[]{ICreatureController.class}, (proxy, method, args) -> {
                    String name = method.getName();
                    if (name.equals("playRisingSound") || name.equals("endRising")) {
                        calls.add(name);
                    }
                    if (name.equals("isStateTimeExceeded")) {
                        return timeUp[0];
                    }
                    return name.equals("getStateMachine") ? stateMachine : null;
                });

        CreatureState.RISING.update(creature);
        timeUp[0] = true;
        CreatureState.RISING.update(creature);

        assertEquals(List.of("playRisingSound", "endRising", "changeState IDLE"), calls);
    }

    @Test
    void endingTheRisingRemovesTheComponent() {
        entityData.setComponent(entity, new CreatureRising(2));

        controller().endRising();

        assertNull(entityData.getComponent(entity, CreatureRising.class));
    }

    private CreatureController controller() {
        Creature creature = ShotFixtures.creature((short) 1, EnumSet.noneOf(Creature.CreatureFlag.class),
                EnumSet.noneOf(Creature.CreatureFlag3.class));
        ILevelInfo levelInfo = (ILevelInfo) Proxy.newProxyInstance(ILevelInfo.class.getClassLoader(),
                new Class<?>[]{ILevelInfo.class}, (proxy, method, args) -> null);
        return new CreatureController(entity, entityData, creature, null, null, () -> now, Map.of(), null, null, null, levelInfo, null, null, null);
    }
}
