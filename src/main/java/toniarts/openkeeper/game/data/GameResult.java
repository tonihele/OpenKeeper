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
package toniarts.openkeeper.game.data;

import java.util.HashMap;
import java.util.Map;

/**
 * The result and statistics of a game for a player, shown on the debriefing screen
 *
 * @author archdemon
 */
public final class GameResult {

    public enum ResultType {
        TOTAL_RATING,
        OVERALL_TOTAL_RATING,
        LEVEL_RATING,
        OWN_CREATURES_KILLED,
        ENEMY_KEEPERS_VANQUISHED,
        SPECIALS_FOUND,
        SPECIALS_MAX,

        LEVEL_WON,
        TIME_TAKEN,
        ENEMY_CREATURES_KILLED,
        HEROES_DESTROYED,
        ROOMS_CAPTURED,
        LAND_OWNED,
        GOLD_MINED,
        MANA_STORED,
        ITEMS_MANUFACTURED,
        CREATURES_COMMANDED,
        CREATURES_CONVERTED,
        CREATURE_TRAINING,
        ATTEMPTS_AT_LEVEL,
        /**
         * Not shown, a hundredth of the size times the cost per tile of the rooms captured
         */
        ROOMS_CAPTURED_VALUE,
    };

    /**
     * The Evil Rating weights per statistic, from DK II
     */
    private static final int ENEMY_KEEPER_VANQUISHED_RATING = 1000;
    private static final int ENEMY_CREATURE_KILLED_RATING = 40;
    private static final int HERO_DESTROYED_RATING = 50;
    private static final int ROOM_CAPTURED_RATING = 5;
    private static final int LAND_OWNED_RATING = 5;
    private static final int GOLD_MINED_RATING = 1;
    private static final int MANA_STORED_RATING = 2;
    private static final int ITEM_MANUFACTURED_RATING = 5;
    private static final int CREATURE_COMMANDED_RATING = 20;
    private static final int CREATURE_CONVERTED_RATING = 40;
    private static final int CREATURE_TRAINING_RATING = 50;
    private static final int ROOMS_CAPTURED_VALUE_RATING = 1;

    /**
     * The level rating points for 0 to 4 enemy keepers vanquished, from DK II (0x4C0280)
     */
    private static final int[] ENEMY_KEEPERS_VANQUISHED_LEVEL_RATING = {0, 6, 8, 9, 10};

    private Map<ResultType, Object> data = null;
    private Map<Short, GameResult> players = null;

    public GameResult() {

    }

    public <T> T getData(ResultType key) {
        if (data == null) {
            return null;
        }

        Object s = data.get(key);
        return (T) s;
    }

    public void setData(ResultType key, Object value) {
        if (data == null) {
            data = new HashMap<>();
        }
        if (data.containsKey(key)) {
            return;
        }

        data.put(key, value);
    }

    /**
     * Gets the results of the keepers whose game had ended when this one did, this one's own too
     *
     * @return the results by player ID, {@code null} if not known
     */
    public Map<Short, GameResult> getPlayers() {
        return players;
    }

    /**
     * Gives this result with the results of the keepers whose game has ended. DK II records each
     * keeper's statistics as its game ends (0x4BE630 copies them with 0x561E00) and the
     * debriefing of a skirmish or multiplayer game shows those keepers side by side (0x53D550)
     *
     * @param players the results by player ID
     * @return a result with the same statistics and the keepers' results
     */
    public GameResult withPlayers(Map<Short, GameResult> players) {
        GameResult result = new GameResult();
        result.data = data;
        result.players = players;
        return result;
    }

    /**
     * See if the level was won. A result that doesn't say so is no win.
     *
     * @return {@code true} if the level was won
     */
    public boolean isLevelWon() {
        return Boolean.TRUE.equals(getData(ResultType.LEVEL_WON));
    }

    /**
     * Calculates the Evil Rating of the level from the statistics. It is a weighted sum of the
     * statistics, the won or lost status and the time taken don't count. Besides the statistics on
     * the screen, the worth of the rooms captured counts too (DKII.EXE 0x4BE630 adds CPlayer +0x152
     * unweighted). The creature training
     * (the average experience level) counts with two decimals, cut off rather than rounded, as DK II
     * does. Statistics that are not set count as zero.
     *
     * @return the Evil Rating of the level
     */
    public int calculateEvilRating() {
        Number training = getData(ResultType.CREATURE_TRAINING);
        float averageLevel = training != null ? training.floatValue() : 0;
        int level = (int) averageLevel;
        int levelHundredths = (int) ((averageLevel - level) * 100);

        return ENEMY_KEEPER_VANQUISHED_RATING * getInt(ResultType.ENEMY_KEEPERS_VANQUISHED)
                + ENEMY_CREATURE_KILLED_RATING * getInt(ResultType.ENEMY_CREATURES_KILLED)
                + HERO_DESTROYED_RATING * getInt(ResultType.HEROES_DESTROYED)
                + ROOM_CAPTURED_RATING * getInt(ResultType.ROOMS_CAPTURED)
                + LAND_OWNED_RATING * getInt(ResultType.LAND_OWNED)
                + GOLD_MINED_RATING * getInt(ResultType.GOLD_MINED)
                + MANA_STORED_RATING * getInt(ResultType.MANA_STORED)
                + ITEM_MANUFACTURED_RATING * getInt(ResultType.ITEMS_MANUFACTURED)
                + CREATURE_COMMANDED_RATING * getInt(ResultType.CREATURES_COMMANDED)
                + CREATURE_CONVERTED_RATING * getInt(ResultType.CREATURES_CONVERTED)
                + ROOMS_CAPTURED_VALUE_RATING * getInt(ResultType.ROOMS_CAPTURED_VALUE)
                + CREATURE_TRAINING_RATING * level + CREATURE_TRAINING_RATING * levelHundredths / 100;
    }

    /**
     * Calculates the level rating, which gives the keeper's rank on the debriefing screen. It starts
     * at 50 and each statistic adds or takes up to 10: the kills, creatures commanded, rooms
     * captured, items manufactured and creatures converted take less the more there are, the
     * creature training adds 10/9 per experience level above the first, a won level adds 10, and
     * own creatures killed take away from a bonus of 10. A quick finish adds up to 10: all of it up
     * to a third of the average time, falling to nothing at twice the average time. DK II counts the
     * time here in game ticks times the ticks per second, so only a very quick finish gets any. The
     * enemy keepers vanquished add 6, 8, 9 or 10 for 1 to 4 keepers (none for more, as in DK II). The
     * sum is multiplied by the level's rating multiplier and capped at 100.
     *
     * @param levelRating the level's rating multiplier (LEVEL_RATING)
     * @param averageTime the level's average time in minutes (AVERAGE_TIME)
     * @param ticksPerSecond the level's ticks per second
     * @return the level rating, up to 100
     */
    public int calculateLevelRating(float levelRating, float averageTime, int ticksPerSecond) {
        Number training = getData(ResultType.CREATURE_TRAINING);
        int level = training != null ? training.intValue() : 0;
        int rating = 50 + (int) (level * (10.0 / 9) - 10.0 / 9)
                - (int) (133 / (getInt(ResultType.ENEMY_CREATURES_KILLED) + getInt(ResultType.HEROES_DESTROYED) + 13.3))
                - (int) (83 / (getInt(ResultType.CREATURES_COMMANDED) + 8.3))
                - (int) (33 / (getInt(ResultType.ROOMS_CAPTURED) + 3.3))
                - (int) (67 / (getInt(ResultType.ITEMS_MANUFACTURED) + 6.7))
                - (int) (33 / (getInt(ResultType.CREATURES_CONVERTED) + 3.3))
                + (int) (90 / (getInt(ResultType.OWN_CREATURES_KILLED) + 9.0));
        int keepersVanquished = getInt(ResultType.ENEMY_KEEPERS_VANQUISHED);
        if (keepersVanquished < ENEMY_KEEPERS_VANQUISHED_LEVEL_RATING.length) {
            rating += ENEMY_KEEPERS_VANQUISHED_LEVEL_RATING[keepersVanquished];
        }
        if (isLevelWon()) {
            rating += 10;
        }

        Number timeTaken = getData(ResultType.TIME_TAKEN);
        long time = (long) ((timeTaken != null ? timeTaken.doubleValue() : 0) * ticksPerSecond) * ticksPerSecond;
        long average = (long) averageTime * 60;
        if (time <= average / 3) {
            rating += 10;
        } else if (time < 2 * average) {
            rating += (int) (12 - time * 6 / average);
        }

        return Math.min((int) (rating * levelRating), 100);
    }

    private int getInt(ResultType key) {
        Number value = getData(key);
        return value != null ? value.intValue() : 0;
    }
}
