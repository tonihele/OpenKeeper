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

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

/**
 * DK II changes the zoom by a fixed ratio per step, whatever the input size.
 */
class PlayerCameraZoomTest {

    @Test
    void zoomInStepShrinksDistanceTo242Over256() {
        assertEquals(100f - 100f * 242f / 256f, PlayerCamera.zoomStep(100f, 1f), 1e-4f);
        assertEquals(PlayerCamera.zoomStep(100f, 0.1f), PlayerCamera.zoomStep(100f, 7f), 1e-6f);
    }

    @Test
    void zoomOutStepGrowsDistanceTo270Over256() {
        assertEquals(100f - 100f * 270f / 256f, PlayerCamera.zoomStep(100f, -1f), 1e-4f);
        assertEquals(PlayerCamera.zoomStep(100f, -0.1f), PlayerCamera.zoomStep(100f, -7f), 1e-6f);
    }

    @Test
    void zeroInputTakesTheShrinkBranch() {
        assertEquals(100f - 100f * 242f / 256f, PlayerCamera.zoomStep(100f, 0f), 1e-4f);
    }
}
