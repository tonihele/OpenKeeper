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
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.Creature;

/**
 * A class to hold player's miscellaneous statistics
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class PlayerStatsControl {

    private int payDays;
    private int goldSpentOnBuilding;
    private final Map<Creature, Integer> slapsMap = new HashMap<>();
    private final Map<Creature, Integer> pickUpsMap = new HashMap<>();
    private final Map<Creature, Integer> dropsMap = new HashMap<>();
    private final Keeper keeper;

    public PlayerStatsControl(Keeper keeper) {
        this.keeper = keeper;
    }

    /**
     * The player has killed a creature, DK II counts the heroes apart from the
     * other creatures (DKII.EXE 0x487C70, CPlayer +0x14A and +0x146)
     *
     * @param creature the creature that was killed
     */
    public void creatureKilled(Creature creature) {
        if (creature.getFlags().contains(Creature.CreatureFlag.IS_GOOD)) {
            keeper.setHeroesDestroyed(keeper.getHeroesDestroyed() + 1);
        } else {
            keeper.setEnemyCreaturesKilled(keeper.getEnemyCreaturesKilled() + 1);
        }
    }

    /**
     * One of the player's own creatures has died (DKII.EXE 0x487C70, CPlayer
     * +0x173)
     */
    public void ownCreatureKilled() {
        keeper.setOwnCreaturesKilled(keeper.getOwnCreaturesKilled() + 1);
    }

    public boolean hasSlapped() {
        return !slapsMap.isEmpty();
    }

    public boolean hasSlapped(Creature creature) {
        return slapsMap.containsKey(creature);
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

    private void increaseMapCount(Creature creature, Map<Creature, Integer> map) {
        Integer count = map.get(creature);
        if (count == null) {
            count = 0;
        }
        count++;
        map.put(creature, count);
    }

    public boolean hasPickedUp() {
        return !pickUpsMap.isEmpty();
    }

    public boolean hasPickedUp(Creature creature) {
        return pickUpsMap.containsKey(creature);
    }

    public void creaturePickedUp(Creature creature) {
        increaseMapCount(creature, pickUpsMap);
    }

    public boolean hasDropped() {
        return !dropsMap.isEmpty();
    }

    public boolean hasDropped(Creature creature) {
        return dropsMap.containsKey(creature);
    }

    public void creatureDropped(Creature creature) {
        increaseMapCount(creature, dropsMap);
    }

    /**
     * Get the number of the player's own creatures that have died
     *
     * @return own creatures killed
     */
    public int getOwnCreaturesKilled() {
        return keeper.getOwnCreaturesKilled();
    }

    /**
     * Get the number of enemy creatures, not heroes, killed
     *
     * @return enemy creatures killed
     */
    public int getEnemyCreaturesKilled() {
        return keeper.getEnemyCreaturesKilled();
    }

    /**
     * Get the number of heroes killed
     *
     * @return heroes destroyed
     */
    public int getHeroesDestroyed() {
        return keeper.getHeroesDestroyed();
    }

    /**
     * The player has activated a special
     */
    public void specialFound() {
        keeper.setSpecialsFound(keeper.getSpecialsFound() + 1);
    }

    /**
     * Get the number of specials the player has activated
     *
     * @return specials found
     */
    public int getSpecialsFound() {
        return keeper.getSpecialsFound();
    }

    /**
     * A workshop has finished a trap or a door for the player
     */
    public void itemManufactured() {
        keeper.setItemsManufactured(keeper.getItemsManufactured() + 1);
    }

    /**
     * Get the number of traps and doors the player's workshops have finished
     *
     * @return items manufactured
     */
    public int getItemsManufactured() {
        return keeper.getItemsManufactured();
    }

    /**
     * A creature has been converted to the player's side in the torture chamber
     */
    public void creatureConverted() {
        keeper.setCreaturesConverted(keeper.getCreaturesConverted() + 1);
    }

    /**
     * Get the number of creatures the player has converted by torturing
     *
     * @return creatures converted
     */
    public int getCreaturesConverted() {
        return keeper.getCreaturesConverted();
    }

    /**
     * Get how many times each creature type has been slapped
     *
     * @return read only view
     */
    public Map<Creature, Integer> getSlaps() {
        return Collections.unmodifiableMap(slapsMap);
    }

    /**
     * Get how many times each creature type has been picked up
     *
     * @return read only view
     */
    public Map<Creature, Integer> getPickUps() {
        return Collections.unmodifiableMap(pickUpsMap);
    }

    /**
     * Get how many times each creature type has been dropped
     *
     * @return read only view
     */
    public Map<Creature, Integer> getDrops() {
        return Collections.unmodifiableMap(dropsMap);
    }

}
