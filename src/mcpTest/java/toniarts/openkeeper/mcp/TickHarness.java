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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.function.BooleanSupplier;
import toniarts.openkeeper.game.controller.LoopDriver;
import toniarts.openkeeper.game.state.loop.GameLoopManager;

/**
 * Advances the loops of a game tick by tick, on the calling thread and without a sleep, so that a test of the
 * running game does not depend on the clock. The loops of the manager must not be started.
 * <p>
 * A tick is what a loop thread does for a frame, with the loops held between frames like a reader of the game
 * holds them, so a read from another thread never sees half a tick. As in the real game, a paused game does not
 * tick. Where a test has to wait for something that only a tick brings, it ticks until the condition is met
 * ({@link #tickUntil}, {@link #pump}), instead of waiting for time to pass.
 */
final class TickHarness implements AutoCloseable {

    private final GameLoopManager manager;
    private final LoopDriver driver;
    private final float tpf;
    private final int substeps;
    private final Map<String, String> errors = new LinkedHashMap<>();
    private long ticks;

    /**
     * @param manager the game
     * @param ticksPerSecond the logic ticks per second of the game, a tick takes this long in game time
     * @param substeps the game logic runs this many times for a tick, with a smaller time step each, 1 is the
     * plain tick. The imps dig reliably from 4 on, see {@code level_load} of the headless world
     */
    TickHarness(GameLoopManager manager, float ticksPerSecond, int substeps) {
        this.manager = manager;
        this.substeps = substeps;
        this.tpf = 1f / ticksPerSecond / substeps;
        try {
            driver = new LoopDriver(manager, this::error);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("the loops of the game can't be reached", e);
        }
        driver.start();
    }

    private synchronized void error(String source, Exception e) {
        errors.merge(source, String.valueOf(e), (a, b) -> a);
    }

    /** What the systems of the game threw, by source */
    synchronized Map<String, String> errors() {
        return new LinkedHashMap<>(errors);
    }

    /** The ticks that were run */
    long ticks() {
        return ticks;
    }

    /**
     * Runs one tick, which first runs the player actions that are queued
     *
     * @throws IllegalStateException if the game is paused, nothing runs then
     */
    void tick() {
        manager.readConsistent(() -> {
            if (manager.isPaused()) {
                throw new IllegalStateException("the game is paused, it does not tick");
            }
            for (int i = 0; i < substeps; i++) {
                driver.step(tpf, this::error);
            }
            ticks++;
            return null;
        });
    }

    /** Runs a number of ticks */
    void tick(int count) {
        for (int i = 0; i < count; i++) {
            tick();
        }
    }

    /**
     * Ticks until a condition is met
     *
     * @param condition the condition, checked before each tick and after the last
     * @param maxTicks gives up with an {@link AssertionError} after this many ticks
     * @return the ticks that were run
     */
    int tickUntil(BooleanSupplier condition, int maxTicks) {
        for (int i = 0; i < maxTicks; i++) {
            if (condition.getAsBoolean()) {
                return i;
            }
            tick();
        }
        if (!condition.getAsBoolean()) {
            throw new AssertionError("the condition was not met in " + maxTicks + " ticks");
        }
        return maxTicks;
    }

    /**
     * Takes the place of the clock: ticks until the latch is down, the way a loop thread would run what the latch
     * waits for. It is for a thread that waits for the game, run on that thread
     *
     * @param latch the latch the game counts down
     * @param maxTicks the most ticks to run
     * @return whether the latch is down, {@code false} if the game is paused or took too many ticks
     */
    boolean pump(CountDownLatch latch, int maxTicks) {
        for (int i = 0; i < maxTicks && latch.getCount() > 0; i++) {
            if (manager.isPaused()) {
                return false;
            }
            tick();
        }
        return latch.getCount() == 0;
    }

    @Override
    public void close() {
        driver.stop();
    }
}
