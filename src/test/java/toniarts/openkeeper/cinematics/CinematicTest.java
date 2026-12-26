/*
 * Copyright (C) 2026 OpenKeeper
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

import com.jme3.app.LegacyApplication;
import com.jme3.app.state.AppStateManager;
import com.jme3.asset.DesktopAssetManager;
import com.jme3.audio.Listener;
import com.jme3.cinematic.events.CinematicEvent;
import com.jme3.cinematic.events.CinematicEventListener;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Node;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CinematicTest {

    private final Camera camera = new Camera(640, 480);
    private final Node scene = new Node();
    private final AppStateManager states = new AppStateManager(new LegacyApplication() {
        @Override
        public Camera getCamera() {
            return camera;
        }
    });
    private Cinematic cinematic;
    private int completions;

    @BeforeEach
    void play() {
        var assets = new DesktopAssetManager() {
            @Override
            public Object loadAsset(String name) {
                return new CameraSweepData(List.of(
                        new CameraSweepDataEntry(new Vector3f(), new Quaternion(), 60, 1),
                        new CameraSweepDataEntry(new Vector3f(1, 0, 0), new Quaternion(), 60, 1),
                        new CameraSweepDataEntry(new Vector3f(2, 0, 0), new Quaternion(), 60, 1)));
            }
        };
        cinematic = new Cinematic(assets, camera, new Listener(), new Vector3f(), "TestPath", scene, states);
        cinematic.addListener(new CinematicEventListener() {
            @Override
            public void onPlay(CinematicEvent event) {
            }

            @Override
            public void onPause(CinematicEvent event) {
            }

            @Override
            public void onStop(CinematicEvent event) {
                completions++;
            }
        });
        states.attach(cinematic);
        cinematic.play();
    }

    @Test
    void skipBeforeInitializationWaitsForFirstUpdate() {
        cinematic.skip();
        assertEquals(0, completions);
        states.update(0.01f);
        assertFinishedOnce();
    }

    @Test
    void skipAfterInitializationFinishesImmediately() {
        states.update(0.01f);
        cinematic.skip();
        assertFinishedOnce();
    }

    @Test
    void naturalCompletionDoesNotNotifyListenersAgainOnDetach() {
        for (int i = 0; i < 15; i++) {
            states.update(0.01f);
        }
        assertFinishedOnce();
    }

    private void assertFinishedOnce() {
        assertEquals(1, completions);
        assertFalse(states.hasState(cinematic));
        assertEquals(0, scene.getQuantity());
        assertEquals(new Vector3f(2, 0, 0), camera.getLocation());
    }
}
