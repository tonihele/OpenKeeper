/*
 * Copyright (C) 2026 OpenKeeper
 *
 * OpenKeeper is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * OpenKeeper is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with OpenKeeper. If not, see <http://www.gnu.org/licenses/>.
 */
package toniarts.openkeeper.gui.nifty.effect;

import de.lessvoid.nifty.effects.Falloff;
import de.lessvoid.nifty.effects.impl.FollowMouse;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.render.NiftyRenderEngine;
import de.lessvoid.nifty.tools.SizeValue;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Keeps a tooltip at the mouse like {@link FollowMouse}, but never higher than
 * 40 / 480 of the screen, so that it doesn't cover the top bar (DKII.EXE
 * 0x42E590)
 */
public final class FollowMouseBelowTopBar extends FollowMouse {

    @Override
    public void execute(@Nonnull final Element element, final float normalizedTime,
            @Nullable final Falloff falloff, @Nonnull final NiftyRenderEngine r) {
        super.execute(element, normalizedTime, falloff, r);

        int top = r.getHeight() * 40 / 480;
        if (element.getY() < top) {
            element.setConstraintY(SizeValue.px(top));
            element.getParent().layoutElements();
        }
    }
}
