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
package toniarts.openkeeper.game.logic;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Creature.Attraction;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;

/**
 * The attraction requirements a creature sets for coming in through a Portal,
 * checked as the original checks them.
 */
public final class CreatureAttraction {

    private CreatureAttraction() {
        // Nope
    }

    /**
     * See if the keeper meets all the creature's attraction requirements:
     * <ul>
     * <li>room: the keeper's rooms of the type have at least the given number
     * of tiles together, a room without a size needs none</li>
     * <li>gold: the keeper has at least the given amount of gold</li>
     * <li>mana: the keeper has at least the given amount of mana</li>
     * <li>creature: never stops the creature, the original compares the
     * creature count with zero</li>
     * </ul>
     *
     * @param creature the creature
     * @param player the keeper
     * @param kwdFile the level data
     * @return true if the creature can be attracted
     */
    public static boolean isSatisfied(Creature creature, IPlayerController player, IKwdFile kwdFile) {
        return getUnmet(creature, player, kwdFile).isEmpty();
    }

    /**
     * Get the attraction requirements the keeper does not meet, see {@link #isSatisfied}
     *
     * @param creature the creature
     * @param player the keeper
     * @param kwdFile the level data
     * @return the unmet requirements, empty if the creature can be attracted
     */
    public static List<Attraction> getUnmet(Creature creature, IPlayerController player, IKwdFile kwdFile) {
        List<Attraction> unmet = new ArrayList<>();
        for (Attraction attraction : creature.getAttractions()) {
            boolean met = switch (attraction.getType()) {
                case ROOM -> isRoomRequirementMet(attraction, player, kwdFile);
                case GOLD -> player.getKeeper().getGold() >= attraction.getAmount();
                case MANA -> player.getKeeper().getMana() >= attraction.getAmount();
                default -> true; // No requirement
            };
            if (!met) {
                unmet.add(attraction);
            }
        }
        return unmet;
    }

    private static boolean isRoomRequirementMet(Attraction attraction, IPlayerController player, IKwdFile kwdFile) {
        Room room = kwdFile.getRoomById(attraction.getRoomId());

        // A room without a size is always met, like in the original. The Portal's choice then weighs the
        // creature by the capacity of its rooms, so most still need theirs, but a Lair creature comes first
        return getTileCount(room, player) >= attraction.getRoomSize();
    }

    /** The tiles of all the keeper's rooms of the type together */
    public static int getTileCount(Room room, IPlayerController player) {
        Set<IRoomController> rooms = player.getRoomControl().getRoomControllers().get(room);
        if (rooms == null) {
            return 0;
        }
        int tiles = 0;
        for (IRoomController roomController : new ArrayList<>(rooms)) {
            tiles += roomController.getRoomInstance().getCoordinates().size();
        }
        return tiles;
    }

}
