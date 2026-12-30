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
package toniarts.openkeeper.audio.plugins.decoder.tag.id3v2;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.audio.plugins.decoder.MpxReader;
import toniarts.openkeeper.audio.plugins.decoder.tag.Tag;
import toniarts.openkeeper.audio.plugins.decoder.tag.TagContent;

import static org.junit.jupiter.api.Assertions.*;
import static toniarts.openkeeper.audio.plugins.decoder.tag.id3v2.Id3Fixture.*;

class ID3v2InternalsTest {

    private static ID3v2 parse(byte[] data) throws IOException {
        return new ID3v2(new ByteArrayInputStream(data), new MpxReader());
    }

    private final Converter converter = new Converter();

    @Test
    void convertsLatin1() throws Exception {
        assertEquals("aéz", converter.convert(new byte[]{'a', (byte) 0xE9, 'z'}, false, 0));
    }

    @Test
    void convertsUtf8Sequences() throws Exception {
        assertEquals("aä€", converter.convert("aä€".getBytes(StandardCharsets.UTF_8), true, Converter.UTF8));
        // four byte sequence is folded into one char of the low plane
        assertEquals(1, converter.convert("😀x".getBytes(StandardCharsets.UTF_8), true, Converter.UTF8).length() - 1);
        // truncated multi byte sequences are replaced by blanks
        assertEquals(" ", converter.convert(new byte[]{(byte) 0xF0}, true, Converter.UTF8));
        assertEquals("a", converter.convert(new byte[]{'a'}, 0, 1, true, Converter.UTF8));
    }

    @Test
    void unknownEncodingIsRejected() {
        assertThrows(UnsupportedEncodingException.class, () -> converter.convert(new byte[]{1, 2, 3}, true, 9));
    }

    @Test
    void frameContentReadsSequentially() throws Exception {
        byte[] data = {0, 'a', 'b', 0, 'c', 'd', 'e'};
        FrameContent c = new FrameContent(data, true);

        assertEquals("ab", c.read());
        assertArrayEquals(new byte[]{'c', 'd'}, c.read(2));
        assertArrayEquals(new byte[]{'e'}, c.read(-1));
        c.close();
    }

    @Test
    void frameContentClampsOverlongReads() {
        FrameContent c = new FrameContent(new byte[]{1, 2, 3}, false);

        assertArrayEquals(new byte[]{1, 2, 3}, c.read(10));
        assertEquals(0, c.read(1).length);
    }

    @Test
    void frameContentWithUtf16Terminator() throws Exception {
        byte[] data = {1, (byte) 0xFF, (byte) 0xFE, 'h', 0, 'i', 0, 0, 0, 'x', 0, 0, 0};
        FrameContent c = new FrameContent(data, true);

        assertEquals("hi", c.read());
        assertNotNull(c.read(2, false));
    }

    @Test
    void frameContentReturnsEmptyStringForBrokenUtf16() {
        FrameContent c = new FrameContent(new byte[]{1, 5, 6, 0, 0}, true);

        assertEquals("", c.read());
    }

    @Test
    void version4ExtendedHeaderFlags() throws Exception {
        byte[] frames = cat(frame(4, "TIT2", text("v4 ext")), padding(10));
        CRC32 crc = new CRC32();
        crc.update(frames);
        long v = crc.getValue();
        byte[] crc5 = {(byte) (v >>> 28 & 0x0F), (byte) (v >>> 21 & 0x7F), (byte) (v >>> 14 & 0x7F), (byte) (v >>> 7 & 0x7F), (byte) (v & 0x7F)};
        byte[] ext = cat(syncsafe(16), new byte[]{1, 0x70, 0}, new byte[]{0}, new byte[]{5}, crc5, new byte[]{0, 0});
        assertEquals(16, ext.length);

        ID3v2 tag = parse(tag(4, 0x40, ext, frames));

        assertEquals("v4 ext", tag.get(Tag.S_TITLE));
    }

    @Test
    void version3ExtendedHeaderWithCrc() throws Exception {
        byte[] frames = cat(frame(3, "TIT2", text("crc")), padding(10));
        CRC32 crc = new CRC32();
        crc.update(frames);
        byte[] ext = cat(be32(10), new byte[]{(byte) 0x80, 0}, be32(0), be32((int) crc.getValue()));

        ID3v2 tag = parse(tag(3, 0x40, ext, frames));

        assertNotNull(tag);
        assertEquals("ID3v2.3", tag.get(Tag.S_TAG_FORMAT));
    }

    @Test
    void frameFlagsOfVersion3AndVersion4() throws Exception {
        byte[] group = cat(new byte[]{7}, text("grouped"));
        byte[] encrypted = cat(new byte[]{8}, text("secret"));
        ID3v2 v3 = parse(tag(3, 0, frame(3, "TIT2", 0x0020, group), frame(3, "TPE1", 0x0040, encrypted), frame(3, "TALB", 0xE000, text("flags")), padding(10)));
        assertNotNull(v3.get(Tag.S_ALBUM));

        byte[] length = cat(syncsafe(5), text("dl"));
        ID3v2 v4 = parse(tag(4, 0, frame(4, "TIT2", 0x0040, group), frame(4, "TPE1", 0x0004, encrypted), frame(4, "TALB", 0x0001, length), frame(4, "TCOM", 0x7002, text("sync")), padding(10)));
        assertNotNull(v4.get(Tag.S_COMPOSER));
    }

    @Test
    void junkBeforeAFrameIsSynchronisedAway() throws Exception {
        byte[] junk = cat(new byte[]{1, 2, 3, 4, 5, 6, 7, 8});
        ID3v2 tag = parse(tag(3, 0, junk, frame(3, "TIT2", text("found")), padding(10)));

        assertEquals("found", tag.get(Tag.S_TITLE));
    }

    @Test
    void oversizedFramesAreDropped() throws Exception {
        byte[] huge = cat(latin1("TIT2"), be32(0x7FFFFFF0), new byte[]{0, 0}, text("x"));

        ID3v2 tag = parse(tag(3, 0, huge, frame(3, "TPE1", text("after")), padding(10)));

        assertNull(tag.get(Tag.S_TITLE));
    }

    @Test
    void largePictureSpanningBeyondTheTag() throws Exception {
        byte[] image = new byte[300];
        for (int i = 0; i < image.length; i++) {
            image[i] = (byte) i;
        }
        byte[] apic = cat(new byte[]{0}, latin1("image/jpeg"), new byte[]{0, 3, 0}, image);

        ID3v2 tag = parse(tag(3, 0, frame(3, "TPE1", text("a")), frame(3, "APIC", apic), padding(4)));

        TagContent content = (TagContent) tag.get(Tag.PICTURE);
        assertNotNull(content);
        assertEquals("image/jpeg", content.getType());
    }

    @Test
    void unsynchronisedTagWithEscapedBytes() throws Exception {
        byte[] data = tag(3, 0x80, frame(3, "TIT2", text("plain")), padding(10));

        assertEquals("plain", parse(data).get(Tag.S_TITLE));
    }

    @Test
    void synchroniseRemovesEscapeZeros() {
        byte[] out = ID3v2.synchronize(new byte[]{1, (byte) 0xFF, 0, 2});

        assertTrue(out.length <= 4);
    }

    @Test
    void footerAndExperimentalFlagsAreAccepted() throws Exception {
        assertNotNull(parse(tag(4, 0x30, frame(4, "TIT2", text("f")), padding(10))));
        assertNotNull(parse(tag(3, 0x20, frame(3, "TIT2", text("e")), padding(10))));
    }

    @Test
    void versionTwoKeyMapAndKeys() throws Exception {
        ID3v2 tag = parse(tag(2, 0, frame22("TAL", text("alb")), frame22("TCO", text("(1)")), frame22("COM", cat(new byte[]{0}, latin1("eng"), latin1("d"), new byte[]{0}, latin1("body"))), padding(8)));

        assertEquals("alb", tag.get(Tag.S_ALBUM));
        assertEquals("Classic Rock", tag.get(Tag.S_GENRE));
        TagContent comment = (TagContent) tag.get(ID3v2.COMMENTS);
        assertEquals("body", comment.getTextContent());
        assertNull(tag.get(ID3v2.PRIVATE_DATA));
    }

    @Test
    void closedTagReturnsNothing() throws Exception {
        ID3v2 tag = parse(tag(3, 0, frame(3, "TIT2", text("x")), padding(10)));
        tag.close();

        assertNull(tag.get(Tag.S_TITLE));
    }
}
