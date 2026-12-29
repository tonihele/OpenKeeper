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
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests the rectangles {@link FixedSizeRepeatStrategy} draws.
 *
 * @author OpenKeeper
 */
public class FixedSizeRepeatStrategyTest {

    @Test
    public void repeatsAtTheGivenSizeAndCutsAtTheEdges() {
        List<List<Object>> drawn = new ArrayList<>();
        RenderDevice device = (RenderDevice) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{RenderDevice.class},
                (proxy, method, args) -> {
                    if ("renderImage".equals(method.getName())) {
                        drawn.add(Arrays.asList(args).subList(1, 9));
                    }
                    return null;
                });

        new FixedSizeRepeatStrategy(32, 32).render(device, null, new Box(0, 0, 16, 16), 10, 20, 72, 42, Color.WHITE, 1f);

        // On screen x, y, width and height, then the same in the image
        assertEquals(List.of(
                List.of(10, 20, 32, 32, 0, 0, 16, 16),
                List.of(42, 20, 32, 32, 0, 0, 16, 16),
                List.of(74, 20, 8, 32, 0, 0, 4, 16),
                List.of(10, 52, 32, 10, 0, 0, 16, 5),
                List.of(42, 52, 32, 10, 0, 0, 16, 5),
                List.of(74, 52, 8, 10, 0, 0, 4, 5)), drawn);
    }
}
