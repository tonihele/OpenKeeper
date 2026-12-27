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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * The chat lines shown during a game. Like in DK II, the newest three lines are
 * kept (0x409E30) and each of them goes away 30 seconds after it arrived
 * (0x409F30).
 */
public final class ChatLog {

    /**
     * The number of lines kept
     */
    private static final int LINES = 3;
    /**
     * How long a line is shown, in seconds
     */
    private static final double LINE_TIME = 30;

    private final Deque<ChatEntry> lines = new ArrayDeque<>(LINES);
    private final Deque<Double> expiries = new ArrayDeque<>(LINES);

    /**
     * Adds a line, the oldest line makes room for it
     *
     * @param line the new line
     * @param time the current time, in seconds
     */
    public synchronized void add(ChatEntry line, double time) {
        if (lines.size() == LINES) {
            lines.removeFirst();
            expiries.removeFirst();
        }
        lines.addLast(line);
        expiries.addLast(time + LINE_TIME);
    }

    /**
     * Gets the lines to show, oldest first
     *
     * @param time the current time, in seconds
     * @return the lines that have not expired
     */
    public synchronized List<ChatEntry> getLines(double time) {
        while (!expiries.isEmpty() && expiries.peekFirst() <= time) {
            lines.removeFirst();
            expiries.removeFirst();
        }
        return new ArrayList<>(lines);
    }
}
