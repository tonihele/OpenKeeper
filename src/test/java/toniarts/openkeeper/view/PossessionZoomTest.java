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

import com.jme3.app.LegacyApplication;
import com.jme3.audio.Listener;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.math.FastMath;
import com.jme3.renderer.Camera;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.component.PossessedAbility;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.GameClientState;
import toniarts.openkeeper.game.state.lobby.ClientInfo;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.view.control.CreatureViewControl;
import toniarts.openkeeper.view.control.IEntityViewControl;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The view of a possessed creature zooms in while it is in sniper mode. The
 * client may only read the creature through the entities it watches
 */
class PossessionZoomTest {

    private static final float ZOOM = 3;

    @Test
    void sniperModeZoomsTheViewInAndOutAgain() throws Exception {
        EntityData entityData = new DefaultEntityData();
        var constructor = Main.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        Main app = constructor.newInstance();
        Camera camera = new Camera(800, 600);
        set(LegacyApplication.class, app, "cam", camera);
        set(LegacyApplication.class, app, "listener", new Listener());
        set(LegacyApplication.class, app, "inputManager", new InputManager(stub(MouseInput.class, null), stub(KeyInput.class, null), null, null));

        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> method.getName().equals("getGameLevel") ? new GameLevel() : null);
        ClientInfo player = new ClientInfo(0, null, 0);
        player.setKeeper(new Keeper(false, Player.KEEPER1_ID));
        Creature creature = new Creature();
        set(Creature.class, creature, "sniperZoomMultiplier", ZOOM);
        set(Creature.class, creature, "flags", EnumSet.noneOf(Creature.CreatureFlag.class));
        EntityId target = entityData.createEntity();
        CreatureViewControl control = new CreatureViewControl(target, entityData, creature, null, null, null, null);
        GameSessionClientService service = stub(GameSessionClientService.class, new ClientEntityData(entityData));
        GameClientState client = new GameClientState(level, Player.KEEPER1_ID, List.of(player), service, app, null);
        Node model = new Node("Creature");
        set(GameClientState.class, client, "playerModelViewState",
                new PlayerEntityViewState(level, null, entityData, Player.KEEPER1_ID, null, app.getRootNode()) {
            @Override
            public void setHiddenEntity(EntityId entityId) {
            }

            @Override
            public Spatial getEntitySpatial(EntityId entityId) {
                return model;
            }

            @Override
            public IEntityViewControl getEntityViewControl(EntityId entityId) {
                return control;
            }
        });
        app.getStateManager().attach(client);

        PossessionCameraState state = new PossessionCameraState(false);
        state.initialize(app.getStateManager(), app);
        state.setTarget(target);
        state.setEnabled(true);

        state.update(1);
        float normal = width(camera);

        entityData.setComponent(target, new PossessedAbility(Creature.SpecialAbility.SNIPER_MODE, 0));
        state.update(1);
        state.update(1);
        assertEquals(normal / ZOOM, width(camera), 1e-4f);

        entityData.removeComponent(target, PossessedAbility.class);
        state.update(1);
        state.update(1);
        assertEquals(normal, width(camera), 1e-4f);

        state.setEnabled(false);
        entityData.close();
    }

    /**
     * The tangent of half the field of view
     */
    private static float width(Camera camera) {
        return FastMath.abs(camera.getFrustumTop() / camera.getFrustumNear());
    }

    private static void set(Class<?> type, Object object, String name, Object value) throws Exception {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(object, value);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, EntityData entityData) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getName().equals("getEntityData")) {
                return entityData;
            }
            Class<?> returnType = method.getReturnType();
            if (returnType == boolean.class) {
                return false;
            }
            if (returnType == long.class) {
                return 0L;
            }
            return returnType == int.class ? 0 : null;
        });
    }
}
