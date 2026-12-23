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
package toniarts.openkeeper.game.component;

import com.simsilica.es.EntityComponent;

/**
 * How far the creature is to becoming fearless from gambling in the Casino. As
 * in DKII.EXE it counts down while the creature gambles (0x47AD70) and keeps
 * its progress between visits. When it runs out the creature is armed, and
 * when it then leaves the Casino it is fearless for the same time (0x47AF20).
 */
public final class GamblingFearless implements EntityComponent {

    /**
     * Seconds of gambling left until the creature is armed
     */
    public float secondsLeft;
    /**
     * Gambled the whole time, fearless once it leaves the Casino
     */
    public boolean armed;
    /**
     * The game time the fearlessness ends at
     */
    public double fearlessUntil;

    public GamblingFearless() {
        // For serialization
    }

    public GamblingFearless(float secondsLeft, boolean armed, double fearlessUntil) {
        this.secondsLeft = secondsLeft;
        this.armed = armed;
        this.fearlessUntil = fearlessUntil;
    }

    /**
     * Is the creature fearless because of its gambling
     *
     * @param gameTime the game time now
     * @return true if the fearless time has not ended
     */
    public boolean isFearless(double gameTime) {
        return gameTime < fearlessUntil;
    }

}
