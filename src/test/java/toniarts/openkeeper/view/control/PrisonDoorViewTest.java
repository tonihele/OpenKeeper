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

import com.simsilica.es.EntityData;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.ObjectViewState.GameObjectAnimState;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.GameObject;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.tools.convert.map.GameObjectFixtures.gameObject;

class PrisonDoorViewTest {

    @Test
    void theDoorStaysWhereItsAnimationTookIt() {
        assertTrue(control(new ObjectViewState((short) 109, GameObject.State.PRISON_DOOR_OPEN,
                GameObjectAnimState.MESH_RESOURCE, true)).isHoldLastFrame());
    }

    /**
     * The hand shows what it holds with an empty view state
     */
    @Test
    void anObjectInTheHandKeepsPlayingItsAnimation() {
        ObjectViewControl chicken = control(new ObjectViewState());

        assertDoesNotThrow(chicken::onAnimationCycleDone);
        assertFalse(chicken.isHoldLastFrame());
    }

    private static ObjectViewControl control(ObjectViewState state) {
        EntityData entityData = new DefaultEntityData();
        return new ObjectViewControl(entityData.createEntity(), entityData,
                gameObject((short) 9, new ArtResource("Mesh", ArtResource.ArtResourceType.ANIMATING_MESH)), state, null, null);
    }
}
