/*
 * Copyright (C) 2014-2015 OpenKeeper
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
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.Entity;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.PortalGemEffectFixtures;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.VisualEffect;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An effect on a model, like the stars over a stunned creature, goes with the
 * model
 */
class RemovedModelEffectTest {

    // The effect that is in the test level
    private static final int EFFECT_ID = 257;

    @Test
    void effectEndsWithItsModel() throws Exception {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> method.getName().equals("getGameLevel") ? new GameLevel() : null);
        SimpleApplication app = new SimpleApplication() {
            @Override
            public void simpleInitApp() {
            }
        };
        AppStateManager stateManager = new AppStateManager(app);
        EffectManagerState effects = new EffectManagerState(PortalGemEffectFixtures.level(), PortalGemEffectFixtures.assets());
        stateManager.attach(effects);
        Node scene = new Node();
        Node pickedUp = new Node();
        Node other = new Node();
        scene.attachChild(pickedUp);
        scene.attachChild(other);
        VisualEffect pickedUpEffect = loadEffect(effects, pickedUp);
        VisualEffect otherEffect = loadEffect(effects, other);

        DefaultEntityData entityData = new DefaultEntityData();
        try {
            PlayerEntityViewState view = new PlayerEntityViewState(kwdFile, null, entityData, (short) 3, null, scene, effects);
            view.initialize(stateManager, app);
            var removeModel = PlayerEntityViewState.class.getDeclaredMethod("removeModel", Spatial.class, Entity.class);
            removeModel.setAccessible(true);
            removeModel.invoke(view, pickedUp, entityData.getEntity(entityData.createEntity()));
            view.cleanup();
        } finally {
            entityData.close();
        }

        assertFalse(pickedUpEffect.update(0.1f));
        assertTrue(otherEffect.update(0.1f));
    }

    /**
     * On a node of its own on the model, like the stars
     */
    private static VisualEffect loadEffect(EffectManagerState effects, Node model) {
        Node node = new Node();
        model.attachChild(node);
        return effects.load(node, null, EFFECT_ID, false);
    }
}
