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
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.ResourceChunkReader;

class CreatureMassAndAirFrictionTest {

    @Test
    void decodesStockImpValues() {
        Creature creature = read(4096, 327);
        assertEquals(1f, creature.getMass());
        assertEquals(327f / 65536, creature.getAirFriction());
    }

    @Test
    void preservesFractionsAndUnsignedHighBits() {
        Creature creature = read(0x80000800, 0x80004000);
        assertEquals(524288.5f, creature.getMass());
        assertEquals(32768.25f, creature.getAirFriction());
    }

    private static Creature read(int mass, int airFriction) {
        var data = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        data.putInt(mass).putInt(airFriction).flip();
        Creature creature = new Creature();
        KwdFile.readCreatureMassAndAirFriction(new ResourceChunkReader(data), creature);
        assertEquals(8, data.position());
        return creature;
    }
}
