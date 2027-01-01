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
package toniarts.openkeeper.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * The harness that runs a game tick by tick, on level 1 of the user's Dungeon Keeper II files (skipped without
 * them, the synthetic level can't be started as a whole game).
 */
@ExtendWith(Dk2SettingGuard.class)
class TickHarnessTest {

    private GameFixture game;
    private TickHarness ticks;

    @BeforeEach
    void setUp() {
        game = GameFixture.level1();
        ticks = game.ticks;
    }

    @AfterEach
    void tearDown() {
        if (game != null) {
            game.close();
        }
    }

    private double time() {
        return game.loop.getGameController().getGameTimer().getGameTime();
    }

    @Test
    void everyTickMovesTheGameTimeByOneTick() {
        double before = time();
        ticks.tick();
        double oneTick = time() - before;
        assertEquals(1.0 / game.level.getGameLevel().getTicksPerSec(), oneTick, 1e-4);
        ticks.tick(7);
        assertEquals(8, ticks.ticks());
        assertEquals(before + 8 * oneTick, time(), 1e-3);
        assertTrue(ticks.errors().isEmpty(), () -> String.valueOf(ticks.errors()));
    }

    @Test
    void aPlayerActionRunsAtTheStartOfTheNextTickAndNotBefore() {
        AtomicInteger ran = new AtomicInteger();
        game.loop.runPlayerAction(ran::incrementAndGet);
        assertEquals(0, ran.get(), "queued, not run");
        ticks.tick();
        assertEquals(1, ran.get());
        ticks.tick(3);
        assertEquals(1, ran.get(), "it ran once");
    }

    @Test
    void aPausedGameDoesNotTickAndResumes() {
        game.loop.pause();
        assertTrue(game.loop.isPaused());
        assertThrows(IllegalStateException.class, ticks::tick);
        assertEquals(0, ticks.ticks());
        // A paused game runs no player action either
        AtomicInteger ran = new AtomicInteger();
        game.loop.runPlayerAction(ran::incrementAndGet);
        assertFalse(ticks.pump(new CountDownLatch(1), 5));
        assertEquals(0, ran.get());
        game.loop.resume();
        assertFalse(game.loop.isPaused());
        ticks.tick();
        assertEquals(1, ran.get());
    }

    @Test
    void ticksRunUntilAConditionIsMet() {
        assertEquals(0, ticks.tickUntil(() -> true, 5));
        assertEquals(3, ticks.tickUntil(() -> ticks.ticks() == 3, 10));
        // The condition is also checked after the last tick
        assertEquals(2, ticks.tickUntil(() -> ticks.ticks() == 5, 2));
        AssertionError missed = assertThrows(AssertionError.class, () -> ticks.tickUntil(() -> false, 2));
        assertTrue(missed.getMessage().contains("2 ticks"));
    }

    @Test
    void pumpingTicksUntilTheGameHasCountedALatchDown() {
        CountDownLatch latch = new CountDownLatch(1);
        game.loop.runPlayerAction(latch::countDown);
        assertTrue(ticks.pump(latch, 5));
        assertEquals(1, ticks.ticks(), "one tick ran what was queued");
        // Nothing counts this one down
        assertFalse(ticks.pump(new CountDownLatch(1), 3));
        assertEquals(4, ticks.ticks());
    }
}
