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
package toniarts.openkeeper.gui.nifty;

/**
 * Position of the scrolling credits: the index of the entry at the top and the
 * pixel offset inside it. Mirrors the DK II credits scroll (DKII.EXE
 * 0x53AF80).
 *
 * @param entryIndex index of the first visible entry
 * @param offset pixels scrolled into that entry, negative while the text is
 * still below the top of the box
 */
public record CreditsScroll(int entryIndex, int offset) {

    /**
     * Milliseconds per pixel on a slow frame (DKII.EXE 0x53AF80)
     */
    public static final int MS_PER_PIXEL = 25;
    /**
     * Offset every cycle starts at, 294 px below the top (DKII.EXE 0x53AF80)
     */
    public static final int START_OFFSET = -294;
    /**
     * The state every cycle starts from
     */
    public static final CreditsScroll START = new CreditsScroll(0, START_OFFSET);

    /**
     * Moves the credits on by one frame. The step is one pixel, or one per
     * full 25 ms of the frame when that is more; the remainder is dropped.
     *
     * @param elapsedMs milliseconds since the previous frame
     * @param lineHeight height of one entry in pixels
     * @param entryCount number of entries
     * @return the new state, {@link #START} once past the last entry
     */
    public CreditsScroll advance(long elapsedMs, int lineHeight, int entryCount) {
        int newOffset = offset + (int) Math.max(1, elapsedMs / MS_PER_PIXEL);
        int index = entryIndex;
        while (newOffset >= lineHeight) {
            newOffset -= lineHeight;
            index++;
        }
        return index >= entryCount ? START : new CreditsScroll(index, newOffset);
    }
}
