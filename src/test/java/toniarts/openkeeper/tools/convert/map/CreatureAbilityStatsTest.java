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
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.ResourceChunkReader;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CreatureAbilityStatsTest {

    @Test
    void fireflyJumpHeightIsInTilesAndCreepIsAWholePercentage() {
        var data = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        data.putInt(2048).putInt(50).putShort((short) -3).putShort((short) 5).flip();
        var reader = new ResourceChunkReader(data);
        var creature = new Creature();

        KwdFile.readCreatureAbilityStats(reader, creature);

        assertEquals(0.5f, creature.getAbilityJumpHeight());
        assertEquals(50, creature.getAbilityCreepPercentage());
        // Possession mana cost and own-land healing follow the two abilities.
        assertEquals(-3, reader.readShort());
        assertEquals(5, reader.readShort());
    }
}
