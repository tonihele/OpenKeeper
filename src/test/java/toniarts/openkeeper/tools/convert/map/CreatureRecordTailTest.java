/*
 * Copyright (C) 2026 OpenKeeper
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
import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import toniarts.openkeeper.tools.convert.ResourceChunkReader;
import toniarts.openkeeper.tools.convert.map.Creature.CreatureFlag2;

class CreatureRecordTailTest {

    @Test
    void stockKnightIsAvailableViaHeroPortal() {
        var record = ByteBuffer.allocate(0x1549).order(ByteOrder.LITTLE_ENDIAN);
        record.putInt(0x1545, 8);

        Creature knight = readTail(record);

        assertEquals(EnumSet.of(CreatureFlag2.AVAILABLE_VIA_HERO_PORTAL), knight.getFlags2());
        assertNull(knight.getUnknownExtraBytes());
    }

    @Test
    void stockStoneKnightHasBothFlags() {
        var record = ByteBuffer.allocate(0x1549).order(ByteOrder.LITTLE_ENDIAN);
        record.putInt(0x1545, 3);

        assertEquals(EnumSet.of(CreatureFlag2.IS_IMMUNE_TO_LIGHTNING, CreatureFlag2.IS_STONE_KNIGHT),
                readTail(record).getFlags2());
    }

    @Test
    void extendedRecordReadsFlagsAfterAllExtraBytes() {
        var record = ByteBuffer.allocate(0x15a1).order(ByteOrder.LITTLE_ENDIAN);
        record.putInt(0x1545, 3);
        record.put(0x1598, (byte) 0xff);
        record.putInt(0x1599, 0x0c);
        record.putShort(0x159d, (short) 0x8001);
        record.putShort(0x159f, (short) 4096);

        Creature creature = readTail(record);

        assertEquals(EnumSet.of(CreatureFlag2.IS_EMOTIONLESS, CreatureFlag2.AVAILABLE_VIA_HERO_PORTAL),
                creature.getFlags2());
        assertEquals(84, creature.getUnknownExtraBytes().length);
        assertEquals(3, creature.getUnknownExtraBytes()[0]);
        assertEquals(255, creature.getUnknownExtraBytes()[83]);
        assertEquals(32769, creature.getUnknown());
        assertEquals(1f, creature.getUnknown_1());
    }

    private static Creature readTail(ByteBuffer record) {
        Creature creature = new Creature();
        record.position(0x1545);
        KwdFile.readCreatureRecordTail(new ResourceChunkReader(record), creature, record.capacity());
        assertFalse(record.hasRemaining());
        return creature;
    }
}
