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
package toniarts.openkeeper.tools.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class KmfModelLoaderTest {

    @Test
    void interpolatesNormalGeometryTransition() {
        assertEquals(0f,
                KmfModelLoader.calculateGeometryFactor(0, 0, 10));
        assertEquals(0.5f,
                KmfModelLoader.calculateGeometryFactor(5, 0, 10));
        assertEquals(1f,
                KmfModelLoader.calculateGeometryFactor(10, 0, 10));
    }

    @Test
    void zeroDurationTerminalPoseHasFiniteWeight() {
        // Chain_swing: final frame 30.
        float weight =
                KmfModelLoader.calculateGeometryFactor(30, 30, 30);

        assertTrue(Float.isFinite(weight));
        assertEquals(0f, weight);
    }

    @Test
    void singleFrameFinalBlockHasFiniteWeight() {
        // PR1-Eat, Darkangel-Eat and Dangel-Drink:
        // frame 128 is the only frame in the second block.
        float weight =
                KmfModelLoader.calculateGeometryFactor(128, 0, 0);

        assertTrue(Float.isFinite(weight));
        assertEquals(0f, weight);
    }

    @Test
    void interpolatesUsingBlockRelativeFrameIndex() {
        assertEquals(0f,
                KmfModelLoader.calculateGeometryFactor(128, 0, 10));
        assertEquals(0.5f,
                KmfModelLoader.calculateGeometryFactor(133, 0, 10));
        assertEquals(1f,
                KmfModelLoader.calculateGeometryFactor(138, 0, 10));
    }
}
