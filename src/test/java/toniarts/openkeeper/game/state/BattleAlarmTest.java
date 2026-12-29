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
package toniarts.openkeeper.game.state;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BattleAlarmTest {

    @Test
    void battleAlarmPulsesOncePerAlternateWindow() {
        var alarm = new BattleAlarm();
        assertFalse(alarm.pulse(0.14f));
        assertTrue(alarm.pulse(0.02f));
        assertFalse(alarm.pulse(0.01f));
        assertFalse(alarm.pulse(0.14f));
        assertTrue(alarm.pulse(0.15f));
    }

    @Test
    void battleAlarmSkipsMissedWindowsWithoutCatchingUp() {
        var alarm = new BattleAlarm();
        assertTrue(alarm.pulse(0.16f));
        assertTrue(alarm.pulse(0.91f));
        assertFalse(alarm.pulse(0.01f));
        assertFalse(alarm.pulse(0.75f));
    }

    @Test
    void inactiveBattleTabResetsAlarmTiming() {
        var alarm = new BattleAlarm();
        assertFalse(alarm.pulse(0.12f));
        alarm.update(1f, false);
        assertFalse(alarm.pulse(0.05f));
        assertTrue(alarm.pulse(0.11f));
    }
}
