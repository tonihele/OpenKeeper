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
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.tools.Color;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests the rectangles {@link FitHeightRepeatStrategy} draws.
 *
 * @author OpenKeeper
 */
public class FitHeightRepeatStrategyTest {

    /**
     * Renders and returns each drawn image as {x, y, width, height, sourceX,
     * sourceY, sourceWidth, sourceHeight}.
     */
    private static List<int[]> render(Box source, int x, int y, int width, int height) {
        List<int[]> drawn = new ArrayList<>();
        RenderDevice device = (RenderDevice) Proxy.newProxyInstance(FitHeightRepeatStrategyTest.class.getClassLoader(), new Class<?>[]{RenderDevice.class},
                (proxy, method, args) -> {
                    if ("renderImage".equals(method.getName())) {
                        drawn.add(new int[]{(int) args[1], (int) args[2], (int) args[3], (int) args[4],
                            (int) args[5], (int) args[6], (int) args[7], (int) args[8]});
                    }
                    return null;
                });
        new FitHeightRepeatStrategy().render(device, null, source, x, y, width, height, Color.WHITE, 1f);
        return drawn;
    }

    @Test
    public void scalesToTheHeightAndRepeatsAcrossTheWidth() {
        List<int[]> drawn = render(new Box(0, 0, 64, 64), 10, 20, 300, 100);

        // Three whole images scaled to 100x100
        assertEquals(3, drawn.size());
        assertArrayEquals(new int[]{10, 20, 100, 100, 0, 0, 64, 64}, drawn.get(0));
        assertArrayEquals(new int[]{110, 20, 100, 100, 0, 0, 64, 64}, drawn.get(1));
        assertArrayEquals(new int[]{210, 20, 100, 100, 0, 0, 64, 64}, drawn.get(2));
    }

    @Test
    public void fitsWholeImagesInsteadOfCuttingTheLastOne() {

        // 3.3 images of 100 wide fit, so three are drawn 110 wide (one gets the odd pixel)
        List<int[]> drawn = render(new Box(0, 0, 64, 64), 0, 0, 330, 100);
        assertEquals(3, drawn.size());
        assertArrayEquals(new int[]{0, 0, 110, 100, 0, 0, 64, 64}, drawn.get(0));
        assertArrayEquals(new int[]{110, 0, 110, 100, 0, 0, 64, 64}, drawn.get(1));
        assertArrayEquals(new int[]{220, 0, 110, 100, 0, 0, 64, 64}, drawn.get(2));

        // 3.7 images fit, so four are drawn about 92 wide
        drawn = render(new Box(0, 0, 64, 64), 0, 0, 370, 100);
        assertEquals(4, drawn.size());
        assertEquals(370, drawn.get(3)[0] + drawn.get(3)[2]);
    }

    @Test
    public void drawsOnlyTheWholeSourceArea() {

        // An HD copy of a 64x64 image is 256x256. HdImageNiftyJmeDisplay takes a part of it in
        // the original's pixels, so a part read in the copy's pixels came from the next atlas images.
        Box source = new Box(0, 0, 256, 256);
        for (int width = 1; width < 700; width++) {
            List<int[]> drawn = render(source, 5, 0, width, 144);
            int x = 5;
            for (int[] image : drawn) {
                assertArrayEquals(new int[]{0, 0, 256, 256}, new int[]{image[4], image[5], image[6], image[7]});

                // Side by side, filling the element exactly
                assertEquals(x, image[0]);
                x += image[2];
            }
            assertEquals(5 + width, x);
        }
    }

    @Test
    public void drawsNothingWithoutASize() {
        assertEquals(0, render(new Box(0, 0, 64, 64), 0, 0, 100, 0).size());
        assertEquals(0, render(new Box(0, 0, 64, 64), 0, 0, 0, 100).size());
    }

    @Test
    public void keepsTheAspectRatioOfANonSquareImage() {
        List<int[]> drawn = render(new Box(8, 4, 128, 64), 0, 0, 400, 50);

        // 128x64 scaled to the height of 50 is 100 wide
        assertEquals(4, drawn.size());
        assertEquals(100, drawn.get(1)[0]);
        assertEquals(100, drawn.get(0)[2]);
        assertEquals(50, drawn.get(0)[3]);
        assertEquals(8, drawn.get(0)[4]);
        assertEquals(4, drawn.get(0)[5]);
    }

    @Test
    public void rejectsParameters() {
        assertThrows(IllegalArgumentException.class, () -> new FitHeightRepeatStrategy().setParameters("1,2"));
    }
}
