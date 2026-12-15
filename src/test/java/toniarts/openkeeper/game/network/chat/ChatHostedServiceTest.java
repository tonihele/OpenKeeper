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
package toniarts.openkeeper.game.network.chat;

import com.jme3.network.HostedConnection;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.network.lobby.LobbyHostedService;

/**
 * The server sends a chat line only to the players it is meant for
 */
class ChatHostedServiceTest {

    private final ChatHostedService service = new ChatHostedService();
    private final List<Keeper> keepers = new ArrayList<>();

    @Test
    void aLineGoesToEveryoneToAlliesOrToOnePlayer() throws Exception {
        Client first = connect((short) 3);
        Client second = connect((short) 4);
        Client third = connect((short) 5);
        keepers.get(0).createAlliance((short) 4);
        keepers.get(1).createAlliance((short) 3);
        service.setKeepers(keepers);

        first.session.sendMessage("all");
        first.session.sendMessageToAllies("allies");
        first.session.sendMessageToPlayer("one", (short) 5);
        third.session.sendMessageToAllies("alone");

        assertEquals(List.of("all"), first.lines);
        assertEquals(List.of("all", "allies"), second.lines);
        assertEquals(List.of("all", "one"), third.lines);
    }

    @Test
    void nobodyIsAnAllyBeforeTheGame() throws Exception {
        Client first = connect((short) 3);
        Client second = connect((short) 4);

        first.session.sendMessageToAllies("allies");

        assertEquals(List.of(), first.lines);
        assertEquals(List.of(), second.lines);
    }

    @SuppressWarnings("unchecked")
    private Client connect(short keeperId) throws Exception {
        keepers.add(new Keeper(false, keeperId));
        List<String> lines = new ArrayList<>();
        HostedConnection conn = (HostedConnection) Proxy.newProxyInstance(HostedConnection.class.getClassLoader(),
                new Class<?>[]{HostedConnection.class}, (proxy, method, arguments) -> switch (method.getName()) {
            case "getAttribute" ->
                LobbyHostedService.ATTRIBUTE_KEEPER_ID.equals(arguments[0]) ? keeperId : null;
            case "getId" ->
                (int) keeperId;
            default ->
                null;
        });
        ChatSessionListener callback = (ChatSessionListener) Proxy.newProxyInstance(ChatSessionListener.class.getClassLoader(),
                new Class<?>[]{ChatSessionListener.class}, (proxy, method, arguments) -> {
                    assertEquals("newMessage", method.getName());
                    lines.add((String) arguments[3]);
                    return null;
                });

        // The session of a connected player, without opening sockets
        Class<?> sessionClass = Class.forName(ChatHostedService.class.getName() + "$ChatSessionImpl");
        var constructor = sessionClass.getDeclaredConstructor(ChatHostedService.class, HostedConnection.class, String.class);
        constructor.setAccessible(true);
        Object session = constructor.newInstance(service, conn, "Keeper " + keeperId);
        var callbackField = sessionClass.getDeclaredField("callback");
        callbackField.setAccessible(true);
        callbackField.set(session, callback);
        var playersField = ChatHostedService.class.getDeclaredField("players");
        playersField.setAccessible(true);
        ((List<Object>) playersField.get(service)).add(session);

        return new Client((ChatSession) session, lines);
    }

    private record Client(ChatSession session, List<String> lines) {

    }
}
