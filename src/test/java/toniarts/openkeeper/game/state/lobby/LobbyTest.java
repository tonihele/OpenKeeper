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
package toniarts.openkeeper.game.state.lobby;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.AI;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The local lobby of a skirmish and the rules for the players of a lobby
 */
class LobbyTest {

    private HeadlessApp headless;

    @BeforeEach
    void texts() {
        // The name of the human player is a text of the game
        headless = new HeadlessApp();
    }

    @AfterEach
    void close() {
        headless.close();
    }

    private static ClientInfo client(int id, boolean ai, short keeperId) {
        ClientInfo info = new ClientInfo(1024, "127.0.0.1", id);
        info.setKeeper(new Keeper(ai, keeperId));
        info.setName("Player " + id);
        return info;
    }

    @Test
    void clientInfoIsIdentifiedByItsId() {
        ClientInfo info = client(3, false, Player.KEEPER1_ID);
        info.setPing(42);
        info.setLoadingProgress(0.5f);
        info.setLoaded(true);
        info.setReadyToLoad(true);
        info.setReady(true);
        info.setId(4);

        assertEquals(42, info.getPing());
        assertEquals("127.0.0.1", info.getAddress());
        assertEquals(1024, info.getSystemMemory());
        assertEquals(0.5f, info.getLoadingProgress());
        assertTrue(info.isLoaded());
        assertTrue(info.isReadyToLoad());
        assertTrue(info.isReady());
        assertEquals(4, info.getId());
        assertEquals("Player 3", info.getName());

        assertEquals(info, info); // skipcq: JAVA-E1012 equals must be reflexive
        assertEquals(client(4, true, Player.KEEPER2_ID), info);
        assertEquals(client(4, true, Player.KEEPER2_ID).hashCode(), info.hashCode());
        assertNotEquals(client(5, false, Player.KEEPER1_ID), info);
        assertFalse(info.equals(null));
        assertNotEquals("4", info);

        ClientInfo computer = client(6, true, Player.KEEPER2_ID);
        assertEquals(computer.getKeeper().getAiType().toString(), computer.getName(), "computer players are named by their kind");
        assertEquals(0, new ClientInfo().getId());
    }

    @Test
    void nextKeeperFillsTheFirstGap() {
        Set<ClientInfo> players = new HashSet<>(List.of(client(0, false, Player.KEEPER1_ID), client(1, true, (short) (Player.KEEPER1_ID + 2))));

        Keeper next = LobbyUtils.getNextKeeper(true, players);

        assertEquals(Player.KEEPER2_ID, next.getId());
        assertTrue(next.isAi());
        assertEquals(Player.KEEPER1_ID, LobbyUtils.getNextKeeper(false, Set.of()).getId());
    }

    @Test
    void compactingKicksComputerPlayersAndRenumbersTheKeepers() {
        ClientInfo human = client(0, false, Player.KEEPER1_ID);
        ClientInfo otherHuman = client(1, false, (short) (Player.KEEPER1_ID + 3));
        ClientInfo computer = client(2, true, (short) (Player.KEEPER1_ID + 2));
        ClientInfo lastComputer = client(3, true, (short) (Player.KEEPER1_ID + 4));
        Set<ClientInfo> players = new HashSet<>(List.of(human, otherHuman, computer, lastComputer));

        Set<ClientInfo> kicked = LobbyUtils.compactPlayers(players, 3);

        assertEquals(Set.of(lastComputer), kicked, "the computer player with the highest keeper goes");
        assertEquals(Player.KEEPER1_ID, human.getKeeper().getId());
        assertEquals(Player.KEEPER2_ID, computer.getKeeper().getId());
        assertEquals(Player.KEEPER1_ID + 2, otherHuman.getKeeper().getId());

        // Humans are never kicked
        Set<ClientInfo> humans = new HashSet<>(List.of(client(5, false, Player.KEEPER1_ID), client(6, false, Player.KEEPER2_ID)));
        assertTrue(LobbyUtils.compactPlayers(humans, 1).isEmpty());
    }

    @Test
    void localLobbyHasThePlayerAndAComputerPlayer() {
        LocalLobby lobby = new LocalLobby();
        List<Object[]> events = new ArrayList<>();
        LobbySessionListener listener = new LobbySessionListener() {
            @Override
            public void onPlayerListChanged(List<ClientInfo> players) {
                events.add(new Object[]{"players", players.size()});
            }

            @Override
            public void onMapChanged(String mapName) {
                events.add(new Object[]{"map", mapName});
            }

            @Override
            public void onGameStarted(String mapName, List<ClientInfo> players) {
                events.add(new Object[]{"started", mapName});
            }
        };
        lobby.addLobbySessionListener(listener);

        List<ClientInfo> players = lobby.getPlayers();
        assertEquals(2, players.size());
        assertFalse(players.get(0).getKeeper().isAi());
        assertEquals("58", players.get(0).getName(), "the text of the player");
        assertTrue(players.get(1).getKeeper().isAi());
        assertTrue(players.get(1).isReady(), "computer players are always ready");
        assertEquals(0, lobby.getPlayerId());

        // No room for more before there is a map
        lobby.addPlayer();
        assertEquals(2, lobby.getPlayers().size());

        lobby.setMap("Four", 4);
        assertEquals("Four", lobby.getMap());
        lobby.addPlayer();
        lobby.addPlayer();
        lobby.addPlayer();
        assertEquals(4, lobby.getPlayers().size());

        // A smaller map kicks out computer players
        lobby.setMap("Two", 2);
        assertEquals(2, lobby.getPlayers().size());

        ClientInfo computer = lobby.getPlayers().get(1);
        lobby.changeAIType(computer, AI.AIType.MASTER_KEEPER);
        assertEquals(AI.AIType.MASTER_KEEPER, computer.getKeeper().getAiType());
        // DK II keeps the last computer player in the lobby (#1633)
        lobby.removePlayer(computer);
        assertEquals(2, lobby.getPlayers().size());

        assertFalse(lobby.isReady());
        lobby.setReady(true);
        assertTrue(lobby.isReady());
        assertTrue(lobby.getPlayers().get(0).isReady());

        lobby.startGame();
        lobby.removeLobbySessionListener(listener);
        lobby.startGame();

        assertEquals("started", events.get(events.size() - 1)[0]);
        assertEquals(1, events.stream().filter(e -> e[0].equals("started")).count());
        assertTrue(events.stream().anyMatch(e -> e[0].equals("map") && e[1].equals("Two")));
    }
}
