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
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureFall;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.tools.convert.map.Creature;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * What the {@link CreatureViewSystem} shows of a frozen creature
 */
class FrozenCreatureViewTest {

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final CreatureViewSystem system = new CreatureViewSystem(entityData, null);
    private final EntityId creature = entityData.createEntity();

    @Test
    void frozenCreatureStandsStill() {
        freeze(CreatureState.MELEE_ATTACK);

        assertEquals(Creature.AnimationType.STAND_STILL, shownAnimation());
    }

    @Test
    void knockedOutCreatureFallsAllTheSame() {
        freeze(CreatureState.STUNNED);
        entityData.setComponent(creature, new Unconscious());

        assertEquals(Creature.AnimationType.DIE, shownAnimation());
    }

    @Test
    void droppedCreatureFallsAllTheSame() {
        freeze(CreatureState.STUNNED);
        entityData.setComponent(creature, new CreatureFall(CreatureFall.FallType.DROPPED));

        assertEquals(Creature.AnimationType.FALLBACK, shownAnimation());
    }

    private void freeze(CreatureState state) {
        entityData.setComponents(creature, new CreatureViewState((short) 1, 0, Creature.AnimationType.MELEE_ATTACK),
                new Position(0, new Vector3f()), new CreatureAi(0, state, (short) 1), new Frozen(0, 10));
    }

    private Creature.AnimationType shownAnimation() {
        system.processTick(1);
        return entityData.getComponent(creature, CreatureViewState.class).state;
    }
}
