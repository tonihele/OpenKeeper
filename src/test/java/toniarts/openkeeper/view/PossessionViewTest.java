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

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Thing;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The first person view takes its angle and its view distance from the level's
 * first person camera (DKII.EXE 0x598880)
 */
class PossessionViewTest {

    private static Thing.Camera camera(Thing.Camera.CameraMode id, float lens, float viewDistance) throws ReflectiveOperationException {
        Thing.Camera camera = new Thing.Camera();
        set(camera, "id", id);
        set(camera, "lensValue", lens);
        set(camera, "viewDistanceValue", viewDistance);
        return camera;
    }

    private static void set(Thing.Camera camera, String field, Object value) throws ReflectiveOperationException {
        Field f = Thing.Camera.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(camera, value);
    }

    private static IKwdFile level(Thing.Camera... cameras) {
        return (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> List.of(cameras));
    }

    @Test
    void dk2LevelsLookSeventyFourDegreesHighAndTwelveTilesFar() throws ReflectiveOperationException {
        IKwdFile level = level(camera(Thing.Camera.CameraMode.GAME, 2f, 5f), camera(Thing.Camera.CameraMode.POSSESSION, 1f, 12f));

        // Half of 480 pixels over a focal length of 320: 90 degrees across a 4:3 screen
        assertEquals(73.74f, PossessionCameraState.getFieldOfView(level), 0.01f);
        assertEquals(12f, PossessionCameraState.getViewDistance(level));
        assertEquals(19.21f, PossessionCameraState.getViewReach(level, 4f / 3), 0.01f);
        assertEquals(21.93f, PossessionCameraState.getViewReach(level, 16f / 9), 0.01f);
    }

    @Test
    void aLongerLensAndViewDistanceOfTheLevelAreFollowed() throws ReflectiveOperationException {
        IKwdFile level = level(camera(Thing.Camera.CameraMode.POSSESSION, 2f, 20f));

        assertEquals(41.11f, PossessionCameraState.getFieldOfView(level), 0.01f);
        assertEquals(20f, PossessionCameraState.getViewDistance(level));
    }

    @Test
    void aLevelWithoutTheCameraGetsTheViewOfDk2sLevels() {
        assertEquals(73.74f, PossessionCameraState.getFieldOfView(level()), 0.01f);
        assertEquals(12f, PossessionCameraState.getViewDistance(level()));
    }
}
