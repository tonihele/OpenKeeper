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
package toniarts.openkeeper.game.network.game;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.function.LongSupplier;
import toniarts.openkeeper.game.component.GameStartSync;

/**
 * Decides when a multiplayer game starts: when everyone has loaded, or when
 * the wait for the slowest player has run out (DKII.EXE 0x522FA0).
 */
final class GameStartSynchronizer {

    private final EntityData entityData;
    private final LongSupplier clock;
    private final long timeoutMs;

    GameStartSynchronizer(EntityData entityData, LongSupplier clock, long timeoutMs) {
        this.entityData = entityData;
        this.clock = clock;
        this.timeoutMs = timeoutMs;
    }

    /**
     * The first call starts the wait.
     *
     * @param allLoaded have all players finished loading
     * @return true exactly once, when the game should start
     */
    synchronized boolean tryStart(boolean allLoaded) {
        long now = clock.getAsLong();
        EntityId id = entityData.findEntity(null, GameStartSync.class);
        if (id == null) {
            id = entityData.createEntity();
            entityData.setComponent(id, new GameStartSync(now + timeoutMs, false));
        }
        GameStartSync sync = entityData.getComponent(id, GameStartSync.class);
        if (sync.started || !allLoaded && now < sync.deadlineMs) {
            return false;
        }
        entityData.setComponent(id, new GameStartSync(sync.deadlineMs, true));
        return true;
    }

    /**
     * @return true if the game has already started
     */
    synchronized boolean isStarted() {
        EntityId id = entityData.findEntity(null, GameStartSync.class);
        return id != null && entityData.getComponent(id, GameStartSync.class).started;
    }
}
