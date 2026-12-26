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
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SmoothMoveControlTest {

    /** 4 game turns a second */
    private static final float TURN = 0.25f;
    private static final float FRAME = 1 / 60f;

    private final Node creature = new Node();
    private final SmoothMoveControl control = new SmoothMoveControl();

    SmoothMoveControlTest() {
        creature.addControl(control);
        serverMoves(0, 0);
    }

    private void serverMoves(float x, float rotation) {
        control.moveTo(new Vector3f(x, 0, 0), rotation, TURN);
    }

    private void frames(int count) {
        for (int i = 0; i < count; i++) {
            creature.updateLogicalState(FRAME);
        }
    }

    /** The way the creature is drawn facing, as an angle around the y axis */
    private float drawnFacing() {
        Vector3f facing = creature.getLocalRotation().mult(Vector3f.UNIT_Z);
        return FastMath.atan2(facing.x, facing.z);
    }

    @Test
    void walkerIsDrawnOnItsWayToItsNewPosition() {
        serverMoves(0.5f, 0);
        assertEquals(0, creature.getLocalTranslation().x, "it does not jump");

        frames(7);

        float x = creature.getLocalTranslation().x;
        assertTrue(x > 0.15f && x < 0.3f, "about half way after half a turn, drawn at " + x);
    }

    /** A possessed runner covers nearly a tile a turn */
    @Test
    void walkerMovesEveryFrameOfASteadyWalk() {
        float drawn = 0;
        float longestStep = 0;
        for (int turn = 1; turn <= 20; turn++) {
            serverMoves(turn * 0.95f, 0);

            // A position comes a frame early or late now and then
            for (int frame = 0; frame < 15 + (turn % 3) - 1; frame++) {
                frames(1);
                float step = creature.getLocalTranslation().x - drawn;
                drawn += step;
                assertTrue(step > 0, "stood still in turn " + turn);
                assertTrue(drawn <= turn * 0.95f, "drawn ahead of the server in turn " + turn);
                longestStep = Math.max(longestStep, step);
            }
        }

        // A frame's share of the server's step is 0.063
        assertTrue(longestStep < 0.08f, "longest step in a frame " + longestStep);
    }

    @Test
    void walkerStopsExactlyOnItsPosition() {
        serverMoves(0.5f, 0);
        frames(8);
        serverMoves(0.7f, 1);

        frames(30);

        assertEquals(new Vector3f(0.7f, 0, 0), creature.getLocalTranslation());
        assertEquals(1, drawnFacing(), 1e-5f);
    }

    @Test
    void thingPutSomewhereElseIsDrawnThereAtOnce() {
        serverMoves(0.5f, 0);
        frames(3);

        serverMoves(8, 2);

        assertEquals(new Vector3f(8, 0, 0), creature.getLocalTranslation());
        assertEquals(2, drawnFacing(), 1e-5f);
        frames(1);
        assertEquals(new Vector3f(8, 0, 0), creature.getLocalTranslation());
    }

    @Test
    void walkerTurnsTheShortWayRound() {
        serverMoves(0, FastMath.DEG_TO_RAD * 170);
        frames(30);

        serverMoves(0, FastMath.DEG_TO_RAD * -170);
        frames(8);

        // Through 180 degrees, not back through 0
        assertTrue(Math.abs(drawnFacing()) > FastMath.DEG_TO_RAD * 170, "facing " + drawnFacing() * FastMath.RAD_TO_DEG);
    }

    @Test
    void samePositionAgainKeepsAWalkerOnItsWay() {
        serverMoves(0.5f, 0);
        frames(7);
        float x = creature.getLocalTranslation().x;

        // The entity changed, but not its position
        serverMoves(0.5f, 0);

        assertEquals(x, creature.getLocalTranslation().x);
    }

    @Test
    void samePositionAgainPutsAStandingThingBack() {
        creature.move(0, 1, 0);

        serverMoves(0, 0);

        assertEquals(Vector3f.ZERO, creature.getLocalTranslation());
    }

}
