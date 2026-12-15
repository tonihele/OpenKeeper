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

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.AssetsConverter;

import static org.junit.jupiter.api.Assertions.*;

class ConversionTaskTest {

    private static final class Recorder implements IConversionTaskUpdate {

        final List<String> events = new ArrayList<>();

        @Override
        public void onUpdateStatus(Integer currentProgress, Integer totalProgress, AssetsConverter.ConvertProcess process) {
            events.add("status " + currentProgress + "/" + totalProgress + " " + process);
        }

        @Override
        public void onComplete(AssetsConverter.ConvertProcess process) {
            events.add("complete " + process);
        }

        @Override
        public void onError(Exception ex, AssetsConverter.ConvertProcess process) {
            events.add("error " + ex.getMessage() + " " + process);
        }
    }

    private static final class TestTask extends ConversionTask {

        private final Runnable action;

        TestTask(Runnable action) {
            super("dk/", "dest/", true);
            this.action = action;
        }

        @Override
        public AssetsConverter.ConvertProcess getConvertProcess() {
            return AssetsConverter.ConvertProcess.TEXTURES;
        }

        @Override
        protected void internalExecuteTask() {
            action.run();
        }

        void progress(int a, int b) {
            updateStatus(a, b);
        }

        void fail(Exception e) {
            onError(e);
        }
    }

    @Test
    void notifiesListenersOfProgressAndCompletion() throws Exception {
        Recorder recorder = new Recorder();
        TestTask[] holder = new TestTask[1];
        holder[0] = new TestTask(() -> holder[0].progress(1, 2));
        holder[0].addListener(recorder);
        holder[0].executeTask();
        assertEquals(List.of("status 1/2 TEXTURES", "complete TEXTURES"), recorder.events);
        assertEquals("dk/", holder[0].dungeonKeeperFolder);
        assertEquals("dest/", holder[0].destination);
        assertTrue(holder[0].overwriteData);
    }

    @Test
    void exceptionsAreReportedAndRethrown() {
        Recorder recorder = new Recorder();
        TestTask task = new TestTask(() -> {
            throw new IllegalStateException("boom");
        });
        task.addListener(recorder);
        assertThrows(IllegalStateException.class, task::executeTask);
        assertEquals(List.of("error boom TEXTURES"), recorder.events);
    }

    @Test
    void errorFlaggedByTheTaskFailsAfterItFinishes() {
        Recorder recorder = new Recorder();
        TestTask[] holder = new TestTask[1];
        holder[0] = new TestTask(() -> holder[0].fail(new RuntimeException("late")));
        holder[0].addListener(recorder);
        assertThrows(RuntimeException.class, holder[0]::executeTask);
        assertEquals(List.of("error late TEXTURES"), recorder.events);
        assertTrue(holder[0].isInError());
    }
}
