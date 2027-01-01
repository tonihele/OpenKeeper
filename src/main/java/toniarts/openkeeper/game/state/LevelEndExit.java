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

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * The exit after a won level that was started straight with {@code -level},
 * when an MCP bridge reads the game. The game stays up until the bridge has
 * delivered the ended result once ({@link #resultRead}, then
 * {@link #GRACE_MILLIS} for the reply to leave), and for
 * {@link #MAX_WAIT_MILLIS} at most. The timer is a scheduler of its own, so it
 * does not depend on the game's update loop still running.
 * <p>
 * Without a bridge this class is not used, the game exits at once.
 */
final class LevelEndExit {

    /** The longest wait for the bridge to deliver the result */
    static final long MAX_WAIT_MILLIS = 30_000;
    /** The wait after the result was read, so the reply reaches the client */
    static final long GRACE_MILLIS = 1_000;

    private final ScheduledExecutorService scheduler;
    private final Runnable exit;
    private boolean resultRead;
    private boolean won;
    private boolean exited;
    /** An exit that is scheduled later is replaced by a sooner one, never the other way */
    private long scheduledFor = Long.MAX_VALUE;
    private ScheduledFuture<?> future;

    /**
     * @param scheduler runs the delayed exit, on a thread that is not the game's
     * @param exit stops the game
     */
    LevelEndExit(ScheduledExecutorService scheduler, Runnable exit) {
        this.scheduler = scheduler;
        this.exit = exit;
    }

    /** The bridge has delivered the ended result to a client */
    synchronized void resultRead() {
        if (resultRead) {
            return;
        }
        resultRead = true;
        if (won) {
            schedule(GRACE_MILLIS);
        }
    }

    /** The level has been won */
    synchronized void levelWon() {
        won = true;
        schedule(resultRead ? GRACE_MILLIS : MAX_WAIT_MILLIS);
    }

    private void schedule(long delayMillis) {
        if (exited || delayMillis >= scheduledFor) {
            return;
        }
        if (future != null) {
            future.cancel(false);
        }
        scheduledFor = delayMillis;
        future = scheduler.schedule(this::run, delayMillis, TimeUnit.MILLISECONDS);
    }

    private void run() {
        synchronized (this) {
            if (exited) {
                return;
            }
            exited = true;
        }
        exit.run();
    }

}
