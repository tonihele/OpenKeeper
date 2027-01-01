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

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.control.Container;
import toniarts.openkeeper.game.control.IContainer;
import toniarts.openkeeper.game.control.IControl;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.view.camera.PlayerCameraControl;
import toniarts.openkeeper.view.minimap.MinimapCoordinates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerCameraTest {

    private static void set(Thing.Camera presets, String field, Object value) throws ReflectiveOperationException {
        Field f = Thing.Camera.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(presets, value);
    }

    private static PlayerCamera playerCamera(Camera camera) throws ReflectiveOperationException {
        Thing.Camera presets = new Thing.Camera();
        set(presets, "zoomValue", 12f);
        set(presets, "lensValue", 1f);
        set(presets, "anglePitch", 300);
        set(presets, "flags", EnumSet.noneOf(Thing.Camera.CameraFlag.class));
        return new PlayerCamera(camera, presets);
    }

    private static Thing.Camera mode(int pitch, float zoom, float zoomMin, float zoomMax, float lens, float focusHeight)
            throws ReflectiveOperationException {
        Thing.Camera mode = new Thing.Camera();
        set(mode, "anglePitch", pitch);
        set(mode, "zoomValue", zoom);
        set(mode, "zoomValueMin", zoomMin);
        set(mode, "zoomValueMax", zoomMax);
        set(mode, "lensValue", lens);
        set(mode, "position", new javax.vecmath.Vector3f(0, 0, focusHeight));
        set(mode, "flags", EnumSet.noneOf(Thing.Camera.CameraFlag.class));
        return mode;
    }

    @Test
    void switchingModeKeepsLookAtAndRotationAndFollowsTheRecord() throws ReflectiveOperationException {
        Thing.Camera standard = mode(220, 10f, 4f, 13f, 2f, 1f);
        Thing.Camera far = mode(240, 29f, 4f, 52f, 10f, 1f);
        Thing.Camera overhead = mode(0, 6f, 4f, 13f, 2f, 0f);
        Camera camera = new Camera(800, 600);
        PlayerCamera playerCamera = new PlayerCamera(camera, standard);
        playerCamera.setLookAt(20.5f, 30.5f);
        playerCamera.rotateAround(1.234f);
        float yaw = MinimapCoordinates.cameraYawRadians(camera);
        float height = camera.getLocation().y;

        playerCamera.switchTo(far, 0f);

        assertEquals(20.5f, playerCamera.getLookAt().x, 1e-3f);
        assertEquals(30.5f, playerCamera.getLookAt().z, 1e-3f);
        assertEquals(yaw, MinimapCoordinates.cameraYawRadians(camera), 1e-3f);
        assertEquals(FastMath.PI * 240 / 1024, FastMath.acos(-camera.getDirection().y), 1e-3f);
        // Zoom scales with the lens, 2 -> 10
        assertEquals(height * 5f, camera.getLocation().y, 1e-2f);

        playerCamera.switchTo(overhead, 0f);

        assertEquals(20.5f, playerCamera.getLookAt().x, 1e-3f);
        assertEquals(30.5f, playerCamera.getLookAt().z, 1e-3f);
        assertEquals(0f, playerCamera.getLookAt().y, 1e-6f);
        assertEquals(-1f, camera.getDirection().y, 1e-3f);
        assertEquals(yaw, MinimapCoordinates.cameraYawRadians(camera), 1e-3f, "Straight down the minimap keeps its heading");
        // 5 * height / 5 back to the original, but the range is 4 - 13
        assertEquals(Math.min(13f, height), camera.getLocation().y, 1e-2f);
    }

    @Test
    void tiltRunsFromStraightDownToAbout81Degrees() throws ReflectiveOperationException {
        Camera camera = new Camera(800, 600);
        PlayerCamera playerCamera = playerCamera(camera);
        playerCamera.switchTo(mode(300, 10f, 4f, 13f, 2f, 0f), 0f);

        playerCamera.pitchAround(1.5f);
        assertEquals(0f, FastMath.acos(-camera.getDirection().y), 1e-3f);

        playerCamera.pitchAround(-1.5f);
        assertEquals(FastMath.PI * 460 / 1024, FastMath.acos(-camera.getDirection().y), 1e-3f);
    }

    @Test
    void switchingModeBlendsOverTime() throws ReflectiveOperationException {
        Thing.Camera standard = mode(220, 10f, 4f, 13f, 2f, 1f);
        Thing.Camera overhead = mode(0, 6f, 4f, 13f, 2f, 0f);
        Camera camera = new Camera(800, 600);
        PlayerCamera playerCamera = new PlayerCamera(camera, standard);

        assertFalse(playerCamera.isBlending());
        playerCamera.switchTo(overhead, 0.5f);
        assertTrue(playerCamera.isBlending());
        playerCamera.update(0.25f);

        assertEquals(FastMath.PI * 220 / 1024 / 2, FastMath.acos(-camera.getDirection().y), 1e-3f);

        playerCamera.update(0.25f);
        playerCamera.update(1f);

        assertFalse(playerCamera.isBlending());

        assertEquals(-1f, camera.getDirection().y, 1e-3f);
    }

    @Test
    void returnsToSavedZoomAfterLeavingTheNormalView() throws ReflectiveOperationException {
        Thing.Camera standard = mode(220, 10f, 4f, 13f, 2f, 1f);
        Camera camera = new Camera(800, 600);
        PlayerCamera playerCamera = new PlayerCamera(camera, standard);
        playerCamera.setHeight(-3f);
        float zoomed = playerCamera.getHeight();

        // DK II 0x44ACE0 saves the live zoom when leaving a normal view and restores it on return
        playerCamera.saveZoom();
        camera.setLocation(new Vector3f(5f, 1.5f, 5f));
        playerCamera.initialize();

        assertEquals(zoomed, playerCamera.getHeight(), 1e-3f);

        // The saved zoom is used once, and stays inside the view's range
        playerCamera.initialize();
        assertEquals(10f, playerCamera.getHeight(), 1e-3f);
        playerCamera.setHeight(30f);
        playerCamera.saveZoom();
        playerCamera.initialize();
        assertEquals(13f, playerCamera.getHeight(), 1e-3f);
    }

    @Test
    void resetYawToNorthFacesNorthKeepingPitchAndLookAt()throws ReflectiveOperationException {
        Camera camera = new Camera(800, 600);
        PlayerCamera playerCamera = playerCamera(camera);
        playerCamera.setLookAt(20.5f, 30.5f);
        playerCamera.rotateAround(1.234f);
        float pitch = camera.getDirection().y;
        Vector3f lookAt = playerCamera.getLookAt();

        playerCamera.resetYawToNorth();

        float yaw = MinimapCoordinates.cameraYawRadians(camera);
        assertEquals(0f, FastMath.sin(yaw), 1e-4f);
        assertEquals(1f, FastMath.cos(yaw), 1e-4f);
        assertEquals(pitch, camera.getDirection().y, 1e-4f);
        assertEquals(lookAt.x, playerCamera.getLookAt().x, 1e-3f);
        assertEquals(lookAt.z, playerCamera.getLookAt().z, 1e-3f);
    }

    @Test
    void resetYawToNorthWorksFromEveryDirection() throws ReflectiveOperationException {
        for (float angle = -3f; angle <= 3f; angle += 0.7f) {
            Camera camera = new Camera(800, 600);
            PlayerCamera playerCamera = playerCamera(camera);
            playerCamera.rotateAround(angle);

            playerCamera.resetYawToNorth();

            assertEquals(1f, FastMath.cos(MinimapCoordinates.cameraYawRadians(camera)), 1e-4f, "after turning by " + angle);
        }
    }

    @Test
    void resetYawToNorthWorksLookingStraightDown() throws ReflectiveOperationException {
        Camera camera = new Camera(800, 600);
        PlayerCamera playerCamera = playerCamera(camera);
        playerCamera.rotateAround(1.234f);
        playerCamera.switchTo(mode(0, 6f, 4f, 13f, 2f, 0f), 0f);

        playerCamera.resetYawToNorth();

        assertEquals(-1f, camera.getDirection().y, 1e-3f);
        assertEquals(1f, FastMath.cos(MinimapCoordinates.cameraYawRadians(camera)), 1e-4f);
    }

    @Test
    void movingByNothingKeepsTheView() throws ReflectiveOperationException {
        PlayerCamera playerCamera = playerCamera(new Camera(800, 600));
        playerCamera.setLimit(new com.jme3.math.Vector2f(50, 50));
        playerCamera.setLookAt(20.5f, 30.5f);
        Vector3f lookAt = playerCamera.getLookAt().clone();

        playerCamera.move(0f, 0f);

        assertEquals(lookAt.x, playerCamera.getLookAt().x, 1e-4f);
        assertEquals(lookAt.z, playerCamera.getLookAt().z, 1e-4f);
    }

    @Test
    void glideToAPlaceTakesLongerTheFurtherItGoes() throws ReflectiveOperationException {

        // DK II (0x44A270): 25.6 ms for every squared tile of the distance, 2 tiles take 102.4 ms
        PlayerCamera playerCamera = playerCamera(new Camera(800, 600));
        playerCamera.setLookAt(10f, 10f);
        List<IControl> removed = new ArrayList<>();
        PlayerCameraControl glide = glide(playerCamera, new Vector3f(12f, 0, 10f), removed);

        glide.update(0.0512f);
        assertEquals(11f, playerCamera.getLookAt().x, 1e-3f);
        assertTrue(removed.isEmpty());

        glide.update(0.06f);
        assertEquals(12f, playerCamera.getLookAt().x, 1e-3f);
        assertEquals(List.of(glide), removed);

        // A long jump takes half a second at most
        playerCamera.setLookAt(10f, 10f);
        removed.clear();
        glide = glide(playerCamera, new Vector3f(10f, 0, 40f), removed);
        glide.update(0.25f);
        assertEquals(25f, playerCamera.getLookAt().z, 1e-3f);
        glide.update(0.25f);
        assertEquals(40f, playerCamera.getLookAt().z, 1e-3f);
        assertEquals(List.of(glide), removed);
    }

    @Test
    void skippingAGlideFinishesItOnTheNextTick() throws ReflectiveOperationException {

        // DK II (0x44A270 with 1): the glide ends 1 ms from now, it is not cut off on the spot
        PlayerCamera playerCamera = playerCamera(new Camera(800, 600));
        playerCamera.setLookAt(10f, 10f);
        List<IControl> removed = new ArrayList<>();
        PlayerCameraControl glide = glide(playerCamera, new Vector3f(10f, 0, 40f), removed);
        glide.update(0.1f);
        assertTrue(removed.isEmpty());

        glide.finish();
        glide.update(0.002f);

        assertEquals(40f, playerCamera.getLookAt().z, 1e-3f);
        assertEquals(List.of(glide), removed);
    }

    @Test
    void aSecondGlideTakesOverFromTheFirst() throws ReflectiveOperationException {
        PlayerCamera playerCamera = playerCamera(new Camera(800, 600));
        playerCamera.setLookAt(10f, 10f);
        PlayerCameraState state = cameraState(playerCamera);
        Container container = container(state);

        // A long glide, then 0.1 s later a click on a place next to the camera
        state.zoomToPoint(new Vector3f(10f, 0, 40f));
        container.update(0.1f);
        Vector3f nearby = playerCamera.getLookAt().add(1f, 0, 0);
        state.zoomToPoint(nearby);
        for (int i = 0; i < 20; i++) {
            container.update(0.05f);
        }

        assertEquals(nearby.x, playerCamera.getLookAt().x, 1e-3f);
        assertEquals(nearby.z, playerCamera.getLookAt().z, 1e-3f);
    }

    @Test
    void aGlideStartedAgainEveryFrameStillArrives() throws ReflectiveOperationException {
        PlayerCamera playerCamera = playerCamera(new Camera(800, 600));
        playerCamera.setLookAt(10f, 10f);
        PlayerCameraState state = cameraState(playerCamera);
        Container container = container(state);

        // The mouse moves on the minimap with the button held: 2 seconds at 60 fps, across 60 tiles
        for (int i = 0; i < 120; i++) {
            state.zoomToPoint(new Vector3f(10f, 0, 70f));
            container.update(1 / 60f);
        }

        assertEquals(10f, playerCamera.getLookAt().x, 1e-3f);
        assertEquals(70f, playerCamera.getLookAt().z, 1e-3f);
    }

    @Test
    void aJumpEndsARunningGlide() throws ReflectiveOperationException {
        PlayerCamera playerCamera = playerCamera(new Camera(800, 600));
        playerCamera.setLookAt(10f, 10f);
        PlayerCameraState state = cameraState(playerCamera);
        Container container = container(state);

        // A click on the minimap, then one on the full-screen map before the view is there
        state.zoomToPoint(new Vector3f(10f, 0, 40f));
        container.update(0.1f);
        state.setCameraLookAt(new Vector3f(20f, 0, 5f));
        container.update(1f);

        assertEquals(20f, playerCamera.getLookAt().x, 1e-3f);
        assertEquals(5f, playerCamera.getLookAt().z, 1e-3f);
    }

    private static PlayerCameraState cameraState(PlayerCamera playerCamera) throws ReflectiveOperationException {
        PlayerCameraState state = new PlayerCameraState(null);
        Field cameraField = PlayerCameraState.class.getDeclaredField("camera");
        cameraField.setAccessible(true);
        cameraField.set(state, playerCamera);
        return state;
    }

    private static Container container(PlayerCameraState state) throws ReflectiveOperationException {
        Field containerField = PlayerCameraState.class.getDeclaredField("container");
        containerField.setAccessible(true);
        return (Container) containerField.get(state);
    }

    private static PlayerCameraControl glide(PlayerCamera playerCamera, Vector3f to, List<IControl> removed) {
        PlayerCameraControl glide = new PlayerCameraControl(playerCamera, to);
        glide.setParent((IContainer) Proxy.newProxyInstance(PlayerCameraTest.class.getClassLoader(), new Class<?>[]{IContainer.class},
                (proxy, method, args) -> method.getName().equals("removeControl") ? removed.add((IControl) args[0]) : null));
        return glide;
    }
}
