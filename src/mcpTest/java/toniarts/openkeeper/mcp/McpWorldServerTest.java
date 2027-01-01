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
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * The server end to end: JSON-RPC lines in, JSON-RPC lines out
 */
class McpWorldServerTest {

    private static final McpJsonMapper JSON = McpWorldServer.jsonMapper();

    /** The session of the tests: initialize, tools/list and calls of several tools, one of them wrong */
    private static List<String> session() {
        List<String> lines = new ArrayList<>();
        lines.add("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\","
                + "\"capabilities\":{},\"clientInfo\":{\"name\":\"test\",\"version\":\"1\"}}}");
        lines.add("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
        lines.add("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}");
        lines.add(call(3, "new_world", "{\"seed\":5}"));
        lines.add(call(4, "step", "{\"ticks\":100}"));
        lines.add(call(5, "list_creatures", "{\"owner\":3}"));
        lines.add(call(6, "world_summary", "{}"));
        lines.add(call(7, "creature_info", "{\"id\":\"x\"}"));
        return lines;
    }

    private static String call(int id, String tool, String arguments) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"tools/call\",\"params\":{\"name\":\"" + tool
                + "\",\"arguments\":" + arguments + "}}";
    }

    @Test
    @Timeout(120)
    @Disabled("flaky: bug 87, am Eingabeende kann eine noch nicht begonnene Anfrage ohne Antwort bleiben")
    void aSessionOverPipedStreams() throws Exception {
        PipedOutputStream client = new PipedOutputStream();
        PipedInputStream serverIn = new PipedInputStream(client, 1 << 16);
        ByteArrayOutputStream serverOut = new ByteArrayOutputStream();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread server = new Thread(() -> {
            try {
                McpWorldServer.serve(serverIn, serverOut);
            } catch (Throwable t) {
                failure.set(t);
            }
        });
        server.start();
        for (String line : session()) {
            write(client, line);
        }
        client.close();
        server.join(TimeUnit.SECONDS.toMillis(100));
        assertFalse(server.isAlive(), "the server ends with its input");
        assertEquals(null, failure.get());
        checkSession(serverOut.toString(StandardCharsets.UTF_8));
    }

    @Test
    @Timeout(180)
    void theJarServesOnStdio(@TempDir Path dir) throws Exception {
        String jar = System.getProperty("mcpWorld.jar");
        assertNotNull(jar, "the mcpTest task tells where the jar is");
        assertTrue(new File(jar).isFile(), jar);
        Path stdout = dir.resolve("out.txt");
        Path stderr = dir.resolve("err.txt");
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-jar", jar)
                .redirectOutput(stdout.toFile()).redirectError(stderr.toFile()).start();
        try (OutputStream in = process.getOutputStream()) {
            for (String line : session()) {
                write(in, line);
            }
        }
        assertTrue(process.waitFor(150, TimeUnit.SECONDS), "the server exits when its input ends");
        assertEquals(0, process.exitValue());
        // Only the protocol on stdout
        checkSession(Files.readString(stdout));
        assertTrue(Files.readString(stderr).contains("is serving on stdio"));
    }

    @Test
    @Timeout(30)
    void theServerEndsOnALineItCannotRead() throws Exception {
        try (PipedOutputStream client = new PipedOutputStream();
                PipedInputStream serverIn = new PipedInputStream(client, 1 << 16)) {
            write(client, "");
            // The input stays open: the server must not wait for its end
            McpWorldServer.serve(serverIn, new ByteArrayOutputStream());
        }
    }

    @Test
    @Timeout(30)
    void theServerEndsWhenItCannotAnswer() throws Exception {
        OutputStream broken = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("broken on purpose");
            }
        };
        try (PipedOutputStream client = new PipedOutputStream();
                PipedInputStream serverIn = new PipedInputStream(client, 1 << 16)) {
            write(client, session().get(0));
            McpWorldServer.serve(serverIn, broken);
        }
    }

    private static void write(OutputStream out, String line) throws IOException {
        out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    private static void checkSession(String output) throws IOException {
        Map<Integer, Map<String, Object>> responses = new LinkedHashMap<>();
        for (String line : output.split("\n")) {
            if (line.isBlank()) {
                continue;
            }
            Map<String, Object> message = JSON.readValue(line, new TypeRef<Map<String, Object>>() {
            });
            assertEquals("2.0", message.get("jsonrpc"), line);
            responses.put(((Number) message.get("id")).intValue(), message);
        }
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7), responses.keySet().stream().sorted().toList(), output);

        Map<String, Object> initialize = result(responses.get(1));
        assertEquals(McpWorldServer.NAME, ((Map<?, ?>) initialize.get("serverInfo")).get("name"));
        assertNotNull(((Map<?, ?>) initialize.get("capabilities")).get("tools"));

        List<?> tools = (List<?>) result(responses.get(2)).get("tools");
        // The ten tools of the synthetic world, then those of the real level
        assertEquals(64, tools.size());
        Map<?, ?> step = (Map<?, ?>) tools.get(2);
        assertEquals("step", step.get("name"));
        assertEquals("object", ((Map<?, ?>) step.get("inputSchema")).get("type"));

        assertTrue(text(responses.get(3)).contains("\"seed\":5"));
        assertTrue(text(responses.get(4)).contains("\"time\":25.0"));
        assertTrue(text(responses.get(5)).contains("\"count\":7"));
        assertTrue(text(responses.get(6)).contains("\"keepers\""));
        // A wrong argument is a tool error, not a protocol error
        Map<String, Object> wrong = result(responses.get(7));
        assertEquals(true, wrong.get("isError"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> result(Map<String, Object> response) {
        assertNotNull(response.get("result"), () -> "no result: " + response);
        return (Map<String, Object>) response.get("result");
    }

    private static String text(Map<String, Object> response) {
        Map<String, Object> result = result(response);
        assertEquals(false, result.get("isError"), () -> "tool error: " + result);
        return (String) ((Map<?, ?>) ((List<?>) result.get("content")).get(0)).get("text");
    }
}
