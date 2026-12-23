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
package toniarts.openkeeper.tools.convert.bf4;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes bitmap font files with plain (uncompressed, 4 bit) glyphs
 */
public final class Bf4FontBuilder {

    private Bf4FontBuilder() {
    }

    /**
     * A glyph of the given size filled with the given palette index, no image when a dimension is zero
     */
    public static byte[] glyph(char c, int width, int height, int index) {
        int rowBytes = (width + 1) / 2;
        int dataSize = width > 0 && height > 0 ? ((width % 2 == 0) ? rowBytes * height : (width * height + 1) / 2) : 0;
        ByteBuffer bb = ByteBuffer.allocate(24 + dataSize).order(ByteOrder.LITTLE_ENDIAN);
        bb.putChar(c).putShort((short) 0).putInt(dataSize).putInt(24 + dataSize).put((byte) 0).put((byte) 0).put((byte) 0)
                .put((byte) 0).putShort((short) width).putShort((short) height).put((byte) 0).put((byte) 1).putShort((short) (width + 1));
        for (int i = 0; i < dataSize; i++) {
            bb.put((byte) (index << 4 | index));
        }
        return bb.array();
    }

    public static Path write(Path file, byte[]... glyphs) throws IOException {
        ByteBuffer head = ByteBuffer.allocate(8 + 4 * glyphs.length).order(ByteOrder.LITTLE_ENDIAN);
        head.put("F4FB".getBytes(StandardCharsets.ISO_8859_1)).put((byte) 1).put((byte) 1).putShort((short) glyphs.length);
        int offset = head.capacity();
        for (byte[] g : glyphs) {
            head.putInt(offset);
            offset += g.length;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(head.array());
        for (byte[] g : glyphs) {
            out.writeBytes(g);
        }
        Files.createDirectories(file.getParent());
        Files.write(file, out.toByteArray());
        return file;
    }
}
