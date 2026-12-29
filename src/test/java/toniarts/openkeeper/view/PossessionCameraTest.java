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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The possession view pitch saturates at 45 degrees (DKII.EXE 0x44BED0).
 */
class PossessionCameraTest {

    private Camera cam;
    private PossessionCamera possession;

    @BeforeEach
    void setUp() {
        cam = new Camera(640, 480);
        cam.lookAtDirection(Vector3f.UNIT_Z, Vector3f.UNIT_Y);
        possession = new PossessionCamera(cam, 1f, 0f);
    }

    private float elevation() {
        return FastMath.asin(cam.getDirection().y);
    }

    @Test
    void largeStepIsClampedDown() {
        possession.rotate(1f, false);
        assertEquals(-FastMath.QUARTER_PI, elevation(), 1e-3f);
    }

    @Test
    void largeStepIsClampedUp() {
        possession.rotate(-1f, false);
        assertEquals(FastMath.QUARTER_PI, elevation(), 1e-3f);
    }

    @Test
    void smallStepsEndAtLimitWithoutExceedingIt() {
        for (int i = 0; i < 200; i++) {
            possession.rotate(-0.01f, false);
            assertTrue(Math.abs(elevation()) <= FastMath.QUARTER_PI + 1e-3f);
        }
        assertEquals(FastMath.QUARTER_PI, elevation(), 1e-3f);
    }

    @Test
    void yawStillWorksAtLimit() {
        possession.rotate(-1f, false);
        Vector3f before = cam.getDirection();
        possession.rotate(0.1f, true);
        assertTrue(before.distance(cam.getDirection()) > 1e-3f);
        assertEquals(FastMath.QUARTER_PI, elevation(), 1e-3f);
    }

    /** The half angle the view shows upwards, as its tangent */
    private float halfViewTangent() {
        return cam.getFrustumTop() / cam.getFrustumNear();
    }

    @Test
    void sniperZoomDividesTheViewOverThreeHundredMilliseconds() {
        float normal = FastMath.tan(22.5f * FastMath.DEG_TO_RAD);

        // Halfway there the lens is 2.5, DK II moves the lens and not the angle
        possession.zoom(45f, 4f, 0.15f);
        assertEquals(normal / 2.5f, halfViewTangent(), 1e-4f);

        possession.zoom(45f, 4f, 0.15f);
        assertEquals(normal / 4, halfViewTangent(), 1e-4f);
        assertEquals(11.83f, 2 * FastMath.atan(halfViewTangent()) * FastMath.RAD_TO_DEG, 0.01f);

        // And back out again
        possession.zoom(45f, 1f, 0.1f);
        assertEquals(normal / 3, halfViewTangent(), 1e-4f);
        possession.zoom(45f, 1f, 1f);
        assertEquals(normal, halfViewTangent(), 1e-4f);
    }

    @Test
    void sniperZoomSeesTenTilesFurtherAtOnce() {
        cam.setFrustumPerspective(45f, 4f / 3, 0.01f, 12f);

        possession.zoom(45f, 4f, 0.01f);
        assertEquals(22f, cam.getFrustumFar(), 1e-4f);
        possession.zoom(45f, 4f, 1f);
        assertEquals(22f, cam.getFrustumFar(), 1e-4f);

        possession.zoom(45f, 1f, 0.01f);
        assertEquals(12f, cam.getFrustumFar(), 1e-4f);
    }
}
