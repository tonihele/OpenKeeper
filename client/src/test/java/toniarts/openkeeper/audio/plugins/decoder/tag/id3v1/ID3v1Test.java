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
package toniarts.openkeeper.audio.plugins.decoder.tag.id3v1;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.audio.plugins.decoder.tag.Tag;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ID3v1Test {

    @Test
    void readsVersion11TrackNumber() throws Exception {
        byte[] tag = new byte[128];
        System.arraycopy("TAG".getBytes(StandardCharsets.ISO_8859_1), 0, tag, 0, 3);
        // The comment field is 30 bytes at offset 97; ID3v1.1 stores a zero
        // byte and the track number in its last two bytes (offsets 125, 126)
        tag[125] = 0;
        tag[126] = 'A';

        ID3v1 id3 = new ID3v1(new ByteArrayInputStream(tag));

        assertEquals("ID3v1.1", id3.get(Tag.S_TAG_FORMAT));
        assertEquals("A", id3.get(Tag.S_TRACK));
    }
}
