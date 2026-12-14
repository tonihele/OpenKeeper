/*
 * Copyright (C) 2014-2025 OpenKeeper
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
package toniarts.openkeeper.game.sound;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import toniarts.openkeeper.tools.convert.map.Creature.CreatureFlag;

/**
 * The arrival sound of a new creature (DKII.EXE 0x4872A0, end of the creature init).
 */
class ThingSoundsArrivalTest {

    @Test
    void arrivalEventFollowsOriginalRules() {
        EnumSet<CreatureFlag> none = EnumSet.noneOf(CreatureFlag.class);

        // The Horned Reaper always sounds, whoever owns it and whenever it appears
        assertEquals(0xFB, ThingSounds.getArrivalEvent(EnumSet.of(CreatureFlag.IS_HORNY), false, 0));

        // Others only for the local keeper, from tick 2 on
        assertEquals(0xE0, ThingSounds.getArrivalEvent(none, true, 2));
        assertEquals(-1, ThingSounds.getArrivalEvent(none, true, 0));
        assertEquals(-1, ThingSounds.getArrivalEvent(none, true, 1));
        assertEquals(-1, ThingSounds.getArrivalEvent(none, false, 50));
    }
}
