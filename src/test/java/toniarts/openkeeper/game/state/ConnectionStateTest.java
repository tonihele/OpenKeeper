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

import com.jme3.app.state.AppStateManager;
import com.jme3.network.ClientStateListener;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import toniarts.openkeeper.HeadlessApp;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The connection of the multiplayer game: hosting a game starts a server of
 * its own and logs in to it, a lost connection or a refused login is told
 * to the listeners or ends the connection, and nothing is told while it
 * closes
 */
class ConnectionStateTest {

    private HeadlessApp headless;
    private AppStateManager stateManager;
    private final List<String> errors = new ArrayList<>();

    @BeforeEach
    void setUp() {
        headless = new HeadlessApp();
        stateManager = headless.app().getStateManager();
    }

    @AfterEach
    void tearDown() {
        headless.close();
    }

    private static int freePort() throws java.io.IOException {
        try (java.net.ServerSocket socket = new java.net.ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private boolean runUntil(BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < end) {
            stateManager.update(0.05f);
            headless.runQueuedTasks();
            if (condition.getAsBoolean()) {
                return true;
            }
            Thread.sleep(20);
        }
        return false;
    }

    /** A connection that is not started, as the state manager would hold it */
    private ConnectionState unstarted() throws ReflectiveOperationException {
        ConnectionState connection = new ConnectionState("localhost", 1, "Keeper");
        connection.addConnectionErrorListener((title, message, e, fatal) -> errors.add(title + ": " + message + " " + fatal));
        HeadlessApp.set(connection, "stateManager", stateManager);
        stateManager.attach(connection);
        return connection;
    }

    @Test
    void aLostConnectionIsToldToTheListeners() throws ReflectiveOperationException {
        ConnectionState connection = unstarted();

        connection.onDisconnected(null);
        ClientStateListener.DisconnectInfo info = new ClientStateListener.DisconnectInfo();
        info.reason = "Kicked";
        connection.onDisconnected(info);

        assertEquals(List.of("Disconnected: Unknown error true", "Disconnect: Kicked true"), errors);
        assertFalse(connection.isGameHost());
        assertNull(connection.getLobbyService(), "only the host has the lobby of the server");
        assertNull(connection.getGameSessionServerService());
    }

    @Test
    void aRefusedLoginEndsTheConnectionWithoutAWord() throws ReflectiveOperationException {
        ConnectionState connection = unstarted();

        connection.onLoggedOn(true);
        assertSame(connection, stateManager.getState(ConnectionState.class));

        connection.onLoggedOn(false);
        assertNull(stateManager.getState(ConnectionState.class));

        // Closing, losing the connection is no news
        connection.onDisconnected(null);
        assertTrue(errors.isEmpty());
    }
}
