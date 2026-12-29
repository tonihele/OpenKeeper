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
package toniarts.openkeeper.gui.nifty.effect;

import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.effects.EffectImpl;
import de.lessvoid.nifty.effects.EffectProperties;
import de.lessvoid.nifty.effects.Falloff;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.render.NiftyRenderEngine;
import toniarts.openkeeper.gui.nifty.CreditsScroll;

/**
 * Scrolls the credits up the way DK II does, a pixel or more per frame, see
 * {@link CreditsScroll}. Runs on the render thread, and the state is the
 * effect's own UI state.
 */
public final class CreditsAutoScroll implements EffectImpl {

    private CreditsScroll scroll;
    private long lastNanos;

    @Override
    public void activate(Nifty nifty, Element element, EffectProperties parameter) {
        scroll = CreditsScroll.START;
        lastNanos = 0;
    }

    @Override
    public void execute(Element element, float normalizedTime, Falloff falloff, NiftyRenderEngine r) {
        long now = System.nanoTime();
        var rows = element.getChildren();
        if (!rows.isEmpty()) {
            int lineHeight = Math.max(1, rows.getFirst().getHeight());
            if (lastNanos != 0) {
                scroll = scroll.advance((now - lastNanos) / 1_000_000, lineHeight, rows.size());
            }
            r.moveTo(0, -(scroll.entryIndex() * lineHeight + scroll.offset()));
        }
        lastNanos = now;
    }

    @Override
    public void deactivate() {
    }
}
