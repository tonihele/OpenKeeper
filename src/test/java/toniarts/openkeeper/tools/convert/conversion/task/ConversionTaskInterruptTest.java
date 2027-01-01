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
package toniarts.openkeeper.tools.convert.conversion.task;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * When a conversion step fails, the others are interrupted. The threads a step
 * started itself have to stop too
 */
class ConversionTaskInterruptTest {

    @TempDir
    Path folder;

    @Test
    void theTexturesStepStopsItsThreads() throws Exception {
        assertThreadsStop(new ConvertTextures(folder("dk2"), folder("textures"), true));
    }

    @Test
    void theFontsStepStopsItsThreads() throws Exception {
        assertThreadsStop(new ConvertFonts(folder("dk2"), folder("fonts"), true));
    }

    private String folder(String name) {
        return folder.resolve(name) + File.separator;
    }

    private static void assertThreadsStop(ConversionTask task) throws Exception {
        Field field = task.getClass().getDeclaredField("executorService");
        field.setAccessible(true);
        ExecutorService threads = (ExecutorService) field.get(task);
        CountDownLatch working = new CountDownLatch(1);
        CountDownLatch endless = new CountDownLatch(1);
        threads.submit(() -> {
            working.countDown();
            endless.await();
            return null;
        });
        assertTrue(working.await(5, TimeUnit.SECONDS));

        // There is no DK II in the folder, the step still waits for its threads
        Thread step = new Thread(() -> {
            try {
                task.executeTask();
            } catch (Exception ex) {
                // The missing files
            }
        });
        try {
            step.start();
            step.interrupt();
            step.join(TimeUnit.SECONDS.toMillis(5));

            assertFalse(step.isAlive());
            assertTrue(threads.awaitTermination(5, TimeUnit.SECONDS));
        } finally {
            endless.countDown();
        }
    }
}
