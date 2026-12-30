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

import com.jme3.asset.DesktopAssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Box;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.utils.AssetUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.tools.convert.map.GameObjectFixtures.gameObject;

/**
 * The steps and the arches of the dungeon heart fade in when they show up
 */
class HeartFadeInTest {

    private static final short ARCHES = FiveByFiveRotatedController.OBJECT_ARCHES_ID;

    private final Node model = new Node();
    private final Geometry geometry = new Geometry("stone", new Box(1, 1, 1));

    @BeforeEach
    void setUp() {
        geometry.setMaterial(new Material(new DesktopAssetManager(true), "Common/MatDefs/Misc/Unshaded.j3md"));

        // Keeps the synthetic model when the state changes
        geometry.setUserData(AssetUtils.USER_DATA_KEY_REMOVABLE, false);
        model.attachChild(geometry);
    }

    @Test
    void archesFadeInOverTwoSeconds() {
        ObjectViewControl control = control(ARCHES, false);

        control.setTargetState(state(ARCHES, true));
        assertEquals(0f, opacity());
        assertEquals(BlendMode.Alpha, blendMode());

        control.controlUpdate(0.5f);
        control.controlUpdate(0.5f);
        assertEquals(0.5f, opacity(), 1e-4f);

        control.controlUpdate(1.1f);
        assertTrue(model.getLocalMatParamOverrides().isEmpty());
        assertEquals(BlendMode.Off, blendMode());
    }

    @Test
    void archesOfAHeartAlreadyBuiltDoNot() {
        ObjectViewControl control = control(ARCHES, true);

        control.setTargetState(new ObjectViewState(ARCHES, GameObject.State.DO_NOTHING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true));

        assertTrue(model.getLocalMatParamOverrides().isEmpty());
    }

    @Test
    void otherObjectsShowUpAtOnce() {
        ObjectViewControl control = control((short) 1, false);

        control.setTargetState(state((short) 1, true));

        assertTrue(model.getLocalMatParamOverrides().isEmpty());
    }

    private ObjectViewControl control(short objectId, boolean visible) {
        DefaultEntityData entityData = new DefaultEntityData();
        EntityId entityId = entityData.createEntity();
        ObjectViewControl control = new ObjectViewControl(entityId, entityData, gameObject("Synthetic", objectId, 0),
                state(objectId, visible), null, null);
        model.addControl(control);
        return control;
    }

    private static ObjectViewState state(short objectId, boolean visible) {
        return new ObjectViewState(objectId, null, ObjectViewState.GameObjectAnimState.MESH_RESOURCE, visible);
    }

    private float opacity() {
        return (float) model.getLocalMatParamOverrides().get(0).getValue();
    }

    private BlendMode blendMode() {
        return geometry.getMaterial().getAdditionalRenderState().getBlendMode();
    }
}
