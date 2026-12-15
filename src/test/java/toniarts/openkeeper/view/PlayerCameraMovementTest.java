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

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import java.lang.reflect.Field;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.Thing;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Zooming, strafing, pitching and rolling of the player camera, and the
 * camera flags of the level that block them
 */
class PlayerCameraMovementTest {

    private static void set(Thing.Camera presets, String field, Object value) throws ReflectiveOperationException {
        Field f = Thing.Camera.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(presets, value);
    }


    private static PlayerCamera camera(EnumSet<Thing.Camera.CameraFlag> flags) throws ReflectiveOperationException {
        Thing.Camera presets = new Thing.Camera();
        set(presets, "zoomValue", 10f);
        set(presets, "zoomValueMin", 4f);
        set(presets, "zoomValueMax", 13f);
        set(presets, "lensValue", 2f);
        set(presets, "anglePitch", 220);
        set(presets, "flags", flags);
        set(presets, "position", new javax.vecmath.Vector3f(0, 0, 1));
        PlayerCamera camera = new PlayerCamera(new Camera(800, 600), presets);
        camera.setLimit(new Vector2f(30, 40));
        camera.setLookAt(10f, 12f);
        return camera;
    }

    private static float distance(PlayerCamera camera) {
        return camera.getLookAt().subtract(camera.getCamera().getLocation()).length();
    }

    @Test
    void zoomingMovesTowardsTheLookAtPointWithinTheLimitsOfTheMode() throws ReflectiveOperationException {
        PlayerCamera camera = camera(EnumSet.noneOf(Thing.Camera.CameraFlag.class));
        float start = distance(camera);

        // DK II scales the distance by a fixed ratio per step, whatever the input (#1632)
        camera.zoom(1f);
        assertEquals(start * 242f / 256f, distance(camera), 1e-3f);
        camera.zoom(-2f);
        assertEquals(start * 242f / 256f * 270f / 256f, distance(camera), 1e-3f);

        // Nothing goes beyond the near and far limits
        // (a step is a ratio now, so it takes many of them to get there)
        for (int i = 0; i < 500; i++) {
            camera.zoom(1f);
        }
        float nearest = distance(camera);
        camera.zoom(1f);
        assertEquals(nearest, distance(camera), 1e-3f);
        for (int i = 0; i < 500; i++) {
            camera.zoom(-1f);
        }
        float farthest = distance(camera);
        camera.zoom(-1f);
        assertEquals(farthest, distance(camera), 1e-3f);
        assertTrue(nearest < start && start < farthest);
    }

    @Test
    void zoomingCanBeDisabledByTheLevel() throws ReflectiveOperationException {
        PlayerCamera camera = camera(EnumSet.of(Thing.Camera.CameraFlag.DISABLE_ZOOM));
        float start = distance(camera);

        camera.zoom(2f);

        assertEquals(start, distance(camera), 1e-6f);
    }

    @Test
    void movingStrafesOverTheMapAtTheSameHeight() throws ReflectiveOperationException {
        PlayerCamera camera = camera(EnumSet.noneOf(Thing.Camera.CameraFlag.class));
        Vector3f start = camera.getLookAt();

        camera.move(1f, 0f);
        Vector3f moved = camera.getLookAt();
        assertEquals(1f, moved.subtract(start).length(), 1e-3f);
        assertEquals(start.y, moved.y, 1e-4f);

        camera.move(0f, 1f);
        assertNotEquals(moved.z, camera.getLookAt().z);
        camera.move(0f, 0f);
        assertEquals(start.y, camera.getLookAt().y, 1e-4f);
    }

    @Test
    void movingNeverGoesPastTheEdgesOfTheMap() throws ReflectiveOperationException {
        for (float direction : new float[]{1000f, -1000f}) {
            for (boolean sideways : new boolean[]{true, false}) {
                PlayerCamera camera = camera(EnumSet.noneOf(Thing.Camera.CameraFlag.class));
                for (int i = 0; i < 3; i++) {
                    camera.move(sideways ? direction : 0f, sideways ? 0f : direction);
                    assertTrue(camera.getLookAt().x >= -1e-3f && camera.getLookAt().x <= 30f + 1e-3f, "x " + camera.getLookAt());
                    assertTrue(camera.getLookAt().z >= -1e-3f && camera.getLookAt().z <= 40f + 1e-3f, "z " + camera.getLookAt());
                }
            }
        }
    }

    @Test
    void pitchingAndRollingAreBlockedByTheirFlags() throws ReflectiveOperationException {
        PlayerCamera free = camera(EnumSet.noneOf(Thing.Camera.CameraFlag.class));
        PlayerCamera blocked = camera(EnumSet.of(Thing.Camera.CameraFlag.DISABLE_PITCH, Thing.Camera.CameraFlag.DISABLE_ROLL));
        Vector3f freeBefore = free.getCamera().getDirection().clone();
        Vector3f blockedBefore = blocked.getCamera().getDirection().clone();

        free.pitch(0.1f);
        blocked.pitch(0.1f);
        assertNotEquals(freeBefore.y, free.getCamera().getDirection().y);
        assertEquals(blockedBefore.y, blocked.getCamera().getDirection().y, 1e-6f);

        Vector3f upBefore = free.getCamera().getUp().clone();
        free.roll(0.2f);
        assertNotEquals(upBefore.x + upBefore.z, free.getCamera().getUp().x + free.getCamera().getUp().z);
        Vector3f blockedUp = blocked.getCamera().getUp().clone();
        blocked.roll(0.2f);
        assertEquals(blockedUp, blocked.getCamera().getUp());

        // Free rolling does not ask the flags
        blocked.rollFree(0.2f);
        assertNotEquals(blockedUp, blocked.getCamera().getUp());
    }

    @Test
    void pitchingAroundKeepsTheViewBetweenHorizontalAndStraightDown() throws ReflectiveOperationException {
        PlayerCamera camera = camera(EnumSet.of(Thing.Camera.CameraFlag.DISABLE_PITCH));
        Vector3f lookAt = camera.getLookAt();
        float height = camera.getCamera().getLocation().y;

        camera.pitchAround(0.1f);
        float tilted = camera.getCamera().getDirection().y;
        assertNotEquals(-1f, tilted);
        assertEquals(lookAt.x, camera.getLookAt().x, 1e-2f);
        assertNotEquals(height, camera.getCamera().getLocation().y);

        // The view can not flip over, a push too far is ignored
        for (int i = 0; i < 100; i++) {
            camera.pitchAround(0.1f);
        }
        float lowest = camera.getCamera().getDirection().y;
        camera.pitchAround(0.1f);
        assertEquals(lowest, camera.getCamera().getDirection().y, 1e-6f);
        for (int i = 0; i < 200; i++) {
            camera.pitchAround(-0.1f);
        }
        float highest = camera.getCamera().getDirection().y;
        camera.pitchAround(-0.1f);
        assertEquals(highest, camera.getCamera().getDirection().y, 1e-6f);
        assertTrue(highest > lowest);
    }

    @Test
    void theLookAtAndTheLimitCanBeSetAndRead() throws ReflectiveOperationException {
        PlayerCamera camera = camera(EnumSet.noneOf(Thing.Camera.CameraFlag.class));

        camera.setLookAt(new Vector2f(3f, 4f));
        assertEquals(new Vector2f(3f, 4f), camera.getLookAtPoint());
        camera.setLookAt(new Vector3f(5f, 0f, 6f));
        assertEquals(5f, camera.getLookAt().x, 1e-3f);
        assertEquals(6f, camera.getLookAt().z, 1e-3f);
        assertEquals(new Vector2f(30, 40), camera.getLimit());
    }

    @Test
    void initializingPutsTheCameraAtTheZoomOfTheMode() throws ReflectiveOperationException {
        PlayerCamera camera = camera(EnumSet.noneOf(Thing.Camera.CameraFlag.class));

        camera.initialize();

        assertEquals(10f, camera.getCamera().getLocation().y, 1e-4f);
    }
}
