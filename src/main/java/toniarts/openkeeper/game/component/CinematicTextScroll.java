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
 * The scroll of the speech text shown during a camera path. A text taller than
 * its panel waits {@link #DELAY_MS}, then moves up one pixel every
 * {@link #STEP_MS} until its end is visible. The times are wall clock times.
 */
public final class CinematicTextScroll implements EntityComponent {

    /**
     * Wait before the scroll starts (DKII.EXE 0x40A3E0)
     */
    public static final long DELAY_MS = 8000;
    /**
     * Time for each pixel of scroll (DKII.EXE 0x40A3E0)
     */
    public static final long STEP_MS = 200;

    /**
     * The text that scrolls
     */
    public int textId;
    /**
     * When the scroll starts, in ms. Meaningless while the text is not measured
     */
    public long startMs;
    /**
     * How much taller the text is than its panel, in pixels. Negative while the
     * text is not measured yet
     */
    public int overflowPx = -1;

    public CinematicTextScroll() {
        // For serialization
    }

    /**
     * A shown text that is not measured yet
     *
     * @param textId the text id
     */
    public CinematicTextScroll(int textId) {
        this.textId = textId;
    }

    private CinematicTextScroll(int textId, long startMs, int overflowPx) {
        this.textId = textId;
        this.startMs = startMs;
        this.overflowPx = overflowPx;
    }

    /**
     * Whether the text still needs measuring
     *
     * @return true if not measured
     */
    public boolean isPending() {
        return overflowPx < 0;
    }

    /**
     * Measures the text against its panel
     *
     * @param nowMs wall clock time
     * @param textHeightPx height of the text
     * @param panelHeightPx height of the panel
     * @return the measured scroll, with nothing to scroll if the text fits
     */
    public CinematicTextScroll measured(long nowMs, int textHeightPx, int panelHeightPx) {
        return new CinematicTextScroll(textId, nowMs + DELAY_MS, Math.max(0, textHeightPx - panelHeightPx));
    }

    /**
     * How far up the text is moved
     *
     * @param nowMs wall clock time
     * @return pixels, 0 before the start and at most the overflow
     */
    public int offsetPx(long nowMs) {
        if (isPending() || nowMs <= startMs) {
            return 0;
        }
        return (int) Math.min((nowMs - startMs) / STEP_MS, overflowPx);
    }
}
