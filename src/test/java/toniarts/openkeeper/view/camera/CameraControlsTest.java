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
package toniarts.openkeeper.view.camera;

import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.export.binary.BinaryExporter;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.ActionPoint;
import toniarts.openkeeper.tools.convert.map.MapViewFixtures;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.view.PlayerCamera;

import static org.junit.jupiter.api.Assertions.*;

class CameraControlsTest {

    private static PlayerCamera camera() throws ReflectiveOperationException {
        Thing.Camera presets = new Thing.Camera();
        for (Object[] field : new Object[][]{{"zoomValue", 12f}, {"lensValue", 1f}, {"anglePitch", 300},
        {"flags", EnumSet.noneOf(Thing.Camera.CameraFlag.class)}}) {
            Field f = Thing.Camera.class.getDeclaredField((String) field[0]);
            f.setAccessible(true);
            f.set(presets, field[1]);
        }
        return new PlayerCamera(new Camera(800, 600), presets);
    }

    private static ActionPoint actionPoint() {
        return new ActionPoint(MapViewFixtures.revealingActionPoint(1, 4, 6, 6, 8));
    }

    @Test
    void theGlideControlWithoutAParentOrCameraDoesNothing() throws ReflectiveOperationException {
        PlayerCamera camera = camera();
        camera.setLookAt(0f, 0f);
        PlayerCameraControl control = new PlayerCameraControl(camera, new Vector3f(3, 0, 4));

        control.updateControl(1f);
        assertEquals(0f, camera.getLookAt().x, 1e-3f);

        PlayerCameraControl bare = new PlayerCameraControl();
        actionPoint().addControl(bare);
        bare.update(1f);
        assertNull(bare.getCamera());
        bare.setCamera(camera);
        assertSame(camera, bare.getCamera());
    }

    @Test
    void rotatingTurnsTheCameraForItsTimeAndThenRemovesItself() throws ReflectiveOperationException {
        PlayerCamera camera = camera();
        float yaw = toniarts.openkeeper.view.minimap.MinimapCoordinates.cameraYawRadians(camera.getCamera());
        ActionPoint parent = actionPoint();
        PlayerCameraRotateControl control = new PlayerCameraRotateControl(camera, false, 90, 2);
        parent.addControl(control);

        // The action point is the centre of the turn
        assertEquals(5f, camera.getLookAt().x, 1e-3f);
        assertEquals(7f, camera.getLookAt().z, 1e-3f);
        parent.update(0.5f);
        float turned = toniarts.openkeeper.view.minimap.MinimapCoordinates.cameraYawRadians(camera.getCamera());
        assertNotEquals(yaw, turned, 1e-4f);
        assertSame(control, parent.getControl(0));

        parent.update(0.5f);
        parent.update(0.5f);
        parent.update(0.5f);
        parent.update(0.5f);
        assertThrows(IndexOutOfBoundsException.class, () -> parent.getControl(0));
        assertSame(camera, control.getCamera());
    }

    @Test
    void theRotateControlWithoutAParentOrCameraDoesNothing() throws ReflectiveOperationException {
        PlayerCameraRotateControl control = new PlayerCameraRotateControl();

        control.updateControl(1f);
        control.setCamera(camera());
        control.updateControl(1f);

        assertNotNull(control.getCamera());
    }

    @Test
    void theControlsAreSavable() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BinaryExporter.getInstance().save(new PlayerCameraControl(), out);
        BinaryExporter.getInstance().save(new PlayerCameraRotateControl(), out);

        assertTrue(out.size() > 0);
    }
}
