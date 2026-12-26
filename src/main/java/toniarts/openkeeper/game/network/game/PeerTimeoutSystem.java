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

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.util.ArrayList;
import java.util.List;
import toniarts.openkeeper.game.component.LastHeard;

/**
 * Tracks when each network peer was last heard from. DK II drops a peer that
 * has been silent for more than 35 seconds (DKII.EXE 0x522FA0). The stamps are
 * {@link LastHeard} components in a private entity data, so nothing is sent to
 * the clients.
 */
public final class PeerTimeoutSystem {

    private final EntityData ed = new DefaultEntityData();

    /**
     * Starts tracking a peer.
     *
     * @param nowMs current time
     * @return the id to use for this peer
     */
    public EntityId register(long nowMs) {
        EntityId id = ed.createEntity();
        ed.setComponent(id, new LastHeard(nowMs));
        return id;
    }

    /**
     * Marks the peer as heard from just now.
     *
     * @param id the peer
     * @param nowMs current time
     */
    public void heard(EntityId id, long nowMs) {
        ed.setComponent(id, new LastHeard(nowMs));
    }

    /**
     * Stops tracking a peer.
     *
     * @param id the peer
     */
    public void remove(EntityId id) {
        ed.removeEntity(id);
    }

    /**
     * Marks every peer as heard from just now.
     *
     * @param nowMs current time
     */
    public void resetAll(long nowMs) {
        for (EntityId id : ed.findEntities(null, LastHeard.class)) {
            heard(id, nowMs);
        }
    }

    /**
     * Finds the peers that have been silent for more than the timeout.
     *
     * @param nowMs current time
     * @param timeoutMs the silence allowed
     * @return the silent peers
     */
    public List<EntityId> expired(long nowMs, long timeoutMs) {
        List<EntityId> result = new ArrayList<>();
        for (EntityId id : ed.findEntities(null, LastHeard.class)) {
            LastHeard last = ed.getComponent(id, LastHeard.class);
            if (last != null && Math.max(0, nowMs - last.getTimeMs()) > timeoutMs) {
                result.add(id);
            }
        }
        return result;
    }
}
