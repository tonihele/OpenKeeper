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

import com.jme3.network.Client;
import com.jme3.network.serializing.Serializer;
import com.simsilica.es.EntityId;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class NetworkClientTest {

    /**
     * Whoever closes the client goes on, a host shuts its server down next
     */
    @Test
    void closingAConnectionThatIsJustClosingDoesNotThrow() throws Exception {
        AtomicInteger closes = new AtomicInteger();
        Client closingClient = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[]{Client.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "isConnected" -> true;
            case "close" -> {
                closes.incrementAndGet();
                throw new NullPointerException("The reader thread closed the socket");
            }
            default -> throw new UnsupportedOperationException(method.getName());
        });

        // Touching the Serializer first initializes it before FieldSerializer
        Serializer.getExactSerializerRegistration(EntityId.class);
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            NetworkClient networkClient = new NetworkClient(server.getInetAddress().getHostAddress(), server.getLocalPort());
            Field client = NetworkClient.class.getDeclaredField("client");
            client.setAccessible(true);
            client.set(networkClient, closingClient);

            assertDoesNotThrow(networkClient::close);
        }

        assertEquals(1, closes.get());
    }
}
