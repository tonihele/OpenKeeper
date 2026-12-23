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
package toniarts.openkeeper.gui;

import com.jme3.asset.AssetInfo;
import com.jme3.asset.AssetKey;
import com.jme3.asset.AssetLocator;
import com.jme3.asset.AssetManager;
import com.jme3.asset.DesktopAssetManager;
import com.jme3.cursors.plugins.JmeCursor;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.IntBuffer;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The mouse cursors of the game, cut from the cursor images: the images here
 * are made by the test, a column of frames 20 pixels wide and high, green is
 * see-through
 */
class CursorTest {

    private static final int SIZE = 20;
    private static final int GREEN = 0xFF00FF00;
    private static final int RED = 0xFFFF0000;

    /** Cursor images of 14 frames, the most the game has; the even pixels are red, the others green */
    public static final class CursorImages implements AssetLocator {

        @Override
        public void setRootPath(String rootPath) {
        }

        @Override
        public AssetInfo locate(AssetManager manager, AssetKey key) {
            String name = key.getName();
            if (!name.toLowerCase().endsWith(".png") || !name.contains("Cursors")) {
                return null;
            }
            boolean alpha = name.contains("Hold");
            BufferedImage image = new BufferedImage(SIZE, SIZE * 14, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_3BYTE_BGR);
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < SIZE; x++) {
                    image.setRGB(x, y, (x + y) % 2 == 0 ? RED : GREEN);
                }
            }
            byte[] png;
            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                ImageIO.write(image, "png", out);
                png = out.toByteArray();
            } catch (IOException ex) {
                throw new IllegalStateException(ex);
            }
            return new AssetInfo(manager, key) {
                @Override
                public InputStream openStream() {
                    return new ByteArrayInputStream(png);
                }
            };
        }
    }

    private AssetManager assetManager;

    @BeforeEach
    void createAssets() throws ReflectiveOperationException {
        assetManager = new DesktopAssetManager(true);
        assetManager.registerLocator("/", CursorImages.class);
        HeadlessApp.set(CursorFactory.class, null, "cursors", null);
    }

    @AfterEach
    void forgetTheCursors() throws ReflectiveOperationException {
        HeadlessApp.set(CursorFactory.class, null, "cursors", null);
    }

    @Test
    void animatedCursorIsCutToItsFrames() {
        Cursor cursor = new Cursor(assetManager, "Point.png", 14, 3, 14);

        assertEquals(14, cursor.getNumImages());
        assertEquals(32, cursor.getWidth(), "the width is a multiple of 16");
        assertEquals(32, cursor.getHeight());
        assertEquals(14, cursor.getXHotSpot());
        assertEquals(32 - 3, cursor.getYHotSpot(), "the hot spot is counted from the bottom");
        IntBuffer delays = cursor.getImagesDelay();
        assertEquals(Cursor.DELAY, delays.get(0));

        IntBuffer data = cursor.getImagesData();
        assertEquals(32 * 32 * 14, data.capacity());
        assertEquals(0, data.get(31), "the padding is see-through");
        int red = 0;
        int seeThrough = 0;
        for (int x = 0; x < SIZE; x++) {
            int pixel = data.get(x);
            if (pixel == 0) {
                seeThrough++;
            } else {
                red++;
            }
        }
        assertTrue(red > 0 && seeThrough > 0, "green is see-through, red is not");
    }

    @Test
    void staticCursorWithAnAlphaChannel() {
        Cursor cursor = new Cursor(assetManager, "HoldGold.png", 5, 5);

        assertEquals(1, cursor.getNumImages());
        assertNull(cursor.getImagesDelay());
        assertEquals(32, cursor.getWidth());
        assertEquals(SIZE * 14 % 16 == 0 ? SIZE * 14 : SIZE * 14 - SIZE * 14 % 16 + 16, cursor.getHeight());
    }

    @Test
    void cursorNeedsAFrame() {
        assertThrows(IllegalArgumentException.class, () -> new Cursor(assetManager, "Point.png", 0, 0, 0));
    }

    @Test
    void factoryMakesEveryCursorOnce() {
        JmeCursor pointer = CursorFactory.getCursor(CursorFactory.CursorType.POINTER, assetManager);

        for (CursorFactory.CursorType type : CursorFactory.CursorType.values()) {
            assertNotNull(CursorFactory.getCursor(type, assetManager), type.name());
        }
        assertSame(pointer, CursorFactory.getCursor(CursorFactory.CursorType.POINTER, assetManager));
        assertEquals(15 * Cursor.DELAY / 1000f, CursorFactory.getAnimationDuration(CursorFactory.CursorType.SLAP, assetManager));
    }
}
