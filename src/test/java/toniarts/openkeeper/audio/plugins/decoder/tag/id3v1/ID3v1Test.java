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
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.audio.plugins.decoder.tag.Tag;
import toniarts.openkeeper.audio.plugins.decoder.tag.TagContent;

import static org.junit.jupiter.api.Assertions.*;

class ID3v1Test {

    private static void put(byte[] tag, int offset, String s) {
        byte[] b = s.getBytes(StandardCharsets.ISO_8859_1);
        System.arraycopy(b, 0, tag, offset, b.length);
    }

    private static byte[] tag(String title, String artist, String album, String year, String comment, int genre, int track) {
        byte[] t = new byte[128];
        put(t, 0, "TAG");
        put(t, 3, title);
        put(t, 33, artist);
        put(t, 63, album);
        put(t, 93, year);
        put(t, 97, comment);
        if (track > 0) {
            t[125] = 0;
            t[126] = (byte) track;
        }
        t[127] = (byte) genre;
        return t;
    }

    @Test
    void readsVersion10Tag() throws Exception {
        ID3v1 tag = new ID3v1(new ByteArrayInputStream(tag("Title", "Artist", "Alb", "1999", "A comment", 17, 0)));

        assertEquals("ID3v1.0", tag.get(Tag.S_TAG_FORMAT));
        assertEquals("Title", tag.get(Tag.S_TITLE));
        assertEquals("Artist", tag.get(Tag.S_ARTIST));
        assertEquals("Alb", tag.get(Tag.S_ALBUM));
        assertEquals("1999", tag.get(Tag.S_YEAR));
        assertEquals("A comment", tag.get(Tag.S_COMMENT));
        assertEquals("Rock", tag.get(Tag.S_GENRE));
        assertNull(tag.get(Tag.S_TRACK));
        assertEquals(10, tag.correctedBytePosition(10, true));
    }

    @Test
    void blankFieldsAreOmitted() throws Exception {
        ID3v1 tag = new ID3v1(new ByteArrayInputStream(tag("T", "", "", "", "c", 0, 0)));

        assertNull(tag.get(Tag.S_ARTIST));
        assertEquals("Blues", tag.get(Tag.S_GENRE));
    }

    @Test
    void unknownGenreIsOmitted() throws Exception {
        ID3v1 tag = new ID3v1(new ByteArrayInputStream(tag("T", "", "", "", "", 255, 0)));

        assertNull(tag.get(Tag.S_GENRE));
    }

    @Test
    void lowerCaseMarkerIsAccepted() throws Exception {
        byte[] t = tag("Low", "", "", "", "", 0, 0);
        t[0] = 't';
        t[1] = 'a';
        t[2] = 'g';

        assertEquals("Low", new ID3v1(new ByteArrayInputStream(t)).get(Tag.S_TITLE));
    }

    @Test
    void rejectsDataWithoutMarker() {
        byte[] t = new byte[128];
        assertThrows(IOException.class, () -> new ID3v1(new ByteArrayInputStream(t)));
    }

    @Test
    void closeClearsTheTag() throws Exception {
        ID3v1 tag = new ID3v1(new ByteArrayInputStream(tag("T", "", "", "", "", 0, 0)));

        tag.close();

        assertTrue(tag.isEmpty());
    }

    @Test
    void tagCloneConvertsContent() throws Exception {
        ID3v1 tag = new ID3v1(new ByteArrayInputStream(tag("Clone", "", "", "", "", 0, 0)));
        TagContent content = new TagContent();
        content.setType("t");
        tag.put("content", content);

        assertEquals("Clone", tag.getHashtable().get(Tag.S_TITLE));
        assertEquals("t", ((TagContent) tag.getHashtable().get("content")).getType());
    }

    @Test
    void tagContentAccessors() {
        TagContent c = new TagContent();
        c.setType(null);
        c.setSubtype((String) null);
        c.setSubtype((byte[]) null);
        c.setDescription(null);
        c.setContent((String) null);
        c.setContent((byte[]) null);
        assertTrue(c.isEmpty());

        c.setType("type");
        c.setSubtype("sub");
        c.setDescription("desc");
        c.setContent("text");
        assertEquals("type", c.getType());
        assertEquals("sub", c.getTextSubtype());
        assertEquals("desc", c.getDescription());
        assertEquals("text", c.getTextContent());

        c.setSubtype(new byte[]{1});
        c.setContent(new byte[]{2, 3});
        assertArrayEquals(new byte[]{1}, c.getBinarySubtype());
        assertArrayEquals(new byte[]{2, 3}, c.getBinaryContent());

        TagContent copy = (TagContent) c.clone();
        assertEquals(c, copy);
        assertEquals(c, c.getHashtable());
        assertEquals(c, new TagContent(c));
        c.close();
        assertTrue(c.isEmpty());
    }

    @Test
    void readsVersion11TrackNumberFromAnyByte() throws Exception {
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
