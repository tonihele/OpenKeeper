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

import com.jme3.app.Application;
import com.jme3.app.state.AppStateManager;
import com.jme3.cinematic.events.CinematicEvent;
import com.jme3.cinematic.events.CinematicEventListener;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.controls.AnalogListener;
import com.jme3.input.controls.KeyTrigger;
import com.jme3.input.controls.MouseAxisTrigger;
import com.jme3.input.controls.MouseButtonTrigger;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Spatial;
import toniarts.openkeeper.utils.Point;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.cinematics.Cinematic;
import toniarts.openkeeper.game.control.Container;
import toniarts.openkeeper.game.data.ActionPoint;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.game.data.Settings.Setting;
import toniarts.openkeeper.game.state.AbstractPauseAwareState;
import toniarts.openkeeper.game.state.GameClientState;
import toniarts.openkeeper.game.state.PlayerState;
import toniarts.openkeeper.game.state.SoundState;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.camera.PlayerCameraControl;
import toniarts.openkeeper.view.camera.PlayerCameraRotateControl;

/**
 * The player camera state. Listens for camera movement inputs.
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class PlayerCameraState extends AbstractPauseAwareState implements ActionListener, AnalogListener {

    private Main app;
    private AppStateManager stateManager;
    private InputManager inputManager;

    private final Container container;
    private PlayerCameraRotateControl rotateControl;
    private PlayerCameraControl glideControl;
    private PlayerCamera camera;
    private Camera storedCamera;
    private final Player player;
    // Camera moves asked for before the state is initialized, done in initialize()
    private final List<Runnable> waitingForCamera = new ArrayList<>();

    private final Set<Integer> keys = new HashSet<>();
    private boolean mouseRotating = false;
    private boolean speedScroll = false;

    // Extra keys
    private static final float ZOOM_MOUSE = 0.08f;
    private static final float ZOOM_SPEED = 20f;
    private static final float MOVE_SPEED = 10f;
    private static final float SPEED_SCROLL_FACTOR = 8f;
    private static final List<Set<Integer>> SPECIAL_KEY_PAIRS = List.of(Set.of(KeyInput.KEY_LSHIFT, KeyInput.KEY_RSHIFT),
            Set.of(KeyInput.KEY_LCONTROL, KeyInput.KEY_RCONTROL), Set.of(KeyInput.KEY_LMENU, KeyInput.KEY_RMENU));
    private static final float ROTATION_SPEED = 4f;
    private static final float EDGE_SCROLL_MARGIN = 5f;
    private static final float CAMERA_MODE_BLEND_TIME = 0.5f;
    private static final String CAMERA_MOUSE_ZOOM_IN = "CAMERA_MOUSE_ZOOM_IN";
    private static final String CAMERA_MOUSE_ZOOM_OUT = "CAMERA_MOUSE_ZOOM_OUT";
    private static final String CAMERA_MOUSE_ROTATE = "CAMERA_MOUSE_ROTATE";
    private static final String CAMERA_MOUSE_ROTATE_LEFT = "CAMERA_MOUSE_ROTATE_LEFT";
    private static final String CAMERA_MOUSE_ROTATE_RIGHT = "CAMERA_MOUSE_ROTATE_RIGHT";
    private static final String CAMERA_KEY_ROTATE_LEFT = "CAMERA_KEY_ROTATE_LEFT";
    private static final String CAMERA_KEY_ROTATE_RIGHT = "CAMERA_KEY_ROTATE_RIGHT";
    private static final String CAMERA_KEY_ZOOM_IN = "CAMERA_KEY_ZOOM_IN";
    private static final String CAMERA_KEY_ZOOM_OUT = "CAMERA_KEY_ZOOM_OUT";
    private static final String CAMERA_MOUSE_PITCH_UP ="CAMERA_MOUSE_PITCH_UP";
    private static final String CAMERA_MOUSE_PITCH_DOWN = "CAMERA_MOUSE_PITCH_DOWN";
    private static final String SPECIAL_KEY_CONTROL = "SPECIAL_KEY_CONTROL";
    private static final String SPECIAL_KEY_ALT = "SPECIAL_KEY_ALT";
    private static final String SPECIAL_KEY_SHIFT = "SPECIAL_KEY_SHIFT";
    // User set keys
    private static final String[] MAPPINGS = new String[]{
        Settings.Setting.CAMERA_DOWN.name(),
        Settings.Setting.CAMERA_LEFT.name(),
        Settings.Setting.CAMERA_RIGHT.name(),
        //Settings.Setting.CAMERA_ROTATE.name(),
        Settings.Setting.CAMERA_ROTATE_LEFT.name(),
        Settings.Setting.CAMERA_ROTATE_RIGHT.name(),
        Settings.Setting.CAMERA_UP.name(),
        Settings.Setting.CAMERA_ZOOM_IN.name(),
        Settings.Setting.CAMERA_ZOOM_OUT.name(),
        Setting.PITCH_CAMERA_UP.name(),
        Setting.PITCH_CAMERA_DOWN.name(),
        Setting.ROLL_CAMERA_LEFT.name(),
        Setting.ROLL_CAMERA_RIGHT.name(),
        Setting.YAW_CAMERA_LEFT.name(),
        Setting.YAW_CAMERA_RIGHT.name(),
        Setting.USE_ATTACK.name(),
        Setting.ISOMETRIC_CAMERA.name(),
        Setting.TOP_DOWN_CAMERA.name(),
        Setting.OBLIQUE_CAMERA.name(),
        Setting.SPEED_SCROLL.name(),
        CAMERA_MOUSE_ZOOM_IN,
        CAMERA_MOUSE_ZOOM_OUT,
        CAMERA_MOUSE_ROTATE,
        CAMERA_MOUSE_ROTATE_LEFT,
        CAMERA_MOUSE_ROTATE_RIGHT,
        CAMERA_MOUSE_PITCH_UP,
        CAMERA_MOUSE_PITCH_DOWN,
        CAMERA_KEY_ROTATE_LEFT,
        CAMERA_KEY_ROTATE_RIGHT,
        CAMERA_KEY_ZOOM_IN,
        CAMERA_KEY_ZOOM_OUT,
        SPECIAL_KEY_CONTROL,
        SPECIAL_KEY_ALT,
        SPECIAL_KEY_SHIFT};

    public PlayerCameraState(Player player) {
        this.player = player;
        this.container = new Container();
    }

    @Override
    public void initialize(final AppStateManager stateManager, final Application app) {
        super.initialize(stateManager, app);
        this.app = (Main) app;
        this.stateManager = this.app.getStateManager();
        inputManager = this.app.getInputManager();

        // The camera
        camera = new PlayerCamera(app.getCamera(), getCameraPresets());
        camera.setLimit(getCameraMapLimit());
        loadCameraStartLocation();
        // Add listener
        if (isEnabled()) {
            setEnabled(true);
        }

        waitingForCamera.forEach(Runnable::run);
        waitingForCamera.clear();
    }

    /**
     * Does the camera move now, or in initialize() if the state is not
     * initialized yet. A level script can start a camera path or a zoom on the
     * same frame the state is attached. Render thread only.
     */
    private void whenInitialized(Runnable cameraMove) {
        if (isInitialized()) {
            cameraMove.run();
        } else {
            waitingForCamera.add(cameraMove);
        }
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);

        if (enabled) {
            /*
             if (storedCamera != null) {
             Camera cam = app.getCamera();
             cam.setLocation(storedCamera.getLocation().clone());
             cam.setRotation(storedCamera.getRotation().clone());
             //cam.setAxes(storedCamera.getLeft(), storedCamera.getUp(), storedCamera.getDirection());
             //camera.setZoomValue(storedCamera.getLocation().y);
             camera.setLookAt(cam.getLocation());
             //cameraRestore();
             }*/
            // The controls
            registerInput();
        } else {
            cameraStore();
            unregisterInput();
        }
    }

    public PlayerCamera getCamera() {
        return camera;
    }

    private Vector2f getCameraMapLimit() {
        GameMap gm = this.stateManager.getState(GameClientState.class).getLevelData().getMap();
        return new Vector2f(gm.getWidth(), gm.getHeight());
    }

    private Thing.Camera getCameraPresets() {
        return getCameraPresets(Thing.Camera.CameraMode.GAME);
    }

    private Thing.Camera getCameraPresets(Thing.Camera.CameraMode id) {
        GameClientState gs = this.stateManager.getState(GameClientState.class);
        Thing.Camera result = null;

        // Like in DK II (0x449A30), a later record of the same mode replaces the earlier one
        for (Thing.Camera thing : gs.getLevelData().getThings(Thing.Camera.class)) {
            if (thing.getId() == id) {
                result = thing;
            }
        }

        return result;
    }

    /**
     * Switch to one of the F1 - F3 camera modes
     *
     * @param id the camera record to use
     */
    private void setCameraMode(Thing.Camera.CameraMode id) {
        Thing.Camera mode = getCameraPresets(id);
        if (mode != null) {
            camera.switchTo(mode, CAMERA_MODE_BLEND_TIME);
        }
    }

    /**
     * Load the initial main menu camera position
     */
    private void loadCameraStartLocation() {
        Vector3f location = WorldUtils.pointToVector3f(player.getStartingCameraX(),
                player.getStartingCameraY());
        camera.setLookAt(location);
    }

    public void cameraStore() {
        storedCamera = app.getCamera().clone();
    }

    public void cameraRestore() {
        Camera cam = app.getCamera();
        //cam.setAxes(storedCamera.getLeft(), storedCamera.getUp(), storedCamera.getDirection());
        //cam.setRotation(storedCamera.getRotation());
        cam.setFrame(storedCamera.getLocation(), storedCamera.getRotation());
        cam.setFrustum(storedCamera.getFrustumNear(), storedCamera.getFrustumFar(), storedCamera.getFrustumLeft(),
                storedCamera.getFrustumRight(), storedCamera.getFrustumTop(), storedCamera.getFrustumBottom());
        //cam.setLocation(storedCamera.getLocation());
    }

    public void setCameraLookAt(ActionPoint point) {
        Vector3f location = WorldUtils.ActionPointToVector3f(point);
        camera.setLookAt(location);
    }

    public void setCameraLookAt(Point point) {
        Vector3f location = WorldUtils.pointToVector3f(point);
        camera.setLookAt(location);
    }

    public void setCameraLookAt(Spatial spatial) {
        camera.setLookAt(spatial.getWorldTranslation());
    }

    public void setCameraLookAt(Vector3f position) {
        camera.setLookAt(position);
    }

    public void doTransition(int sweepFileId, final ActionPoint point) {
        this.doTransition(sweepFileId, WorldUtils.ActionPointToVector3f(point), null);
    }

    /**
     * Plays a camera path. If the state is not initialized yet, the path
     * starts when it is.
     *
     * @param sweepFileId the camera path (EnginePath) number
     * @param start where the path starts
     * @param listener told when the path plays and stops, can be null
     */
    public void doTransition(int sweepFileId, final Vector3f start, final CinematicEventListener listener) {
        whenInitialized(() -> playTransition(sweepFileId, start, listener));
    }

    private void playTransition(int sweepFileId, final Vector3f start, final CinematicEventListener listener) {
        String sweepFile = "EnginePath" + sweepFileId;

        // Do cinematic transition
        Cinematic c = new Cinematic(app, sweepFile, start);
        c.addListener(new CinematicEventListener() {
            @Override
            public void onPlay(CinematicEvent cinematic) {
                PlayerCameraState.this.cameraStore();
                stateManager.getState(PlayerState.class).setWideScreen(true);
                inputManager.setCursorVisible(false);
            }

            @Override
            public void onPause(CinematicEvent cinematic) {
            }

            @Override
            public void onStop(CinematicEvent cinematic) {
                PlayerState playerState = stateManager.getState(PlayerState.class);
                playerState.setTransitionEnd(true);

                // If the level has ended, the end screen is up and stays
                if (playerState.isEnabled()) {
                    playerState.setWideScreen(false);
                }
                inputManager.setCursorVisible(true);
                PlayerCameraState.this.cameraRestore();
            }
        });
        if (listener != null) {
            c.addListener(listener);
        }
        // GuiEvent ce = new GuiEvent(app.getNifty(), PlayerState.CINEMATIC_SCREEN_ID);
        // c.addCinematicEvent(0, ce);
        // SoundEvent se = new SoundEvent(sweepFile);
        // c.addCinematicEvent(0, se);
        stateManager.getState(PlayerState.class).setTransitionEnd(false);
        stateManager.attach(c);
        c.play();
    }

    public void zoomToPoint(Vector3f point) {

        // Only one glide at a time, the latest one wins. Glides take as long as the distance needs, so an
        // older long one would otherwise outlast a newer short one and pull the camera back to its target
        whenInitialized(() -> {
            if (glideControl != null) {
                container.removeControl(glideControl);
            }
            glideControl = new PlayerCameraControl(camera, point);
            container.addControl(glideControl);
        });
    }

    public void rotateAroundPoint(Vector3f point, boolean relative, int angle, int time) {
        whenInitialized(() -> {

            // Only one orbit at a time, and it starts from the point
            if (rotateControl != null) {
                container.removeControl(rotateControl);
            }
            camera.setLookAt(point);
            rotateControl = new PlayerCameraRotateControl(camera, relative, angle, time);
            container.addControl(rotateControl);
        });
    }

    @Override
    public void cleanup() {

        // Unregister controls
        unregisterInput();

        super.cleanup();
    }

    @Override
    public void update(float tpf) {
        super.update(tpf);

        // Update the container
        container.update(tpf);

        camera.update(tpf);

        updateEdgeScroll(tpf);
        updateAudioListener();
    }

    public void updateAudioListener() {
        // Update audio listener position. The camera hovers high up and behind what it looks at, and the more
        // it is zoomed out the further behind. Listen from right above the look at point instead, so that
        // the rooms and creatures on the screen do not get further away as you zoom out.
        Vector3f listenerLocation = app.getCamera().getLocation().clone();
        if (app.getCamera().getDirection().y < -0.01f) {
            Vector3f lookAt = camera.getLookAt();
            listenerLocation.x = lookAt.x;
            listenerLocation.z = lookAt.z;
        }
        app.getListener().setLocation(listenerLocation);
        app.getListener().setRotation(app.getCamera().getRotation());
        SoundManager.setListener(WorldUtils.vectorToPoint(listenerLocation));
    }

    /**
     * DK II refuses camera input during a scripted path, a scripted view and a
     * change of view (CCamera_isInputAllowed, DKII.EXE 0x44D590).
     */
    private boolean isCameraInputAllowed() {
        return stateManager.getState(Cinematic.class) == null && !camera.isBlending()
                && container.getNumControls() == 0;
    }

    private void updateEdgeScroll(float tpf) {
        if (!isCameraInputAllowed() || !inputManager.isCursorVisible()) {
            return;
        }

        Vector2f cursorPosition = inputManager.getCursorPosition();
        Camera applicationCamera = app.getCamera();
        int width = applicationCamera.getWidth();
        int height = applicationCamera.getHeight();

        // Ignore cursor coordinates outside the game window. This also prevents
        // scrolling when the pointer leaves a windowed game.
        if (cursorPosition.x < 0 || cursorPosition.x >= width
                || cursorPosition.y < 0 || cursorPosition.y >= height) {
            return;
        }

        float distance = tpf * getMoveSpeed();
        if (cursorPosition.x < EDGE_SCROLL_MARGIN) {
            camera.move(distance, 0);
        } else if (cursorPosition.x >= width - EDGE_SCROLL_MARGIN) {
            camera.move(-distance, 0);
        }

        if (cursorPosition.y < EDGE_SCROLL_MARGIN) {
            camera.move(0, -distance);
        } else if (cursorPosition.y >= height - EDGE_SCROLL_MARGIN) {
            camera.move(0, distance);
        }
    }

    private static float getMoveSpeed() {
        return MOVE_SPEED * Main.getUserSettings().getFloat(Setting.SCROLL_SPEED);
    }

    private void addKeyMapping(Setting s) {
        inputManager.addMapping(s.name(), new KeyTrigger(Main.getUserSettings().getInteger(s)));
    }

    private void registerInput() {

        // Add the keys
        addKeyMapping(Setting.CAMERA_UP);
        addKeyMapping(Setting.CAMERA_DOWN);
        addKeyMapping(Setting.CAMERA_LEFT);
        addKeyMapping(Setting.CAMERA_RIGHT);
        //addMapping(Setting.CAMERA_ROTATE);
        addKeyMapping(Setting.CAMERA_ROTATE_LEFT);
        addKeyMapping(Setting.CAMERA_ROTATE_RIGHT);

        addKeyMapping(Setting.CAMERA_ZOOM_IN);
        addKeyMapping(Setting.CAMERA_ZOOM_OUT);

        addKeyMapping(Setting.YAW_CAMERA_LEFT);
        addKeyMapping(Setting.YAW_CAMERA_RIGHT);

        addKeyMapping(Setting.PITCH_CAMERA_DOWN);
        addKeyMapping(Setting.PITCH_CAMERA_UP);

        addKeyMapping(Setting.ROLL_CAMERA_LEFT);
        addKeyMapping(Setting.ROLL_CAMERA_RIGHT);

        addKeyMapping(Setting.USE_ATTACK);

        addKeyMapping(Setting.ISOMETRIC_CAMERA);
        addKeyMapping(Setting.TOP_DOWN_CAMERA);
        addKeyMapping(Setting.OBLIQUE_CAMERA);
        addKeyMapping(Setting.SPEED_SCROLL);

        inputManager.addMapping(SPECIAL_KEY_ALT, new KeyTrigger(KeyInput.KEY_LMENU), new KeyTrigger(KeyInput.KEY_RMENU));
        inputManager.addMapping(SPECIAL_KEY_CONTROL, new KeyTrigger(KeyInput.KEY_LCONTROL), new KeyTrigger(KeyInput.KEY_RCONTROL));
        inputManager.addMapping(SPECIAL_KEY_SHIFT, new KeyTrigger(KeyInput.KEY_LSHIFT), new KeyTrigger(KeyInput.KEY_RSHIFT));
        // Extra
        inputManager.addMapping(CAMERA_MOUSE_ZOOM_IN, new MouseAxisTrigger(MouseInput.AXIS_WHEEL, false));
        inputManager.addMapping(CAMERA_MOUSE_ZOOM_OUT, new MouseAxisTrigger(MouseInput.AXIS_WHEEL, true));

        // Fixed keys without modifier: Del / Page Down rotate, Home / End zoom
        inputManager.addMapping(CAMERA_KEY_ROTATE_LEFT, new KeyTrigger(KeyInput.KEY_DELETE));
        inputManager.addMapping(CAMERA_KEY_ROTATE_RIGHT, new KeyTrigger(KeyInput.KEY_NEXT));
        inputManager.addMapping(CAMERA_KEY_ZOOM_IN, new KeyTrigger(KeyInput.KEY_HOME));
        inputManager.addMapping(CAMERA_KEY_ZOOM_OUT, new KeyTrigger(KeyInput.KEY_END));

        // Hold the middle mouse button and drag horizontally to rotate
        inputManager.addMapping(CAMERA_MOUSE_ROTATE, new MouseButtonTrigger(MouseInput.BUTTON_MIDDLE));
        inputManager.addMapping(CAMERA_MOUSE_ROTATE_LEFT, new MouseAxisTrigger(MouseInput.AXIS_X, true));
        inputManager.addMapping(CAMERA_MOUSE_ROTATE_RIGHT, new MouseAxisTrigger(MouseInput.AXIS_X, false));
        inputManager.addMapping(CAMERA_MOUSE_PITCH_UP, new MouseAxisTrigger(MouseInput.AXIS_Y, false));
        inputManager.addMapping(CAMERA_MOUSE_PITCH_DOWN, new MouseAxisTrigger(MouseInput.AXIS_Y, true));

        inputManager.addListener(this, MAPPINGS);
    }

    private void unregisterInput() {
        mouseRotating = false;
        for (String s : MAPPINGS) {
            inputManager.deleteMapping(s);
        }

        inputManager.removeListener(this);
    }

    /**
     * Skips a scripted camera move, like Space or Esc do in DK II (0x405010): a running camera path, else a
     * glide, else an orbit. The speech is cut off too.
     *
     * @return {@code true} if there was something to skip and the key is used up
     */
    public boolean skipScriptedCamera() {
        Cinematic transition = stateManager.getState(Cinematic.class);
        PlayerCameraControl glide = container.getControl(PlayerCameraControl.class);
        PlayerCameraRotateControl orbit = container.getControl(PlayerCameraRotateControl.class);
        if (transition == null && glide == null && orbit == null) {
            return false;
        }
        stateManager.getState(SoundState.class).stopSpeech();
        if (transition != null) {
            transition.stop();
        } else if (glide != null) {
            glide.finish();
        } else {
            orbit.finish();
        }
        return true;
    }

    @Override
    public void onAction(String name, boolean isPressed, float tpf) {
        if (!isEnabled()) {
            return;
        }

        if (name.equals(Setting.USE_ATTACK.name())) {
            if (isPressed) {
                skipScriptedCamera();
            }
            return;
        }

        if (isPressed && isCameraInputAllowed()) {
            if (name.equals(Setting.ISOMETRIC_CAMERA.name())) {
                setCameraMode(Thing.Camera.CameraMode.GAME);
                return;
            } else if (name.equals(Setting.TOP_DOWN_CAMERA.name())) {
                setCameraMode(Thing.Camera.CameraMode.OVERHEAD);
                return;
            } else if (name.equals(Setting.OBLIQUE_CAMERA.name())) {
                setCameraMode(Thing.Camera.CameraMode.FAR);
                return;
            }
        }

        if (name.equals(Setting.SPEED_SCROLL.name())) {
            speedScroll = isPressed;
        }

        switch (name) {
            case CAMERA_MOUSE_ROTATE:
                mouseRotating = isPressed;
                break;

            case SPECIAL_KEY_CONTROL:
                if (isPressed) {
                    keys.add(KeyInput.KEY_LCONTROL);
                    keys.add(KeyInput.KEY_RCONTROL);
                } else {
                    keys.remove(KeyInput.KEY_LCONTROL);
                    keys.remove(KeyInput.KEY_RCONTROL);
                }
                break;

            case SPECIAL_KEY_ALT:
                if (isPressed) {
                    keys.add(KeyInput.KEY_LMENU);
                    keys.add(KeyInput.KEY_RMENU);
                } else {
                    keys.remove(KeyInput.KEY_LMENU);
                    keys.remove(KeyInput.KEY_RMENU);
                }
                break;

            case SPECIAL_KEY_SHIFT:
                if (isPressed) {
                    keys.add(KeyInput.KEY_LSHIFT);
                    keys.add(KeyInput.KEY_RSHIFT);
                } else {
                    keys.remove(KeyInput.KEY_LSHIFT);
                    keys.remove(KeyInput.KEY_RSHIFT);
                }
                break;
        }
    }

    @Override
    public void onAnalog(String name, float value, float tpf) {
        if (!isEnabled() || !isCameraInputAllowed()) {
            return;
        }

        if (name.startsWith("CAMERA_KEY_")) {
            // With Ctrl the keys tilt (Home / End) and roll (Del / Page Down) instead
            boolean ctrl = keys.contains(KeyInput.KEY_LCONTROL);
            switch (name) {
                case CAMERA_KEY_ROTATE_LEFT:
                    if (ctrl) {
                        camera.rollFree(-value * ROTATION_SPEED);
                    } else {
                        camera.rotateAround(-value * ROTATION_SPEED);
                    }
                    break;
                case CAMERA_KEY_ROTATE_RIGHT:
                    if (ctrl) {
                        camera.rollFree(value * ROTATION_SPEED);
                    } else {
                        camera.rotateAround(value * ROTATION_SPEED);
                    }
                    break;
                case CAMERA_KEY_ZOOM_IN:
                    if (ctrl) {
                        camera.pitchAround(value * ROTATION_SPEED);
                    } else {
                        camera.zoom(value * ZOOM_SPEED);
                    }
                    break;
                case CAMERA_KEY_ZOOM_OUT:
                    if (ctrl) {
                        camera.pitchAround(-value * ROTATION_SPEED);
                    } else {
                        camera.zoom(-value * ZOOM_SPEED);
                    }
                    break;
            }
        } else if (isFixedCameraKey(name)) {
            // Handled by the CAMERA_KEY_ mappings above
            return;
        } else if (name.equals(CAMERA_MOUSE_ROTATE_LEFT) || name.equals(CAMERA_MOUSE_ROTATE_RIGHT)) {
            // Shift locks the drag to pitching only
            if (mouseRotating && !keys.contains(KeyInput.KEY_LSHIFT)) {
                float angle = value * Main.getUserSettings().getFloat(Setting.MOUSE_SENSITIVITY) * 2f;
                camera.rotateAround(name.equals(CAMERA_MOUSE_ROTATE_LEFT) ? -angle : angle);
            }
        } else if (name.equals(CAMERA_MOUSE_PITCH_UP) || name.equals(CAMERA_MOUSE_PITCH_DOWN)) {
            // Ctrl locks the drag to rotating only
            if (mouseRotating && !keys.contains(KeyInput.KEY_LCONTROL)) {
                float angle = value * Main.getUserSettings().getFloat(Setting.MOUSE_SENSITIVITY) * 2f;
                if (Main.getUserSettings().getBoolean(Setting.MOUSE_INVERT)) {
                    angle = -angle;
                }
                camera.pitchAround(name.equals(CAMERA_MOUSE_PITCH_UP) ? -angle : angle);
            }
        } else if (name.equals(CAMERA_MOUSE_ZOOM_IN) || isCombinationPressed(name, Setting.CAMERA_ZOOM_IN)) {
            if (name.equals(CAMERA_MOUSE_ZOOM_IN)) {
                value = Main.getUserSettings().getFloat(Setting.MOUSE_SENSITIVITY) * ZOOM_MOUSE;
                if (Main.getUserSettings().getBoolean(Setting.MOUSE_INVERT)) {
                    value = -value;
                }
            }
            camera.zoom(value * ZOOM_SPEED);

        } else if (name.equals(CAMERA_MOUSE_ZOOM_OUT) || isCombinationPressed(name, Setting.CAMERA_ZOOM_OUT)) {
            if (name.equals(CAMERA_MOUSE_ZOOM_OUT)) {
                value = Main.getUserSettings().getFloat(Setting.MOUSE_SENSITIVITY) * ZOOM_MOUSE;
                if (Main.getUserSettings().getBoolean(Setting.MOUSE_INVERT)) {
                    value = -value;
                }
            }
            camera.zoom(-value * ZOOM_SPEED);

        } else if (isScrollKeyPressed(name, Setting.CAMERA_UP)) {
            camera.move(0, value * getScrollKeySpeed());
        } else if (isScrollKeyPressed(name, Setting.CAMERA_DOWN)) {
            camera.move(0, -value * getScrollKeySpeed());
        } else if (isScrollKeyPressed(name, Setting.CAMERA_LEFT)) {
            camera.move(value * getScrollKeySpeed(), 0);
        } else if (isScrollKeyPressed(name, Setting.CAMERA_RIGHT)) {
            camera.move(-value * getScrollKeySpeed(), 0);
        } else if (isCombinationPressed(name, Setting.CAMERA_ROTATE_LEFT)) {
            camera.rotateAround(-value * ROTATION_SPEED);
        } else if (isCombinationPressed(name, Setting.CAMERA_ROTATE_RIGHT)) {
            camera.rotateAround(value * ROTATION_SPEED);
        } else if (isCombinationPressed(name, Setting.YAW_CAMERA_LEFT)) {
            camera.rotateAround(-value * ROTATION_SPEED);
        } else if (isCombinationPressed(name, Setting.YAW_CAMERA_RIGHT)) {
            camera.rotateAround(value * ROTATION_SPEED);
        } else if (isCombinationPressed(name, Setting.PITCH_CAMERA_UP)) {
            camera.pitch(-value * ROTATION_SPEED);
        } else if (isCombinationPressed(name, Setting.PITCH_CAMERA_DOWN)) {
            camera.pitch(value * ROTATION_SPEED);
        } else if (isCombinationPressed(name, Setting.ROLL_CAMERA_LEFT)) {
            camera.roll(-value * ROTATION_SPEED);
        } else if (isCombinationPressed(name, Setting.ROLL_CAMERA_RIGHT)) {
            camera.roll(value * ROTATION_SPEED);
        }
    }

    /**
     * The pitch / roll / yaw settings default to Ctrl + Home / End / Del / Page
     * Down, which now do something else. Skip those so they don't act twice.
     */
    private static boolean isFixedCameraKey(String name) {
        for (Setting s : new Setting[]{Setting.PITCH_CAMERA_UP, Setting.PITCH_CAMERA_DOWN,
            Setting.ROLL_CAMERA_LEFT, Setting.ROLL_CAMERA_RIGHT,
            Setting.YAW_CAMERA_LEFT, Setting.YAW_CAMERA_RIGHT}) {
            if (name.equals(s.name())) {
                int key = Main.getUserSettings().getInteger(s);
                return key == KeyInput.KEY_HOME || key == KeyInput.KEY_END
                        || key == KeyInput.KEY_DELETE || key == KeyInput.KEY_NEXT;
            }
        }
        return false;
    }

    /**
     * The speed scroll key, Shift by default, doesn't stop the scroll keys like
     * the other special keys do, it speeds them up
     */
    private boolean isScrollKeyPressed(String name, Setting s) {
        return isCombinationPressed(name, s) || speedScroll && name.equals(s.name()) && getSpeedScrollKeys().containsAll(keys);
    }

    /**
     * The special keys held down while the speed scroll key is, both of the
     * pair when it is bound to Shift, Ctrl or Alt, and none for another key
     */
    private static Set<Integer> getSpeedScrollKeys() {
        int key = Main.getUserSettings().getInteger(Setting.SPEED_SCROLL);
        for (Set<Integer> pair : SPECIAL_KEY_PAIRS) {
            if (pair.contains(key)) {
                return pair;
            }
        }
        return Set.of();
    }

    /**
     * Like DK II, the scroll keys move the view 8 times as fast while the speed
     * scroll key is held (0x442140). Scrolling at the screen edges is never
     * sped up (0x406DF0).
     */
    private float getScrollKeySpeed() {
        return speedScroll ? getMoveSpeed() * SPEED_SCROLL_FACTOR : getMoveSpeed();
    }

    private boolean isCombinationPressed(String name, Setting s) {
        if (name.equals(s.name())) {
            // FIXME use user settings
            if (s.getSpecialKey() == null && keys.isEmpty()) {
                return true;
            } else if (keys.contains(s.getSpecialKey())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isPauseable() {
        return false;
    }
}
