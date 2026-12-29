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
package toniarts.openkeeper.view;

import com.jme3.math.FastMath;
import com.jme3.math.Matrix3f;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import toniarts.openkeeper.utils.WorldUtils;

/**
 *
 * @author ArchDemon
 */

public final class PossessionCamera {
    private final Camera camera;
    //private static final float ZOOM_SPEED = 25f;
    private float speed;
    private float oscillate;
    private float appliedRoll;
    private static final float ROTATION_SPEED = 5f;
    /** DKII.EXE 0x44BED0 clamps the possession pitch to 0x100..0x300 of 0x800 per turn: 45 degrees about level. */
    private static final float PITCH_LIMIT = FastMath.QUARTER_PI;
    /** The lens takes 300 ms to reach a new value, in a straight line (DKII.EXE 0x40FDF0, 0x4424A0, 0x44BED0). */
    private static final float LENS_TIME = 0.3f;
    /**
     * How many tiles further the view reaches while the lens is longer. DK II
     * adds them to the view distance when the lens is to grow and takes them
     * off when it is to shrink, at once (DKII.EXE 0x4424A0).
     */
    public static final float ZOOM_VIEW_DISTANCE_TILES = 10f;
    private float lens = 1;
    private float lensTarget = 1;
    private float lensTimeLeft;

    public PossessionCamera(Camera cam, float speed, float oscillate) {
        this.camera = cam;
        this.speed = speed;
        this.oscillate = oscillate;
    }

    protected void move(float value, boolean sideways) {

        // Moving is strafing over the map plane
        Vector3f vel = camera.getLeft().clone();
        Vector3f pos = camera.getLocation().clone();
        if (!sideways) {
            vel.crossLocal(Vector3f.UNIT_Y);
        }

        vel.multLocal(value * speed, 0, value * speed);

        pos.addLocal(vel);

        camera.setLocation(pos);
    }

    protected void rotate(float value, boolean sideways) {

        Matrix3f mat = new Matrix3f();
        if (sideways) {
            mat.fromAngleNormalAxis(ROTATION_SPEED * value, Vector3f.UNIT_Y.clone());
        } else {
            // Positive rotation about left lowers the elevation; saturate at the limit instead of dropping the step
            float elevation = FastMath.asin(FastMath.clamp(camera.getDirection().y, -1f, 1f));
            float clamped = FastMath.clamp(elevation - ROTATION_SPEED * value, -PITCH_LIMIT, PITCH_LIMIT);
            float step = elevation - clamped;
            if (step == 0) {
                return;
            }
            mat.fromAngleNormalAxis(step, camera.getLeft().clone());
        }

        Vector3f up = camera.getUp();
        Vector3f left = camera.getLeft();
        Vector3f dir = camera.getDirection();

        mat.mult(up, up);
        mat.mult(left, left);
        mat.mult(dir, dir);

        Quaternion q = new Quaternion();
        q.fromAxes(left, up, dir);
        q.normalizeLocal();

        camera.setAxes(q);
    }

    /**
     * Roll the camera about its forward axis. The roll is set absolutely: only
     * the difference to the previously applied roll is rotated, so the look
     * direction set by the mouse is left alone.
     *
     * @param degrees the wanted roll, 0 is level
     */
    protected void setRoll(float degrees) {
        float radians = degrees * FastMath.DEG_TO_RAD;
        float delta = radians - appliedRoll;
        if (delta == 0) {
            return;
        }

        Quaternion roll = new Quaternion().fromAngleNormalAxis(delta, camera.getDirection());
        camera.setRotation(roll.mult(camera.getRotation()).normalizeLocal());
        appliedRoll = radians;
    }

    /**
     * Zooms the view by moving the camera's lens towards the wanted one. DK
     * II multiplies the lens of the first person view, which the engine turns
     * into the distance to the screen (DKII.EXE 0x598880), so a lens of 4
     * divides the tangent of half the field of view by 4.
     *
     * @param fieldOfView the field of view without a zoom, in degrees
     * @param wantedLens how many times the view is zoomed in, 1 is no zoom
     * @param tpf the time since the last frame, in seconds
     */
    protected void zoom(float fieldOfView, float wantedLens, float tpf) {
        float viewDistance = camera.getFrustumFar();
        if (wantedLens != lensTarget) {
            viewDistance += Math.signum(wantedLens - lensTarget) * ZOOM_VIEW_DISTANCE_TILES * WorldUtils.TILE_WIDTH;
            lensTarget = wantedLens;
            lensTimeLeft = LENS_TIME;
        }
        if (lens == lensTarget && viewDistance == camera.getFrustumFar()) {
            return;
        }

        lens = tpf < lensTimeLeft ? lens + (lensTarget - lens) * tpf / lensTimeLeft : lensTarget;
        lensTimeLeft -= tpf;
        camera.setFrustumPerspective(2 * FastMath.atan(FastMath.tan(fieldOfView * FastMath.DEG_TO_RAD / 2) / lens) * FastMath.RAD_TO_DEG,
                (float) camera.getWidth() / camera.getHeight(), camera.getFrustumNear(), viewDistance);
    }

    public float getSpeed() {
        return speed;
    }

    public void setSpeed(float speed) {
        this.speed = speed;
    }

    public float getOscillate() {
        return oscillate;
    }

    public void setOscillate(float oscillate) {
        this.oscillate = oscillate;
    }
}
