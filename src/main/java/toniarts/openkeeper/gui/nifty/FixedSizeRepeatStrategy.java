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
 * Nifty render strategy that repeats the image at a given size, and cuts the
 * copies that don't fit at the right and bottom edges. Nifty's own repeat
 * always draws the image at its own size.
 *
 * @author OpenKeeper
 */
public class FixedSizeRepeatStrategy implements RenderStrategy {

    private final int tileWidth;
    private final int tileHeight;

    /**
     * Creates the strategy
     *
     * @param tileWidth how wide to draw each copy, in pixels
     * @param tileHeight how high to draw each copy, in pixels
     */
    public FixedSizeRepeatStrategy(int tileWidth, int tileHeight) {
        this.tileWidth = tileWidth;
        this.tileHeight = tileHeight;
    }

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
        int centerX = x + width / 2;
        int centerY = y + height / 2;

        for (int tileY = 0; tileY < height; tileY += tileHeight) {
            int drawHeight = Math.min(tileHeight, height - tileY);
            int sourceHeight = Math.ceilDiv(sourceArea.getHeight() * drawHeight, tileHeight);
            for (int tileX = 0; tileX < width; tileX += tileWidth) {
                int drawWidth = Math.min(tileWidth, width - tileX);
                int sourceWidth = Math.ceilDiv(sourceArea.getWidth() * drawWidth, tileWidth);
                renderDevice.renderImage(image, x + tileX, y + tileY, drawWidth, drawHeight, sourceArea.getX(),
                        sourceArea.getY(), sourceWidth, sourceHeight, color, scale, centerX, centerY);
            }
        }
    }
}
