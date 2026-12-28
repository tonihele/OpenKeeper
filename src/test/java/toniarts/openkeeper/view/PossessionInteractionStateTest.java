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
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.RawInputListener;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.input.event.MouseButtonEvent;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.math.Vector3f;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.Renderer;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.game.state.PlayerFixture;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.tools.convert.map.Thing;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Possessing a creature, with the possession of the player state of a
 * headless game: the camera flies into the creature and out of it, the
 * attack and the end of the possession go to the server and the keys choose
 * the action
 */
class PossessionInteractionStateTest {

    private static final EntityId CREATURE = new EntityId(7);

    private PlayerFixture game;
    private AppStateManager stateManager;
    private PossessionInteractionState possession;
    private PossessionCameraState possessionCamera;
    private final List<String> server = new ArrayList<>();
    private final Node creatureParent = new Node("world");
    private Spatial creature;

    /** The entity view, only made, with the creature in it */
    static final class EntityView extends PlayerEntityViewState {

        Spatial creature;

        private EntityView() {
            super(null, null, null, (short) 0, null, null);
        }

        @Override
        public Spatial getEntitySpatial(EntityId entityId) {
            return CREATURE.equals(entityId) ? creature : null;
        }

        @Override
        public toniarts.openkeeper.view.control.IEntityViewControl getEntityViewControl(EntityId entityId) {
            return null;
        }

        @Override
        public void setHiddenEntity(EntityId entityId) {
            // Nothing is drawn
        }
    }

    /** The interaction of the keeper, only made, to be told to stop */
    static final class Interaction extends PlayerInteractionState {

        final List<Object> calls = new ArrayList<>();

        private Interaction() {
            super(null, null, null, null, null);
        }

        @Override
        public void setInteractionState(InteractionState.Type type, int id) {
            calls.add(type);
        }

        @Override
        protected void onInteractionStateChange(InteractionState interactionState) {
            // Not used
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        game = new PlayerFixture();
        stateManager = game.stateManager;
        HeadlessApp.set(game.headless.app(), "renderManager", new RenderManager(HeadlessApp.stub(Renderer.class)));

        // The camera of the keeper
        Thing.Camera mode = new Thing.Camera();
        HeadlessApp.set(mode, "id", Thing.Camera.CameraMode.GAME);
        HeadlessApp.set(mode, "anglePitch", 220);
        HeadlessApp.set(mode, "zoomValue", 10f);
        HeadlessApp.set(mode, "zoomValueMin", 4f);
        HeadlessApp.set(mode, "zoomValueMax", 13f);
        HeadlessApp.set(mode, "lensValue", 2f);
        HeadlessApp.set(mode, "position", new javax.vecmath.Vector3f(0, 0, 1));
        HeadlessApp.set(mode, "flags", EnumSet.noneOf(Thing.Camera.CameraFlag.class));
        game.levelData.put("getThings" + Thing.Camera.class, List.of(mode));
        game.showHud();

        // The server and the world of the client
        GameSessionClientService service = HeadlessApp.proxy(GameSessionClientService.class, (method, args) -> {
            server.add(method.getName() + (args == null ? "" : " " + List.of(args)));
            return HeadlessApp.defaultValue(method.getReturnType());
        });
        HeadlessApp.set(game.client, "gameClientService", service);
        EntityView view = PlayerFixture.allocate(EntityView.class);
        creature = new Node("creature");
        creature.setLocalTranslation(new Vector3f(3, 0.5f, 3));
        creatureParent.attachChild(creature);
        view.creature = creature;
        HeadlessApp.set(game.client, "playerModelViewState", view);
        Interaction interaction = PlayerFixture.allocate(Interaction.class);
        HeadlessApp.set(Interaction.class, interaction, "calls", new ArrayList<>());
        HeadlessApp.set(game.player, "interactionState", interaction);

        // The possession and the cameras of the player state
        possession = (PossessionInteractionState) HeadlessApp.get(game.player, "possessionState");
        possessionCamera = (PossessionCameraState) HeadlessApp.get(game.player, "possessionCameraState");
        stateManager.attach(possessionCamera);
        stateManager.attach((PlayerCameraState) HeadlessApp.get(game.player, "cameraState"));
        stateManager.attach(possession);
        stateManager.update(0);
        stateManager.update(0);
    }

    @AfterEach
    void tearDown() throws Exception {
        game.close();
    }

    @SuppressWarnings("unchecked")
    private void input(Object event) throws ReflectiveOperationException {
        List<RawInputListener> listeners = new ArrayList<>((Collection<RawInputListener>) HeadlessApp.get(
                com.jme3.input.InputManager.class, game.headless.app().getInputManager(), "rawListeners"));
        for (RawInputListener listener : listeners) {
            if (event instanceof MouseButtonEvent button) {
                listener.onMouseButtonEvent(button);
            } else if (event instanceof MouseMotionEvent motion) {
                listener.onMouseMotionEvent(motion);
            } else if (event instanceof KeyInputEvent key) {
                listener.onKeyEvent(key);
            }
        }
    }

    private void release(int key) throws ReflectiveOperationException {
        input(new KeyInputEvent(key, '\0', false, false));
    }

    /** The node that carries the camera in and out of the creature */
    private Node transition() throws ReflectiveOperationException {
        return (Node) HeadlessApp.get(PossessionInteractionState.class, possession, "cameraTransitionNode");
    }

    /** Runs the camera flight until it is over */
    private void fly() throws ReflectiveOperationException {
        Node transition = transition();
        for (int i = 0; i < 100 && transition.getControl(PossessionCameraControl.class) != null; i++) {
            transition.updateLogicalState(0.1f);
        }
        assertNull(transition.getControl(PossessionCameraControl.class), "the flight is over");
    }

    private int key(Settings.Setting setting) {
        return (Integer) setting.getDefaultValue();
    }

    @Test
    void theCameraFliesIntoTheCreatureAndOutAgain() throws ReflectiveOperationException {
        possession.setTarget(CREATURE);
        assertEquals(CREATURE, possession.getTarget());
        assertFalse(possession.isPauseable());

        possession.setEnabled(true);
        assertEquals(PossessionInteractionState.Action.MELEE, possession.getAction());
        assertNotNull(transition().getControl(PossessionCameraControl.class), "flying in");
        fly();
        assertTrue(possessionCamera.isEnabled(), "the eyes of the creature");
        assertEquals(CREATURE, game.client.getPossessedCreature());

        possession.setEnabled(false);
        assertFalse(possessionCamera.isEnabled());
        assertNull(game.client.getPossessedCreature(), "the HUD is back at once");
        assertNotNull(transition().getControl(PossessionCameraControl.class), "flying out");
        fly();
        assertNull(possession.getTarget());
    }

    @Test
    void withoutTheModelOfTheCreatureThereIsNoFlight() throws ReflectiveOperationException {
        creatureParent.detachChild(creature);
        possession.setTarget(CREATURE);

        possession.setEnabled(true);
        assertTrue(possessionCamera.isEnabled(), "straight into the eyes of the creature");

        possession.setEnabled(false);
        assertFalse(possessionCamera.isEnabled());
    }

    @Test
    void theAttackAndTheEndOfThePossessionGoToTheServer() throws ReflectiveOperationException {
        possession.setTarget(CREATURE);
        possession.setEnabled(true);
        fly();

        input(new MouseMotionEvent(10, 20, 1, 1, 0, 0));
        assertEquals(10, possession.mousePosition.x, 0.01f);
        input(new MouseButtonEvent(MouseInput.BUTTON_LEFT, true, 10, 20));
        input(new MouseButtonEvent(MouseInput.BUTTON_LEFT, false, 10, 20));
        input(new KeyInputEvent(key(Settings.Setting.USE_ATTACK), ' ', true, false));
        input(new KeyInputEvent(key(Settings.Setting.USE_ATTACK), ' ', true, true));
        input(new MouseButtonEvent(MouseInput.BUTTON_RIGHT, true, 10, 20));
        input(new MouseButtonEvent(MouseInput.BUTTON_RIGHT, false, 10, 20));
        input(new MouseButtonEvent(MouseInput.BUTTON_MIDDLE, false, 10, 20));

        assertEquals(List.of("setPossessedAttack [true, 0]", "setPossessedAttack [false, 0]",
                "setPossessedAttack [true, 0]", "endPossession"), server);
    }

    @Test
    void theKeysChooseTheAction() throws ReflectiveOperationException {
        possession.setTarget(CREATURE);
        possession.setEnabled(true);
        fly();

        Object[][] choices = {
            {Settings.Setting.POSSESSED_SELECT_SPELL_1, PossessionInteractionState.Action.SPELL_1},
            {Settings.Setting.POSSESSED_SELECT_SPELL_2, PossessionInteractionState.Action.SPELL_2},
            {Settings.Setting.POSSESSED_SELECT_SPELL_3, PossessionInteractionState.Action.SPELL_3},
            {Settings.Setting.POSSESSED_SELECT_ABILITY_1, PossessionInteractionState.Action.ABILITY_1},
            {Settings.Setting.POSSESSED_SELECT_ABILITY_2, PossessionInteractionState.Action.ABILITY_2},
            {Settings.Setting.POSSESSED_SELECT_GROUP, PossessionInteractionState.Action.GROUP},
            {Settings.Setting.POSSESSED_SELECT_MELEE, PossessionInteractionState.Action.MELEE}
        };
        for (Object[] choice : choices) {
            release(key((Settings.Setting) choice[0]));
            assertEquals(choice[1], possession.getAction());
        }

        // The abilities are not done yet, but letting go always is
        release(key(Settings.Setting.POSSESSED_SELECT_ABILITY_1));
        input(new KeyInputEvent(key(Settings.Setting.USE_ATTACK), ' ', true, false));
        input(new KeyInputEvent(key(Settings.Setting.USE_ATTACK), ' ', false, false));
        assertEquals(List.of("setPossessedAttack [false, 0]"), server);

        // A spell is cast
        server.clear();
        release(key(Settings.Setting.POSSESSED_SELECT_SPELL_1));
        input(new KeyInputEvent(key(Settings.Setting.USE_ATTACK), ' ', true, false));
        input(new KeyInputEvent(key(Settings.Setting.USE_ATTACK), ' ', false, false));
        assertEquals(List.of("setPossessedAttack [true, 1]", "setPossessedAttack [false, 1]"), server);

        // Pressing does not choose, and other keys do nothing
        input(new KeyInputEvent(key(Settings.Setting.POSSESSED_SELECT_GROUP), '\0', true, false));
        release(KeyInput.KEY_F12);
        assertEquals(PossessionInteractionState.Action.SPELL_1, possession.getAction());
    }

    @Test
    void leavingTheGameWhilePossessingLetsGoOfTheInput() {
        possession.setTarget(CREATURE);
        possession.setEnabled(true);

        stateManager.detach(possession);
        stateManager.update(0);

        assertFalse(possession.isInitialized());
    }
}
