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
package toniarts.openkeeper.game.network.game;

import com.jme3.network.Client;
import com.jme3.network.HostedConnection;
import com.jme3.network.Server;
import com.jme3.network.service.ClientServiceManager;
import com.jme3.network.service.HostedServiceManager;
import com.jme3.network.service.rmi.RmiClientService;
import com.jme3.network.service.rmi.RmiHostedService;
import com.jme3.network.service.rpc.RpcClientService;
import com.jme3.network.service.rpc.RpcHostedService;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.lobby.ClientInfo;
import toniarts.openkeeper.game.state.session.GameSession;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Both ends of the game session after the connection between them is gone
 */
class LostConnectionTest {

    @Test
    void theServerForgetsThePlayer() {
        RpcHostedService rpc = new RpcHostedService();
        RmiHostedService rmi = new RmiHostedService();
        GameHostedService game = new GameHostedService();
        new HostedServiceManager(stub(Server.class, (proxy, method, args) -> null)).addServices(rpc, rmi, game);
        Map<String, Object> attributes = new HashMap<>();
        HostedConnection guest = stub(HostedConnection.class, (proxy, method, args) -> switch (method.getName()) {
            case "setAttribute" -> attributes.put((String) args[0], args[1]);
            case "getAttribute" -> attributes.get((String) args[0]);
            case "hashCode" -> 1;
            case "equals" -> proxy == args[0];
            default -> null;
        });
        rpc.startHostingOnConnection(guest);
        rmi.startHostingOnConnection(guest);
        ClientInfo player = new ClientInfo(0, null, 1);
        player.setKeeper(new Keeper(false, Player.KEEPER2_ID));
        game.startHostingOnConnection(guest, player);

        game.stopHostingOnConnection(guest);

        // Talking to a player who isn't there throws in the middle of the game logic
        assertDoesNotThrow(() -> game.onManaChange(Player.KEEPER1_ID, 100, 0, 0));
    }

    @Test
    void theCommandsOfThePlayerGoNowhere() {
        List<String> commands = new ArrayList<>();
        GameSession session = stub(GameSession.class, (proxy, method, args) -> {
            commands.add(method.getName());
            return null;
        });
        boolean[] connected = {true};
        Client client = stub(Client.class, (proxy, method, args) -> method.getName().equals("isConnected") ? connected[0] : null);
        GameClientService game = new GameClientService();
        new ClientServiceManager(client).addServices(new RpcClientService(), new RmiClientService() {
            @Override
            public <T> T getRemoteObject(Class<T> type) {
                return type.cast(session);
            }
        }, game);
        game.pauseGame();

        connected[0] = false;
        game.endPossession();
        game.exitGame();

        assertEquals(List.of("pauseGame"), commands);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
}
