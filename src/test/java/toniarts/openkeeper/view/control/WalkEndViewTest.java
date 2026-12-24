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
package toniarts.openkeeper.view.control;

import com.badlogic.gdx.math.Vector2;
import com.jme3.scene.Node;
import com.simsilica.es.EntityId;
import com.simsilica.es.WatchedEntity;
import com.simsilica.es.base.DefaultEntityData;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WalkEndViewTest {

    /**
     * DK II stops repeating the walk 0.35 tiles before the end of the way
     * (0x470C80), but not in the cage of a Prison
     */
    @Test
    void theWalkGoesOnToItsEndPartNearTheEndOfTheWay() {
        DefaultEntityData entityData = new DefaultEntityData();
        EntityId creature = entityData.createEntity();
        entityData.setComponent(creature, new Navigation(new Point(2, 3), null, List.of(new Vector2(1, 3), new Vector2(2, 3))));
        CreatureViewControl control = new CreatureViewControl(creature, entityData, new Creature(), null, null, null, null);
        Node model = new Node();
        model.addControl(control);
        control.currentState = Creature.AnimationType.WALK;
        control.setTargetState(Creature.AnimationType.WALK);

        model.setLocalTranslation(1.64f, 0, 3);
        assertFalse(control.isStopAnimation());
        model.setLocalTranslation(1.66f, 0, 3);
        assertTrue(control.isStopAnimation());

        entityData.setComponent(creature, new CreatureAi(0, CreatureState.IMPRISONED, (short) 1));
        ((WatchedEntity) control.getEntity()).applyChanges();
        assertFalse(control.isStopAnimation());
    }

}
