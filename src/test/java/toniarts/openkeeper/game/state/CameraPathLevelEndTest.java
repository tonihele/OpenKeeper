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
package toniarts.openkeeper.game.state;

import com.jme3.app.LegacyApplication;
import com.jme3.app.state.AbstractAppState;
import com.jme3.app.state.AppStateManager;
import com.jme3.asset.AssetManager;
import com.jme3.audio.Listener;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.niftygui.NiftyJmeDisplay;
import com.jme3.renderer.Camera;
import com.simsilica.es.base.DefaultEntityData;
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.builder.ScreenBuilder;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.cinematics.CameraSweepData;
import toniarts.openkeeper.cinematics.CameraSweepDataEntry;
import toniarts.openkeeper.cinematics.Cinematic;
import toniarts.openkeeper.game.data.GameResult;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.lobby.ClientInfo;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.game.state.session.GameSessionListener;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.view.PlayerCameraState;
import toniarts.openkeeper.view.PlayerInteractionState;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The level is lost while a camera path plays, like Level 6b does it: its last
 * path, then Lose Game
 */
class CameraPathLevelEndTest {

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final CameraSweepData path = new CameraSweepData(List.of(
            new CameraSweepDataEntry(new Vector3f(), new Quaternion(), 45, 1),
            new CameraSweepDataEntry(new Vector3f(1, 0, 1), new Quaternion(), 45, 1)));
    private Main app;
    private AppStateManager stateManager;
    private GameClientState client;
    private GameSessionListener server;
    private int keeperViewsShown;

    @BeforeEach
    void loseTheLevelDuringACameraPath() throws Exception {
        var constructor = Main.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        app = constructor.newInstance();
        set(LegacyApplication.class, app, "assetManager", stub(AssetManager.class, "loadAsset", path));
        set(LegacyApplication.class, app, "cam", new Camera(800, 600));
        set(LegacyApplication.class, app, "listener", new Listener());
        set(LegacyApplication.class, app, "inputManager", new InputManager(stub(MouseInput.class, "getInputTimeNanos", 0L),
                stub(KeyInput.class, "getInputTimeNanos", 0L), null, null));
        Nifty hud = new Nifty(stub(RenderDevice.class, "getWidth", 800), new NullSoundDevice(), stub(InputSystem.class, "", null),
                new AccurateTimeProvider());
        set(Main.class, app, "niftyDisplay", new NiftyJmeDisplay() {
            @Override
            public Nifty getNifty() {
                return hud;
            }
        });
        set(Main.class, app, "gameUiXml", "<nifty xmlns=\"http://nifty-gui.lessvoid.com/nifty-gui\"/>".getBytes(StandardCharsets.UTF_8));
        new ScreenBuilder("hud") {
        }.build(hud);
        hud.gotoScreen("hud");
        stateManager = app.getStateManager();

        var gameLevel = new GameLevel();
        set(GameLevel.class, gameLevel, "textTableId", GameLevel.TextTable.LEVEL_1);
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getPlayer" -> new Player();
                    case "getGameLevel" -> gameLevel;
                    default -> null;
                });

        ClientInfo player = new ClientInfo(0, null, 0);
        player.setKeeper(new Keeper(false, Player.KEEPER1_ID));
        var service = (GameSessionClientService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{GameSessionClientService.class}, (proxy, method, args) -> {
                    if (method.getName().equals("addGameSessionListener")) {
                        server = (GameSessionListener) args[0];
                    }
                    return null;
                });
        client = new GameClientState(level, Player.KEEPER1_ID, List.of(player), service, app, null);
        stateManager.attach(client);
        client.initialize(stateManager, app);

        PlayerState playerState = new PlayerState(Player.KEEPER1_ID, level, entityData, true, app, null);
        stateManager.attach(playerState);
        playerState.initialize(stateManager, app);
        playerState.interactionState = new PlayerInteractionState(null, null, entityData, null, null) {
            {
                initialized = true;
            }

            @Override
            public void setEnabled(boolean enabled) {
                if (enabled) {
                    keeperViewsShown++;
                }
            }

            @Override
            protected void onInteractionStateChange(InteractionState interactionState) {
            }
        };
        set(GameClientState.class, client, "playerState", playerState);

        PlayerCameraState cameraState = playerState.cameraState;
        set(AbstractAppState.class, cameraState, "initialized", true);
        set(PlayerCameraState.class, cameraState, "app", app);
        set(PlayerCameraState.class, cameraState, "stateManager", stateManager);
        set(PlayerCameraState.class, cameraState, "inputManager", app.getInputManager());

        server.onDoTransition((short) 231, new Vector3f(5, 0, 5));
        GameResult lost = new GameResult();
        lost.setData(GameResult.ResultType.LEVEL_WON, false);
        server.onGameEnded(lost);
        runQueuedTasks();
        assertNotNull(stateManager.getState(Cinematic.class));
    }

    @AfterEach
    void close() {
        entityData.close();
    }

    @Test
    void leavingTheLevelStopsThePath() {
        client.detach();

        assertNull(stateManager.getState(Cinematic.class));
    }

    @Test
    void endOfThePathLeavesTheEndScreenUp() {
        stateManager.getState(Cinematic.class).stop();

        assertEquals(0, keeperViewsShown);
    }

    /**
     * A second path started while the first one plays is still there when the
     * level has been left
     */
    @Test
    void aPathStillThereAfterTheLevelEndsQuietly() throws Exception {
        server.onDoTransition((short) 231, new Vector3f(5, 0, 5));
        runQueuedTasks();
        client.detach();

        assertDoesNotThrow(() -> stateManager.getState(Cinematic.class).stop());
        assertNull(stateManager.getState(Cinematic.class));
    }

    private void runQueuedTasks() throws Exception {
        var runQueuedTasks = LegacyApplication.class.getDeclaredMethod("runQueuedTasks");
        runQueuedTasks.setAccessible(true);
        runQueuedTasks.invoke(app);
    }

    private static void set(Class<?> type, Object object, String name, Object value) throws Exception {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(object, value);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, String method, Object result) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, called, args) -> {
            if (called.getName().equals(method)) {
                return result;
            }
            Class<?> returnType = called.getReturnType();
            if (returnType == boolean.class) {
                return false;
            }
            return returnType == int.class ? 0 : null;
        });
    }
}
