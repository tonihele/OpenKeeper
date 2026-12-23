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
package toniarts.openkeeper.game.state;

import java.lang.ref.WeakReference;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.Main;

import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A closed game of the tests must not stay in memory, else every test that
 * opens one makes the heap of the whole test run smaller
 */
class PlayerFixtureLeakTest {

    @Test
    void aClosedGameIsFreed() throws Exception {
        WeakReference<Main> app = openAndClose();

        for (int i = 0; i < 20 && app.get() != null; i++) {
            System.gc();
            Thread.sleep(50);
        }

        assertNull(app.get(), "the closed game is still reachable");
    }

    private static WeakReference<Main> openAndClose() throws Exception {
        try (PlayerFixture fixture = new PlayerFixture()) {
            fixture.showHud();
            fixture.update();
            return new WeakReference<>(fixture.headless.app());
        }
    }
}
