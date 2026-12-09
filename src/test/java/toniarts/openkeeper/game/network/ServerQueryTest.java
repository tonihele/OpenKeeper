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
package toniarts.openkeeper.game.network;

import java.net.ServerSocket;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The old LAN server search, without any server to find
 */
@SuppressWarnings("deprecation")
class ServerQueryTest {

    @Test
    void anUnreachableServerIsSkippedAndTheQueueEmptied() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        LinkedList<NetworkServer> queue = new LinkedList<>();
        queue.add(new NetworkServer("nobody", closedPort));
        List<NetworkServer> found = new CopyOnWriteArrayList<>();
        ServerQuery query = new ServerQuery(queue) {
            @Override
            public void onFound(NetworkServer server) {
                found.add(server);
            }
        };

        query.start();
        query.join(15000);

        assertTrue(queue.isEmpty());
        assertTrue(found.isEmpty());
    }

    @Test
    void anInterruptedQueryLeavesTheQueueAlone() throws Exception {
        LinkedList<NetworkServer> queue = new LinkedList<>();
        queue.add(new NetworkServer("nobody", 1));
        ServerQuery query = new ServerQuery(queue) {
            @Override
            public void onFound(NetworkServer server) {
            }
        };
        query.interrupt();
        query.run(); // skipcq: JAVA-W0135 runs the query on the test thread on purpose

        assertEquals(1, queue.size());
    }

    @Test
    void theSearchStartsWithNothingFound() throws Exception {
        LocalServerSearch search = new LocalServerSearch(7575) {
            @Override
            public void onFound(NetworkServer server) {
            }
        };

        assertTrue(search.getServers().isEmpty());
    }
}
