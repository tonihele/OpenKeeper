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
package toniarts.openkeeper.utils;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pauseable executor holds tasks back while paused
 */
class PauseableScheduledThreadPoolExecutorTest {

    @Test
    void tasksRunWhenNotPaused() throws Exception {
        PauseableScheduledThreadPoolExecutor executor = new PauseableScheduledThreadPoolExecutor(1, false);
        try {
            AtomicInteger counter = new AtomicInteger();
            executor.submit(counter::incrementAndGet).get(2, TimeUnit.SECONDS);
            assertEquals(1, counter.get());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void pausedExecutorHoldsTasksUntilResumed() throws Exception {
        PauseableScheduledThreadPoolExecutor executor = new PauseableScheduledThreadPoolExecutor(1, true);
        try {
            CountDownLatch ran = new CountDownLatch(1);
            ScheduledFuture<?> future = executor.schedule(ran::countDown, 0, TimeUnit.MILLISECONDS);
            assertFalse(ran.await(150, TimeUnit.MILLISECONDS), "Paused executor must not run the task");

            executor.resume();
            assertTrue(ran.await(2, TimeUnit.SECONDS), "Resumed executor must run the task");
            future.get(2, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void canBePausedAgainAfterResume() throws Exception {
        PauseableScheduledThreadPoolExecutor executor = new PauseableScheduledThreadPoolExecutor(1, false);
        try {
            executor.pause();
            CountDownLatch ran = new CountDownLatch(1);
            executor.execute(ran::countDown);
            assertFalse(ran.await(150, TimeUnit.MILLISECONDS));
            executor.resume();
            assertTrue(ran.await(2, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }
}
