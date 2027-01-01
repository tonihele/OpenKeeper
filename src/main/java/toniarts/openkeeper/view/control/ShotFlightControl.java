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
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.control.AbstractControl;

/**
 * Flies a shot on between the game turns. The server moves the shot once a
 * turn and the view puts the shot on each new position. The shot goes back to
 * where it was drawn and flies on to the new position at its speed, then waits
 * there for the next one. So it is drawn up to a move behind the server, never
 * ahead of it: DKII.EXE draws a shot where its turn left it, and a shot that
 * hits a thing dies in that same turn (0x4ABD60, 0x4B7830). A shot drawn ahead
 * flew on through the creature it had hit.
 */
public final class ShotFlightControl extends AbstractControl {

    private final float speed;
    private final Vector3f drawn = new Vector3f();
    private final Vector3f destination = new Vector3f();
    private boolean placed;
    private float gameSpeed = 1;

    /**
     * @param velocity the shot's velocity, in tiles per second
     */
    public ShotFlightControl(Vector3f velocity) {
        this.speed = velocity.length();
    }

    /**
     * @param gameSpeed how fast the game runs, the shot keeps up with it
     */
    public void setGameSpeed(float gameSpeed) {
        this.gameSpeed = gameSpeed;
    }

    @Override
    protected void controlUpdate(float tpf) {
        Vector3f position = spatial.getLocalTranslation();
        if (!placed) {
            drawn.set(position);
            destination.set(position);
            placed = true;
            return;
        }
        if (!position.equals(drawn)) {

            // The view put the shot on its new position from the server
            destination.set(position);
        }

        // A shot standing still, like an instant one, goes straight to its new position
        float distance = drawn.distance(destination);
        float step = speed * gameSpeed * tpf;
        if (speed == 0 || step >= distance) {
            drawn.set(destination);
        } else {
            drawn.interpolateLocal(destination, step / distance);
        }
        spatial.setLocalTranslation(drawn);
    }

    @Override
    protected void controlRender(RenderManager rm, ViewPort vp) {

    }

}
