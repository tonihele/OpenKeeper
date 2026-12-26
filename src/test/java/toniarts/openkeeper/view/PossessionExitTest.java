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

import com.jme3.app.LegacyApplication;
import com.jme3.app.state.AppStateManager;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.renderer.Camera;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.GameClientState;
import toniarts.openkeeper.game.state.lobby.ClientInfo;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Thing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The flight out of a possessed creature gives the keeper's view back
 */
class PossessionExitTest {

    private static final float TPF = 0.1f;

    private final EntityData entityData = new DefaultEntityData();
    private final Node creatureModel = new Node("Creature");
    private Main app;
    private PossessionInteractionState possession;
    private boolean entered;
    private boolean exited;

    @BeforeEach
    void possessCreature() throws Exception {
        var constructor = Main.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        app = constructor.newInstance();
        Camera camera = new Camera(800, 600);
        set(LegacyApplication.class, app, "cam", camera);
        set(LegacyApplication.class, app, "inputManager", new InputManager(stub(MouseInput.class), stub(KeyInput.class), null, null));
        AppStateManager stateManager = app.getStateManager();

        // The level with the creature in it
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> method.getName().equals("getGameLevel") ? new GameLevel() : null);
        ClientInfo player = new ClientInfo(0, null, 0);
        player.setKeeper(new Keeper(false, Player.KEEPER1_ID));
        GameClientState client = new GameClientState(level, Player.KEEPER1_ID, List.of(player), stub(GameSessionClientService.class), app, null);
        set(GameClientState.class, client, "playerModelViewState",
                new PlayerEntityViewState(level, null, entityData, Player.KEEPER1_ID, null, app.getRootNode()) {
            @Override
            public Spatial getEntitySpatial(EntityId entityId) {
                return creatureModel;
            }
        });
        stateManager.attach(client);
        creatureModel.setLocalTranslation(5, 1, 5);
        app.getRootNode().attachChild(creatureModel);

        // The keeper's camera
        Thing.Camera presets = new Thing.Camera();
        set(Thing.Camera.class, presets, "zoomValue", 12f);
        set(Thing.Camera.class, presets, "lensValue", 1f);
        set(Thing.Camera.class, presets, "anglePitch", 300);
        set(Thing.Camera.class, presets, "flags", EnumSet.noneOf(Thing.Camera.CameraFlag.class));
        PlayerCameraState cameraState = new PlayerCameraState(null);
        set(PlayerCameraState.class, cameraState, "camera", new PlayerCamera(camera, presets));
        stateManager.attach(cameraState);

        PossessionCameraState possessionCameraState = new PossessionCameraState(false);
        set(PossessionCameraState.class, possessionCameraState, "stateManager", stateManager);
        stateManager.attach(possessionCameraState);
        possession = new PossessionInteractionState(false) {
            @Override
            protected void onEnter() {
                entered = true;
            }

            @Override
            protected void onExitStart() {
            }

            @Override
            protected void onExit() {
                exited = true;
            }

            @Override
            protected void onActionChange(Action action) {
            }
        };
        possession.initialize(stateManager, app);
        possession.setTarget(entityData.createEntity());
        possession.setEnabled(true);
        play(2.5f);
        assertTrue(entered);
    }

    @AfterEach
    void close() {
        entityData.close();
    }

    /**
     * A creature that dies without leaving a body, like an Imp, is gone from
     * the scene right away
     */
    @Test
    void creatureThatDisappearsStillGivesTheViewBack() {
        possession.setEnabled(false);
        play(1);
        creatureModel.removeFromParent();
        assertFalse(exited);

        play(1.5f);

        assertTrue(exited);
        assertEquals(0, app.getRootNode().getQuantity());
    }

    @Test
    void pauseMenuHasTheMouseUntilTheGameGoesOn() throws Exception {
        InputManager input = app.getInputManager();
        set(PossessionCameraState.class, app.getStateManager().getState(PossessionCameraState.class), "inputManager", input);
        possession.setPaused(false);
        assertFalse(input.isCursorVisible());
        assertTrue(input.hasMapping("CAMERA_VIEW_LEFT"));

        possession.setPaused(true);
        assertTrue(input.isCursorVisible());
        assertFalse(input.hasMapping("CAMERA_VIEW_LEFT"));

        possession.setPaused(false);
        assertFalse(input.isCursorVisible());
        assertTrue(input.hasMapping("CAMERA_VIEW_LEFT"));
        assertTrue(possession.isEnabled());
        assertFalse(exited);
    }

    /**
     * Leaving the level in the middle of the flight
     */
    @Test
    void nothingStaysInTheSceneWhenTheStateGoes() {
        possession.setEnabled(false);
        play(1);

        possession.cleanup();
        play(1.5f);

        assertFalse(exited);
        assertEquals(List.of(creatureModel), app.getRootNode().getChildren());
    }

    private void play(float seconds) {
        for (float time = 0; time < seconds; time += TPF) {
            app.getRootNode().updateLogicalState(TPF);
        }
    }

    private static void set(Class<?> type, Object object, String name, Object value) throws Exception {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(object, value);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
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
