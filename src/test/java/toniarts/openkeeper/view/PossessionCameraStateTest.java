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
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.PossessedMovement;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.data.Settings.Setting;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.game.state.GameClientState;
import toniarts.openkeeper.tools.convert.map.ArtResource.ArtResourceType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.MapViewFixtures;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.view.map.construction.SyntheticModels;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The first person view of a possessed creature on a headless application: the camera sits in the eyes of the
 * creature, looks around with the mouse and tells the server where the keys want to go
 */
class PossessionCameraStateTest {

    private static final short CREATURE = 3;
    private static final java.util.concurrent.atomic.AtomicInteger COUNTER = new java.util.concurrent.atomic.AtomicInteger();

    private record Sent(Vector2f direction, float rotation, float pitch, byte speedMode) {
    }

    private final Map<String, Object> things = new HashMap<>();
    private final List<Sent> sent = new ArrayList<>();
    private final String prefix = "P" + COUNTER.incrementAndGet() + "_";

    private HeadlessApp headless;
    private DefaultEntityData entities;
    private Node rootNode;
    private PlayerEntityViewState entityView;
    private PossessionCameraState state;
    private EntityId creature;

    private static void set(Object target, String field, Object value) {
        try {
            HeadlessApp.set(target, field, value);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        headless = new HeadlessApp();
        AppStateManager stateManager = headless.app().getStateManager();
        entities = new DefaultEntityData();
        rootNode = new Node("root");

        Creature imp = MapViewFixtures.creature("Imp");
        set(imp, "flags", EnumSet.noneOf(Creature.CreatureFlag.class));
        set(imp.getAttributes(), "eyeHeight", 0.5f);
        set(imp.getAttributes(), "speed", 2f);
        things.put("getCreature" + CREATURE, imp);
        things.put("getGameLevel", ShotFixtures.gameLevel(20));
        things.put("getObject5", GameObjectFixtures.gameObject((short) 5, MapViewFixtures.resource(prefix + "Chest", ArtResourceType.MESH)));
        IKwdFile kwd = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (p, m, a) -> switch (m.getName()) {
                    case "hashCode" -> System.identityHashCode(p);
                    case "equals" -> p == a[0];
                    default -> things.get(m.getName() + (a == null ? "" : a[0]));
                });
        entityView = new PlayerEntityViewState(kwd, SyntheticModels.assets(), entities, (short) 1, null, rootNode);
        entityView.initialize(stateManager, headless.app());

        creature = entities.createEntity();
        entities.setComponents(creature, new Position(0, new Vector3f(10, 0, 12)),
                new CreatureViewState(CREATURE, 0, Creature.AnimationType.IDLE_1), new Owner((short) 1, (short) 1));
        entityView.update(0f);
        rootNode.updateGeometricState();

        GameSessionClientService service = (GameSessionClientService) Proxy.newProxyInstance(
                GameSessionClientService.class.getClassLoader(), new Class<?>[]{GameSessionClientService.class},
                (p, m, a) -> {
                    if (m.getName().equals("setPossessedMovement")) {
                        sent.add(new Sent(((Vector2f) a[0]).clone(), (float) a[1], (float) a[2], (byte) a[3]));
                    }
                    return null;
                });
        GameClientState client = allocate(GameClientState.class);
        HeadlessApp.set(client, "playerModelViewState", entityView);
        HeadlessApp.set(client, "gameClientService", service);
        @SuppressWarnings("unchecked")
        Collection<Object> states = (Collection<Object>) HeadlessApp.get(AppStateManager.class, stateManager, "states");
        states.add(client);

        state = new PossessionCameraState(false);
        state.initialize(stateManager, headless.app());
    }

    @AfterEach
    void tearDown() {
        if (state.isInitialized()) {
            state.cleanup();
        }
        entityView.cleanup();
        entities.close();
        headless.close();
    }

    private static <T> T allocate(Class<T> type) throws ReflectiveOperationException {
        java.lang.reflect.Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Object unsafe = field.get(null);
        return type.cast(unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, type));
    }

    private void possess() {
        state.setTarget(creature);
        state.setEnabled(true);
    }

    private Vector3f camera() {
        return headless.app().getCamera().getLocation();
    }

    @Test
    void thePossessedCreatureIsHiddenAndTheCameraSitsInItsEyes() {
        possess();

        Spatial model = entityView.getEntitySpatial(creature);
        assertEquals(Spatial.CullHint.Always, model.getCullHint());
        assertEquals(10f, camera().x, 1e-3f);
        assertEquals(12f, camera().z, 1e-3f);
        assertTrue(camera().y >= 0.5f - 1e-3f);

        state.setEnabled(false);
        assertNotEquals(Spatial.CullHint.Always, model.getCullHint());
        assertFalse(state.isPauseable());
    }

    @Test
    void theCameraFollowsTheCreature() {
        possess();

        entities.setComponent(creature, new Position(0, new Vector3f(14, 0, 9)));
        entityView.update(0f);
        rootNode.updateGeometricState();
        state.update(0.05f);

        assertEquals(14f, camera().x, 1e-3f);
        assertEquals(9f, camera().z, 1e-3f);
    }

    @Test
    void theMovementKeysSendTheDirectionOnlyWhenItChanges() {
        possess();
        Vector3f direction = headless.app().getCamera().getDirection();

        state.onAction("POSSESSION_" + Setting.CAMERA_UP.name(), true, 0f);
        state.update(0.05f);
        state.update(0.05f);

        assertEquals(1, sent.size());
        Vector2f forward = new Vector2f(direction.x, direction.z).normalizeLocal();
        assertEquals(forward.x, sent.get(0).direction().x, 1e-3f);
        assertEquals(forward.y, sent.get(0).direction().y, 1e-3f);
        assertEquals(PossessedMovement.SPEED_WALK, sent.get(0).speedMode());

        state.onAction("POSSESSION_" + Setting.CAMERA_UP.name(), false, 0f);
        state.update(0.05f);
        assertEquals(2, sent.size());
        assertEquals(0f, sent.get(1).direction().length(), 1e-6f);
    }

    @Test
    void backwardLeftAndRightMakeTheirOwnDirections() {
        possess();

        state.onAction("POSSESSION_" + Setting.CAMERA_DOWN.name(), true, 0f);
        state.update(0.05f);
        Vector2f back = sent.get(sent.size() - 1).direction();
        state.onAction("POSSESSION_" + Setting.CAMERA_DOWN.name(), false, 0f);
        state.onAction("POSSESSION_" + Setting.CAMERA_LEFT.name(), true, 0f);
        state.update(0.05f);
        Vector2f left = sent.get(sent.size() - 1).direction();
        state.onAction("POSSESSION_" + Setting.CAMERA_LEFT.name(), false, 0f);
        state.onAction("POSSESSION_" + Setting.CAMERA_RIGHT.name(), true, 0f);
        state.update(0.05f);
        Vector2f right = sent.get(sent.size() - 1).direction();

        assertEquals(1f, back.length(), 1e-3f);
        assertEquals(1f, left.length(), 1e-3f);
        assertEquals(-1f, right.dot(left), 1e-3f);
        assertEquals(0f, back.dot(left), 1e-3f);
    }

    @Test
    void diagonalMovementIsNormalised() {
        possess();

        state.onAction("POSSESSION_" + Setting.CAMERA_UP.name(), true, 0f);
        state.onAction("POSSESSION_" + Setting.CAMERA_RIGHT.name(), true, 0f);
        state.update(0.05f);

        assertEquals(1f, sent.get(0).direction().length(), 1e-3f);
    }

    @Test
    void runAndCreepChangeTheSpeedMode() {
        possess();

        state.onAction(Setting.POSSESSED_RUN.name(), true, 0f);
        state.update(0.05f);
        assertEquals(PossessedMovement.SPEED_RUN, sent.get(sent.size() - 1).speedMode());
        state.onAction(Setting.POSSESSED_RUN.name(), false, 0f);
        state.onAction(Setting.POSSESSED_CREEP.name(), true, 0f);
        state.update(0.05f);
        assertEquals(PossessedMovement.SPEED_CREEP, sent.get(sent.size() - 1).speedMode());
        state.onAction(Setting.POSSESSED_CREEP.name(), false, 0f);
        state.update(0.05f);
        assertEquals(PossessedMovement.SPEED_WALK, sent.get(sent.size() - 1).speedMode());
    }

    @Test
    void lookingAroundTurnsTheCameraAndTheNewFacingIsSentAfterTheInterval() {
        possess();
        Vector3f before = headless.app().getCamera().getDirection().clone();
        state.update(0.05f);
        sent.clear();

        state.onAnalog("CAMERA_VIEW_LEFT", 0.5f, 0.05f);
        state.update(0.01f);
        assertTrue(sent.isEmpty(), "facing updates wait for the interval");
        state.update(0.2f);

        assertTrue(before.distance(headless.app().getCamera().getDirection()) > 1e-3f);
        assertEquals(1, sent.size());
        assertEquals(PossessedMovement.SPEED_WALK, sent.get(0).speedMode());

        Vector3f turned = headless.app().getCamera().getDirection().clone();
        state.onAnalog("CAMERA_VIEW_RIGHT", 0.5f, 0.05f);
        assertTrue(turned.distance(headless.app().getCamera().getDirection()) > 1e-3f);
        Vector3f level = headless.app().getCamera().getDirection().clone();
        state.onAnalog("CAMERA_VIEW_UP", 0.1f, 0.05f);
        assertNotEquals(level.y, headless.app().getCamera().getDirection().y, 1e-4f);
        state.onAnalog("CAMERA_VIEW_DOWN", 0.1f, 0.05f);
        assertEquals(level.y, headless.app().getCamera().getDirection().y, 1e-3f);
    }

    @Test
    void nothingMovesWhileDisabledOrWithoutATarget() {
        state.onAction("POSSESSION_" + Setting.CAMERA_UP.name(), true, 0f);
        state.onAnalog("CAMERA_VIEW_LEFT", 0.5f, 0.05f);
        state.update(0.05f);
        assertTrue(sent.isEmpty());

        state.setEnabled(true);
        state.onAnalog("CAMERA_VIEW_LEFT", 0.5f, 0.05f);
        state.update(0.05f);
        assertTrue(sent.isEmpty());
    }

    @Test
    void aTargetThatIsNoCreatureIsRefused() {
        EntityId chest = entities.createEntity();
        entities.setComponents(chest, new Position(0, new Vector3f(2, 0, 2)),
                new ObjectViewState((short) 5, null, ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true));
        entityView.update(0f);

        state.setTarget(chest);
        state.setEnabled(true);
        state.update(0.05f);

        assertTrue(sent.isEmpty());
        state.setTarget(null);
        state.setTarget(entities.createEntity());
    }

    @Test
    void leavingPossessionStopsTheKeys() {
        possess();
        state.onAction("POSSESSION_" + Setting.CAMERA_UP.name(), true, 0f);
        state.setEnabled(false);
        state.setEnabled(true);
        sent.clear();

        state.update(0.05f);

        assertTrue(sent.isEmpty() || sent.get(0).direction().length() == 0f);
    }

    @Test
    void cleaningUpRemovesTheMappings() {
        possess();
        assertTrue(headless.app().getInputManager().hasMapping("CAMERA_VIEW_LEFT"));

        state.cleanup();

        assertFalse(headless.app().getInputManager().hasMapping("CAMERA_VIEW_LEFT"));
    }
}
