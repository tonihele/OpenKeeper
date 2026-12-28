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

import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;
import tools.jackson.databind.json.JsonMapper;

/**
 * An MCP server over stdio that lets an agent drive the headless synthetic game world: create it, place
 * creatures and rooms, let time run and look at the state. stdout carries only the protocol, everything else
 * goes to stderr. See docs/mcp-world.md.
 */
public final class McpWorldServer {

    public static final String NAME = "openkeeper-world";
    public static final String VERSION = "0.1.0";
    static final String INSTRUCTIONS = "Drives a headless OpenKeeper game world on a small synthetic level (no Dungeon Keeper II "
            + "files, no graphics). Start with new_world, then step to let time run and inspect with world_summary, "
            + "list_creatures, creature_info and tile_info. Keepers are player ids 3 (keeper) and 4 (rival). "
            + "Tiles are [x, y].";

    private McpWorldServer() {
    }

    /**
     * Starts a server on the given streams. The SDK reads requests on its own threads
     *
     * @param in the requests, one JSON-RPC message a line
     * @param out the responses
     * @param tools the tools to serve
     * @return the running server
     */
    public static McpSyncServer start(InputStream in, OutputStream out, WorldTools tools) {
        StdioServerTransportProvider transport = new StdioServerTransportProvider(jsonMapper(), in, out);
        return McpServer.sync(transport)
                .serverInfo(NAME, VERSION)
                .instructions(INSTRUCTIONS)
                .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build())
                .jsonMapper(jsonMapper())
                .tools(tools.specifications())
                .build();
    }

    public static McpJsonMapper jsonMapper() {
        return new JacksonMcpJsonMapper(JsonMapper.builder().build());
    }

    public static void main(String[] args) throws InterruptedException {
        // The protocol owns stdout, whatever the game prints goes to stderr
        OutputStream stdout = new FileOutputStream(FileDescriptor.out);
        System.setOut(System.err);
        quietLogging(Boolean.getBoolean("mcpWorld.verbose") ? Level.INFO : Level.WARNING);
        serve(new FileInputStream(FileDescriptor.in), stdout);
        System.exit(0);
    }

    /**
     * Serves until the input ends, then answers what was asked and closes the server
     *
     * @param input the requests
     * @param output the responses
     */
    static void serve(InputStream input, OutputStream output) throws InterruptedException {
        serve(input, output, new WorldTools(jsonMapper()));
    }

    /**
     * Serves the given tools, see {@link #serve(InputStream, OutputStream)}
     *
     * @param input the requests
     * @param output the responses
     * @param tools the tools to serve, closed at the end
     */
    static void serve(InputStream input, OutputStream output, WorldTools tools) throws InterruptedException {
        CountDownLatch endOfInput = new CountDownLatch(1);
        CountDownLatch closed = new CountDownLatch(1);
        AtomicLong lastWrite = new AtomicLong(System.nanoTime());
        InputStream in = new FilterInputStream(input) {
            @Override
            public int read() throws IOException {
                return ended(super.read());
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                return ended(super.read(b, off, len));
            }

            private int ended(int read) {
                if (read < 0) {
                    // The transport drops the requests it has not answered yet when it sees the end, so it
                    // only sees it once they are answered
                    endOfInput.countDown();
                    try {
                        closed.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                return read;
            }
        };
        OutputStream out = new FilterOutputStream(output) {
            @Override
            public void write(byte[] b, int off, int len) throws IOException {
                out.write(b, off, len);
                lastWrite.set(System.nanoTime());
            }
        };
        McpSyncServer server = start(in, out, tools);
        System.err.println(NAME + " " + VERSION + " is serving on stdio");

        endOfInput.await();
        long quiet = TimeUnit.MILLISECONDS.toNanos(300);
        do {
            Thread.sleep(100);
            tools.awaitIdle();
        } while (System.nanoTime() - lastWrite.get() < quiet);
        server.closeGracefully();
        tools.close();
        closed.countDown();
    }

    static void quietLogging(Level level) {
        Logger root = Logger.getLogger("");
        root.setLevel(level);
        for (Handler handler : root.getHandlers()) {
            handler.setLevel(level);
        }
    }
}
