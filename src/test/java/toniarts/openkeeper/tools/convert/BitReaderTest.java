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

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BitReaderTest {

    private static BitReader reader(ByteOrder order, int... bytes) {
        ByteBuffer bb = ByteBuffer.allocate(bytes.length).order(order);
        for (int b : bytes) {
            bb.put((byte) b);
        }
        bb.flip();
        return new BitReader(bb);
    }

    @Test
    void readsSingleBitsMostSignificantFirst() {
        BitReader r = reader(ByteOrder.BIG_ENDIAN, 0b10100000, 0, 0, 0, 0xFF);
        assertEquals(1, r.read1Bit());
        assertEquals(0, r.read1Bit());
        assertEquals(1, r.read1Bit());
        assertEquals(0, r.read1Bit());
        assertEquals(4, r.position());
        assertFalse(r.isByteAligned());
        assertEquals(4, r.curBit());
    }

    @Test
    void littleEndianWordsAreAssembledFromTheBytes() {
        BitReader r = reader(ByteOrder.LITTLE_ENDIAN, 0x78, 0x56, 0x34, 0x12);
        assertEquals(0x12345678, r.checkAllBits());
        assertEquals(0x12, r.readNBit(8));
        assertEquals(0x34, r.readNBit(8));
    }

    @Test
    void readNBitCrossesWordBoundary() {
        BitReader r = reader(ByteOrder.BIG_ENDIAN, 0xAB, 0xCD, 0xEF, 0x01, 0x23, 0x45, 0x67, 0x89);
        assertEquals(0xABCDEF01 >>> 4, r.readNBit(28));
        // 4 bits of the first word and 8 of the second
        assertEquals(0x1 << 8 | 0x23, r.readNBit(12));
        assertEquals(40, r.position());
        assertThrows(IllegalArgumentException.class, () -> r.readNBit(33));
    }

    @Test
    void shortInputIsPaddedWithZeros() {
        BitReader r = reader(ByteOrder.BIG_ENDIAN, 0xFF, 0x80);
        assertEquals(0xFF80, r.readNBit(16));
        assertEquals(0, r.readNBit(8));
    }

    @Test
    void skippingAndAligning() {
        BitReader r = reader(ByteOrder.BIG_ENDIAN, 0x0F, 0xF0, 0xAA, 0x55, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11);
        assertEquals(3, r.skip(3));
        assertEquals(5, r.align());
        assertTrue(r.isByteAligned());
        assertEquals(0, r.align());
        assertEquals(0xF0, r.readNBit(8));
        // skipping several words goes through the buffer directly
        r.skip(40);
        assertEquals(6, r.skipFast(6));
    }

    @Test
    void lookaheadDoesNotConsume() {
        BitReader r = reader(ByteOrder.BIG_ENDIAN, 0xAB, 0xCD, 0xEF, 0x01, 0x23, 0x45);
        r.readNBit(12);
        assertEquals(0xDEF01, r.checkNBit(20));
        assertEquals(0xDEF, r.checkNBit(12));
        assertThrows(IllegalArgumentException.class, () -> r.checkNBit(25));
        assertEquals(0xDEF, r.readNBit(12));
    }

    @Test
    void check16And24Bits() {
        BitReader r = reader(ByteOrder.BIG_ENDIAN, 0x12, 0x34, 0x56, 0x78, 0x9A, 0xBC, 0xDE);
        r.readNBit(20);
        assertEquals(0x6789, r.check16Bits());
        assertEquals(0x6789AB, r.check24Bits(), "24 bit check");
    }

    @Test
    void readFast16() {
        BitReader r = reader(ByteOrder.BIG_ENDIAN, 0x12, 0x34, 0x56, 0x78, 0x9A, 0xBC);
        assertEquals(0, r.readFast16(0));
        assertEquals(0x1234, r.readFast16(16));
        assertEquals(0x56, r.readFast16(8));
    }

    @Test
    void remainingAndMoreData() {
        BitReader r = reader(ByteOrder.BIG_ENDIAN, 0, 0, 0, 0, 0, 0xFF);
        assertEquals(48, r.remaining());
        assertTrue(r.moreData());
        r.readNBit(32);
        assertEquals(16, r.remaining());
        assertTrue(r.moreData());
        r.readNBit(8);
        assertTrue(r.lastByte());
        assertTrue(r.moreData());
        r.readNBit(8);
        assertFalse(r.moreData());
    }

    @Test
    void forkIsIndependentAndTerminatePutsBytesBack() {
        ByteBuffer bb = ByteBuffer.wrap(new byte[]{1, 2, 3, 4, 5, 6, 7, 8});
        BitReader r = new BitReader(bb);
        BitReader fork = r.fork();
        assertEquals(0x01, fork.readNBit(8));
        assertEquals(0x01, r.readNBit(8));
        r.readNBit(8);
        r.terminate();
        assertEquals(2, bb.position());
        r.stop();
        assertEquals(0, bb.position());
    }
}
