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
package toniarts.openkeeper.utils.display;

import com.jme3.system.AppSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Display mode grouping
 */
class DisplayModeTest {

    private static final class Provider extends DefaultDisplayModeProvider {

        @Override
        public List<DisplayMode> getDisplayModes() {
            return List.of();
        }

        @Override
        public boolean isFullScreenSupported() {
            return false;
        }

        @Override
        public boolean isBorderlessFullScreenSupported() {
            return false;
        }
    }

    @Test
    void identityIsResolutionOnly() {
        DisplayMode a = new DisplayMode(800, 600);
        a.addBitDepth(32);
        DisplayMode b = new DisplayMode(800, 600);
        b.addBitDepth(16);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertFalse(a.equals(new DisplayMode(800, 601)));
        assertFalse(a.equals(new DisplayMode(801, 600)));
        assertFalse(a.equals(null));
        assertFalse(a.equals("800 x 600"));
        assertEquals("800 x 600", a.toString());
    }

    @Test
    void orderingIsByWidthThenHeight() {
        TreeSet<DisplayMode> modes = new TreeSet<>();
        modes.add(new DisplayMode(1024, 768));
        modes.add(new DisplayMode(800, 600));
        modes.add(new DisplayMode(1024, 600));
        assertEquals("[800 x 600, 1024 x 600, 1024 x 768]", modes.toString());
    }

    @Test
    void settingsConstructorTakesResolutionDepthAndRate() {
        AppSettings settings = new AppSettings(true);
        settings.setResolution(1280, 720);
        settings.setBitsPerPixel(24);
        settings.setFrequency(75);
        DisplayMode mode = new DisplayMode(settings);
        assertEquals(1280, mode.getWidth());
        assertEquals(720, mode.getHeight());
        assertEquals(List.of(24), new ArrayList<>(mode.getBitDepths()));
        assertEquals(List.of(75), new ArrayList<>(mode.getRefreshRates()));
    }

    @Test
    void providerMergesSameResolutionsAndKeepsListSorted() {
        Provider provider = new Provider();
        List<DisplayMode> modes = new ArrayList<>();

        DisplayMode big = new DisplayMode(1920, 1080);
        big.addBitDepth(32);
        big.addRefreshRate(60);
        provider.addDisplayMode(modes, big);

        DisplayMode small = new DisplayMode(640, 480);
        small.addBitDepth(16);
        small.addRefreshRate(60);
        provider.addDisplayMode(modes, small);

        DisplayMode bigAgain = new DisplayMode(1920, 1080);
        bigAgain.addBitDepth(24);
        bigAgain.addRefreshRate(144);
        provider.addDisplayMode(modes, bigAgain);

        assertEquals(2, modes.size());
        assertEquals(640, modes.get(0).getWidth());
        DisplayMode merged = modes.get(1);
        assertEquals(List.of(24, 32), new ArrayList<>(merged.getBitDepths()));
        assertEquals(List.of(60, 144), new ArrayList<>(merged.getRefreshRates()).stream().sorted().toList());
        assertTrue(merged == big);
    }
}
