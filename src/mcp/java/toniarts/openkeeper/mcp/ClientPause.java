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

import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Pauses the game the way the player does: the request runs on the render thread, where the pause menu runs, and
 * goes through the game's own client and server. This waits until the game loops follow.
 */
public final class ClientPause implements PauseControl {

    /** How long a request waits for the game, in milliseconds */
    static final long TIMEOUT_MS = 5000;

    private final Executor renderThread;
    private final Consumer<Boolean> menu;
    private final BooleanSupplier paused;
    private final long timeoutMs;

    /**
     * @param renderThread runs a task on the render thread
     * @param menu does what the pause menu does, with {@code true} to pause. Runs on the render thread
     * @param paused whether the game loops are paused
     */
    public ClientPause(Executor renderThread, Consumer<Boolean> menu, BooleanSupplier paused) {
        this(renderThread, menu, paused, TIMEOUT_MS);
    }

    ClientPause(Executor renderThread, Consumer<Boolean> menu, BooleanSupplier paused, long timeoutMs) {
        this.renderThread = renderThread;
        this.menu = menu;
        this.paused = paused;
        this.timeoutMs = timeoutMs;
    }

    @Override
    public void request(boolean wanted) {
        if (paused.getAsBoolean() == wanted) {
            return;
        }
        java.util.concurrent.atomic.AtomicReference<RuntimeException> failure = new java.util.concurrent.atomic.AtomicReference<>();
        renderThread.execute(() -> {
            try {
                menu.accept(wanted);
            } catch (RuntimeException e) {
                failure.set(e);
            }
        });
        long end = System.nanoTime() + timeoutMs * 1_000_000;
        while (paused.getAsBoolean() != wanted) {
            RuntimeException e = failure.get();
            if (e != null) {
                throw new ToolException("the game could not be " + (wanted ? "paused" : "resumed") + ": " + e.getMessage());
            }
            if (System.nanoTime() > end) {
                throw new ToolException("the game did not " + (wanted ? "pause" : "resume") + " within " + timeoutMs / 1000.0
                        + " seconds, check level_status (paused) and try again");
            }
            try {
                Thread.sleep(10);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new ToolException("interrupted while the game was " + (wanted ? "paused" : "resumed"));
            }
        }
    }
}
