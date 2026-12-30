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
package toniarts.openkeeper.tools.convert.textures.loadingscreens;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.textures.ImageUtil;

import static org.junit.jupiter.api.Assertions.*;

class LoadingScreenFileTest {

    @Test
    void decodesAFlatImage() {
        // 8 bit values 100, 50 and 200 each followed by the end of block code
        String bits = "01100100" + "10" + "00110010" + "10" + "11001000" + "10";
        ByteBuffer bb = ByteBuffer.allocate(8 + 4 * 6).order(ByteOrder.LITTLE_ENDIAN);
        bb.putShort((short) 8).putShort((short) 8).putInt(0);
        long word = Long.parseLong(bits + "0".repeat(32 - bits.length()), 2);
        bb.putInt((int) word);
        LoadingScreenFile file = new LoadingScreenFile(bb.array());
        assertEquals(8, file.getImage().getWidth());
        assertEquals(8, file.getImage().getHeight());
        assertEquals(0xff6432c8, file.getImage().getRGB(3, 3));
    }

    @Test
    void imageUtilMapsTheBytes() {
        byte[] pixels = {1, 2, 3, (byte) 0x80, 9, 8, 7, 6};
        var rgb = ImageUtil.createImage(2, 1, false, pixels);
        assertEquals(0xff010203, rgb.getRGB(0, 0));
        var argb = ImageUtil.createImage(2, 1, true, pixels);
        assertEquals(0x80010203, argb.getRGB(0, 0));
        assertEquals(0x06090807, argb.getRGB(1, 0));
    }
}
