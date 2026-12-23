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
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.control.AbstractControl;
import java.util.function.DoubleSupplier;

/**
 * Turns a tracking trap smoothly. The game turns the trap once a tick and the
 * view puts the trap on each new rotation. The trap goes back to how it was
 * drawn and turns to the new rotation, the shorter way round, within a tick.
 */
public final class TrapTurnControl extends AbstractControl {

    private final float tickLength;
    private final DoubleSupplier gameSpeed;
    private final Quaternion drawn = new Quaternion();
    private float yaw;
    private float destination;
    private float rate;
    private boolean placed;

    /**
     * @param tickLength the length of a game tick in seconds of game time
     * @param gameSpeed the speed the game runs at, zero while it is paused
     */
    public TrapTurnControl(float tickLength, DoubleSupplier gameSpeed) {
        this.tickLength = tickLength;
        this.gameSpeed = gameSpeed;
    }

    @Override
    protected void controlUpdate(float tpf) {
        Quaternion rotation = spatial.getLocalRotation();
        if (!placed) {
            yaw = getYaw(rotation);
            destination = yaw;
            drawn.set(rotation);
            placed = true;
            return;
        }
        if (!rotation.equals(drawn)) {

            // The view put the trap on its new rotation from the game
            destination = getYaw(rotation);
            rate = FastMath.abs(shortestTurn(yaw, destination)) / tickLength;
        }

        float difference = shortestTurn(yaw, destination);
        float step = rate * tpf * (float) gameSpeed.getAsDouble();
        yaw = step >= FastMath.abs(difference) ? destination : yaw + Math.copySign(step, difference);
        spatial.setLocalRotation(drawn.fromAngles(0, yaw, 0));
    }

    private static float getYaw(Quaternion rotation) {
        return 2 * FastMath.atan2(rotation.getY(), rotation.getW());
    }

    private static float shortestTurn(float from, float to) {
        float result = (to - from) % FastMath.TWO_PI;
        if (result > FastMath.PI) {
            result -= FastMath.TWO_PI;
        } else if (result < -FastMath.PI) {
            result += FastMath.TWO_PI;
        }
        return result;
    }

    @Override
    protected void controlRender(RenderManager rm, ViewPort vp) {

    }

}
