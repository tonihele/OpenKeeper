package toniarts.openkeeper.view;

import com.jme3.scene.Spatial;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The body of the map loader thread. Builds the map and hands the result over
 * to the render thread, unless the load has been cancelled meanwhile (the
 * owning state was cleaned up). A cancelled load never reaches the completion
 * callback, not even when the result was already queued for the render thread.
 */
final class MapLoadSession implements Runnable {

    private final Supplier<Spatial> loader;
    private final Consumer<Runnable> renderThread;
    private final Consumer<Spatial> onComplete;
    private volatile boolean cancelled = false;

    /**
     * @param loader builds the map, runs on the loader thread
     * @param renderThread queues work to the render thread
     * @param onComplete takes in the map, called on the render thread
     */
    MapLoadSession(Supplier<Spatial> loader, Consumer<Runnable> renderThread, Consumer<Spatial> onComplete) {
        this.loader = loader;
        this.renderThread = renderThread;
        this.onComplete = onComplete;
    }

    /**
     * Ignore the result of this load. Safe to call from any thread, and more
     * than once.
     */
    void cancel() {
        cancelled = true;
    }

    boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void run() {
        Spatial map = loader.get();

        // Nobody wants it anymore
        if (cancelled) {
            return;
        }
        renderThread.accept(() -> {

            // Cleaned up while this was waiting in the queue
            if (!cancelled) {
                onComplete.accept(map);
            }
        });
    }

}
