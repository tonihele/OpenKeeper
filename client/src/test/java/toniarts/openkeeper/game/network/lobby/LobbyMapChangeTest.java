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
package toniarts.openkeeper.game.network.lobby;

import com.jme3.network.HostedConnection;
import com.jme3.network.Server;
import com.jme3.network.service.HostedServiceManager;
import com.jme3.network.service.rmi.RmiHostedService;
import com.jme3.network.service.rpc.RpcHostedService;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.lobby.ClientInfo;
import toniarts.openkeeper.game.state.lobby.LobbySession;
import toniarts.openkeeper.game.state.lobby.LobbySessionListener;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A player is only ready for the map they said it for
 */
class LobbyMapChangeTest {

    @Test
    void theServerClearsTheReadyPlayers() throws Exception {
        HostedServiceManager services = new HostedServiceManager(stub(Server.class));
        services.addServices(new RpcHostedService(), new RmiHostedService());
        LobbyHostedService lobby = new LobbyHostedService();
        services.addService(lobby);
        ClientInfo human = client(0, false, Player.KEEPER1_ID);
        ClientInfo computer = client(-1, true, Player.KEEPER2_ID);
        for (ClientInfo clientInfo : new ClientInfo[]{human, computer}) {
            join(lobby, clientInfo);
        }

        lobby.setMap("Arena", 4);

        assertFalse(human.isReady());
        assertTrue(computer.isReady());
    }

    @Test
    void theClientIsNotReadyForTheNewMap() throws Exception {
        LobbyClientService client = new LobbyClientService();
        field(LobbyClientService.class, "delegate").set(client, stub(LobbySession.class));
        client.setReady(true);
        assertTrue(client.isReady());

        ((LobbySessionListener) field(LobbyClientService.class, "sessionCallback").get(client)).onMapChanged("Arena");

        assertFalse(client.isReady());
    }

    private static ClientInfo client(int id, boolean ai, short keeperId) {
        ClientInfo info = new ClientInfo(0, null, id);
        info.setKeeper(new Keeper(ai, keeperId));
        info.setReady(true);
        return info;
    }

    /**
     * Puts the player in the lobby without opening a connection
     */
    @SuppressWarnings("unchecked")
    private static void join(LobbyHostedService lobby, ClientInfo clientInfo) throws Exception {
        Class<?> sessionClass = Class.forName(LobbyHostedService.class.getName() + "$LobbySessionImpl");
        var constructor = sessionClass.getDeclaredConstructor(LobbyHostedService.class, HostedConnection.class, ClientInfo.class);
        constructor.setAccessible(true);
        Object session = constructor.newInstance(lobby, null, clientInfo);
        field(sessionClass, "callback").set(session, stub(LobbySessionListener.class));
        ((Map<ClientInfo, Object>) field(LobbyHostedService.class, "players").get(lobby)).put(clientInfo, session);
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> null);
    }
}
