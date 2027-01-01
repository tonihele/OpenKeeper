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

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The exit at the level end, with a scheduler that runs nothing until the test says so. The scheduler stands for the
 * timer thread, so running its tasks without any game update shows that the exit does not need the game to be updated
 * (a disabled or detached player state).
 */
class LevelEndExitTest {

    /** What was scheduled: the delay in milliseconds, the task, and whether it was cancelled */
    private static final class Scheduled {

        final long delay;
        final Runnable task;
        boolean cancelled;

        Scheduled(long delay, Runnable task) {
            this.delay = delay;
            this.task = task;
        }
    }

    private final List<Scheduled> scheduled = new ArrayList<>();
    private int exits;
    private final LevelEndExit exit = new LevelEndExit(scheduler(), () -> exits++);

    private ScheduledExecutorService scheduler() {
        return (ScheduledExecutorService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{ScheduledExecutorService.class}, (proxy, method, args) -> {
                    if (method.getName().equals("schedule")) {
                        Scheduled entry = new Scheduled(((TimeUnit) args[2]).toMillis((Long) args[1]), (Runnable) args[0]);
                        scheduled.add(entry);
                        return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{ScheduledFuture.class},
                                (future, m, a) -> {
                                    if (m.getName().equals("cancel")) {
                                        entry.cancelled = true;
                                        return true;
                                    }
                                    return m.getReturnType() == boolean.class ? Boolean.FALSE : null;
                                });
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    /** Runs the tasks that were scheduled and not cancelled, like the timer thread would */
    private void runDue() {
        for (Scheduled entry : List.copyOf(scheduled)) {
            if (!entry.cancelled) {
                entry.task.run();
            }
        }
    }

    private long lastDelay() {
        return scheduled.get(scheduled.size() - 1).delay;
    }

    @Test
    void theGameWaitsForTheReadAndThenExitsAfterTheGrace() {
        exit.levelWon();
        assertEquals(LevelEndExit.MAX_WAIT_MILLIS, lastDelay(), "the cap is set while nobody has read the result");
        assertEquals(0, exits);

        exit.resultRead();
        assertEquals(LevelEndExit.GRACE_MILLIS, lastDelay());
        assertTrue(scheduled.get(0).cancelled, "the cap is replaced by the sooner exit");
        runDue();
        assertEquals(1, exits, "one exit, not one for the cap and one for the read");
    }

    @Test
    void withNoReadTheGameExitsAtTheCap() {
        exit.levelWon();
        assertEquals(30_000, lastDelay());
        runDue();
        assertEquals(1, exits);
    }

    @Test
    void aReadBeforeTheLevelEndedIsNotLost() {
        exit.resultRead();
        assertTrue(scheduled.isEmpty(), "no exit before the level has been won");
        exit.levelWon();
        assertEquals(LevelEndExit.GRACE_MILLIS, lastDelay());
        runDue();
        assertEquals(1, exits);
    }

    @Test
    void laterReadsDoNotScheduleAgain() {
        exit.levelWon();
        exit.resultRead();
        exit.resultRead();
        assertEquals(2, scheduled.size(), "the cap, then the grace");
        runDue();
        runDue();
        assertEquals(1, exits, "the exit happens once even when the timer fires twice");
    }

}
