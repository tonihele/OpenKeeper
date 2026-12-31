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
import com.jme3.app.state.AppStateManager;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.math.Vector3f;
import com.jme3.niftygui.NiftyJmeDisplay;
import com.jme3.renderer.Camera;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.builder.ControlBuilder;
import de.lessvoid.nifty.builder.LayerBuilder;
import de.lessvoid.nifty.builder.PanelBuilder;
import de.lessvoid.nifty.builder.ScreenBuilder;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.SummonedReaper;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.lobby.ClientInfo;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.game.state.session.GameSessionListener;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.utils.Utils;
import toniarts.openkeeper.view.PossessionInteractionState;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ListResourceBundle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the player's states leave behind when a level ends
 */
class PlayerStateLevelEndTest {

    private final DefaultEntityData entityData = new DefaultEntityData();
    private Main app;
    private AppStateManager stateManager;
    private PlayerState playerState;
    private GameSessionListener server;
    private int possessionsEnded;

    @BeforeEach
    void enterLevel() throws Exception {
        var constructor = Main.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        app = constructor.newInstance();
        set(LegacyApplication.class, app, "inputManager", new InputManager(stub(MouseInput.class), stub(KeyInput.class), null, null));
        set(LegacyApplication.class, app, "cam", new Camera(640, 480));
        Nifty hud = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class),
                new AccurateTimeProvider());
        set(Main.class, app, "niftyDisplay", new NiftyJmeDisplay() {
            @Override
            public Nifty getNifty() {
                return hud;
            }
        });
        set(Main.class, app, "gameUiXml", "<nifty xmlns=\"http://nifty-gui.lessvoid.com/nifty-gui\"/>".getBytes(StandardCharsets.UTF_8));
        new ScreenBuilder("hud") {}.build(hud);
        hud.gotoScreen("hud");

        stateManager = new AppStateManager(app);
        ClientInfo player = new ClientInfo(0, null, 0);
        player.setKeeper(new Keeper(false, Player.KEEPER1_ID));
        var service = (GameSessionClientService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{GameSessionClientService.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "addGameSessionListener" -> server = (GameSessionListener) args[0];
                        case "endPossession" -> possessionsEnded++;
                    }
                    return null;
                });
        var gameLevel = new GameLevel();
        set(GameLevel.class, gameLevel, "textTableId", GameLevel.TextTable.LEVEL_1);
        IKwdFile kwd = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getPlayer" -> new Player();
                    case "getGameLevel" -> gameLevel;
                    default -> null;
                });
        GameClientState client = new GameClientState(kwd, Player.KEEPER1_ID, List.of(player), service, app, null);
        stateManager.attach(client);

        playerState = new PlayerState(Player.KEEPER1_ID, kwd, entityData, true, app, null);
        playerState.initialize(stateManager, app);
        set(GameClientState.class, client, "playerState", playerState);
    }

    @AfterEach
    void close() throws Exception {
        set(Utils.class, null, "bundle", null);
        entityData.close();
    }

    @Test
    void endOfTheLevelEndsThePossession() throws Exception {
        PossessionInteractionState possession = new PossessionInteractionState(true) {
            @Override
            protected void onEnter() {
            }

            @Override
            protected void onExitStart() {
            }

            @Override
            protected void onExit() {
            }

            @Override
            protected void onActionChange(Action action) {
            }
        };
        set(PlayerState.class, playerState, "possessionState", possession);

        server.onGameEnded(false);
        var runQueuedTasks = LegacyApplication.class.getDeclaredMethod("runQueuedTasks");
        runQueuedTasks.setAccessible(true);
        runQueuedTasks.invoke(app);

        assertFalse(possession.isEnabled());
        assertEquals(1, possessionsEnded);
    }

    /**
     * Playing on after the end keeps the end game state, the pause menu offers
     * the debriefing by it. The next level must not find it.
     */
    @Test
    void endGameStateGoesWithTheLevel() {
        stateManager.attach(new EndGameState(playerState));

        playerState.cleanup();

        assertNull(stateManager.getState(EndGameState.class));
    }

    /**
     * DK II remembers Escape until the end of the level is over (DKII.EXE
     * 0x405010)
     */
    @Test
    void escapeWaitsForTheReaperWithThePortalGem() throws Exception {
        SummonedReaper sent = new SummonedReaper();
        sent.gem = entityData.createEntity();
        EntityId reaper = entityData.createEntity();
        entityData.setComponents(reaper, sent, new CreatureComponent(), new Position(0, new Vector3f()));
        EndGameState endGameState = endLevel();
        endGameState.update(0.1f);

        assertTrue(press(endGameState, KeyInput.KEY_ESCAPE), "The pause menu must not open");
        endGameState.update(0.1f);
        assertFalse(playerState.isEnabled());

        SummonedReaper complete = new SummonedReaper();
        complete.gem = sent.gem;
        complete.complete = true;
        entityData.setComponent(reaper, complete);
        endGameState.update(0.1f);
        assertTrue(playerState.isEnabled());
    }

    @Test
    void escapePlaysOnOnceTheEndIsOver() throws Exception {
        EndGameState endGameState = endLevel();
        endGameState.update(0.1f);

        assertTrue(press(endGameState, KeyInput.KEY_ESCAPE), "The pause menu must not open");
        endGameState.update(0.1f);

        assertTrue(playerState.isEnabled());
    }

    @Test
    void leftControlDoesNotEndTheLevelEnd() throws Exception {
        EndGameState endGameState = endLevel();
        endGameState.update(0.1f);

        assertFalse(press(endGameState, KeyInput.KEY_LCONTROL));
        endGameState.update(0.1f);

        assertFalse(playerState.isEnabled());
    }

    private EndGameState endLevel() throws Exception {
        Nifty nifty = app.getNifty();
        nifty.loadStyleFile("nifty-default-styles.xml");
        nifty.loadStyleFile("Interface/CustomTabStyle.xml");
        nifty.loadControlFile("nifty-default-controls.xml");
        nifty.loadControlFile("Interface/CustomTabControl.xml");
        for (String screen : List.of("hud", "possession", "cinematic")) {
            new ScreenBuilder(screen) {{
                layer(new LayerBuilder("layer") {{
                    childLayoutVertical();
                    panel(new PanelBuilder("optionsMenu"));
                    control(new ControlBuilder("speechText", "label"));
                    control(new ControlBuilder("tabs-hud", "customTabGroup"));
                }});
            }}.build(nifty);
        }
        set(Utils.class, null, "bundle", new ListResourceBundle() {
            @Override
            protected Object[][] getContents() {
                return new Object[][]{{"2901", "Press Space"}};
            }
        });
        playerState.setEnabled(false);
        EndGameState endGameState = new EndGameState(playerState);
        endGameState.initialize(stateManager, app);
        return endGameState;
    }

    private static boolean press(EndGameState endGameState, int key) {
        KeyInputEvent event = new KeyInputEvent(key, '\0', true, false);
        endGameState.onKeyEvent(event);
        return event.isConsumed();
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
