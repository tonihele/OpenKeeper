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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * An MCP call all the way: from a client through {@link BridgeProxy} and the socket to the {@link McpBridgeState}
 * and back, without a GUI. The bridge is started on a port of its own and gets the game of the
 * {@link GameFixture}, which the GUI does by finding it in the state manager. The client asks, waits for the
 * answer and asks again, so nothing here waits for time to pass.
 */
@ExtendWith(Dk2SettingGuard.class)
@Timeout(300)
class BridgeSocketTest {

    private static final McpJsonMapper JSON = McpWorldServer.jsonMapper();

    private McpBridgeState bridge;
    private Client client;
    private GameFixture game;

    @BeforeEach
    void setUp() {
        bridge = new McpBridgeState(0);
        bridge.initialize(null);
    }

    @AfterEach
    void tearDown() throws IOException {
        if (client != null) {
            client.close();
        }
        bridge.cleanup(null);
        if (game != null) {
            game.close();
        }
    }

    /** The proxy of Claude Code, with its stdio replaced by pipes of the test */
    private static final class Client implements AutoCloseable {

        private final PipedOutputStream requests = new PipedOutputStream();
        private final PipedOutputStream answersOut = new PipedOutputStream();
        private final BufferedReader answers;
        private final Thread proxy;
        private final AtomicReference<Throwable> failure = new AtomicReference<>();
        private final AtomicInteger code = new AtomicInteger(-1);
        private final AtomicInteger ids = new AtomicInteger();

        Client(int port) throws IOException {
            PipedInputStream proxyIn = new PipedInputStream(requests, 1 << 16);
            answers = new BufferedReader(new InputStreamReader(new PipedInputStream(answersOut, 1 << 16), StandardCharsets.UTF_8));
            proxy = new Thread(() -> {
                try {
                    code.set(BridgeProxy.run(port, proxyIn, answersOut, new PrintStream(new ByteArrayOutputStream())));
                } catch (Throwable t) {
                    failure.set(t);
                } finally {
                    try {
                        answersOut.close();
                    } catch (IOException e) {
                        // Nothing to do
                    }
                }
            }, "test proxy");
            proxy.start();
            Map<String, Object> init = request("initialize", "{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},"
                    + "\"clientInfo\":{\"name\":\"test\",\"version\":\"1\"}}");
            assertNotNull(init.get("result"), () -> String.valueOf(init));
            send("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
        }

        private void send(String line) throws IOException {
            requests.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            requests.flush();
        }

        /** Sends a request and waits for its answer */
        Map<String, Object> request(String method, String params) throws IOException {
            int id = ids.incrementAndGet();
            send("{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"" + method + "\",\"params\":" + params + "}");
            String line = answers.readLine();
            assertNotNull(line, "the bridge answers");
            Map<String, Object> message = JSON.readValue(line, new TypeRef<Map<String, Object>>() {
            });
            assertEquals(id, ((Number) message.get("id")).intValue(), line);
            return message;
        }

        /** The result of a tool call: its text and whether it is an error */
        record Answer(boolean error, String text) {

            Map<String, Object> json() {
                try {
                    return JSON.readValue(text, new TypeRef<Map<String, Object>>() {
                    });
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }

        Answer call(String tool, String arguments) throws IOException {
            Map<String, Object> message = request("tools/call", "{\"name\":\"" + tool + "\",\"arguments\":" + arguments + "}");
            assertFalse(message.containsKey("error"), () -> "a protocol error, not a tool error: " + message);
            Map<?, ?> result = (Map<?, ?>) message.get("result");
            Map<?, ?> content = (Map<?, ?>) ((List<?>) result.get("content")).get(0);
            return new Answer(Boolean.TRUE.equals(result.get("isError")), (String) content.get("text"));
        }

        @Override
        public void close() throws IOException {
            requests.close();
            try {
                proxy.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            assertEquals(null, failure.get());
            assertEquals(0, code.get());
        }
    }

    @Test
    void withoutAGameTheToolsSaySoOverTheSocket() throws IOException {
        client = new Client(bridge.port());

        // The tools of the bridge
        Map<String, Object> list = client.request("tools/list", "{}");
        List<?> tools = (List<?>) ((Map<?, ?>) list.get("result")).get("tools");
        assertTrue(tools.stream().map(t -> ((Map<?, ?>) t).get("name")).toList().containsAll(
                List.of("level_status", "level_creatures", "level_tile", "level_events")));

        // No game yet: a tool error that says so, not a protocol error
        Client.Answer none = client.call("level_status", "{}");
        assertTrue(none.error());
        assertTrue(none.text().contains("no game is running"), none.text());
    }

    @Test
    void aCallGoesFromTheProxyThroughTheSocketToTheGameAndBack() throws IOException {
        game = GameFixture.level1();
        client = new Client(bridge.port());
        assertTrue(client.call("level_status", "{}").error(), "the game is not found yet");

        // The game is found, as the GUI does in its update
        bridge.follow(game.loop, game.session);
        game.ticks.tick(160);
        Client.Answer status = client.call("level_status", "{}");
        assertFalse(status.error(), status.text());
        assertEquals("level1", status.json().get("level").toString().toLowerCase());
        assertEquals(160L, ((Number) status.json().get("ticks")).longValue());

        Client.Answer creatures = client.call("level_creatures", "{\"owner\":3}");
        assertTrue(((Number) creatures.json().get("count")).intValue() > 0, creatures.text());

        // What the game told its player reaches the log of the bridge through the listener of the session
        Client.Answer events = client.call("level_events", "{}");
        List<?> logged = (List<?>) events.json().get("events");
        assertFalse(logged.isEmpty(), events.text());

        // A bad argument is a tool error over the same way
        Client.Answer bad = client.call("level_tile", "{\"x\":100000,\"y\":1}");
        assertTrue(bad.error());
        assertTrue(bad.text().contains("'x' must be from 0 to"), bad.text());

        // The game ends: the bridge lets go of it
        bridge.follow(null, null);
        assertTrue(client.call("level_status", "{}").error());
    }

    @Test
    void theKeepersActionsGoOverTheSocketIntoARunningGame() throws IOException {
        // The loops run on their own threads, as in the GUI: the action waits for the real tick that processes it
        game = GameFixture.level1(false, 1);
        client = new Client(bridge.port());
        bridge.follow(game.loop, game.session);
        Client.Answer tagged = client.call("level_tag_tiles", "{\"x1\":14,\"y1\":24,\"x2\":14,\"y2\":24}");
        assertFalse(tagged.error(), tagged.text());
        assertEquals(1, ((Number) tagged.json().get("tagged")).intValue());
        assertEquals(true, client.call("level_tile", "{\"x\":14,\"y\":24}").json().get("tagged"));
        Client.Answer waited = client.call("level_wait", "{\"ticks\":2}");
        assertFalse(waited.error(), waited.text());
        assertEquals(2, ((Number) waited.json().get("ticks")).intValue());

        game.loop.pause();
        Client.Answer paused = client.call("level_tag_tiles", "{\"x1\":14,\"y1\":24,\"x2\":14,\"y2\":24,\"tag\":false}");
        assertTrue(paused.error());
        assertTrue(paused.text().contains("the game is paused"), paused.text());
        game.loop.resume();
    }

    @Test
    void aStandingOrderStaysWithItsGameOverConnections() throws IOException {
        game = GameFixture.level1();
        bridge.follow(game.loop, game.session);
        client = new Client(bridge.port());
        Client.Answer started = client.call("level_heal_fighters", "{\"guardSeconds\":60}");
        assertFalse(started.error(), started.text());
        client.close();

        client = new Client(bridge.port());
        Client.Answer second = client.call("level_heal_fighters", "{\"guardSeconds\":60}");
        assertTrue(second.error(), second.text());
        assertTrue(second.text().contains("runs already"), second.text());
        assertTrue(client.call("level_orders", "{}").json().containsKey("heal"));

        // Another game starts without the orders of the one before
        try (GameFixture other = GameFixture.level1()) {
            bridge.follow(other.loop, other.session);
            Client.Answer none = client.call("level_orders", "{}");
            assertEquals(Map.of(), none.json(), none.text());
            bridge.follow(null, null);
        }
    }

    @Test
    @Timeout(60)
    void anEmptyLineOrBrokenJsonDoesNotBlockTheNextClient() throws IOException {
        for (String bad : List.of("", "{\"jsonrpc\":")) {
            try (Socket socket = connect()) {
                socket.getOutputStream().write((bad + "\n").getBytes(StandardCharsets.UTF_8));
            }
            assertTheNextClientIsAnswered();
        }
    }

    @Test
    @Timeout(60)
    void aClientThatFailedButStaysConnectedIsLetGo() throws IOException {
        try (Socket socket = connect()) {
            socket.getOutputStream().write('\n');
            assertTheNextClientIsAnswered();
            assertEquals(-1, socket.getInputStream().read(), "the bridge closed the failed connection");
        }
    }

    /** A bare connection to the bridge that does not wait for ever */
    private Socket connect() throws IOException {
        Socket socket = new Socket(InetAddress.getLoopbackAddress(), bridge.port());
        socket.setSoTimeout(20_000);
        return socket;
    }

    private void assertTheNextClientIsAnswered() throws IOException {
        try (Socket socket = connect()) {
            socket.getOutputStream().write(("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{"
                    + "\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},\"clientInfo\":{\"name\":\"test\",\"version\":\"1\"}}}\n")
                    .getBytes(StandardCharsets.UTF_8));
            String line = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)).readLine();
            assertNotNull(line, "the bridge answers");
            assertTrue(line.contains("\"result\""), line);
        }
    }

    @Test
    void theProxySaysWhenNoGameListens() throws IOException {
        int port;
        try (ServerSocket free = new ServerSocket(0)) {
            port = free.getLocalPort();
        }
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = BridgeProxy.run(port, new ByteArrayInputStream(new byte[0]), new ByteArrayOutputStream(), new PrintStream(err));
        assertEquals(1, code);
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("no game listens on localhost:" + port), err.toString());
    }
}
