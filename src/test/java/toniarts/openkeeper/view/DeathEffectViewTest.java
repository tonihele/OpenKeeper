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
package toniarts.openkeeper.view;

import com.jme3.app.SimpleApplication;
import com.jme3.app.state.AppStateManager;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.view.control.IEntityViewControl;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.VisualEffect;

import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * A dying creature's blood pool goes on the floor under its head, like DK II
 * (DKII.EXE 0x487C70)
 */
class DeathEffectViewTest {

    private static final int BLOOD_POOL_EFFECT_ID = 140;

    @Test
    void bloodPoolIsOnTheFloorUnderTheHead() throws Exception {
        Node creature = new Node();
        creature.setLocalTranslation(10, 0.25f, 20);
        Node animation = new Node();
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, new float[]{0, 0, 0, 0.5f, 0.1f, -0.25f});
        animation.attachChild(new Geometry("Body", mesh));
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 5000, "0 1");
        creature.attachChild(animation);
        creature.updateGeometricState();

        Map<Integer, Vector3f> effects = showDeathEffects(creature, 0);

        assertEquals(Map.of(BLOOD_POOL_EFFECT_ID, new Vector3f(10.5f, 0.25f, 19.75f)), effects);
    }

    @Test
    void withoutAHeadPointTheBloodPoolIsWhereTheCreatureIs() throws Exception {
        Node creature = new Node();
        creature.setLocalTranslation(10, 0.25f, 20);
        creature.updateGeometricState();

        Map<Integer, Vector3f> effects = showDeathEffects(creature, 0);

        assertEquals(Map.of(BLOOD_POOL_EFFECT_ID, new Vector3f(10, 0.25f, 20)), effects);
    }

    @Test
    void ownDeathEffectIsWhereTheCreatureIs() throws Exception {
        Node creature = new Node();
        creature.setLocalTranslation(10, 0.25f, 20);
        creature.updateGeometricState();

        Map<Integer, Vector3f> effects = showDeathEffects(creature, 226);

        assertEquals(new Vector3f(10, 0.25f, 20), effects.get(226));
    }

    private Map<Integer, Vector3f> showDeathEffects(Node creature, int deathEffectId) throws Exception {
        var data = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (p, m, a) -> m.getName().equals("getGameLevel") ? new GameLevel() : null);
        var control = (IEntityViewControl) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IEntityViewControl.class}, (p, m, a) -> switch (m.getName()) {
                    case "getDeathEffectId" -> deathEffectId;
                    case "getOwnerId" -> (short) 3;
                    default -> null;
                });
        Map<Integer, Vector3f> effects = new LinkedHashMap<>();
        var effectManager = new EffectManagerState(data, null) {
            @Override
            public VisualEffect load(Node node, Vector3f location, int effectId, boolean infinite, short ownerId) {
                assertFalse(infinite);
                if (effectId != 0) {
                    effects.put(effectId, location.clone());
                }
                return null;
            }
        };
        var app = new SimpleApplication() {
            @Override
            public void simpleInitApp() {
            }
        };
        var states = new AppStateManager(app);
        states.attach(effectManager);
        var entities = new DefaultEntityData();
        try {
            var view = new PlayerEntityViewState(data, null, entities, (short) 3, null, new Node(), effectManager);
            var show = PlayerEntityViewState.class.getDeclaredMethod("showDeathEffects", Spatial.class, IEntityViewControl.class);
            show.setAccessible(true);
            view.initialize(states, app);
            try {
                show.invoke(view, creature, control);
            } finally {
                view.cleanup();
            }
        } finally {
            entities.close();
        }
        return effects;
    }
}
