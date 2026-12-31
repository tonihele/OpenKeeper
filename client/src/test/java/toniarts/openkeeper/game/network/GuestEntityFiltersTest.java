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
import com.jme3.scene.Node;
import com.simsilica.es.ComponentFilter;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.base.DefaultEntityData;
import com.simsilica.es.net.EntitySerializers;
import com.simsilica.es.net.GetEntitySetMessage;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.view.CameraTargetCycler;
import toniarts.openkeeper.view.PortalEffectState;
import toniarts.openkeeper.view.text.GuardPostCounter;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Checks that the entity sets a guest watches can be sent to the server
 */
class GuestEntityFiltersTest {

    @Test
    void theEntityFiltersOfAGuestReachTheServer() {
        Serializer.getExactSerializerRegistration(EntityId.class);
        EntitySerializers.initialize();
        NetworkServer.initialize();
        List<GetEntitySetMessage> requests = new ArrayList<>();
        DefaultEntityData entityData = new DefaultEntityData() {
            @Override
            public EntitySet getEntities(ComponentFilter filter, Class... types) {
                requests.add(new GetEntitySetMessage(0, filter, types));
                return super.getEntities(filter, types);
            }
        };
        PortalEffectState portalEffects = new PortalEffectState(null, entityData, new Node(), null);
        portalEffects.initialize(null, null);
        portalEffects.cleanup();
        new GuardPostCounter(entityData, Player.KEEPER2_ID, trapId -> true);
        new CameraTargetCycler(entityData, Player.KEEPER2_ID);

        assertFalse(requests.isEmpty());
        for (GetEntitySetMessage request : requests) {
            assertDoesNotThrow(() -> Serializer.writeClassAndObject(ByteBuffer.allocate(1024), request), request.toString());
        }
    }
}
