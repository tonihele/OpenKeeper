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

import com.jme3.app.state.AppStateManager;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.data.ActionPoint;
import toniarts.openkeeper.game.data.Settings.Setting;
import toniarts.openkeeper.game.state.GameClientState;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The player camera state on a headless application: the camera of the
 * level records, the key and mouse controls and the edge scrolling
 */
class PlayerCameraStateTest {

    private static final float DELTA = 1e-3f;

    private HeadlessApp headless;
    private AppStateManager stateManager;
    private PlayerCameraState state;
    private final List<Thing.Camera> records = new ArrayList<>();

    private static Thing.Camera record(Thing.Camera.CameraMode id, int pitch, float zoom, float zoomMin, float zoomMax,
            float lens) throws ReflectiveOperationException {
        Thing.Camera mode = new Thing.Camera();
        HeadlessApp.set(mode, "id", id);
        HeadlessApp.set(mode, "anglePitch", pitch);
        HeadlessApp.set(mode, "zoomValue", zoom);
        HeadlessApp.set(mode, "zoomValueMin", zoomMin);
        HeadlessApp.set(mode, "zoomValueMax", zoomMax);
        HeadlessApp.set(mode, "lensValue", lens);
        HeadlessApp.set(mode, "position", new javax.vecmath.Vector3f(0, 0, 1));
        HeadlessApp.set(mode, "flags", EnumSet.noneOf(Thing.Camera.CameraFlag.class));
        return mode;
    }

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        headless = new HeadlessApp();
        stateManager = headless.app().getStateManager();
        records.add(record(Thing.Camera.CameraMode.GAME, 220, 10f, 4f, 13f, 2f));
        records.add(record(Thing.Camera.CameraMode.OVERHEAD, 0, 6f, 4f, 13f, 2f));
        records.add(record(Thing.Camera.CameraMode.FAR, 240, 29f, 4f, 52f, 10f));

        GameMap map = new GameMap(40, 30);
        IKwdFile kwd = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getMap" -> map;
                    case "getThings" -> args[0] == Thing.Camera.class ? records : List.of();
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
        // The game client state is only asked for the level data
        GameClientState client = allocate(GameClientState.class);
        HeadlessApp.set(client, "kwdFile", kwd);
        @SuppressWarnings("unchecked")
        Collection<Object> states = (Collection<Object>) HeadlessApp.get(AppStateManager.class, stateManager, "states");
        states.add(client);

        Player player = new Player();
        HeadlessApp.set(player, "startingCameraX", 10);
        HeadlessApp.set(player, "startingCameraY", 12);
        state = new PlayerCameraState(player);
        state.initialize(stateManager, headless.app());
        // The dummy mouse sits in the corner of the window, which scrolls the view, only the edge tests want that
        headless.app().getInputManager().setCursorVisible(false);
    }

    @AfterEach
    void tearDown() {
        headless.close();
    }

    private static <T> T allocate(Class<T> type) throws ReflectiveOperationException {
        java.lang.reflect.Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Object unsafe = field.get(null);
        return type.cast(unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, type));
    }

    private float height() {
        return headless.app().getCamera().getLocation().y;
    }

    @Test
    void startsLookingAtTheStartingPositionOfThePlayer() {
        PlayerCamera camera = state.getCamera();

        assertNotNull(camera);
        assertEquals(10f, camera.getLookAt().x, DELTA);
        assertEquals(12f, camera.getLookAt().z, DELTA);
        assertEquals(new com.jme3.math.Vector2f(40, 30), camera.getLimit());
        assertFalse(state.isPauseable());
    }

    @Test
    void theLastRecordOfAModeWins() throws ReflectiveOperationException {
        records.add(record(Thing.Camera.CameraMode.OVERHEAD, 0, 9f, 4f, 13f, 2f));
        state.onAction(Setting.TOP_DOWN_CAMERA.name(), true, 0f);
        state.update(10f);

        assertEquals(-1f, headless.app().getCamera().getDirection().y, DELTA);
    }

    @Test
    void theCameraModeKeysSwitchTheCamera() {
        state.onAction(Setting.TOP_DOWN_CAMERA.name(), true, 0f);
        state.update(10f);
        assertEquals(-1f, headless.app().getCamera().getDirection().y, DELTA);

        state.onAction(Setting.OBLIQUE_CAMERA.name(), true, 0f);
        state.update(10f);
        float far = height();
        assertNotEquals(-1f, headless.app().getCamera().getDirection().y, DELTA);

        state.onAction(Setting.ISOMETRIC_CAMERA.name(), true, 0f);
        state.update(10f);
        assertTrue(height() < far);
    }

    @Test
    void releasingTheCameraModeKeyDoesNothing() {
        float before = height();

        state.onAction(Setting.TOP_DOWN_CAMERA.name(), false, 0f);
        state.update(10f);

        assertEquals(before, height(), DELTA);
    }

    @Test
    void aModeWithoutARecordIsIgnored() {
        records.removeIf(r -> r.getId() == Thing.Camera.CameraMode.OVERHEAD);
        float before = height();

        state.onAction(Setting.TOP_DOWN_CAMERA.name(), true, 0f);
        state.update(10f);

        assertEquals(before, height(), DELTA);
    }

    @Test
    void zoomKeysMoveTheCameraCloserAndAway() {
        float start = height();

        state.onAnalog("CAMERA_KEY_ZOOM_IN", 0.1f, 0.1f);
        state.update(10f);
        float closer = height();
        state.onAnalog("CAMERA_KEY_ZOOM_OUT", 0.1f, 0.1f);
        state.update(10f);

        assertTrue(closer < start);
        assertTrue(height() > closer);
    }

    @Test
    void mouseWheelZoomsAndTheInvertedSettingIsFollowed() {
        float start = height();

        state.onAnalog("CAMERA_MOUSE_ZOOM_IN", 1f, 0.1f);
        state.update(10f);
        float closer = height();
        state.onAnalog("CAMERA_MOUSE_ZOOM_OUT", 1f, 0.1f);
        state.update(10f);

        assertTrue(closer < start);
        assertEquals(start, height(), 0.05f);
    }

    @Test
    void zoomSettingKeysAreRespected() {
        state.onAction("SPECIAL_KEY_CONTROL", true, 0f);
        float start = height();

        state.onAnalog(Setting.CAMERA_ZOOM_IN.name(), 0.1f, 0.1f);
        state.update(10f);
        float closer = height();
        state.onAnalog(Setting.CAMERA_ZOOM_OUT.name(), 0.2f, 0.1f);
        state.update(10f);

        assertTrue(closer < start);
        assertTrue(height() > closer);
    }

    @Test
    void controlTurnsTheZoomKeysIntoTilting() {
        state.onAction("SPECIAL_KEY_CONTROL", true, 0f);
        float start = height();
        float pitch = headless.app().getCamera().getDirection().y;

        state.onAnalog("CAMERA_KEY_ZOOM_IN", 0.1f, 0.1f);
        state.update(10f);
        float pitched = headless.app().getCamera().getDirection().y;
        state.onAnalog("CAMERA_KEY_ZOOM_OUT", 0.1f, 0.1f);
        state.update(10f);

        assertNotEquals(pitch, pitched, 1e-5f);
        assertEquals(pitch, headless.app().getCamera().getDirection().y, 1e-3f);
        assertEquals(start, height(), 0.5f);
    }

    @Test
    void controlTurnsTheRotateKeysIntoRolling() {
        state.onAction("SPECIAL_KEY_CONTROL", true, 0f);
        Vector3f up = headless.app().getCamera().getUp().clone();

        state.onAnalog("CAMERA_KEY_ROTATE_LEFT", 0.1f, 0.1f);
        state.update(10f);
        Vector3f rolled = headless.app().getCamera().getUp().clone();
        state.onAnalog("CAMERA_KEY_ROTATE_RIGHT", 0.1f, 0.1f);
        state.update(10f);

        assertTrue(up.distance(rolled) > 1e-4f);
        assertTrue(up.distance(headless.app().getCamera().getUp()) < 1e-2f);
    }

    @Test
    void theRotateKeysTurnTheCameraAroundWhatItLooksAt() {
        Vector3f direction = headless.app().getCamera().getDirection().clone();
        Vector3f lookAt = state.getCamera().getLookAt().clone();

        state.onAnalog("CAMERA_KEY_ROTATE_LEFT", 0.1f, 0.1f);
        state.update(10f);
        Vector3f left = headless.app().getCamera().getDirection().clone();
        state.onAnalog("CAMERA_KEY_ROTATE_RIGHT", 0.2f, 0.1f);
        state.update(10f);

        assertTrue(direction.distance(left) > 1e-4f);
        assertTrue(left.distance(headless.app().getCamera().getDirection()) > 1e-4f);
        assertEquals(lookAt.x, state.getCamera().getLookAt().x, 1e-2f);
    }

    @Test
    void mouseDragRotatesOnlyWhileTheMiddleButtonIsHeld() {
        Vector3f direction = headless.app().getCamera().getDirection().clone();

        state.onAnalog("CAMERA_MOUSE_ROTATE_LEFT", 0.1f, 0.1f);
        state.update(0f);
        assertEquals(0f, direction.distance(headless.app().getCamera().getDirection()), 1e-5f);

        state.onAction("CAMERA_MOUSE_ROTATE", true, 0f);
        state.onAnalog("CAMERA_MOUSE_ROTATE_LEFT", 0.1f, 0.1f);
        state.update(10f);
        Vector3f turnedLeft = headless.app().getCamera().getDirection().clone();
        assertTrue(direction.distance(turnedLeft) > 1e-4f);

        state.onAnalog("CAMERA_MOUSE_ROTATE_RIGHT", 0.1f, 0.1f);
        state.update(10f);
        assertEquals(0f, direction.distance(headless.app().getCamera().getDirection()), 1e-2f);

        state.onAction("CAMERA_MOUSE_ROTATE", false, 0f);
        state.onAnalog("CAMERA_MOUSE_ROTATE_LEFT", 0.1f, 0.1f);
        state.update(0f);
        assertEquals(0f, direction.distance(headless.app().getCamera().getDirection()), 1e-2f);
    }

    @Test
    void shiftLocksTheMouseDragToPitchingAndControlToRotating() {
        state.onAction("CAMERA_MOUSE_ROTATE", true, 0f);
        Vector3f direction = headless.app().getCamera().getDirection().clone();

        state.onAction("SPECIAL_KEY_SHIFT", true, 0f);
        state.onAnalog("CAMERA_MOUSE_ROTATE_LEFT", 0.1f, 0.1f);
        state.update(0f);
        assertEquals(0f, direction.distance(headless.app().getCamera().getDirection()), 1e-5f);
        state.onAnalog("CAMERA_MOUSE_PITCH_UP", 0.1f, 0.1f);
        state.update(0f);
        assertTrue(direction.distance(headless.app().getCamera().getDirection()) > 1e-4f);
        state.onAction("SPECIAL_KEY_SHIFT", false, 0f);
        state.onAnalog("CAMERA_MOUSE_PITCH_DOWN", 0.1f, 0.1f);
        state.update(0f);
        assertEquals(0f, direction.distance(headless.app().getCamera().getDirection()), 1e-2f);

        state.onAction("SPECIAL_KEY_CONTROL", true, 0f);
        state.onAnalog("CAMERA_MOUSE_PITCH_UP", 0.1f, 0.1f);
        state.update(0f);
        assertEquals(0f, direction.distance(headless.app().getCamera().getDirection()), 1e-2f);
        state.onAction("SPECIAL_KEY_CONTROL", false, 0f);
    }

    @Test
    void altIsRememberedAsAPressedKey() {
        state.onAction("SPECIAL_KEY_ALT", true, 0f);
        state.onAction("SPECIAL_KEY_ALT", false, 0f);
        state.onAction("SPECIAL_KEY_CONTROL", false, 0f);
        state.onAction("SPECIAL_KEY_SHIFT", false, 0f);

        // The unmodified scroll keys work again after releasing every special key
        Vector3f lookAt = state.getCamera().getLookAt().clone();
        state.onAnalog(Setting.CAMERA_UP.name(), 0.1f, 0.1f);
        state.update(0f);
        assertNotEquals(lookAt.z, state.getCamera().getLookAt().z, 1e-5f);
    }

    @Test
    void theSettingRotateYawAndRollKeysNeedControl() {
        // The scroll keys on Ctrl + A and D rotate, nothing happens without Ctrl
        Vector3f direction = headless.app().getCamera().getDirection().clone();
        state.onAnalog(Setting.CAMERA_ROTATE_LEFT.name(), 0.1f, 0.1f);
        assertEquals(0f, direction.distance(headless.app().getCamera().getDirection()), 1e-6f);
        state.onAction("SPECIAL_KEY_CONTROL", true, 0f);

        for (Setting s : new Setting[]{Setting.CAMERA_ROTATE_LEFT, Setting.CAMERA_ROTATE_RIGHT, Setting.YAW_CAMERA_LEFT}) {
            Vector3f before = headless.app().getCamera().getDirection().clone();
            state.onAnalog(s.name(), 0.1f, 0.1f);
            assertTrue(before.distance(headless.app().getCamera().getDirection()) > 1e-5f, s.name());
        }
        // Page Down is one of the fixed keys, it is skipped
        Vector3f yawn = headless.app().getCamera().getDirection().clone();
        state.onAnalog(Setting.YAW_CAMERA_RIGHT.name(), 0.1f, 0.1f);
        assertEquals(0f, yawn.distance(headless.app().getCamera().getDirection()), 1e-6f);
        Vector3f up = headless.app().getCamera().getUp().clone();
        state.onAnalog(Setting.ROLL_CAMERA_LEFT.name(), 0.1f, 0.1f);
        state.onAnalog(Setting.ROLL_CAMERA_RIGHT.name(), 0.1f, 0.1f);
        state.onAnalog(Setting.ROLL_CAMERA_RIGHT.name(), 0.1f, 0.1f);
        assertTrue(up.distance(headless.app().getCamera().getUp()) > 1e-5f);
        Vector3f dir = headless.app().getCamera().getDirection().clone();
        state.onAnalog(Setting.PITCH_CAMERA_UP.name(), 0.1f, 0.1f);
        state.onAnalog(Setting.PITCH_CAMERA_DOWN.name(), 0.1f, 0.1f);
        assertEquals(0f, dir.distance(headless.app().getCamera().getDirection()), 1e-5f);
    }

    @Test
    void theCameraDoesNotReactWhileDisabled() {
        state.setEnabled(false);
        float before = height();

        state.onAnalog("CAMERA_KEY_ZOOM_IN", 1f, 1f);
        state.onAction(Setting.TOP_DOWN_CAMERA.name(), true, 0f);
        state.update(10f);

        assertEquals(before, height(), DELTA);

        state.setEnabled(true);
        state.onAnalog("CAMERA_KEY_ZOOM_IN", 0.1f, 0.1f);
        state.update(10f);
        assertTrue(height() < before);
    }

    @Test
    void attackKeyWithoutATransitionDoesNothing() {
        state.onAction(Setting.USE_ATTACK.name(), true, 0f);
        state.onAction(Setting.USE_ATTACK.name(), false, 0f);

        assertTrue(state.isEnabled());
    }

    @Test
    void theCameraCanBeStoredAndRestored() {
        com.jme3.renderer.Camera cam = headless.app().getCamera();
        state.cameraStore();
        Vector3f location = cam.getLocation().clone();

        cam.setLocation(new Vector3f(1, 2, 3));
        state.cameraRestore();

        assertEquals(0f, location.distance(cam.getLocation()), 1e-5f);
    }

    @Test
    void lookAtTakesPointsActionPointsSpatialsAndVectors() throws ReflectiveOperationException {
        state.setCameraLookAt(new Vector3f(5.5f, 0f, 7.5f));
        state.update(0f);
        assertEquals(5.5f, state.getCamera().getLookAt().x, DELTA);
        assertEquals(7.5f, state.getCamera().getLookAt().z, DELTA);

        state.setCameraLookAt(new Point(10, 12));
        assertEquals(10f, state.getCamera().getLookAt().x, 1f);
        assertEquals(12f, state.getCamera().getLookAt().z, 1f);

        Node node = new Node();
        node.setLocalTranslation(3.5f, 0f, 4.5f);
        state.setCameraLookAt(node);
        assertEquals(3.5f, state.getCamera().getLookAt().x, DELTA);

        Thing.ActionPoint thing = new Thing.ActionPoint();
        HeadlessApp.set(thing, "startX", 2);
        HeadlessApp.set(thing, "startY", 3);
        HeadlessApp.set(thing, "endX", 4);
        HeadlessApp.set(thing, "endY", 5);
        HeadlessApp.set(thing, "flags", EnumSet.noneOf(Thing.ActionPoint.ActionPointFlag.class));
        state.setCameraLookAt(new ActionPoint(thing));
        assertEquals(WorldUtils.ActionPointToVector3f(new ActionPoint(thing)).x, state.getCamera().getLookAt().x, DELTA);
    }

    @Test
    void theCursorAtTheScreenEdgeScrollsTheView() {
        headless.app().getInputManager().setCursorVisible(true);
        Vector3f start = state.getCamera().getLookAt().clone();

        state.update(0.5f);

        assertTrue(state.getCamera().getLookAt().distance(start) > 0f);
    }

    @Test
    void aHiddenCursorOrOneOutsideTheWindowDoesNotScroll() {
        headless.app().getInputManager().setCursorVisible(false);
        Vector3f start = state.getCamera().getLookAt().clone();

        state.update(0.5f);

        assertEquals(0f, state.getCamera().getLookAt().distance(start), 1e-4f);
    }

    @Test
    void cleaningUpRemovesTheInput() {
        state.cleanup();

        assertFalse(headless.app().getInputManager().hasMapping(Setting.CAMERA_UP.name()));
    }
}
