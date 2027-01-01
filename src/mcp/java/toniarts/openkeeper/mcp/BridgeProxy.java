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

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.Socket;

/**
 * A stdio proxy for Claude Code to the MCP bridge of a running game: it copies stdin to the bridge's socket
 * ({@code localhost}) and the socket to stdout, nothing else. Usage: {@code BridgeProxy <port>}. Claude Code
 * starts it as a stdio MCP server, see docs/mcp-world.md.
 */
public final class BridgeProxy {

    private BridgeProxy() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 1) {
            System.err.println("usage: BridgeProxy <port>, the port the game was started with (-mcp <port>)");
            System.exit(2);
        }
        int code = run(Integer.parseInt(args[0]), System.in, System.out, System.err);
        if (code != 0) {
            System.exit(code);
        }
    }

    /**
     * Copies the requests to the bridge and its answers back, until the bridge closes
     *
     * @param port the port of the bridge on localhost
     * @param in the requests, the end of them is told to the bridge, which answers what was asked and closes
     * @param out the answers
     * @param err where to say that no game listens
     * @return the exit code, 0 if the session ended as it should
     * @throws IOException if the connection fails
     */
    static int run(int port, InputStream in, OutputStream out, PrintStream err) throws IOException {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            Thread requests = new Thread(() -> {
                try {
                    copy(in, socket.getOutputStream());
                    // The input ended: tell the bridge, it answers what was asked and closes
                    socket.shutdownOutput();
                } catch (IOException e) {
                    // The bridge closed
                }
            }, "requests");
            requests.setDaemon(true);
            requests.start();
            copy(socket.getInputStream(), out);
            return 0;
        } catch (ConnectException e) {
            err.println("no game listens on localhost:" + port + ", start it with -mcp " + port + " (gradlew runWithMcp)");
            return 1;
        }
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) >= 0) {
            out.write(buffer, 0, read);
            out.flush();
        }
    }
}
