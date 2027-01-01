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
package toniarts.openkeeper.game.logic;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.event.GameEventService;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FrozenEffectSystemTest {

    private double gameTime = 0;

    @Test
    void frozenCreatureGivesOffItsEffectEvery16thTickBeforeItThaws() {
        DefaultEntityData entityData = new DefaultEntityData();
        List<String> effects = new ArrayList<>();
        GameEventService events = (GameEventService) Proxy.newProxyInstance(GameEventService.class.getClassLoader(),
                new Class<?>[]{GameEventService.class}, (proxy, method, args) -> {
                    effects.add(gameTime + ": " + args[0] + " at " + args[1] + " " + args[2]);
                    return null;
                });
        FrozenEffectSystem system = new FrozenEffectSystem(entityData, () -> gameTime, 4, events);
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new Frozen(0, 10), new Position(1, new Vector3f(3, 1, 4)));

        for (int turn = 0; turn <= 60; turn++) {
            gameTime = turn / 4.0;
            system.processTick(0.25f);
            if (turn == 40) {
                entityData.removeComponent(creature, Frozen.class);
            }
        }

        // With 32, 16 and no ticks left
        String effect = 114 + " at " + new Vector3f(3, 1, 4) + " " + 1f;
        assertEquals(List.of("2.0: " + effect, "6.0: " + effect, "10.0: " + effect), effects);
    }
}
