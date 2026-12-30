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

import com.jme3.network.HostedConnection;
import com.simsilica.es.EntityId;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.network.message.GameLoadProgressData;
import toniarts.openkeeper.game.network.message.MessagePlayerInfo;
import toniarts.openkeeper.game.network.message.MessageServerInfo;
import toniarts.openkeeper.game.network.message.MessageTime;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The network messages, and the server side listener that answers the time and the player info
 */
class NetworkMessagesTest {

    @Test
    void timeMessageKeepsTheSentTimeWhenTheServerUpdatesTheGameTime() {
        MessageTime sent = new MessageTime(100L);
        assertEquals(100L, sent.getTime());
        assertEquals(100L, sent.getSentTime());

        MessageTime answer = sent.updateGameTime(250L);

        assertEquals(250L, answer.getTime());
        assertEquals(100L, answer.getSentTime());
        assertEquals("MessageTime(time=250, sent=100)", answer.toString());
        assertEquals(3L, new MessageTime(7L, 3L).getSentTime());
        assertEquals(0L, new MessageTime().getTime());
    }

    @Test
    void playerInfoCarriesTheNameMemoryOrEntity() {
        MessagePlayerInfo info = new MessagePlayerInfo("Alice", 16);
        assertEquals("Alice", info.getName());
        assertEquals(16, info.getMemory());
        assertNull(info.getEntityId());
        assertTrue(info.toString().contains("name=Alice"));

        MessagePlayerInfo byEntity = new MessagePlayerInfo(new EntityId(9));
        assertEquals(new EntityId(9), byEntity.getEntityId());
        assertNull(byEntity.getName());
    }

    @Test
    void serverInfoCarriesTheName() {
        assertEquals("Keep", new MessageServerInfo("Keep").getName());
        assertNull(new MessageServerInfo().getName());
    }

    @Test
    void loadProgressIsSentUnreliably() {
        GameLoadProgressData data = new GameLoadProgressData((short) 4, 0.25f);
        assertFalse(data.isReliable());
        assertEquals(4, data.getKeeperId());
        assertEquals(0.25f, data.getProgress());
        data.setKeeperId((short) 5);
        data.setProgress(0.75f);
        assertEquals(5, data.getKeeperId());
        assertEquals(0.75f, data.getProgress());
    }

    @Test
    void serverListenerAnswersTimeAndPlayerInfoMessages() throws Exception {
        NetworkServer server = new NetworkServer("Keep", 1);
        List<Object> sent = new ArrayList<>();
        HostedConnection source = (HostedConnection) Proxy.newProxyInstance(HostedConnection.class.getClassLoader(),
                new Class<?>[]{HostedConnection.class}, (proxy, method, args) -> {
                    if (method.getName().equals("send")) {
                        sent.add(args[0]);
                    }
                    return null;
                });
        ServerListener listener = new ServerListener(server);

        listener.messageReceived(source, new MessageTime(10L));
        assertEquals(1, sent.size());
        MessageTime answer = (MessageTime) sent.get(0);
        assertEquals(10L, answer.getSentTime());
        assertTrue(answer.isReliable());

        sent.clear();
        listener.messageReceived(source, new MessagePlayerInfo("Bob", 8));
        assertEquals(2, sent.size());
        MessagePlayerInfo info = (MessagePlayerInfo) sent.get(0);
        assertEquals("Bob", info.getName());
        assertEquals(8, info.getMemory());
        assertTrue(sent.get(1) instanceof MessageTime);

        sent.clear();
        listener.messageReceived(source, new MessageServerInfo("ignored"));
        assertTrue(sent.isEmpty());
    }
}
