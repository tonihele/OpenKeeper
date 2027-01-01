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
package toniarts.openkeeper.mcp;

/**
 * The pause of the GUI game, as the tools level_pause and level_resume drive it. It is the pause of the player's own
 * pause menu, there is no second one. Only a game with a player has one, see {@link WorldSource#pauseControl()}.
 */
public interface PauseControl {

    /**
     * Pauses or resumes the game, as the pause menu of the player does, and returns when the game has done it.
     * Doing what is already the case is harmless.
     *
     * @param paused {@code true} to pause, {@code false} to resume
     * @throws ToolException if the game did not follow in time
     */
    void request(boolean paused);
}
