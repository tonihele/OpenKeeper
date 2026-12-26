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
import toniarts.openkeeper.game.component.CreatureFall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A fall goes to the clients whether the creature is dropped or thrown, a
 * vector can't be sent when it's {@code null}
 */
class CreatureFallSerializationTest {

    @Test
    void droppedCreatureSurvivesTheNetwork() throws IOException {
        CreatureFall read = send(new CreatureFall(CreatureFall.FallType.CONJURED));

        assertEquals(CreatureFall.FallType.CONJURED, read.fallType);
        assertFalse(read.thrown);
    }

    @Test
    void thrownCreatureSurvivesTheNetwork() throws IOException {
        CreatureFall read = send(new CreatureFall(new Vector3f(0, 1, 2), 50));

        assertTrue(read.thrown);
        assertEquals(new Vector3f(0, 1, 2), read.velocity);
        assertEquals(50, read.damage);
    }

    private static CreatureFall send(CreatureFall creatureFall) throws IOException {

        // Touching the Serializer first initializes it before FieldSerializer
        Serializer.getExactSerializerRegistration(EntityId.class);
        NetworkServer.initialize();
        ByteBuffer buffer = ByteBuffer.allocate(1024);

        Serializer.writeClassAndObject(buffer, creatureFall);
        buffer.flip();
        return (CreatureFall) Serializer.readClassAndObject(buffer);
    }

}
