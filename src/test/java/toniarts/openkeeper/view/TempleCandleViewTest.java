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
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.room.TempleController;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.PortalGemEffectFixtures;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The candles of the Temple burn, like in DK II (DKII.EXE 0x4A29E0)
 */
class TempleCandleViewTest {

    // The effect that is in the test level
    private static final int EFFECT_ID = 257;

    private final EntityData entityData = new DefaultEntityData();
    private final Node rootNode = new Node();
    private boolean visible = true;

    @Test
    void candlesBurnWhileTheyAreThere() {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getGameLevel" -> new GameLevel();
                    case "getObject" -> GameObjectFixtures.objectWithEffect(((Number) args[0]).shortValue(), EFFECT_ID);
                    default -> null;
                });
        IFogOfWarInformation fogOfWar = (IFogOfWarInformation) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IFogOfWarInformation.class}, (proxy, method, args) -> visible);
        SimpleApplication app = new SimpleApplication() {
            @Override
            public void simpleInitApp() {
            }
        };
        AppStateManager stateManager = new AppStateManager(app);
        var effects = new EffectManagerState(PortalGemEffectFixtures.level(), PortalGemEffectFixtures.assets());
        stateManager.attach(effects);
        PlayerEntityViewState view = new PlayerEntityViewState(kwdFile, null, entityData, (short) 3, null, rootNode, null, fogOfWar, effects);
        view.initialize(stateManager, app);
        try {
            addObject(TempleController.OBJECT_TEMPLE_HAND_ID, new Vector3f(3, 1, 3));
            EntityId candlestick = addObject(TempleController.OBJECT_TEMPLE_CANDLESTICK_ID, new Vector3f(5.25f, 1, 6.75f));
            view.update(0.1f);

            // Only the candlestick burns
            assertEquals(1, getEffects().getQuantity());
            assertEquals(new Vector3f(5.25f, 1, 6.75f), getEffects().getChild(0).getLocalTranslation());
            assertEquals(Spatial.CullHint.Inherit, getEffects().getChild(0).getLocalCullHint());

            entityData.removeEntity(candlestick);
            view.update(0.1f);
            assertEquals(0, getEffects().getQuantity());

            // Not to be seen through the fog
            visible = false;
            addObject(TempleController.OBJECT_TEMPLE_CANDLESTICK_ID, new Vector3f(5.25f, 1, 6.75f));
            view.update(0.1f);
            assertEquals(Spatial.CullHint.Always, getEffects().getChild(0).getLocalCullHint());
        } finally {
            view.cleanup();
        }
    }

    private Node getEffects() {
        return (Node) rootNode.getChild("Shots");
    }

    private EntityId addObject(short objectId, Vector3f position) {
        EntityId object = entityData.createEntity();
        entityData.setComponents(object, new Position(0, position),
                new ObjectViewState(objectId, GameObject.State.NONE, ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true));
        return object;
    }
}
