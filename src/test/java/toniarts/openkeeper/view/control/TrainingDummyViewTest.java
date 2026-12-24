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
import com.simsilica.es.EntityId;
import com.simsilica.es.WatchedEntity;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.DummyRecoil;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.ObjectViewState.GameObjectAnimState;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainingDummyViewTest {

    /**
     * The recoil lasts 0.67 seconds, the dummy stands upright again on the next
     * game turn. A second round until then would be cut off as it leans over
     */
    @Test
    void recoilWaitsOnItsLastFrame() {
        EntityData entityData = new DefaultEntityData();
        EntityId dummy = entityData.createEntity();
        GameObject object = GameObjectFixtures.gameObject((short) 14, new ArtResource("Dummy", ArtResource.ArtResourceType.MESH));
        ObjectViewState state = new ObjectViewState((short) 14, GameObject.State.NONE, GameObjectAnimState.MESH_RESOURCE, true);
        ObjectViewControl control = new ObjectViewControl(dummy, entityData, object, state, null, null);
        assertFalse(control.isHoldLastFrame());

        entityData.setComponent(dummy, new DummyRecoil(1));
        ((WatchedEntity) control.getEntity()).applyChanges();
        assertTrue(control.isHoldLastFrame());
    }
}
