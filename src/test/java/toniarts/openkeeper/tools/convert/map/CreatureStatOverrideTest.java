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
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.ResourceChunkReader;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CreatureStatOverrideTest {

    @Test
    void levelOneReplacesBothBaseStatsOnTheLordOfTheLand() {
        Creature lord = new Creature();
        lord.setMeleeDamage(80);
        lord.getAttributes().setThreat(90);
        Map<Short, Creature> creatures = Map.of((short) 29, lord);

        read(29, 4, 200).applyTo(creatures);
        read(29, 3, 125).applyTo(creatures);

        assertEquals(200, lord.getMeleeDamage());
        assertEquals(125, lord.getAttributes().getThreat());
    }

    @Test
    void secretThreeUsesFixedPointSpeedsAndIntegerFear() {
        Creature angel = new Creature();
        Map<Short, Creature> creatures = Map.of((short) 23, angel);

        read(23, 21, 6144).applyTo(creatures);
        read(23, 22, 8192).applyTo(creatures);
        read(23, 2, 16000).applyTo(creatures);

        assertEquals(1.5f, angel.getAttributes().getSpeed());
        assertEquals(2f, angel.getAttributes().getRunSpeed());
        assertEquals(16000, angel.getAttributes().getFear());
    }

    @Test
    void hearingUsesWholeTilesAndCanBeCleared() {
        Creature knight = new Creature();
        Map<Short, Creature> creatures = Map.of((short) 13, knight);

        read(13, 30, 5).applyTo(creatures);
        assertEquals(5f, knight.getAttributes().getDistanceCanHear());
        read(13, 30, 0).applyTo(creatures);
        assertEquals(0f, knight.getAttributes().getDistanceCanHear());
    }

    @Test
    void missingCreatureDoesNotAffectOtherTypes() {
        Creature imp = new Creature();
        Map<Short, Creature> creatures = Map.of((short) 1, imp);

        read(1, 1, 50).applyTo(creatures);
        read(5, 1, 3000).applyTo(creatures);

        assertEquals(50, imp.getAttributes().getHp());
    }

    private static KwdFile.CreatureStatOverride read(int creatureId, int statId, int value) {
        ByteBuffer data = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        data.putInt(creatureId).putInt(statId).putInt(value).flip();
        return KwdFile.CreatureStatOverride.read(new ResourceChunkReader(data));
    }
}
