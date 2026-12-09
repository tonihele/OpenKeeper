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
package toniarts.openkeeper.tools.convert.wad;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes WAD archives with stored (uncompressed) entries
 */
public final class WadBuilder {

    private WadBuilder() {
    }

    public static Path write(Path file, String[] names, byte[][] contents) throws IOException {
        ByteArrayOutputStream nameBlock = new ByteArrayOutputStream();
        int[] nameOffsets = new int[names.length];
        int tableEnd = 0x58 + 40 * names.length;
        for (int i = 0; i < names.length; i++) {
            nameOffsets[i] = tableEnd + nameBlock.size();
            nameBlock.writeBytes(names[i].getBytes(StandardCharsets.ISO_8859_1));
        }
        int offset = tableEnd + nameBlock.size();
        ByteBuffer bb = ByteBuffer.allocate(offset + 65536).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("DWFB".getBytes(StandardCharsets.ISO_8859_1)).putInt(2);
        bb.position(0x48);
        bb.putInt(names.length).putInt(tableEnd).putInt(nameBlock.size()).putInt(0);
        int dataOffset = offset;
        for (int i = 0; i < names.length; i++) {
            bb.putInt(0).putInt(nameOffsets[i]).putInt(names[i].length()).putInt(dataOffset).putInt(contents[i].length)
                    .putInt(0).putInt(contents[i].length).putInt(0).putInt(0).putInt(0);
            dataOffset += contents[i].length;
        }
        bb.put(nameBlock.toByteArray());
        for (byte[] content : contents) {
            bb.put(content);
        }
        Files.createDirectories(file.getParent());
        Files.write(file, java.util.Arrays.copyOf(bb.array(), dataOffset));
        return file;
    }
}
