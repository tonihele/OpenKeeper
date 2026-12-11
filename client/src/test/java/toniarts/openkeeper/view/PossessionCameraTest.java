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
}
