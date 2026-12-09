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
package toniarts.openkeeper.game.data;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameTimerTest {

    @Test
    void inactiveTimerDoesNotAdvance() {
        GameTimer timer = new GameTimer();
        timer.update(5);
        assertFalse(timer.isActive());
        assertEquals(0f, timer.getTime());
    }

    @Test
    void activeTimerAccumulatesAndInitializeResets() {
        GameTimer timer = new GameTimer();
        timer.initialize();
        timer.update(1.5f);
        timer.update(2f);
        assertTrue(timer.isActive());
        assertEquals(3.5f, timer.getTime());

        timer.initialize();
        assertEquals(0f, timer.getTime());
    }

    @Test
    void timeGoingNegativeStopsTheTimerAtMaxValue() {
        GameTimer timer = new GameTimer();
        timer.initialize();
        timer.update(0.5f);
        timer.update(-1f);
        assertEquals(Float.MAX_VALUE, timer.getTime());
        assertFalse(timer.isActive());
    }
}
