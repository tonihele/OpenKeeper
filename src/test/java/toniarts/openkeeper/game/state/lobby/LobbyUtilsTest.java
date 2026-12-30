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
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.Player;

/**
 * DK II refuses to remove the only remaining computer player from the lobby
 * (Button_kickPlayer, DKII.EXE 0x545610).
 */
public class LobbyUtilsTest {

    private static ClientInfo client(int id, boolean ai, short keeperId) {
        ClientInfo info = new ClientInfo(0, null, id);
        info.setKeeper(new Keeper(ai, keeperId));
        return info;
    }

    @Test
    public void cannotRemoveLastComputerPlayer() {
        ClientInfo human = client(0, false, Player.KEEPER1_ID);
        ClientInfo ai = client(1, true, Player.KEEPER2_ID);
        List<ClientInfo> players = new ArrayList<>(List.of(human, ai));

        assertFalse(LobbyUtils.canRemovePlayer(ai, players));
        assertFalse(LobbyUtils.canRemovePlayer(null, players));

        ClientInfo ai2 = client(2, true, Player.KEEPER3_ID);
        players.add(ai2);
        assertTrue(LobbyUtils.canRemovePlayer(ai, players));
        assertTrue(LobbyUtils.canRemovePlayer(ai2, players));
        assertTrue(LobbyUtils.canRemovePlayer(human, players));
    }

    @Test
    public void rejectsFullAndSingleSlotGames() {
        assertTrue(LobbyUtils.canJoin(2, 4));
        assertFalse(LobbyUtils.canJoin(4, 4));
        assertFalse(LobbyUtils.canJoin(1, 1));
    }

    @Test
    public void theHostComesInBeforeAMapIsChosen() {
        assertTrue(LobbyUtils.canJoin(0, 1));
    }

    @Test
    public void onlyHumanPlayersNeedASlotOnTheMap() {
        List<ClientInfo> players = List.of(client(0, false, Player.KEEPER1_ID), client(1, false, Player.KEEPER2_ID),
                client(2, false, Player.KEEPER3_ID), client(3, true, Player.KEEPER4_ID));

        assertFalse(LobbyUtils.fitsHumanPlayers(players, 2));
        assertTrue(LobbyUtils.fitsHumanPlayers(players, 3));
        assertTrue(LobbyUtils.fitsHumanPlayers(players, 4));
    }
}
