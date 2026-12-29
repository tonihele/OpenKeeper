/*
 * Copyright (C) 2014-2017 OpenKeeper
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
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static java.util.stream.Collectors.toList;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.Player;

/**
 * Some helper functions for game lobby management
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class LobbyUtils {

    private LobbyUtils() {
        // No, nope...
    }

    /**
     * Can a player join a game. DK II only lets a game be joined while it has
     * room and more than one player slot (DKII.EXE 0x54D370). The first player
     * is the host, who comes in before a map is chosen.
     *
     * @param occupied the number of players already in the game
     * @param maxPlayers the player limit of the map
     * @return {@code true} if joining is allowed
     */
    public static boolean canJoin(int occupied, int maxPlayers) {
        return occupied == 0 || maxPlayers > 1 && occupied < maxPlayers;
    }

    /**
     * Has the map a slot for every human player of the game. Computer players
     * don't count, they are removed when the map is too small for them
     *
     * @param players the current player list
     * @param maxPlayers the player limit of the map
     * @return {@code true} if nobody has to leave for the map
     */
    public static boolean fitsHumanPlayers(Collection<ClientInfo> players, int maxPlayers) {
        return players.stream().filter(c -> !c.getKeeper().isAi()).count() <= maxPlayers;
    }

    /**
     * Can the player be removed from the lobby. Like in DK II, the only
     * remaining computer player can't be removed (Button_kickPlayer,
     * DKII.EXE 0x545610).
     *
     * @param target the player to remove, may be {@code null}
     * @param players the current player list
     * @return {@code true} if the removal is allowed
     */
    public static boolean canRemovePlayer(ClientInfo target, Collection<ClientInfo> players) {
        if (target == null) {
            return false;
        }
        return !target.getKeeper().isAi() || players.stream().filter(c -> c.getKeeper().isAi()).count() > 1;
    }

    /**
     * Get the next available keeper
     *
     * @param ai AI or human
     * @param players the current player list
     * @return the next available Keeper
     */
    public static Keeper getNextKeeper(boolean ai, Set<ClientInfo> players) {
        short id = Player.KEEPER1_ID;
        List<Short> keepers = players.stream().map(c -> c.getKeeper().getId()).collect(toList());
        Collections.sort(keepers);
        while (Collections.binarySearch(keepers, id) >= 0) {
            id++;
        }
        return new Keeper(ai, id);
    }

    /**
     * Kicks out AI players that do not fit to the map, fixes Keepers so that
     * they are in order
     *
     * @param players the player list
     * @param maxPlayers the max player count
     * @return a list of players to kick
     */
    public static Set<ClientInfo> compactPlayers(Set<ClientInfo> players, int maxPlayers) {
        Set<ClientInfo> kickedPlayers = Collections.emptySet();

        // Kick excessive players (AI only)
        if (players.size() > maxPlayers) {
            List<ClientInfo> keepers = new ArrayList<>(players);
            Collections.sort(keepers, (ClientInfo o1, ClientInfo o2) -> Short.compare(o2.getKeeper().getId(), o1.getKeeper().getId()));
            int playersToKick = players.size() - maxPlayers;
            int playersKicked = 0;
            kickedPlayers = HashSet.newHashSet(playersToKick);
            for (ClientInfo keeper : keepers) {
                if (keeper.getKeeper().isAi()) {
                    kickedPlayers.add(keeper);
                    playersKicked++;
                }
                if (playersKicked == playersToKick) {
                    break;
                }
            }
        }

        // Compact the keeper IDs
        List<ClientInfo> keepers = new ArrayList<>(players);
        Collections.sort(keepers, (ClientInfo o1, ClientInfo o2) -> Short.compare(o1.getKeeper().getId(), o2.getKeeper().getId()));
        short id = Player.KEEPER1_ID;
        for (ClientInfo keeper : keepers) {
            if (!kickedPlayers.contains(keeper)) {
                keeper.getKeeper().setId(id);
                id++;
            }
        }

        return kickedPlayers;
    }

}
