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
package toniarts.openkeeper.game.controller;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * In skirmish and multiplayer the allies chosen before the game are allied
 * both ways, and every keeper is allied with the neutral player
 */
class StartingAlliancesTest {

    @Test
    void lobbyAlliesAreMutualAndKeepersAllyNeutral() {
        Map<Short, Keeper> players = new HashMap<>();
        for (short id = Player.NEUTRAL_PLAYER_ID; id <= 5; id++) {
            players.put(id, new Keeper(false, id));
        }
        players.get((short) 3).createAlliance((short) 4);

        GameController.applyStartingAlliances(players);

        assertTrue(players.get((short) 3).isAlly((short) 4));
        assertTrue(players.get((short) 4).isAlly((short) 3));
        for (short k = 3; k <= 5; k++) {
            assertTrue(players.get(k).isAlly(Player.NEUTRAL_PLAYER_ID));
            assertTrue(players.get(Player.NEUTRAL_PLAYER_ID).isAlly(k));
        }
        assertFalse(players.get((short) 5).isAlly((short) 3));
        assertFalse(players.get((short) 5).isAlly((short) 4));
        assertFalse(players.get((short) 3).isAlly((short) 5));
    }

}
