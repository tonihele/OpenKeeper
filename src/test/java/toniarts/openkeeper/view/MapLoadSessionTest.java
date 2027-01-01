package toniarts.openkeeper.view;

import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A map load finishing after the owning state has been cleaned up must be
 * ignored. The render thread is simulated with a plain queue.
 */
class MapLoadSessionTest {

    private final Queue<Runnable> renderQueue = new ArrayDeque<>();
    private final AtomicInteger completions = new AtomicInteger();
    private final AtomicReference<Spatial> completed = new AtomicReference<>();

    private MapLoadSession session(Spatial map, Runnable duringLoad) {
        return new MapLoadSession(() -> {
            duringLoad.run();
            return map;
        }, renderQueue::add, built -> {
            completions.incrementAndGet();
            completed.set(built);
        });
    }

    private void drainRenderQueue() {
        Runnable r;
        while ((r = renderQueue.poll()) != null) {
            r.run();
        }
    }

    @Test
    void completesOnceWhenNotCancelled() {
        Node map = new Node("map");
        MapLoadSession session = session(map, () -> {
        });

        session.run();
        drainRenderQueue();

        assertEquals(1, completions.get());
        assertSame(map, completed.get());
    }

    @Test
    void cancelledWhileLoadingIsIgnored() {
        MapLoadSession[] holder = new MapLoadSession[1];
        holder[0] = session(new Node("map"), () -> holder[0].cancel());

        holder[0].run();
        drainRenderQueue();

        assertEquals(0, completions.get());
        assertTrue(renderQueue.isEmpty());
    }

    @Test
    void cancelledAfterQueuedIsIgnored() {
        MapLoadSession session = session(new Node("map"), () -> {
        });

        session.run();
        assertEquals(1, renderQueue.size());
        session.cancel();
        drainRenderQueue();

        assertEquals(0, completions.get());
    }

    @Test
    void cancelTwiceIsHarmless() {
        MapLoadSession session = session(new Node("map"), () -> {
        });
        session.cancel();
        session.cancel();

        session.run();
        drainRenderQueue();

        assertTrue(session.isCancelled());
        assertEquals(0, completions.get());
    }

}
