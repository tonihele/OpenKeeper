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

import com.jme3.network.serializing.Serializer;
import com.simsilica.es.EntityId;
import java.io.IOException;
import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.DoorPicked;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The picked door timer goes to the clients as it is
 */
class DoorPickedSerializationTest {

    @Test
    void timerSurvivesTheNetwork() throws IOException {

        // Touching the Serializer first initializes it before FieldSerializer
        Serializer.getExactSerializerRegistration(EntityId.class);
        NetworkServer.initialize();
        ByteBuffer buffer = ByteBuffer.allocate(1024);

        Serializer.writeClassAndObject(buffer, new DoorPicked(4.25));
        buffer.flip();
        Object read = Serializer.readClassAndObject(buffer);

        assertEquals(4.25, ((DoorPicked) read).timeLeft);
    }

    @Test
    void justPickedSurvivesTheNetwork() throws IOException {
        Serializer.getExactSerializerRegistration(EntityId.class);
        NetworkServer.initialize();
        ByteBuffer buffer = ByteBuffer.allocate(1024);

        Serializer.writeClassAndObject(buffer, new DoorPicked(DoorPicked.PICKED_NOW));
        buffer.flip();
        Object read = Serializer.readClassAndObject(buffer);

        assertEquals(DoorPicked.PICKED_NOW, ((DoorPicked) read).timeLeft);
    }

}
