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
package toniarts.openkeeper.tools.convert;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.tools.convert.map.Tile;

import static org.junit.jupiter.api.Assertions.*;

class ReaderTest {

    private static ByteBuffer le(int size) {
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static ResourceChunkReader chunk(ByteBuffer bb) {
        bb.flip();
        return new ResourceChunkReader(bb);
    }

    enum Val implements IValueEnum {
        A(1), B(2);
        private final int v;

        Val(int v) {
            this.v = v;
        }

        @Override
        public int getValue() {
            return v;
        }
    }

    enum Flag implements IFlagEnum {
        ONE(1), FOUR(4), BIG(0x80000000L);
        private final long v;

        Flag(long v) {
            this.v = v;
        }

        @Override
        public long getFlagValue() {
            return v;
        }
    }

    @Test
    void chunkReaderNumbers() throws IOException {
        ByteBuffer bb = le(64);
        bb.put((byte) -2).putShort((short) -3).putInt(-4).putFloat(1.5f).putInt(8192).putInt(131072).putShort((short) 2048);
        bb.putInt(-1);
        ResourceChunkReader r = chunk(bb);
        assertEquals(-2, r.readByte());
        assertEquals(-3, r.readShort());
        assertEquals(-4, r.readInteger());
        assertEquals(1.5f, r.readFloat());
        assertEquals(2f, r.readIntegerAsFloat());
        assertEquals(2f, r.readIntegerAsDouble());
        assertEquals(0.5f, r.readShortAsFloat());
        assertEquals(0xFFFFFFFFL, r.readUnsignedIntegerAsLong());
        assertFalse(r.hasRemaining());
    }

    @Test
    void chunkReaderEnumsAndFlags() {
        ByteBuffer bb = le(32);
        bb.put((byte) 2).putShort((short) 1).putInt(2).putInt(99).put((byte) 5).putShort((short) 1).putInt(0x80000005);
        ResourceChunkReader r = chunk(bb);
        assertEquals(Val.B, r.readByteAsEnum(Val.class));
        assertEquals(Val.A, r.readShortAsEnum(Val.class));
        assertEquals(Val.B, r.readIntegerAsEnum(Val.class));
        assertNull(r.readIntegerAsEnum(Val.class), "unknown values are reported as null");
        assertEquals(EnumSet.of(Flag.ONE, Flag.FOUR), r.readByteAsFlag(Flag.class));
        assertEquals(EnumSet.of(Flag.ONE), r.readShortAsFlag(Flag.class));
        assertEquals(EnumSet.of(Flag.ONE, Flag.FOUR, Flag.BIG), r.readIntegerAsFlag(Flag.class));
    }

    @Test
    void chunkReaderStrings() {
        ByteBuffer bb = le(128);
        bb.put("Hié".getBytes(java.nio.charset.Charset.forName("windows-1252"))).put(new byte[5]);
        bb.put("ab\0cd".getBytes(StandardCharsets.ISO_8859_1));
        bb.put("one\0two\0".getBytes(StandardCharsets.ISO_8859_1));
        bb.put("W\0i\0\0\0x\0".getBytes(StandardCharsets.ISO_8859_1));
        bb.put("W\0i\0".getBytes(StandardCharsets.ISO_8859_1));
        ResourceChunkReader r = chunk(bb);
        assertEquals("Hié", r.readString(3));
        r.position(r.position() + 5);
        assertEquals("ab", r.readVaryingLengthString(5));
        assertEquals(List.of("one", "two"), r.readVaryingLengthStrings(2));
        assertEquals("Wi", r.readVaryingLengthStringUtf16(4));
        assertEquals("Wi", r.readStringUtf16(2));
    }

    @Test
    void chunkReaderTimestamp() throws IOException {
        ByteBuffer bb = le(20);
        bb.putShort((short) 2013).put((byte) 24).put((byte) 12).putShort((short) 0).put((byte) 1).put((byte) 2).put((byte) 3).put((byte) 0);
        bb.put(new byte[10]);
        ResourceChunkReader r = chunk(bb);
        assertEquals(LocalDateTime.of(2013, 12, 24, 1, 2, 3), r.readTimestamp());
        assertNull(r.readTimestamp(), "year 0 is a null timestamp");
    }

    @Test
    void chunkReaderPositioning() throws IOException {
        ByteBuffer bb = le(8);
        bb.putInt(1).putInt(2);
        ResourceChunkReader r = chunk(bb);
        r.mark();
        assertEquals(1, r.readInteger());
        r.reset();
        assertEquals(1, r.readInteger());
        r.position(0);
        r.skipBytes(4);
        assertEquals(2, r.readInteger());
        assertThrows(IOException.class, () -> r.skipBytes(1));
        r.position(0);
        assertArrayEquals(new byte[]{1, 0, 0}, r.read(3));
        r.readAndCheckNull(0);
        r.position(4);
        r.readAndCheckNull(1);
        assertSame(r.getByteBuffer(), r.getByteBuffer());
        assertEquals(r, new ResourceChunkReader(r.getByteBuffer()));
        assertEquals(r, r.getByteBuffer());
        assertNotEquals(r, "x");
        assertEquals(r.hashCode(), r.getByteBuffer().hashCode());
        assertEquals(0, r.compareTo(r.getByteBuffer()));
        assertNotNull(r.toString());
    }

    @Test
    void fileReader(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("f.bin");
        Files.write(file, new byte[]{9, 0, 0, 0, 1, 2, 3, 4, 5});
        try (FileResourceReader reader = new FileResourceReader(file.toString())) {
            assertEquals(9, reader.length());
            assertEquals(9, reader.readChunk(4).readInteger());
            assertEquals(4, reader.getFilePointer());
            assertArrayEquals(new byte[]{1, 2}, reader.read(2));
            reader.skipBytes(1);
            byte[] buf = new byte[4];
            assertEquals(2, reader.read(buf));
            assertTrue(reader.isEof());
            assertNull(reader.readChunk(4), "end of file");
            reader.seek(4);
            IResourceChunkReader rest = reader.readAll();
            assertEquals(5, rest.length());
            assertThrows(IOException.class, () -> reader.read(3));
            reader.seek(0);
            assertEquals(ByteOrder.LITTLE_ENDIAN, reader.readChunk(4).getByteBuffer().order());
        }
    }

    @Test
    void conversionUtilsHelpers() {
        assertEquals(1, ConversionUtils.toUnsignedInteger(new byte[]{1, 0, 0, 0}));
        assertEquals(-1, ConversionUtils.toUnsignedInteger(new byte[]{-1, -1, -1, -1}));
        assertEquals(0x0201, ConversionUtils.toUnsignedShort(new byte[]{1, 2}));
        assertEquals(-1, ConversionUtils.toShort(new byte[]{-1, -1}));
        assertEquals(1.0f, ConversionUtils.toFloat(new byte[]{0, 0, (byte) 0x80, 0x3F}));
        assertEquals("ab", ConversionUtils.toString("ab".getBytes()));
        assertEquals("ab", ConversionUtils.toStringUtf16(new byte[]{'a', 0, 'b', 0}));
        assertEquals(200, ConversionUtils.toUnsignedByte((byte) 200));
        assertArrayEquals(new byte[]{1, 2}, ConversionUtils.toByteArray(List.of((byte) 1, (byte) 2)));
        assertEquals(0b101, ConversionUtils.bits(0b101 << 20, 8, 3));
        javax.vecmath.Vector3f v = new javax.vecmath.Vector3f(1, 2, 3);
        assertEquals(new com.jme3.math.Vector3f(1, -3, 2), ConversionUtils.convertVector(v));
        assertEquals(Tile.BridgeTerrainType.LAVA, ConversionUtils.parseEnum(2, Tile.BridgeTerrainType.class));
        assertNull(ConversionUtils.parseEnum(9, Tile.BridgeTerrainType.class));
        assertEquals(EnumSet.of(Flag.FOUR), ConversionUtils.parseFlagValue(4 | 8, Flag.class));
    }
}
