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
package toniarts.openkeeper.gui.nifty.chat;

import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

/**
 * The in-game chat keeps its newest three lines, each for 30 seconds
 */
class ChatLogTest {

    private final ChatLog log = new ChatLog();

    @Test
    void theNewestThreeLinesAreKept() {
        for (int i = 1; i <= 4; i++) {
            log.add(line(i), i);
        }

        assertEquals(List.of(line(2), line(3), line(4)), log.getLines(5));
    }

    @Test
    void eachLineGoesAwayThirtySecondsAfterItArrived() {
        log.add(line(1), 0);
        log.add(line(2), 20);

        assertEquals(List.of(line(1), line(2)), log.getLines(29.9));
        // A newer line does not keep an older one on the screen
        assertEquals(List.of(line(2)), log.getLines(30));
        assertEquals(List.of(), log.getLines(50));
    }

    private static ChatEntry line(int number) {
        return new ChatEntry("Line " + number, number, (short) 3);
    }
}
