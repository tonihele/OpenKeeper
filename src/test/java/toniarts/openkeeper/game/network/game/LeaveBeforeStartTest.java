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

import com.jme3.network.HostedConnection;
import com.jme3.network.Server;
import com.jme3.network.service.HostedServiceManager;
import com.jme3.network.service.rmi.RmiHostedService;
import com.jme3.network.service.rpc.RpcHostedService;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.lobby.ClientInfo;
import toniarts.openkeeper.game.state.session.GameSession;
import toniarts.openkeeper.game.state.session.GameSessionListener;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A player who said ready and left doesn't keep the others from playing
 */
class LeaveBeforeStartTest {

    private final RpcHostedService rpc = new RpcHostedService();
    private final RmiHostedService rmi = new RmiHostedService();
    private final GameHostedService game = new GameHostedService();
    private final List<Short> started = new ArrayList<>();
    private final HostedConnection guest = connection();
    private Map<ClientInfo, GameSession> players;

    @BeforeEach
    void readyUp() throws Exception {
        new HostedServiceManager(stub(Server.class, (proxy, method, args) -> null)).addServices(rpc, rmi, game);
        players = players();
        ready(connection(), Player.KEEPER1_ID);
        ready(guest, Player.KEEPER2_ID);
    }

    @Test
    void theGuestLeavesTheLobby() {
        game.stopHostingOnConnection(guest);

        session(Player.KEEPER1_ID).loadComplete();

        assertEquals(List.of(Player.KEEPER1_ID), started);
    }

    @Test
    void theGuestLeavesWhileTheOthersWait() {
        session(Player.KEEPER1_ID).loadComplete();
        assertEquals(List.of(), started);

        game.stopHostingOnConnection(guest);

        assertEquals(List.of(Player.KEEPER1_ID), started);
    }

    @Test
    void theGameStartsOnlyOnce() {
        session(Player.KEEPER1_ID).loadComplete();
        session(Player.KEEPER2_ID).loadComplete();
        started.clear();

        game.stopHostingOnConnection(guest);

        assertEquals(List.of(), started);
    }

    private void ready(HostedConnection connection, short keeperId) throws Exception {
        rpc.startHostingOnConnection(connection);
        rmi.startHostingOnConnection(connection);
        ClientInfo player = new ClientInfo(0, null, keeperId);
        player.setKeeper(new Keeper(false, keeperId));
        game.startHostingOnConnection(connection, player);

        // What the client would have shared
        GameSession session = players.get(player);
        field(session.getClass(), "callback").set(session, stub(GameSessionListener.class, (proxy, method, args) -> {
            if (method.getName().equals("onGameStarted")) {
                started.add(keeperId);
            }
            return null;
        }));
    }

    private GameSession session(short keeperId) {
        return players.entrySet().stream().filter(player -> player.getKey().getKeeper().getId() == keeperId)
                .findFirst().orElseThrow().getValue();
    }

    @SuppressWarnings("unchecked")
    private Map<ClientInfo, GameSession> players() throws Exception {
        return (Map<ClientInfo, GameSession>) field(GameHostedService.class, "players").get(game);
    }

    private static HostedConnection connection() {
        Map<String, Object> attributes = new HashMap<>();
        return stub(HostedConnection.class, (proxy, method, args) -> switch (method.getName()) {
            case "setAttribute" -> args[1] == null ? attributes.remove((String) args[0]) : attributes.put((String) args[0], args[1]);
            case "getAttribute" -> attributes.get((String) args[0]);
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            default -> null;
        });
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
}
