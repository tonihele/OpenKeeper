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
package toniarts.openkeeper.game.network;

import com.jme3.math.Vector3f;
import com.jme3.network.serializing.Serializer;
import com.simsilica.es.EntityId;
import java.io.IOException;
import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.PossessedAbility;
import toniarts.openkeeper.tools.convert.map.Creature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The clients watch the ability of the possessed creature, whether it carries
 * or throws a worker or not
 */
class PossessedAbilitySerializationTest {

    @Test
    void abilityThatStaysOnSurvivesTheNetwork() throws IOException {
        PossessedAbility read = send(new PossessedAbility(Creature.SpecialAbility.PRAY, 1.5));

        assertEquals(Creature.SpecialAbility.PRAY, read.ability);
        assertEquals(1.5, read.checkTime);
        assertNull(read.entity);
    }

    @Test
    void carriedWorkerSurvivesTheNetwork() throws IOException {
        PossessedAbility read = send(new PossessedAbility(Creature.SpecialAbility.PICK_UP_WORKERS, 0, new EntityId(4)));

        assertEquals(new EntityId(4), read.entity);
        assertFalse(read.thrown);
    }

    @Test
    void thrownWorkerSurvivesTheNetwork() throws IOException {
        PossessedAbility read = send(new PossessedAbility(Creature.SpecialAbility.PICK_UP_WORKERS, 0, new EntityId(4),
                new Vector3f(0, 1, 2)));

        assertTrue(read.thrown);
        assertEquals(new Vector3f(0, 1, 2), read.releaseVelocity);
    }

    private static PossessedAbility send(PossessedAbility possessedAbility) throws IOException {

        // Touching the Serializer first initializes it before FieldSerializer
        Serializer.getExactSerializerRegistration(EntityId.class);
        NetworkServer.initialize();
        ByteBuffer buffer = ByteBuffer.allocate(1024);

        Serializer.writeClassAndObject(buffer, possessedAbility);
        buffer.flip();
        return (PossessedAbility) Serializer.readClassAndObject(buffer);
    }

}
