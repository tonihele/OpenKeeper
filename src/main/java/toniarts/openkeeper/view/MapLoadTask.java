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

import com.jme3.scene.Spatial;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The body of the map loader thread. Builds the map and hands the outcome, be
 * it a success or a failure, over to the render thread. Whatever goes wrong
 * while building (or while completing on the render thread) ends up in the
 * failure callback, so that the loading never gets stranded silently.
 */
final class MapLoadTask implements Runnable {

    private static final Logger logger = System.getLogger(MapLoadTask.class.getName());

    private final String mapName;
    private final Supplier<Spatial> loader;
    private final Consumer<Runnable> renderThread;
    private final Consumer<Spatial> onSuccess;
    private final Consumer<Throwable> onFailure;

    /**
     * @param mapName name of the map, for logging
     * @param loader builds the map, called on the thread that runs this task
     * @param renderThread queues the given work to the render thread
     * @param onSuccess called on the render thread with the built map
     * @param onFailure called on the render thread when loading, or the
     * completion of it, failed
     */
    MapLoadTask(String mapName, Supplier<Spatial> loader, Consumer<Runnable> renderThread,
            Consumer<Spatial> onSuccess, Consumer<Throwable> onFailure) {
        this.mapName = mapName;
        this.loader = loader;
        this.renderThread = renderThread;
        this.onSuccess = onSuccess;
        this.onFailure = onFailure;
    }

    @Override
    public void run() {
        Spatial map;
        try {
            map = loader.get();
            if (map == null) {
                throw new IllegalStateException("The map loader returned no map");
            }
        } catch (Throwable t) {
            renderThread.accept(() -> fail(t));
            return;
        }
        renderThread.accept(() -> {
            try {
                onSuccess.accept(map);
            } catch (Throwable t) {
                fail(t);
            }
        });
    }

    private void fail(Throwable cause) {
        logger.log(Level.ERROR, "Failed to load the map " + mapName + "!", cause);
        onFailure.accept(cause);
    }

}
