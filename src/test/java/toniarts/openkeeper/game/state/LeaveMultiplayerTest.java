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
package toniarts.openkeeper.game.state;

import com.jme3.app.LegacyApplication;
import com.jme3.app.state.AppStateManager;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.RawInputListener;
import com.jme3.input.event.InputEvent;
import com.jme3.input.event.MouseButtonEvent;
import com.jme3.network.Client;
import com.jme3.network.ErrorListener;
import com.jme3.niftygui.NiftyJmeDisplay;
import com.simsilica.es.base.DefaultEntityData;
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.builder.ScreenBuilder;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.state.lobby.ClientInfo;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.game.state.session.GameSessionServerService;
import toniarts.openkeeper.game.state.session.GameSessionServiceListener;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.view.PossessionInteractionState;
import toniarts.openkeeper.view.minimap.FullscreenMapState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What is left of a multiplayer game when somebody leaves it
 */
class LeaveMultiplayerTest {

    private Main app;
    private AppStateManager stateManager;
    private GameClientState client;
    private IKwdFile level;
    private final List<String> commands = new ArrayList<>();

    @BeforeEach
    void enterLevel() throws Exception {
        var constructor = Main.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        app = constructor.newInstance();
        Nifty gui = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class),
                new AccurateTimeProvider());
        field(Main.class, "niftyDisplay").set(app, new NiftyJmeDisplay() {
            @Override
            public Nifty getNifty() {
                return gui;
            }
        });
        field(Main.class, "inputManager").set(app, new InputManager(stub(MouseInput.class), stub(KeyInput.class), null, null));
        field(Main.class, "gameUiXml").set(app, "<nifty xmlns=\"http://nifty-gui.lessvoid.com/nifty-gui\"/>".getBytes(StandardCharsets.UTF_8));
        new ScreenBuilder("hud") {}.build(gui);
        gui.gotoScreen("hud");

        stateManager = new AppStateManager(app);
        ClientInfo player = new ClientInfo(0, null, 0);
        player.setKeeper(new Keeper(false, Player.KEEPER1_ID));
        var gameLevel = new GameLevel();
        field(GameLevel.class, "textTableId").set(gameLevel, GameLevel.TextTable.LEVEL_1);
        level = stub(IKwdFile.class, (proxy, method, args) -> switch (method.getName()) {
            case "getPlayer" -> new Player();
            case "getGameLevel" -> gameLevel;
            default -> null;
        });
        var service = stub(GameSessionClientService.class, (proxy, method, args) -> {
            if (method.getName().contains("Possess")) {
                commands.add(method.getName());
            }
            return null;
        });
        client = new GameClientState(level, Player.KEEPER1_ID, List.of(player), service, app, null);
        stateManager.attach(client);
        field(GameClientState.class, "stateManager").set(client, stateManager);
        field(GameClientState.class, "initialized").set(client, true);
    }

    @Test
    void theGameGoesOnWithoutTheGuest() {
        GameSessionServiceListener[] session = new GameSessionServiceListener[1];
        GameServerState server = startServer(session);

        session[0].onExitGame(Player.KEEPER2_ID);

        assertTrue(stateManager.hasState(server));
    }

    @Test
    void theGameEndsWithItsHost() {
        GameServerState server = startServer(new GameSessionServiceListener[1]);

        client.cleanup();

        assertFalse(stateManager.hasState(server));
    }

    @Test
    void theGuestLeavesTheLevelWhenTheHostIsGone() throws Exception {
        PlayerState playerState = startPlayer();

        MainMenuState menu = loseHost();

        assertFalse(stateManager.hasState(client));
        assertFalse(stateManager.hasState(playerState));
        assertTrue(menu.isEnabled());
    }

    /**
     * The input is handled after the queued tasks and before the states are
     * cleaned up
     */
    @Test
    void thePossessedCreatureTakesNoInputWhenTheHostIsGone() throws Exception {
        PlayerState playerState = startPlayer();
        var possession = (PossessionInteractionState) field(PlayerState.class, "possessionState").get(playerState);
        possession.initialize(stateManager, app);
        field(PossessionInteractionState.class, "stateManager").set(possession, stateManager);
        field(PossessionInteractionState.class, "action").set(possession, PossessionInteractionState.Action.MELEE);
        InputManager input = app.getInputManager();
        input.addRawInputListener((RawInputListener) field(PossessionInteractionState.class, "inputListener").get(possession));
        click(input);
        assertEquals(List.of("setPossessedAttack", "endPossession"), commands);

        loseHost();
        click(input);

        assertEquals(2, commands.size());
    }

    @Test
    void theFullscreenMapTakesNoInputWhenTheHostIsGone() throws Exception {
        startPlayer();
        var mapData = stub(IMapDataInformation.class);
        FullscreenMapState map = new FullscreenMapState(app, stub(IMapInformation.class, (proxy, method, args) -> mapData),
                null, null, null, level, List.of(), null);
        stateManager.attach(map);
        field(GameClientState.class, "fullscreenMapState").set(client, map);
        List<String> clicks = new ArrayList<>();
        RawInputListener listener = stub(RawInputListener.class, (proxy, method, args) -> {
            if (method.getName().equals("onMouseButtonEvent")) {
                clicks.add(method.getName());
            }
            return method.getName().equals("equals") ? proxy == args[0] : null;
        });
        field(FullscreenMapState.class, "inputListener").set(map, listener);
        InputManager input = app.getInputManager();
        input.addRawInputListener(listener);
        click(input);
        assertEquals(2, clicks.size());

        loseHost();
        click(input);

        assertEquals(2, clicks.size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void aLostConnectionIsReportedOnce() throws Exception {
        ConnectionState connection = new ConnectionState("localhost", 0, "Guest");
        List<String> errors = new ArrayList<>();
        connection.addConnectionErrorListener((title, message, e, fatal) -> errors.add(title));
        var observer = (ErrorListener<Client>) field(ConnectionState.class, "connectionObserver").get(connection);

        // Every channel of the connection has its own
        observer.handleError(stub(Client.class), new Exception("Connector closed."));
        observer.handleError(stub(Client.class), new Exception("Connector closed."));
        connection.onDisconnected(null);

        assertEquals(1, errors.size());
    }

    private PlayerState startPlayer() {
        PlayerState playerState = new PlayerState(Player.KEEPER1_ID, level, new DefaultEntityData(), false, app, null);
        playerState.initialize(stateManager, app);
        stateManager.attach(playerState);
        return playerState;
    }

    private MainMenuState loseHost() throws Exception {
        MainMenuState menu = new MainMenuState(false, null, app);
        field(MainMenuState.class, "stateManager").set(menu, stateManager);
        field(MainMenuState.class, "app").set(menu, app);
        stateManager.attach(menu);

        var listener = (ConnectionState.ConnectionErrorListener) field(MainMenuState.class, "connectionErrorListener").get(menu);
        listener.showError("Disconnect", "Server closing!", null, true);
        var runQueuedTasks = LegacyApplication.class.getDeclaredMethod("runQueuedTasks");
        runQueuedTasks.setAccessible(true);
        runQueuedTasks.invoke(app);
        return menu;
    }

    /**
     * Attacks with the left mouse button and leaves the creature with the right
     */
    @SuppressWarnings("unchecked")
    private void click(InputManager input) throws Exception {
        var events = (List<InputEvent>) field(InputManager.class, "inputQueue").get(input);
        events.add(new MouseButtonEvent(MouseInput.BUTTON_LEFT, true, 0, 0));
        events.add(new MouseButtonEvent(MouseInput.BUTTON_RIGHT, false, 0, 0));
        input.update(0);
    }

    /**
     * There is no level here, so the server fails to load it. It only has to
     * be there.
     */
    private GameServerState startServer(GameSessionServiceListener[] session) {
        var service = stub(GameSessionServerService.class, (proxy, method, args) -> {
            if (method.getName().equals("addGameSessionServiceListener")) {
                session[0] = (GameSessionServiceListener) args[0];
            }
            return null;
        });
        GameServerState server = new GameServerState(stub(IKwdFile.class), List.of(new Keeper(false, Player.KEEPER1_ID),
                new Keeper(false, Player.KEEPER2_ID)), false, service, null);
        server.initialize(stateManager, app);
        stateManager.attach(server);
        return server;
    }

    private static Field field(Class<?> type, String name) throws Exception {
        for (Class<?> declaring = type;; declaring = declaring.getSuperclass()) {
            try {
                Field field = declaring.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ex) {
                if (declaring.getSuperclass() == null) {
                    throw ex;
                }
            }
        }
    }

    private static <T> T stub(Class<T> type) {
        return stub(type, (proxy, method, args) -> switch (method.getReturnType().getName()) {
            case "boolean" -> false;
            case "int" -> 0;
            case "long" -> 0L;
            default -> null;
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
}
