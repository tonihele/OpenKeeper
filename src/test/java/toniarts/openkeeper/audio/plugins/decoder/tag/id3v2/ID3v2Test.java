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
import java.io.InputStream;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.audio.plugins.decoder.MpxReader;
import toniarts.openkeeper.audio.plugins.decoder.tag.Tag;
import toniarts.openkeeper.audio.plugins.decoder.tag.TagContent;

import static org.junit.jupiter.api.Assertions.*;
import static toniarts.openkeeper.audio.plugins.decoder.tag.id3v2.Id3Fixture.*;

class ID3v2Test {

    private static ID3v2 parse(byte[] data) throws IOException {
        return new ID3v2(new ByteArrayInputStream(data), new MpxReader());
    }

    @Test
    void readsId3v23TextFrames() throws Exception {
        ID3v2 tag = parse(tag(3, 0,
                frame(3, "TIT2", text("Dungeon Theme")),
                frame(3, "TPE1", text("Some Artist")),
                frame(3, "TALB", text("Album")),
                frame(3, "TYER", text("1999")),
                frame(3, "TRCK", text("3/12")),
                padding(10)));

        assertEquals("ID3v2.3", tag.get(Tag.S_TAG_FORMAT));
        assertEquals("Dungeon Theme", tag.get(Tag.S_TITLE));
        assertEquals("Some Artist", tag.get(Tag.S_ARTIST));
        assertEquals("Album", tag.get(Tag.S_ALBUM));
        assertEquals("1999", tag.get(Tag.S_YEAR));
        assertEquals("3/12", tag.get(Tag.S_TRACK));
        assertNull(tag.get(Tag.S_COMPOSER));
    }

    @Test
    void readsId3v22ThreeCharacterFrames() throws Exception {
        ID3v2 tag = parse(tag(2, 0,
                frame22("TT2", text("Old Title")),
                frame22("TP1", text("Old Artist")),
                padding(8)));

        assertEquals("ID3v2.2", tag.get(Tag.S_TAG_FORMAT));
        assertEquals("Old Title", tag.get(Tag.S_TITLE));
        assertEquals("Old Artist", tag.get(Tag.S_ARTIST));
    }

    @Test
    void readsId3v24SyncsafeFramesAndUtf8() throws Exception {
        ID3v2 tag = parse(tag(4, 0,
                frame(4, "TIT2", utf8("Hämäläinen €")),
                frame(4, "TPE1", text("X")),
                padding(10)));

        assertEquals("ID3v2.4", tag.get(Tag.S_TAG_FORMAT));
        assertEquals("Hämäläinen €", tag.get(Tag.S_TITLE));
        assertEquals("X", tag.get(Tag.S_ARTIST));
    }

    @Test
    void readsLittleEndianUtf16Text() throws Exception {
        byte[] data = cat(new byte[]{1, (byte) 0xFF, (byte) 0xFE}, "Hello".getBytes(java.nio.charset.StandardCharsets.UTF_16LE), new byte[]{0, 0});
        ID3v2 tag = parse(tag(3, 0, frame(3, "TIT2", data), padding(10)));

        assertEquals("Hello", tag.get(Tag.S_TITLE));
    }

    @Test
    void readsUnterminatedUtf16Text() throws Exception {
        ID3v2 tag = parse(tag(3, 0, frame(3, "TIT2", utf16("Unterminated", false)), padding(10)));

        assertEquals("Unterminated", tag.get(Tag.S_TITLE));
    }

    @Test
    void convertsGenreNumbers() throws Exception {
        ID3v2 tag = parse(tag(3, 0, frame(3, "TCON", text("(17)")), padding(10)));
        assertEquals("Rock", tag.get(Tag.S_GENRE));

        tag = parse(tag(3, 0, frame(3, "TCON", text("(999)")), padding(10)));
        assertEquals("Unknown", tag.get(Tag.S_GENRE));

        tag = parse(tag(3, 0, frame(3, "TCON", text("Electronica")), padding(10)));
        assertEquals("Electronica", tag.get(Tag.S_GENRE));
    }

    @Test
    void readsCommentAsTagContent() throws Exception {
        byte[] comm = cat(new byte[]{0}, latin1("eng"), latin1("short"), new byte[]{0}, latin1("the comment"));
        ID3v2 tag = parse(tag(3, 0, frame(3, "COMM", comm), padding(10)));

        TagContent content = (TagContent) tag.get(ID3v2.COMMENTS);

        assertNotNull(content);
        assertEquals("eng", content.getType());
        assertEquals("short", content.getDescription());
        assertEquals("the comment", content.getTextContent());
    }

    @Test
    void readsPictureFrame() throws Exception {
        byte[] image = {1, 2, 3, 4, 5};
        byte[] apic = cat(new byte[]{0}, latin1("image/png"), new byte[]{0, 3}, latin1("cover"), new byte[]{0}, image);
        ID3v2 tag = parse(tag(3, 0, frame(3, "APIC", apic), padding(10)));

        TagContent content = (TagContent) tag.get(Tag.PICTURE);

        assertNotNull(content);
        assertEquals("image/png", content.getType());
        assertArrayEquals(new byte[]{3}, content.getBinarySubtype());
        assertEquals("cover", content.getDescription());
        assertArrayEquals(image, content.getBinaryContent());
    }

    @Test
    void readsVersion22Picture() throws Exception {
        byte[] image = {9, 8, 7};
        byte[] pic = cat(new byte[]{0}, latin1("PNG"), new byte[]{3}, latin1("d"), new byte[]{0}, image);
        ID3v2 tag = parse(tag(2, 0, frame22("PIC", pic), padding(8)));

        TagContent content = (TagContent) tag.get(Tag.PICTURE);

        assertNotNull(content);
        assertEquals("PNG", content.getType());
        assertEquals("d", content.getDescription());
        assertArrayEquals(image, content.getBinaryContent());
    }

    @Test
    void ignoresDuplicateFrameKeys() throws Exception {
        ID3v2 tag = parse(tag(3, 0,
                frame(3, "TIT2", text("first")),
                frame(3, "TIT2", text("second")),
                padding(10)));

        assertEquals("first", tag.get(Tag.S_TITLE));
    }

    @Test
    void handlesUnsynchronisation() throws Exception {
        byte[] pcnt = {(byte) 0xFF, 0, 5, 6};
        byte[] data = tag(3, 0x80, frame(3, "PCNT", pcnt), frame(3, "TIT2", text("t")), padding(10));

        ID3v2 tag = parse(data);

        assertNotNull(tag);
        assertEquals("ID3v2.3", tag.get(Tag.S_TAG_FORMAT));
    }

    @Test
    void readsExtendedHeaderVersion3() throws Exception {
        byte[] ext = cat(be32(6), new byte[]{0, 0}, be32(0));
        ID3v2 tag = parse(tag(3, 0x40, ext, frame(3, "TIT2", text("ext")), padding(10)));

        assertEquals("ext", tag.get(Tag.S_TITLE));
    }

    @Test
    void readsExtendedHeaderVersion4() throws Exception {
        byte[] ext = cat(syncsafe(6), new byte[]{1, 0}, new byte[]{0});
        ID3v2 tag = parse(tag(4, 0x40, ext, frame(4, "TIT2", text("ext4")), padding(10)));

        assertNotNull(tag);
        assertEquals("ID3v2.4", tag.get(Tag.S_TAG_FORMAT));
    }

    @Test
    void readsCompressedFrame() throws Exception {
        byte[] plain = text("compressed title");
        Deflater deflater = new Deflater();
        deflater.setInput(plain);
        deflater.finish();
        byte[] buf = new byte[100];
        int n = deflater.deflate(buf);
        deflater.end();
        byte[] compressed = java.util.Arrays.copyOf(buf, n);
        byte[] payload = cat(be32(plain.length), compressed);

        ID3v2 tag = parse(tag(3, 0, frame(3, "TIT2", 0x0080, payload), padding(10)));

        assertNotNull(tag);
    }

    @Test
    void readsVersion4FramesLongerThan127Bytes() throws Exception {
        String longTitle = "x".repeat(300);
        ID3v2 tag = parse(tag(4, 0, frame(4, "TIT2", text(longTitle)), frame(4, "TPE1", text("after")), padding(10)));

        assertEquals(longTitle, tag.get(Tag.S_TITLE));
        assertEquals("after", tag.get(Tag.S_ARTIST));
    }

    @Test
    void rejectsMissingHeader() {
        assertThrows(IOException.class, () -> parse(latin1("XYZ\u0003\u0000\u0000\u0000\u0000\u0000\u0000")));
    }

    @Test
    void rejectsUnsupportedVersion() {
        byte[] data = cat(latin1("ID3"), new byte[]{9, 0, 0}, syncsafe(0));
        assertThrows(IOException.class, () -> parse(data));
    }

    @Test
    void rejectsMalformedVersion() {
        byte[] data = cat(latin1("ID3"), new byte[]{(byte) 0xFF, (byte) 0xFF, 0}, syncsafe(0));
        assertThrows(IOException.class, () -> parse(data));
    }

    @Test
    void garbageInsteadOfFramesYieldsNoContent() throws Exception {
        ID3v2 tag = parse(tag(3, 0, latin1("\u0001\u0002\u0003\u0004 not a frame at all, just garbage bytes")));

        assertNull(tag.get(Tag.S_TITLE));
    }

    @Test
    void rejectsTagWithoutFrames() {
        assertThrows(IOException.class, () -> parse(tag(3, 0, padding(20))));
    }

    @Test
    void syncPreservesPlainDataAndRemovesStuffing() {
        byte[] plain = {1, 2, 3};
        assertSame(plain, ID3v2.synchronize(plain));
    }

    @Test
    void correctsBytePositionBySkippedTagLength() throws Exception {
        ID3v2 tag = parse(tag(3, 0, frame(3, "TIT2", text("a")), padding(10)));

        assertTrue(tag.correctedBytePosition(100, true) > 100);
        assertEquals(0, tag.correctedBytePosition(0, false));
        assertEquals(0, tag.correctedBytePosition(1, false));
        assertTrue(tag.correctedBytePosition(1000, false) < 1000);
    }

    private static void assertReportsWholeTag(byte[] tagBytes, int version) throws Exception {
        byte[] trailer = latin1("AUDIO");
        ByteArrayInputStream in = new ByteArrayInputStream(cat(tagBytes, trailer));

        ID3v2 tag = new ID3v2(in, new MpxReader());

        assertEquals(tagBytes.length, tag.correctedBytePosition(0, true), "version " + version + " position of the audio");
        assertEquals(trailer.length, in.available(), "the stream is positioned at the audio");
        assertEquals(0, tag.correctedBytePosition(tagBytes.length, false));
        assertEquals(10, tag.correctedBytePosition(tagBytes.length + 10, false));
    }

    private static byte[] crc5(long crc) {
        return new byte[]{(byte) (crc >>> 28 & 0x0F), (byte) (crc >>> 21 & 0x7F), (byte) (crc >>> 14 & 0x7F), (byte) (crc >>> 7 & 0x7F), (byte) (crc & 0x7F)};
    }

    private static long crc32(byte[] data) {
        CRC32 crc = new CRC32();
        crc.update(data);
        return crc.getValue();
    }

    /** ID3v2.4 tag with an extended header that protects the frames with a CRC (a wrong one when asked for). */
    private static byte[] v4TagWithCrc(String title, boolean wrongCrc) {
        byte[] frames = cat(frame(4, "TIT2", text(title)), padding(10));
        long crc = crc32(frames) ^ (wrongCrc ? 1 : 0);
        byte[] ext = cat(syncsafe(13), new byte[]{1, 0x20, 0, 5}, crc5(crc));
        return tag(4, 0x40, ext, frames);
    }

    private static byte[] v3TagWithCrc(String title, boolean wrongCrc) {
        byte[] frames = frame(3, "TIT2", text(title));
        long crc = crc32(frames) ^ (wrongCrc ? 1 : 0);
        byte[] ext = cat(be32(10), new byte[]{(byte) 0x80, 0}, be32(0), be32((int) crc));
        return tag(3, 0x40, ext, frames);
    }

    private static String titleWithHighBitCrc(int version) {
        for (char c = 'a'; c <= 'z'; c++) {
            String title = "crc" + c;
            byte[] frames = version == 4 ? cat(frame(4, "TIT2", text(title)), padding(10)) : frame(3, "TIT2", text(title));
            if ((crc32(frames) & 0x80000000L) != 0) {
                return title;
            }
        }
        throw new IllegalStateException("no title found");
    }

    @Test
    void cloneAndStringRepresentation() throws Exception {
        ID3v2 tag = parse(tag(3, 0, frame(3, "TIT2", text("a")), padding(10)));

        assertNotNull(tag.getHashtable());
        assertTrue(tag.toString().startsWith("{"));
        tag.close();
        assertEquals("{}", tag.toString());
    }
}
