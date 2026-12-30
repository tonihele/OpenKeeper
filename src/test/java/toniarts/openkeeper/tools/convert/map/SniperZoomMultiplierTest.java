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
package toniarts.openkeeper.tools.convert.map;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.ResourceChunkReader;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SniperZoomMultiplierTest {

    @Test
    void decodesUnsignedFixedPointAndPreservesFollowingField() {
        assertDecoded(0, 0f);
        assertDecoded(16384, 4f); // Dark Elf and Elven Archer
        assertDecoded(24576, 6f); // Unique Dark Elf
        assertDecoded(6144, 1.5f); // Fractional values must not be truncated
        assertDecoded(0x80000000, 524288f); // Unsigned, not negative
    }

    private static void assertDecoded(int raw, float expected) {
        ByteBuffer data = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        data.putInt(raw);
        data.putInt(0x12345678);
        data.flip();

        ResourceChunkReader reader = new ResourceChunkReader(data);
        float zoom = KwdFile.readSniperZoomMultiplier(reader);
        assertEquals(expected, zoom);
        assertEquals(0x12345678, reader.readUnsignedInteger());

        Creature creature = new Creature();
        creature.setSniperZoomMultiplier(zoom);
        assertEquals(expected, creature.getSniperZoomMultiplier());
    }
}
