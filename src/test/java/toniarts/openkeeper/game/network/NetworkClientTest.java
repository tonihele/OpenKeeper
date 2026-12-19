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

import com.jme3.network.serializing.Serializer;
import com.simsilica.es.EntityId;
import java.io.IOException;
import java.net.ServerSocket;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import toniarts.openkeeper.game.network.message.MessageTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * Checks the message handling of {@link NetworkClient}
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class NetworkClientTest {

    @Test
    void roundTripTimeMessageIsHandled() throws Exception {
        // Touching the Serializer first initializes it before FieldSerializer, see NetworkServerTest
        Serializer.getExactSerializerRegistration(EntityId.class);
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        NetworkServer server = new NetworkServer("Test Keep", port);
        NetworkClient client = null;
        try {
            server.start();
            client = new NetworkClient("127.0.0.1", port);

            // The sent time differs from the time, which makes the client report the ping
            MessageTime message = new MessageTime(5L, 3L);
            NetworkClient pinged = client;
            assertDoesNotThrow(() -> pinged.onMessageTime(message));
        } finally {
            if (client != null) {
                client.close();
            }
            server.close();
        }
    }
}
