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

import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.control.AbstractControl;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Draws a thing between the game turns. The server moves a thing once a turn.
 * From where it is drawn the thing moves on to each new position in the time
 * of a turn and waits there for the next one. So it is drawn a turn behind the
 * server, never ahead of it, and it stops exactly where the server stopped it.
 * DK II draws its things between their last two positions in the same way.
 */
public final class SmoothMoveControl extends AbstractControl {

    /**
     * No thing gets this far across the map in a turn on its feet, a possessed
     * runner makes nearly a tile. It was put there, so it is drawn there at once
     */
    private static final float MAX_STEP = 2 * WorldUtils.TILE_WIDTH;
    /**
     * A move takes this much longer than a turn. The next position is often a
     * frame late, and the thing would stand still for that frame
     */
    private static final float LATE_POSITION_ALLOWANCE = 1.1f;

    private final Vector3f from = new Vector3f();
    private final Vector3f to = new Vector3f();
    private final Vector3f drawn = new Vector3f();
    private final Quaternion fromRotation = new Quaternion();
    private final Quaternion toRotation = new Quaternion();
    private final Quaternion drawnRotation = new Quaternion();
    private float rotation;
    private float duration;
    private float time;
    private boolean placed;

    /**
     * Tells where the server has the thing now
     *
     * @param position the position
     * @param rotation the rotation around the y axis
     * @param turnLength the length of a game turn in seconds
     */
    public void moveTo(Vector3f position, float rotation, float turnLength) {
        boolean moving = time < duration;
        if (placed && position.equals(to) && rotation == this.rotation) {
            if (!moving) {
                place();
            }
            return;
        }
        float dx = position.x - to.x;
        float dz = position.z - to.z;
        boolean walked = placed && dx * dx + dz * dz <= MAX_STEP * MAX_STEP;
        from.set(spatial.getLocalTranslation());
        fromRotation.set(spatial.getLocalRotation());
        to.set(position);
        toRotation.fromAngles(0, rotation, 0);
        this.rotation = rotation;
        placed = true;
        time = 0;
        duration = walked ? turnLength * LATE_POSITION_ALLOWANCE : 0;
        if (!walked) {
            place();
        }
    }

    private void place() {
        spatial.setLocalTranslation(to);
        spatial.setLocalRotation(toRotation);
    }

    @Override
    protected void controlUpdate(float tpf) {
        if (time >= duration) {
            return;
        }
        time += tpf;
        if (time >= duration) {
            place();
            return;
        }

        // The quaternions take the short way round
        float progress = time / duration;
        spatial.setLocalTranslation(drawn.interpolateLocal(from, to, progress));
        spatial.setLocalRotation(drawnRotation.slerp(fromRotation, toRotation, progress));
    }

    @Override
    protected void controlRender(RenderManager rm, ViewPort vp) {

    }

}
