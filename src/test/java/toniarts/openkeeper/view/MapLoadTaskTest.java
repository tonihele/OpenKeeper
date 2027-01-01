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
package toniarts.openkeeper.view;

import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests that the map loader reports both the success and the failure to the
 * render thread
 */
public class MapLoadTaskTest {

    private final Queue<Runnable> renderQueue = new ArrayDeque<>();
    private final List<Spatial> successes = new ArrayList<>();
    private final List<Throwable> failures = new ArrayList<>();

    private MapLoadTask task(java.util.function.Supplier<Spatial> loader) {
        return task(loader, successes::add);
    }

    private MapLoadTask task(java.util.function.Supplier<Spatial> loader, java.util.function.Consumer<Spatial> onSuccess) {
        return new MapLoadTask("Level1", loader, renderQueue::add, onSuccess, failures::add);
    }

    private void drainRenderQueue() {
        while (!renderQueue.isEmpty()) {
            renderQueue.poll().run();
        }
    }

    @Test
    public void testLoaderThrowsReportsFailureOnly() {
        RuntimeException error = new IllegalStateException("boom");
        task(() -> {
            throw error;
        }).run();

        // Nothing is reported from the loader thread itself
        assertTrue(failures.isEmpty());

        drainRenderQueue();
        assertEquals(1, failures.size());
        assertSame(error, failures.get(0));
        assertTrue(successes.isEmpty());
    }

    @Test
    public void testLoaderErrorReportsFailure() {
        Error error = new OutOfMemoryError("test");
        task(() -> {
            throw error;
        }).run();
        drainRenderQueue();

        assertSame(error, failures.get(0));
        assertTrue(successes.isEmpty());
    }

    @Test
    public void testLoaderSucceedsReportsSuccessOnly() {
        Node map = new Node("map");
        task(() -> map).run();
        assertTrue(successes.isEmpty());

        drainRenderQueue();
        assertEquals(1, successes.size());
        assertSame(map, successes.get(0));
        assertTrue(failures.isEmpty());
    }

    @Test
    public void testNoMapIsAFailure() {
        task(() -> null).run();
        drainRenderQueue();

        assertEquals(1, failures.size());
        assertTrue(successes.isEmpty());
    }

    @Test
    public void testCompletionThrowsReportsFailure() {
        RuntimeException error = new IllegalStateException("attach failed");
        task(() -> new Node("map"), map -> {
            throw error;
        }).run();
        drainRenderQueue();

        assertEquals(1, failures.size());
        assertSame(error, failures.get(0));
    }

}
