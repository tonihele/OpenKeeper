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

import de.lessvoid.nifty.layout.Box;
import de.lessvoid.nifty.render.image.renderstrategy.RenderStrategy;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.render.RenderImage;
import de.lessvoid.nifty.tools.Color;

/**
 * Nifty render strategy that scales the image to the height of the element
 * and repeats it across the width. Nifty's own strategies either stretch the
 * image in both directions or repeat it at its own size. Use it with
 * {@code new CompoundImageMode(new FullImageAreaProvider(), new FitHeightRepeatStrategy())}.
 * <p>
 * A whole number of copies fills the width, each stretched or squeezed a
 * little to fit, so no copy is cut. A cut copy would draw a part of the
 * image, and a part of an HD interface image is taken in its original's
 * pixels (see {@link toniarts.openkeeper.gui.nifty.jme.HdImageNiftyJmeDisplay}).
 *
 * @author OpenKeeper
 */
public class FitHeightRepeatStrategy implements RenderStrategy {

    @Override
    public void setParameters(String parameters) {
        if (parameters != null) {
            throw new IllegalArgumentException("Trying to parse [" + getClass().getName()
                    + "] : expected no parameters, found [" + parameters + "].");
        }
    }

    @Override
    public void render(RenderDevice renderDevice, RenderImage image, Box sourceArea, int x, int y,
            int width, int height, Color color, float scale) {
        if (width <= 0 || height <= 0) {
            return;
        }
        int centerX = x + width / 2;
        int centerY = y + height / 2;

        // How many images scaled to the element height fit across the width
        float imageWidth = height * (float) sourceArea.getWidth() / sourceArea.getHeight();
        int count = Math.max(1, Math.round(width / imageWidth));

        for (int i = 0; i < count; i++) {
            int startX = x + i * width / count;
            int endX = x + (i + 1) * width / count;
            renderDevice.renderImage(image, startX, y, endX - startX, height, sourceArea.getX(),
                    sourceArea.getY(), sourceArea.getWidth(), sourceArea.getHeight(), color, scale, centerX, centerY);
        }
    }
}
