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
package toniarts.openkeeper.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.app.state.AppStateManager;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.EventLog;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.state.session.GameSessionListener;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.utils.Point;

/**
 * The bridge as an app state, driven by a state manager without the GUI.
 */
class McpBridgeStateTest {

    private static final Logger LOGGER = Logger.getLogger(McpBridgeState.class.getName());

    /** A state manager whose application hands out itself, as the states ask it for the state manager */
    private static AppStateManager stateManager() {
        AppStateManager[] holder = new AppStateManager[1];
        holder[0] = new AppStateManager((com.jme3.app.Application) java.lang.reflect.Proxy.newProxyInstance(
                McpBridgeStateTest.class.getClassLoader(), new Class<?>[]{com.jme3.app.Application.class},
                (proxy, method, args) -> method.getName().equals("getStateManager") ? holder[0] : null));
        return holder[0];
    }

    private static EventLog log() {
        IKwdFile level = (IKwdFile) java.lang.reflect.Proxy.newProxyInstance(McpBridgeStateTest.class.getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> null);
        return new EventLog(level, EventLog.Texts.load(null, null), () -> 0, () -> 0);
    }

    @Test
    void aPortThatIsTakenIsLoggedAndTheBridgeGoesOn() throws IOException {
        List<LogRecord> records = new CopyOnWriteArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                records.add(record);
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        LOGGER.addHandler(handler);
        try (ServerSocket taken = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            McpBridgeState bridge = new McpBridgeState(taken.getLocalPort());
            bridge.initialize(null);
            assertTrue(records.stream().anyMatch(r -> r.getLevel() == Level.SEVERE && r.getMessage().contains("can't listen")),
                    () -> "the failure to listen is logged as severe: " + records.stream().map(LogRecord::getMessage).toList());
            assertFalse(records.stream().anyMatch(r -> r.getMessage().contains("listens on")), "it does not claim to listen");
            // Without a server socket there is nothing to close, and no game to let go of
            bridge.cleanup(null);
        } finally {
            LOGGER.removeHandler(handler);
        }
    }

    @Test
    void theStateIsEnabledAndDisabledWithoutEffectOnTheConnections() throws IOException {
        AppStateManager states = stateManager();
        McpBridgeState bridge = new McpBridgeState(0);
        states.attach(bridge);
        // The manager initializes a state in its next update
        states.update(0.1f);
        try {
            assertTrue(bridge.isEnabled());
            int port = bridge.port();
            assertTrue(port > 0, "the port that was asked for with 0 is the one that was given");
            bridge.setEnabled(false);
            assertFalse(bridge.isEnabled());
            // The bridge listens as before: the render loop does not own the connections
            try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
                assertTrue(socket.isConnected());
            }
            bridge.setEnabled(true);
            assertTrue(bridge.isEnabled());
            assertEquals(port, bridge.port());
        } finally {
            states.detach(bridge);
        }
    }

    @Test
    void theListenerKnowsItself() {
        GameSessionListener listener = McpBridgeState.listener(log());
        assertEquals("MCP bridge listener", listener.toString());
        assertEquals(listener, listener);
        assertNotEquals(listener, McpBridgeState.listener(log()));
        assertEquals(listener.hashCode(), listener.hashCode());
    }

    @Test
    void whatTheGameTellsThePlayerGoesToTheLogAsTheKeeper() {
        EventLog log = log();
        GameSessionListener listener = McpBridgeState.listener(log);
        listener.onShowMessage(5);
        listener.onPlaySpeech(2, true, false, 0);
        listener.onSetWidescreen(true);
        listener.onGameEnded(true);
        // What a screen would need and a log does not: nothing happens
        listener.onGamePaused();
        listener.onGameResumed();

        List<String> types = log.events(0).stream().map(e -> e.type()).toList();
        assertEquals(List.of("message", "speech", "widescreen", "end"), types);
        assertTrue(log.events(0).get(0).text().contains("for player " + McpBridgeState.KEEPER), log.events(0).get(0).text());
        assertEquals("won by player " + McpBridgeState.KEEPER, log.events(0).get(3).text());
        assertEquals("won", log.events(0).get(3).fields().get("result"));
        assertNotNull(log.events(0).get(3).fields().get("tick"));
        assertEquals("true", log.events(0).get(2).text());

        listener.onGameEnded(false);
        assertEquals("lost by player " + McpBridgeState.KEEPER, log.events(0).get(4).text());
    }

    @Test
    void flashingTilesAndButtonsGoToTheLog() {
        EventLog log = log();
        GameSessionListener listener = McpBridgeState.listener(log);
        List<Point> points = List.of(new Point(14, 24), new Point(15, 24));
        listener.onTileFlash(points, true, (short) 3);
        listener.onFlashButton(TriggerAction.MakeType.ROOM, (short) 5, null, true, 0);
        listener.onTileFlash(points, false, (short) 3);
        listener.onFlashButton(TriggerAction.MakeType.ROOM, (short) 5, null, false, 0);

        List<String> types = log.events(0).stream().map(e -> e.type()).toList();
        assertEquals(List.of("flash", "flash_button", "flash", "flash_button"), types);
        assertEquals("on for player 3: 2 tiles [(14,24)-(15,24)]", log.events(0).get(0).text());
        assertEquals("off for player 3: 2 tiles [(14,24)-(15,24)]", log.events(0).get(2).text());
        assertEquals("on ROOM 5, time 0", log.events(0).get(1).text());
        assertEquals("off ROOM 5, time 0", log.events(0).get(3).text());
    }

    @Test
    void theSoundsOfAGameEventAreLoggedAsSoundEntries() {
        EventLog log = log();
        GameSessionListener listener = McpBridgeState.listener(log);
        listener.onEvent(GameEventType.CREATURE_HURT, GameEvent.ThingFlag.CREATURE, 1, null, 0, null, new Point(1, 1));
        assertFalse(log.events(0, Set.of("sound", "sound_missing")).isEmpty());
        // They are not events of the game that the plain log shows
        assertTrue(log.events(0).isEmpty());
    }

    @Test
    void theUpdateOfTheRenderLoopLetsGoWhenThereIsNoGame() {
        AppStateManager states = stateManager();
        McpBridgeState bridge = new McpBridgeState(0);
        states.attach(bridge);
        // Neither the game server nor its client are there: nothing to read
        states.update(0.1f);
        states.update(0.1f);
        assertTrue(bridge.isInitialized());
        states.detach(bridge);
        states.update(0.1f);
        assertFalse(bridge.isInitialized());
    }
}
