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

import com.simsilica.es.base.DefaultEntityData;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameStartSynchronizerTest {

    private static final long TIMEOUT = 15001;

    @Test
    void startsOnlyAfterTimeoutWhenSomeoneIsStuck() {
        AtomicLong clock = new AtomicLong();
        GameStartSynchronizer sync = new GameStartSynchronizer(new DefaultEntityData(), clock::get, TIMEOUT);

        assertFalse(sync.tryStart(false));
        clock.set(14999);
        assertFalse(sync.tryStart(false));
        clock.set(15001);
        assertTrue(sync.tryStart(false));
        assertFalse(sync.tryStart(false));
        assertTrue(sync.isStarted());
    }

    @Test
    void startsAtOnceWhenAllLoaded() {
        GameStartSynchronizer sync = new GameStartSynchronizer(new DefaultEntityData(), () -> 0, TIMEOUT);

        assertTrue(sync.tryStart(true));
        assertFalse(sync.tryStart(true));
    }
}
