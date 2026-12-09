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
package toniarts.openkeeper.game.state.lobby;

import com.jme3.app.state.AppState;
import com.jme3.app.state.AppStateManager;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.MapSelector;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.ConnectionState;
import toniarts.openkeeper.game.state.GameClientState;
import toniarts.openkeeper.game.state.GameServerState;
import toniarts.openkeeper.game.state.MainMenuState;
import toniarts.openkeeper.game.state.PlayerFixture;
import toniarts.openkeeper.game.state.session.GameSessionServerService;
import toniarts.openkeeper.game.state.session.LocalGameSession;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.IKwdMap;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Starting the game from the lobby: when everybody is ready the host starts
 * it, the client and (for the host) the server of the game come in place of
 * the lobby and the main menu goes away. An online game of one human falls
 * back to a local game, a real one uses the services of the connection.
 * The level is only a stand-in, the game itself is not loaded
 */
class LobbyStartTest {

    private HeadlessApp headless;
    private AppStateManager stateManager;
    private MainMenuState menu;
    private final List<String> heard = new ArrayList<>();
    private final LobbySessionListener listener = HeadlessApp.proxy(LobbySessionListener.class, (method, args) -> {
        heard.add(method.getName());
        return null;
    });

    /** The connection of an online game, not connected, with the services of a local session */
    static final class Connection extends ConnectionState {

        final LocalGameSession session = new LocalGameSession();

        Connection() {
            super("localhost", 1, "Keeper");
        }

        @Override
        public GameSessionServerService getGameSessionServerService() {
            return session;
        }

        final List<String> marked = new ArrayList<>();

        /** The client side of the game session, only made, ready to be told about */
        @Override
        public toniarts.openkeeper.game.network.game.GameClientService getGameClientService() {
            try {
                var service = PlayerFixture.allocate(toniarts.openkeeper.game.network.game.GameClientService.class);
                HeadlessApp.set(service, "listeners", new com.jme3.util.SafeArrayList<>(
                        toniarts.openkeeper.game.state.session.GameSessionListener.class));
                HeadlessApp.set(service, "delegate", HeadlessApp.proxy(toniarts.openkeeper.game.state.session.GameSession.class,
                        (method, args) -> {
                            marked.add(method.getName());
                            return HeadlessApp.defaultValue(method.getReturnType());
                        }));
                return service;
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException(ex);
            }
        }
    }

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        headless = new HeadlessApp();
        stateManager = headless.app().getStateManager();
        menu = PlayerFixture.allocate(MainMenuState.class);
        states().add(menu);
    }

    @AfterEach
    void tearDown() throws Exception {
        for (Object state : states()) {
            if (state instanceof GameServerState server) {
                Thread loader = (Thread) HeadlessApp.get(server, "loader");
                loader.join(10_000);
            }
        }
        headless.close();
    }

    @SuppressWarnings("unchecked")
    private Collection<Object> states() throws ReflectiveOperationException {
        return (Collection<Object>) HeadlessApp.get(AppStateManager.class, stateManager, "states");
    }

    /**
     * The map selector with one map whose level is only a stand-in. The
     * loader thread of a server stops on it at once (its stack trace is in
     * the output), the game is not loaded here
     */
    private static MapSelector selector() throws ReflectiveOperationException {
        IKwdFile level = HeadlessApp.proxy(IKwdFile.class, (method, args) -> HeadlessApp.defaultValue(method.getReturnType()));
        toniarts.openkeeper.tools.convert.map.GameLevel gameLevel = toniarts.openkeeper.tools.convert.map.KeeperDefeatFixtures.level();
        HeadlessApp.set(gameLevel, "name", "Map");
        IKwdMap map = HeadlessApp.proxy(IKwdMap.class, (method, args) -> switch (method.getName()) {
            case "load" -> level;
            case "getGameLevel" -> gameLevel;
            default -> HeadlessApp.defaultValue(method.getReturnType());
        });
        // Without the folder of the game, its maps are not read
        MapSelector selector = PlayerFixture.allocate(MapSelector.class);
        for (String maps : new String[]{"skirmishMaps", "multiplayerMaps", "mpdMaps"}) {
            HeadlessApp.set(selector, maps, new ArrayList<>(List.of(map)));
        }
        HeadlessApp.set(selector, "map", map);
        return selector;
    }

    private LobbyState lobby(boolean online, LobbyService service, LobbyClientService client) throws ReflectiveOperationException {
        LobbyState lobby = new LobbyState(online, "Net game", service, client, selector());
        stateManager.attach(lobby);
        stateManager.update(0);
        return lobby;
    }

    @SuppressWarnings("unchecked")
    private LobbySessionListener safe(LobbyState lobby) throws ReflectiveOperationException {
        return ((Map<LobbySessionListener, LobbySessionListener>) HeadlessApp.get(lobby, "listeners")).get(listener);
    }

    private <T> T state(Class<T> type) throws ReflectiveOperationException {
        for (Object state : states()) {
            if (type.isInstance(state)) {
                return type.cast(state);
            }
        }
        return null;
    }

    private static ClientInfo client(int id, boolean ai, short keeperId) {
        ClientInfo info = new ClientInfo(1024, "127.0.0.1", id);
        info.setKeeper(new Keeper(ai, keeperId));
        info.setReady(true);
        return info;
    }

    @Test
    void whenEverybodyIsReadyTheHostStartsTheGame() throws ReflectiveOperationException {
        LocalLobby local = new LocalLobby();
        LobbyState lobby = lobby(false, local, local);
        lobby.addLobbySessionListener(listener);
        menu.setEnabled(true);

        local.setReady(true);
        stateManager.update(0);

        assertTrue(heard.contains("onPlayerListChanged"));
        assertTrue(heard.contains("onGameStarted"));
        assertNotNull(state(GameClientState.class), "the client of the game");
        assertNotNull(state(GameServerState.class), "the host runs the server");
        assertNull(state(LobbyState.class), "the lobby is gone");
        assertFalse(menu.isEnabled(), "and the main menu");
    }

    @Test
    void notReadyNothingStarts() throws ReflectiveOperationException {
        LocalLobby local = new LocalLobby();
        LobbyState lobby = lobby(false, local, local);
        lobby.addLobbySessionListener(listener);

        local.setReady(false);
        safe(lobby).onMapChanged("Another map");

        assertEquals(List.of("onPlayerListChanged", "onMapChanged"), heard);
        assertSame(lobby, state(LobbyState.class));

        lobby.removeLobbySessionListener(listener);
        local.setReady(false);
        assertEquals(2, heard.size(), "no longer listening");
    }

    @Test
    void anOnlineGameOfOneHumanFallsBackToALocalGame() throws ReflectiveOperationException {
        LocalLobby local = new LocalLobby();
        LobbyState lobby = lobby(true, null, local);
        assertEquals("Net game", lobby.getGameName());
        assertFalse(lobby.isHosting());
        ConnectionState connection = new ConnectionState("localhost", 1, "Keeper");
        HeadlessApp.set(connection, "stateManager", stateManager);
        states().add(connection);
        lobby.addLobbySessionListener(listener);

        safe(lobby).onGameStarted("Map", List.of(client(0, false, Player.KEEPER1_ID), client(1, true, Player.KEEPER2_ID)));
        stateManager.update(0);

        assertNull(state(ConnectionState.class), "the connection is let go");
        GameClientState game = state(GameClientState.class);
        assertNotNull(game);
        assertInstanceOf(LocalGameSession.class, game.getGameClientService());
        assertNull(state(GameServerState.class), "only the host runs the server");
    }

    @Test
    void anOnlineGameOfTwoHumansUsesTheConnection() throws Exception {
        LocalLobby local = new LocalLobby();
        LobbyState lobby = lobby(true, null, local);
        Connection connection = new Connection();
        states().add(connection);
        lobby.addLobbySessionListener(listener);
        List<ClientInfo> players = List.of(client(0, false, Player.KEEPER1_ID), client(1, false, Player.KEEPER2_ID));

        // From the network thread, the main menu goes away on the render thread
        LobbySessionListener safe = safe(lobby);
        Thread network = new Thread(() -> safe.onGameStarted("Map", players));
        network.start();
        network.join();
        assertTrue(heard.isEmpty(), "not yet told on the render thread");
        headless.runQueuedTasks();
        stateManager.update(0);

        assertEquals(List.of("onGameStarted"), heard);
        assertSame(connection, state(ConnectionState.class), "the connection stays");
        assertEquals(List.of("markReady"), connection.marked, "the client is ready for the game data of the server");
        assertNotNull(state(GameClientState.class));
        assertFalse(menu.isEnabled());
    }
}
