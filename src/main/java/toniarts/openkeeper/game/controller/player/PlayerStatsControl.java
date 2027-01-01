/*
 * Copyright (C) 2014-2016 OpenKeeper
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
package toniarts.openkeeper.game.controller.player;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import toniarts.openkeeper.tools.convert.map.Creature;

/**
 * A class to hold player's miscellaneous statistics. The counts are kept by
 * creature ID, so that they can be saved with the game.
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class PlayerStatsControl {

    private int payDays;
    private int goldSpentOnBuilding;
    private final Map<Short, Integer> slapsMap = new HashMap<>();
    private final Map<Short, Integer> pickUpsMap = new HashMap<>();
    private final Map<Short, Integer> dropsMap = new HashMap<>();

    public boolean hasSlapped() {
        return !slapsMap.isEmpty();
    }

    public boolean hasSlapped(Creature creature) {
        return slapsMap.containsKey(creature.getCreatureId());
    }

    /**
     * Counts a pay day of the player
     */
    public void payDay() {
        payDays++;
    }

    /**
     * Get how many pay days the player has had
     *
     * @return the pay days
     */
    public int getPayDays() {
        return payDays;
    }

    /**
     * Get the gold the player has paid for room tiles, doors and traps. It
     * isn't given back when they are sold. DK II keeps it in CPlayer +0x177
     * (added in 0x4C5C30 for room tiles, 0x4C33B0 for doors and 0x4C3860 for
     * traps) and shows it with the gold as the Dungeon Value of the Player
     * Information window (0x4C2C30)
     *
     * @return the gold spent on building
     */
    public int getGoldSpentOnBuilding() {
        return goldSpentOnBuilding;
    }

    /**
     * Add the price of a room, a door or a trap the player paid for
     *
     * @param gold the price paid
     */
    public void addGoldSpentOnBuilding(int gold) {
        goldSpentOnBuilding += gold;
    }

    public void creatureSlapped(Creature creature) {
        increaseMapCount(creature, slapsMap);
    }

    private void increaseMapCount(Creature creature, Map<Short, Integer> map) {
        map.merge(creature.getCreatureId(), 1, Integer::sum);
    }

    public boolean hasPickedUp() {
        return !pickUpsMap.isEmpty();
    }

    public boolean hasPickedUp(Creature creature) {
        return pickUpsMap.containsKey(creature.getCreatureId());
    }

    public void creaturePickedUp(Creature creature) {
        increaseMapCount(creature, pickUpsMap);
    }

    public boolean hasDropped() {
        return !dropsMap.isEmpty();
    }

    public boolean hasDropped(Creature creature) {
        return dropsMap.containsKey(creature.getCreatureId());
    }

    public void creatureDropped(Creature creature) {
        increaseMapCount(creature, dropsMap);
    }

    /**
     * Get how many times each creature type (by creature ID) has been slapped
     *
     * @return read only view
     */
    public Map<Short, Integer> getSlaps() {
        return Collections.unmodifiableMap(slapsMap);
    }

    /**
     * Get how many times each creature type (by creature ID) has been picked up
     *
     * @return read only view
     */
    public Map<Short, Integer> getPickUps() {
        return Collections.unmodifiableMap(pickUpsMap);
    }

    /**
     * Get how many times each creature type (by creature ID) has been dropped
     *
     * @return read only view
     */
    public Map<Short, Integer> getDrops() {
        return Collections.unmodifiableMap(dropsMap);
    }

}
