/*
 * Copyright (C) 2014-2018 OpenKeeper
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

import java.util.List;
import java.util.Map;
import java.util.Set;
import toniarts.openkeeper.game.data.ActionPoint;
import toniarts.openkeeper.game.data.GameTimer;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

/**
 * General level related info
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public interface ILevelInfo {

    /**
     * Number of the level script flags
     */
    int FLAG_COUNT = 128;

    /**
     * Number of the level script timers
     */
    int TIMER_COUNT = 16;

    /**
     * Get the level raw data file
     *
     * @return the KWD
     */
    IKwdFile getLevelData();

    Keeper getPlayer(short playerId);

    /**
     * Checks whether two players are the same or allied from the first player's perspective.
     */
    static boolean isAllied(ILevelInfo levelInfo, short playerId, short otherPlayerId) {
        if (playerId == otherPlayerId) {
            return true;
        }

        Keeper keeper = levelInfo == null ? null : levelInfo.getPlayer(playerId);
        return keeper != null && keeper.isAlly(otherPlayerId);
    }

    Map<Short, Keeper> getPlayers();

    int getFlag(int id);

    /**
     * Get level score, not really a player score... kinda
     *
     * @return the level score
     */
    int getLevelScore();

    Float getTimeLimit();

    GameTimer getTimer(int id);

    void setFlag(int id, int value);

    void setLevelScore(int levelScore);

    void setTimeLimit(float timeLimit);

    /**
     * Get action point by id
     *
     * @param id the id
     * @return ActionPoint
     */
    ActionPoint getActionPoint(int id);

    /**
     * Get action points
     *
     * @return ActionPoints
     */
    List<ActionPoint> getActionPoints();

    /**
     * Script toggles set by the level triggers. Nothing in the game reads them
     * yet, they are here so that the trigger system has somewhere to put the
     * values and the consumers can pick them up later.
     *
     * @return the toggle state
     */
    boolean isCreatureMoodsEnabled();

    void setCreatureMoodsEnabled(boolean enabled);

    boolean isSystemMessagesEnabled();

    void setSystemMessagesEnabled(boolean enabled);

    boolean isTimerSpeechEnabled();

    void setTimerSpeechEnabled(boolean enabled);

    /**
     * The effect generators the level triggers have turned off
     *
     * @return the effect generator ids, can be changed
     */
    Set<Short> getDisabledEffectGenerators();

}
