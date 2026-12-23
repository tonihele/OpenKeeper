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
package toniarts.openkeeper.view.control;

import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.scene.Node;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TrapTurnControlTest {

    private static final float TICK = 0.25f;
    private static final float FRAME = TICK / 20;
    private static final float DELTA = 1e-4f;

    private final Node trap = new Node("trap");
    private double gameSpeed = 1;

    private void place(float yaw) {
        trap.addControl(new TrapTurnControl(TICK, () -> gameSpeed));
        turnTo(yaw);
        trap.updateLogicalState(FRAME);
    }

    private void turnTo(float yaw) {
        trap.setLocalRotation(new Quaternion().fromAngles(0, yaw, 0));
    }

    private float frame() {
        trap.updateLogicalState(FRAME);
        Quaternion rotation = trap.getLocalRotation();
        float yaw = 2 * FastMath.atan2(rotation.getY(), rotation.getW());
        return FastMath.atan2(FastMath.sin(yaw), FastMath.cos(yaw));
    }

    @Test
    void theFirstRotationIsTakenAtOnce() {
        place(2);

        assertEquals(2, frame(), DELTA);
    }

    @ParameterizedTest
    @ValueSource(floats = {1, 2})
    void turnsEvenlyAndArrivesWithinATick(float speed) {
        gameSpeed = speed;
        place(0);
        turnTo(FastMath.QUARTER_PI);

        int frames = Math.round(20 / speed);
        for (int i = 1; i <= frames; i++) {
            assertEquals(FastMath.QUARTER_PI * i / frames, frame(), DELTA);
        }
        assertEquals(FastMath.QUARTER_PI, frame(), DELTA);
    }

    /** The idle turn of the Sentry Trap is small but takes the whole tick, too */
    @Test
    void aSmallTurnIsSpreadOverTheTick() {
        place(0);
        turnTo(-0.03f);

        assertEquals(-0.0015f, frame(), DELTA);
    }

    @Test
    void turnsTheShorterWayAcrossTheBack() {
        place(3);
        turnTo(-3);

        float step = (FastMath.TWO_PI - 6) / 20;
        assertEquals(3 + step, frame(), DELTA);
        for (int i = 1; i < 20; i++) {
            frame();
        }
        assertEquals(-3, frame(), DELTA);
    }

    @Test
    void doesNotTurnWhileTheGameIsPaused() {
        place(0);
        turnTo(1);
        float before = frame();

        gameSpeed = 0;
        for (int i = 0; i < 40; i++) {
            assertEquals(before, frame(), DELTA);
        }

        gameSpeed = 1;
        assertEquals(before + 0.05f, frame(), DELTA);
    }

}
