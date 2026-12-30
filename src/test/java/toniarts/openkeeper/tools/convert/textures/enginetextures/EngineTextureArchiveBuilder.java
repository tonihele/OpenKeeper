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
package toniarts.openkeeper.tools.convert.textures.enginetextures;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes an engine texture archive (the data and its directory file) of flat 8x8 textures
 */
public final class EngineTextureArchiveBuilder {

    /** A flat block: no delta for any channel followed by the blanket fill code */
    private static final long FLAT_ZERO = 0b00_10_00_10_00_10L << (32 - 12);

    private EngineTextureArchiveBuilder() {
    }

    static byte[] texture(int res, int words) {
        ByteBuffer bb = ByteBuffer.allocate(20 + 4 * words).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(res).putInt(res).putInt(4 * words + 8).putShort((short) 4).putShort((short) 4).putInt(0);
        bb.putInt((int) FLAT_ZERO);
        return bb.array();
    }

    /**
     * @param dataFile the .dat file to write, the .dir is written next to it
     * @return the data file
     */
    public static Path write(Path dataFile, String... names) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        ByteArrayOutputStream index = new ByteArrayOutputStream();
        for (String name : names) {
            int offset = data.size();
            data.writeBytes(texture(8, 5));
            index.writeBytes(name.getBytes(StandardCharsets.ISO_8859_1));
            index.write(0);
            index.writeBytes(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(offset).array());
        }
        ByteBuffer head = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
        head.put("TCHC".getBytes(StandardCharsets.ISO_8859_1)).putInt(index.size()).putInt(7).putInt(names.length);
        String name = dataFile.toString();
        Files.createDirectories(dataFile.getParent());
        ByteArrayOutputStream dir = new ByteArrayOutputStream();
        dir.writeBytes(head.array());
        dir.writeBytes(index.toByteArray());
        Files.write(Path.of(name.substring(0, name.length() - 3) + "dir"), dir.toByteArray());
        Files.write(dataFile, data.toByteArray());
        return dataFile;
    }
}
