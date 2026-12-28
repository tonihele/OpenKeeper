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
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.minimap.MinimapCoordinates;

/**
 * Player camera movement is modeled here
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class PlayerCamera {

    // Tilt away from straight down is limited to 460 of 2048 turn units, about 81 degrees (DKII.EXE 0x449D40)
    private static final float MAX_TILT = FastMath.PI * 460 / 1024f;

    // tan(half the vertical field of view) * lens. A longer lens sees a narrower
    // slice of the world. Equals the old lens * 45 degrees / 4 at lens 2.
    private static final float LENS_FOV_SCALE = FastMath.tan(0.25f) * 2f;

    private final Camera cam;
    private Thing.Camera presets;
    private Vector2f limit;

    // The height of the plane the camera looks at, from the camera mode
    private float focusHeight;
    private float lens;

    private boolean transitioning;
    private float transitionTime;
    private float transitionDuration;
    private float fromTilt;
    private float toTilt;
    private float fromLens;
    private float toLens;
    private float fromHeight;
    private float toHeight;
    private float fromFocusHeight;
    private float toFocusHeight;
    // The zoom to come back to, set when leaving the normal view
    private Float savedHeight;
    private static final float ZOOM_IN_RATIO = 242f / 256f;
    private static final float ZOOM_OUT_RATIO = 270f / 256f;

    public PlayerCamera(Camera cam, Thing.Camera presets) {
        this.cam = cam;
        this.presets = presets;
        if (presets == null) {
            throw new RuntimeException("Very bad");
        }
        initialize();
    }

    private static float focusHeightOf(Thing.Camera mode) {
        // The record's position holds the focus height in its last component
        return mode.getPosition() != null ? mode.getPosition().z : 0f;
    }

    private static float tiltOf(Thing.Camera mode) {
        // Angle from straight down, 1024 is half a circle
        return FastMath.PI * mode.getAnglePitch() / 1024f;
    }

    private void setLens(float lens) {
        this.lens = lens;
        float fov = 2f * FastMath.atan(LENS_FOV_SCALE / lens) * FastMath.RAD_TO_DEG;
        cam.setFrustumPerspective(fov, (float) cam.getWidth() / cam.getHeight(), 0.1f, 100f);
    }

    /**
     * Gets the camera mode (F1 - F3) the camera is in
     *
     * @return the camera mode
     */
    public Thing.Camera.CameraMode getMode() {
        return presets.getId();
    }

    /**
     * Switch to another camera mode (F1 - F3). Keeps the look at point and the
     * rotation, and keeps the thing you look at the same size on the screen by
     * scaling the zoom with the change of the lens.
     *
     * @param mode the camera record to switch to
     * @param seconds the time to blend over, zero is instant
     */
    public void switchTo(Thing.Camera mode, float seconds) {
        fromTilt = currentTilt();
        toTilt = tiltOf(mode);
        fromLens = lens;
        toLens = mode.getLensValue();
        fromHeight = cam.getLocation().y;
        toHeight = FastMath.clamp(fromHeight * toLens / fromLens, mode.getZoomValueMin(), mode.getZoomValueMax());
        fromFocusHeight = focusHeight;
        toFocusHeight = focusHeightOf(mode);

        presets = mode;
        transitionTime = 0f;
        transitionDuration = seconds;
        transitioning = true;
        update(0f);
    }

    /**
     * Is a camera mode blend (see {@link #switchTo}) still running
     *
     * @return true while blending
     */
    public boolean isBlending() {
        return transitioning;
    }

    /**
     * Advances a running camera mode blend
     *
     * @param tpf time since the last frame
     */
    public void update(float tpf) {
        if (!transitioning) {
            return;
        }
        transitionTime += tpf;
        float t = transitionDuration > 0f ? Math.min(1f, transitionTime / transitionDuration) : 1f;
        transitioning = t < 1f;

        Vector2f lookAt = getLookAtPoint();
        float yaw = currentYaw();

        focusHeight = FastMath.interpolateLinear(t, fromFocusHeight, toFocusHeight);
        setLens(FastMath.interpolateLinear(t, fromLens, toLens));
        place(lookAt, yaw, FastMath.interpolateLinear(t, fromTilt, toTilt),
                FastMath.interpolateLinear(t, fromHeight, toHeight));
    }

    private float currentTilt() {
        return FastMath.acos(FastMath.clamp(-cam.getDirection().y, -1f, 1f));
    }

    private float currentCosTilt() {
        return Math.max(0f, -cam.getDirection().y);
    }

    /**
     * The direction the camera faces on the map plane, as an angle
     */
    private float currentYaw() {
        Vector3f facing = cam.getDirection();
        if (facing.x * facing.x + facing.z * facing.z < 1e-4f) {
            // Looking straight down, the top of the screen tells the way
            facing = cam.getUp();
        }
        return FastMath.atan2(facing.x, facing.z);
    }

    /**
     * Puts the camera without any roll
     *
     * @param lookAt the map point to look at, on the focus plane
     * @param yaw facing on the map plane
     * @param tilt the angle from straight down
     * @param height the height of the camera
     */
    private void place(Vector2f lookAt, float yaw, float tilt, float height) {
        float sinTilt = FastMath.sin(tilt);
        float cosTilt = FastMath.cos(tilt);
        Vector3f forward = new Vector3f(FastMath.sin(yaw), 0, FastMath.cos(yaw));

        Vector3f dir = forward.mult(sinTilt).addLocal(0, -cosTilt, 0);
        Vector3f up = forward.mult(cosTilt).addLocal(0, sinTilt, 0);
        Vector3f left = up.cross(dir);

        Quaternion q = new Quaternion();
        q.fromAxes(left, up, dir);
        q.normalizeLocal();

        float distance = (height - focusHeight) / cosTilt;
        cam.setAxes(q);
        cam.setLocation(new Vector3f(lookAt.x, focusHeight, lookAt.y).subtractLocal(dir.multLocal(distance)));
    }

    /**
     * Remember the current zoom, the next {@link #initialize()} restores it
     * (clamped to the mode's range). Call when leaving the normal view, e.g.
     * for possession.
     */
    public void saveZoom() {
        savedHeight = cam.getLocation().y;
    }

    /**
     * Load the initial camera position and direction
     */
    public final void initialize() {
        // Coming back to a normal view, DK II (0x44ACE0) restores the zoom saved when leaving it
        float height = savedHeight != null
                ? FastMath.clamp(savedHeight, presets.getZoomValueMin(), presets.getZoomValueMax())
                : presets.getZoomValue();
        savedHeight = null;

        // FIXME maybe another default angles
        Quaternion q = new Quaternion().fromAngles(FastMath.PI * (0.5f - presets.getAnglePitch() / 1024f),
                FastMath.PI * (0.75f + presets.getAngleYaw() / 1024f),
                FastMath.PI * (0 + presets.getAngleRoll() / 1024f));

        cam.setRotation(q);
        cam.setLocation(new Vector3f(0, height, 0));
        focusHeight = focusHeightOf(presets);
        setLens(presets.getLensValue());
    }

    /**
     * Zooms by whole steps, each one the same DK II step as one turn of the mouse wheel, and clamped to the zoom
     * range of the camera mode
     *
     * @param steps positive zooms in, negative zooms out, zero does nothing
     */
    public void zoomSteps(int steps) {
        for (int i = 0; i < Math.abs(steps); i++) {
            zoom(steps > 0 ? 1f : -1f);
        }
    }

    /**
     * Zooms to a fixed height of the camera, clamped to the zoom range of the camera mode. The look at point stays
     *
     * @param height the wanted height of the camera above the floor
     */
    public void zoomToHeight(float height) {
        if (presets.getFlags().contains(Thing.Camera.CameraFlag.DISABLE_ZOOM)) {
            return;
        }
        float cosTilt = Math.max(FastMath.cos(tiltOf(presets)), 1e-3f);
        float minDistance = Math.max(0f, (presets.getZoomValueMin() - focusHeight) / cosTilt);
        float maxDistance = Math.max(minDistance, (presets.getZoomValueMax() - focusHeight) / cosTilt);
        float target = FastMath.clamp((height - focusHeight) / cosTilt, minDistance, maxDistance);
        Vector3f pos = cam.getLocation().clone();
        float distance = getLookAt().subtract(pos).length();
        Vector3f dir = new Vector3f();
        cam.getDirection(dir);
        cam.setLocation(pos.addLocal(dir.multLocal(distance - target)));
    }

    /**
     * DK II scales the zoom by a fixed ratio per step, the size of the input does
     * not matter (DKII.EXE 0x4422B0). Zero takes the shrink branch.
     *
     * @param distance current distance to the look at point
     * @param input negative zooms out, otherwise in
     * @return how far to move towards the look at point, negative moves away
     */
    static float zoomStep(float distance, float input) {
        return distance - distance * (input >= 0 ? ZOOM_IN_RATIO : ZOOM_OUT_RATIO);
    }

    protected void zoom(float value) {
        if (presets.getFlags().contains(Thing.Camera.CameraFlag.DISABLE_ZOOM)) {
            return;
        }
        // Zooming is here moving towards the looking at position
        Vector3f vel = new Vector3f();
        Vector3f pos = cam.getLocation().clone();
        cam.getDirection(vel);

        // The limits are distances to the look at point, from the mode's own
        // height range at its own tilt, so they do not change with the camera angle
        float cosTilt = Math.max(FastMath.cos(tiltOf(presets)), 1e-3f);
        float minDistance = Math.max(0f, (presets.getZoomValueMin() - focusHeight) / cosTilt);
        float maxDistance = Math.max(minDistance, (presets.getZoomValueMax() - focusHeight) / cosTilt);
        float distance = getLookAt().subtract(pos).length();
        value = zoomStep(distance, value);
        float requested = value;
        if (value > 0) {
            value = Math.min(value, distance - minDistance);
        } else {
            value = Math.max(value, distance - maxDistance);
        }
        if (value == 0 || Math.signum(value) != Math.signum(requested)) {
            return;
        }
        vel.multLocal(value);
        pos.addLocal(vel);

        cam.setLocation(pos);
    }

    protected void move(float dx, float dz) {
        if (dx == 0 && dz == 0) {
            return;
        }

        // Moving is strafing over the map plane
        Vector3f vel = cam.getLeft();
        if (dx != 0) {
            vel.multLocal(dx);
        } else if (dz != 0) {
            vel.crossLocal(Vector3f.UNIT_Y).multLocal(dz);
        }

        Vector3f look = getLookAt();
        look.addLocal(vel);

        // check limit
        if (look.getX() > limit.x * WorldUtils.TILE_WIDTH) {
            look.setX(limit.x * WorldUtils.TILE_WIDTH);
        } else if (look.getX() < 0) {
            look.setX(0);
        }

        if (look.getZ() > limit.y * WorldUtils.TILE_WIDTH) {
            look.setZ(limit.y * WorldUtils.TILE_WIDTH);
        } else if (look.getZ() < 0) {
            look.setZ(0);
        }

        setLookAt(look);
    }

    /**
     * Rotating is circling around the camera look at point, or similar
     *
     * @param value
     */
    public void rotateAround(float value) {

        Matrix3f mat = new Matrix3f();
        mat.fromAngleNormalAxis(value, Vector3f.UNIT_Y.clone());

        Vector3f up = cam.getUp();
        Vector3f left = cam.getLeft();
        Vector3f dir = cam.getDirection();

        Vector3f pos = cam.getLocation();
        Vector3f look = getLookAt();
        pos.subtractLocal(look);

        mat.mult(up, up);
        mat.mult(left, left);
        mat.mult(dir, dir);
        mat.mult(pos, pos);

        Quaternion q = new Quaternion();
        q.fromAxes(left, up, dir);
        q.normalizeLocal();

        cam.setLocation(look.addLocal(pos));
        cam.setAxes(q);
    }

    /**
     * Turns the camera around its look-at point until it faces north again
     * (yaw 0 in {@link MinimapCoordinates#cameraYawRadians}, the orientation
     * the north-up maps are drawn in). Pitch and zoom are kept.
     */
    public void resetYawToNorth() {
        // Rotating by +a about Y adds a to the yaw
        rotateAround(-MinimapCoordinates.cameraYawRadians(cam));
    }

    public void pitch(float value) {
        if (!presets.getFlags().contains(Thing.Camera.CameraFlag.DISABLE_PITCH)) {
            rotate(value, cam.getLeft());
        }
    }

    /**
     * Tilts the camera around the look at point, like {@link #rotateAround(float)}
     * but vertically. Unlike {@link #pitch(float)} this is not blocked by the
     * level's camera flags, and the view is kept between straight down and
     * about 81 degrees from it so it can never flip over.
     *
     * @param value angle in radians, positive looks further down
     */
    public void pitchAround(float value) {
        Vector3f look = getLookAt();
        Vector3f pos = cam.getLocation().subtract(look);

        Matrix3f mat = new Matrix3f();
        mat.fromAngleNormalAxis(value, cam.getLeft());

        // Stop at the limits instead of refusing the move: tilt from straight down to MAX_TILT
        // The horizontal direction the camera faces, taken from its up vector so it holds when looking straight down
        Vector3f forward = new Vector3f(cam.getUp().x, 0f, cam.getUp().z).normalizeLocal();
        float tilt = FastMath.atan2(cam.getDirection().dot(forward), -cam.getDirection().y);
        float newTilt = tilt - value;
        if (newTilt < 0f || newTilt > MAX_TILT) {
            value = tilt - FastMath.clamp(newTilt, 0f, MAX_TILT);
            mat.fromAngleNormalAxis(value, cam.getLeft());
        }

        Vector3f up = mat.mult(cam.getUp());
        Vector3f left = mat.mult(cam.getLeft());
        Vector3f dir = mat.mult(cam.getDirection());
        mat.mult(pos, pos);

        Quaternion q = new Quaternion();
        q.fromAxes(left, up, dir);
        q.normalizeLocal();

        cam.setAxes(q);
        cam.setLocation(look.addLocal(pos));
    }

    /**
     * Rolls the camera around its viewing direction. Unlike
     * {@link #roll(float)} this is not blocked by the level's camera flags.
     *
     * @param value angle in radians
     */
    public void rollFree(float value) {
        rotate(value, cam.getDirection());
    }

    public void roll(float value) {
        if (!presets.getFlags().contains(Thing.Camera.CameraFlag.DISABLE_ROLL)) {
            rotate(value, cam.getDirection());
        }
    }

    private void rotate(float value, Vector3f axis) {
        Matrix3f mat = new Matrix3f();
        mat.fromAngleNormalAxis(value, axis);

        Vector3f up = cam.getUp();
        Vector3f left = cam.getLeft();
        Vector3f dir = cam.getDirection();

        mat.mult(up, up);
        mat.mult(left, left);
        mat.mult(dir, dir);

        Quaternion q = new Quaternion();
        q.fromAxes(left, up, dir);
        cam.setAxes(q);
    }

    public Vector2f getLookAtPoint() {
        Vector3f dir = cam.getDirection();
        Vector3f pos = cam.getLocation();
        Vector3f result = dir.mult((focusHeight - pos.y) / dir.y).add(pos);
        // Where lookAt camera
        return new Vector2f(result.x, result.z);
    }

    public Vector3f getLookAt() {
        Vector2f l = getLookAtPoint();
        return new Vector3f(l.x, focusHeight, l.y);
    }

    public void setLookAt(Vector2f position) {
        Vector2f pos = getLookAtPoint().subtract(position);
        cam.setLocation(cam.getLocation().subtract(pos.x, 0, pos.y));
    }

    public void setLookAt(float x, float z) {
        setLookAt(new Vector2f(x, z));
    }

    public void setLookAt(Vector3f position) {
        setLookAt(position.x, position.z);
    }

    public float getHeight() {
        return cam.getLocation().y;
    }

    public void setHeight(float height) {
        cam.getLocation().addLocal(0, height, 0);
    }

    public Vector2f getLimit() {
        return limit;
    }

    public void setLimit(Vector2f limit) {
        this.limit = limit;
    }

    /**
     * The underlying jME camera, for callers that need more than
     * {@link #getLookAt()} (e.g. reading its direction for yaw).
     */
    public Camera getCamera() {
        return cam;
    }
}
