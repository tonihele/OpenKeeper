/*
 * Copyright (C) 2014-2015 OpenKeeper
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
package toniarts.openkeeper.cinematics;

import com.jme3.app.state.AppStateManager;
import com.jme3.asset.AssetManager;
import com.jme3.audio.Listener;
import com.jme3.cinematic.events.CinematicEvent;
import com.jme3.cinematic.events.CinematicEventListener;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Node;
import java.lang.reflect.Proxy;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import org.junit.jupiter.api.Test;

/**
 * Camera paths tell their listeners once that they have ended
 */
class CinematicTest {

    private int stops = 0;

    @Test
    void endedPathTellsItsListenersOnce() {
        AppStateManager stateManager = new AppStateManager(null);
        Cinematic cinematic = startPath(stateManager);

        cinematic.stop();

        assertEquals(1, stops);
        assertFalse(stateManager.hasState(cinematic));
    }

    @Test
    void detachingARunningPathEndsIt() {
        AppStateManager stateManager = new AppStateManager(null);
        Cinematic cinematic = startPath(stateManager);

        stateManager.detach(cinematic);

        assertEquals(1, stops);
    }

    private Cinematic startPath(AppStateManager stateManager) {
        CameraSweepData path = new CameraSweepData(List.of(
                new CameraSweepDataEntry(new Vector3f(), new Quaternion(), 45f, 1f),
                new CameraSweepDataEntry(new Vector3f(1f, 0f, 0f), new Quaternion(), 45f, 1f)));
        AssetManager assetManager = (AssetManager) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{AssetManager.class}, (proxy, method, args) -> {
                    if ("loadAsset".equals(method.getName())) {
                        return path;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        Cinematic cinematic = new Cinematic(assetManager, new Camera(640, 480), new Listener(), new Vector3f(),
                "EnginePath1", new Node(), stateManager);
        cinematic.addListener(new CinematicEventListener() {
            @Override
            public void onPlay(CinematicEvent event) {
            }

            @Override
            public void onPause(CinematicEvent event) {
            }

            @Override
            public void onStop(CinematicEvent event) {
                stops++;
            }
        });
        stateManager.attach(cinematic);
        cinematic.play();
        return cinematic;
    }
}
