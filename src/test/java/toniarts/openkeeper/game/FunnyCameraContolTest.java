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
package toniarts.openkeeper.game;

import com.jme3.export.InputCapsule;
import com.jme3.export.JmeImporter;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Node;
import com.jme3.util.clone.Cloner;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The chase camera of the possession and the cinematics, on a plain jME camera
 * and scene node (no renderer needed)
 */
class FunnyCameraContolTest {

    private static final float EPSILON = 0.0001f;

    private final Camera cam = new Camera(640, 480);
    private final Node target = new Node("target");

    private static void assertVector(Vector3f expected, Vector3f actual) {
        assertEquals(expected.x, actual.x, EPSILON, "x of " + actual);
        assertEquals(expected.y, actual.y, EPSILON, "y of " + actual);
        assertEquals(expected.z, actual.z, EPSILON, "z of " + actual);
    }

    @Test
    void attachingPlacesTheCameraAtTheDistanceBesideTheTarget() {
        target.setLocalTranslation(1, 2, 3);
        FunnyCameraContol control = new FunnyCameraContol(cam, target);

        assertSame(control, target.getControl(FunnyCameraContol.class));
        assertVector(new Vector3f(11, 2, 3), cam.getLocation());
        assertEquals(10, control.getDistanceToTarget());
        assertTrue(control.isEnabled());
    }

    @Test
    void theUpVectorIsACopyOfTheCameraUpAtCreation() {
        FunnyCameraContol control = new FunnyCameraContol(cam);
        Vector3f up = cam.getUp().clone();
        assertVector(up, control.getUpVector());
        assertNotSame(cam.getUp(), control.getUpVector());
    }

    @Test
    void updateFollowsTheTargetFromBehindAndLooksAtIt() {
        target.setLocalTranslation(1, 2, 3);
        FunnyCameraContol control = new FunnyCameraContol(cam, target);
        control.setLookAtOffset(new Vector3f(0, 1, 0));
        control.setHeight(2);
        control.setDistance(5);

        control.update(0.1f);

        // Looked at point (1, 3, 3), raised by 2 and backed off by 5 along the target's facing (+z)
        assertVector(new Vector3f(1, 5, -2), cam.getLocation());
        assertEquals(5, control.getDistanceToTarget());
        assertVector(new Vector3f(0, 1, 0), control.getLookAtOffset());
        Vector3f toTarget = new Vector3f(1, 3, 3).subtractLocal(cam.getLocation()).normalizeLocal();
        assertVector(toTarget, cam.getDirection());
    }

    @Test
    void updateTakesTheRotationOfTheTarget() {
        target.setLocalRotation(new Quaternion().fromAngleAxis(FastMath.HALF_PI, Vector3f.UNIT_Y));
        FunnyCameraContol control = new FunnyCameraContol(cam, target);
        control.setDistance(4);

        control.update(0.1f);

        // Facing +x now, so the camera is 4 behind on the x axis
        assertVector(new Vector3f(-4, 0, 0), cam.getLocation());
    }

    @Test
    void aDisabledCameraStaysWhereItIs() {
        FunnyCameraContol control = new FunnyCameraContol(cam, target);
        control.setEnabled(false);
        assertFalse(control.isEnabled());
        Vector3f before = cam.getLocation().clone();
        target.setLocalTranslation(50, 50, 50);

        control.update(1f);

        assertVector(before, cam.getLocation());
    }

    @Test
    void removingTheSpatialLeavesTheCameraAlone() {
        FunnyCameraContol control = new FunnyCameraContol(cam, target);
        Vector3f before = cam.getLocation().clone();

        control.setSpatial(null);

        assertNull(control.target);
        assertVector(before, cam.getLocation());
    }

    @Test
    void cloningForASpatialMakesANewControlOnIt() {
        FunnyCameraContol control = new FunnyCameraContol(cam, target);
        Node other = new Node("other");
        other.setLocalTranslation(0, 0, 7);

        FunnyCameraContol clone = (FunnyCameraContol) control.cloneForSpatial(other);

        assertNotSame(control, clone);
        assertSame(clone, other.getControl(FunnyCameraContol.class));
        assertSame(other, clone.target);
        assertVector(new Vector3f(10, 0, 7), cam.getLocation());
    }

    @Test
    void jmeCloningKeepsTheTargetUntilTheFieldsAreCloned() {
        target.setLocalTranslation(0, 3, 0);
        FunnyCameraContol control = new FunnyCameraContol(cam, target);

        FunnyCameraContol clone = (FunnyCameraContol) control.jmeClone();
        assertSame(target, clone.target);
        assertEquals(1, target.getNumControls(), "the clone is not attached");

        clone.cloneFields(new Cloner(), control);

        assertNotSame(target, clone.target);
        assertVector(target.getLocalTranslation(), clone.target.getLocalTranslation());
        assertVector(new Vector3f(10, 3, 0), cam.getLocation());
    }

    @Test
    void renderingDoesNothing() {
        FunnyCameraContol control = new FunnyCameraContol(cam, target);
        Vector3f before = cam.getLocation().clone();
        control.render(null, null);
        assertVector(before, cam.getLocation());
    }

    @Test
    void theControlCanNotBeSavedButReadingIsHarmless() throws Exception {
        FunnyCameraContol control = new FunnyCameraContol(cam, target);
        assertThrows(UnsupportedOperationException.class, () -> control.write(null));

        boolean[] asked = new boolean[1];
        JmeImporter importer = HeadlessApp.proxy(JmeImporter.class, (method, args) -> {
            if (method.getName().equals("getCapsule")) {
                asked[0] = true;
                assertSame(control, args[0]);
                return HeadlessApp.stub(InputCapsule.class);
            }
            return HeadlessApp.defaultValue(method.getReturnType());
        });
        control.read(importer);
        assertTrue(asked[0]);
    }
}
