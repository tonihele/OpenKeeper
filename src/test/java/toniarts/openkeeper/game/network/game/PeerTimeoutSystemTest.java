/*
 * Copyright (C) 2014-2017 OpenKeeper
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
package toniarts.openkeeper.game.network.game;

import com.simsilica.es.EntityId;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.network.NetworkConstants;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DKII.EXE 0x522FA0: a peer silent for more than 35 seconds is dropped.
 */
class PeerTimeoutSystemTest {

    private static final long TIMEOUT = NetworkConstants.PEER_TIMEOUT_MS;

    @Test
    void silentPeerIsExpiredOnlyAfterMoreThan35Seconds() {
        PeerTimeoutSystem system = new PeerTimeoutSystem();
        EntityId a = system.register(0);
        EntityId b = system.register(0);
        system.heard(b, 30000);

        assertEquals(35000, TIMEOUT);
        assertTrue(system.expired(35000, TIMEOUT).isEmpty());
        assertEquals(List.of(a), system.expired(35001, TIMEOUT));
        List<EntityId> both = system.expired(65001, TIMEOUT);
        assertEquals(2, both.size());
        assertTrue(both.contains(a) && both.contains(b));

        system.resetAll(70000);
        assertTrue(system.expired(70001, TIMEOUT).isEmpty());
        assertTrue(system.expired(1000, TIMEOUT).isEmpty());

        system.remove(a);
        assertEquals(List.of(b), system.expired(200000, TIMEOUT));
    }
}
