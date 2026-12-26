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

import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ShotFlightControlTest {

    /**
     * A shot drawn where the server started it. At 4 tiles a second it flies
     * a tile a turn at 4 turns a second
     */
    private static Node shot(Vector3f velocity) {
        Node shot = new Node();
        shot.addControl(new ShotFlightControl(velocity));
        shot.updateLogicalState(0);
        return shot;
    }

    /** The view puts the shot on its new position from the server */
    private static void serverMoves(Node shot, float x) {
        shot.setLocalTranslation(x, 0, 0);
    }

    private static void frames(Node shot, int count, float tpf) {
        for (int i = 0; i < count; i++) {
            shot.updateLogicalState(tpf);
        }
    }

    @Test
    void shotFliesOnSmoothlyFromWhereItIsDrawn() {
        Node shot = shot(new Vector3f(4, 0, 0));

        serverMoves(shot, 1);
        frames(shot, 1, 0.05f);

        assertEquals(0.2f, shot.getLocalTranslation().x, 1e-4f);
    }

    @Test
    void shotIsNeverDrawnPastItsPositionOnTheServer() {
        Node shot = shot(new Vector3f(4, 0, 0));

        // The server stops the shot at the creature it is about to hit, half a move on, then the shot has its turn
        // late
        serverMoves(shot, 0.5f);
        frames(shot, 20, 0.025f);

        assertEquals(0.5f, shot.getLocalTranslation().x, 1e-4f);
    }

    @Test
    void shotCatchesUpWithEachNewPosition() {
        Node shot = shot(new Vector3f(4, 0, 0));

        serverMoves(shot, 1);
        frames(shot, 5, 0.05f);
        serverMoves(shot, 2);
        frames(shot, 5, 0.05f);

        assertEquals(2f, shot.getLocalTranslation().x, 1e-4f);
    }

    @Test
    void shotInTheAirKeepsUpWithTheGameSpeed() {
        Node shot = shot(new Vector3f(4, 0, 0));
        shot.getControl(ShotFlightControl.class).setGameSpeed(4);

        // The server moves a tile in a quarter of the time now
        serverMoves(shot, 1);
        frames(shot, 1, 0.0625f);

        assertEquals(1f, shot.getLocalTranslation().x, 1e-4f);
    }

    @Test
    void shotStandingStillGoesStraightToItsNewPosition() {
        Node shot = shot(new Vector3f());

        // An instant shot, like Hail Storm, goes onto its target in its turn
        serverMoves(shot, 3);
        frames(shot, 1, 0.05f);

        assertEquals(3f, shot.getLocalTranslation().x, 1e-4f);
    }
}
