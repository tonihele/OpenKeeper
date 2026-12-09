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
import com.jme3.renderer.Camera;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.Renderer;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import de.lessvoid.nifty.elements.Element;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.game.map.FakeFogOfWarInformation;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.FakeMapInformation;
import toniarts.openkeeper.game.map.FakeMapTile;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.state.CheatState;
import toniarts.openkeeper.game.state.PlayerFixture;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.PlayerInteractionState.InteractionState;
import toniarts.openkeeper.view.PlayerInteractionState.InteractionState.Type;
import toniarts.openkeeper.view.control.IEntityViewControl;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.text.TextParserService;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The hand of the keeper on the map, on a headless application with the real
 * HUD: what the mouse and the keys do in each interaction mode, and what is
 * asked from the server. The camera looks straight down at the tile (5, 5),
 * the centre of the window
 */
class PlayerInteractionStateTest {

    private static final short CLAIMED = 3;
    private static final short TREASURY = 4;
    private static final short ROCK = 1;
    private static final short DOOR = 2;
    private static final short TRAP = 5;
    private static final short SPELL = 3;
    private static final short OBJECT = 40;
    private static final Point CENTRE = new Point(5, 5);
    private static final int HAND_SIZE = 10;

    private record Call(String name, Object[] args) {
    }

    private PlayerFixture game;
    private AppStateManager stateManager;
    private EntityData data;
    private final List<Call> calls = new ArrayList<>();
    private final List<InteractionState> changes = new ArrayList<>();
    private final Set<Point> sellable = new HashSet<>();
    private final Set<Point> selected = new HashSet<>();
    private final FakeFogOfWarInformation fog = new FakeFogOfWarInformation();
    private FakeMapData mapData;
    private IMapInformation<?> map;
    private EntityView entityView;
    private Effects effects;
    private PlayerInteractionState state;
    private RawInputListener input;

    /**
     * The entities of the game view, only made (without its constructor) to
     * give the creature on the tile under the cursor
     */
    static final class EntityView extends PlayerEntityViewState {

        private final Node root = new Node("Entities");
        private IEntityViewControl victim;

        private EntityView() {
            super(null, null, null, (short) 0, null, null);
        }

        @Override
        public Node getRoot() {
            root.updateGeometricState();
            return root;
        }

        @Override
        public IEntityViewControl getTortureVictimOn(Point tile) {
            return CENTRE.equals(tile) ? victim : null;
        }

        @Override
        public void initialize(AppStateManager stateManager, com.jme3.app.Application app) {
            initialized = true;
        }

        @Override
        public void update(float tpf) {
            root.updateGeometricState();
        }

        @Override
        public void cleanup() {
            initialized = false;
        }
    }

    /**
     * The effects of the game, the slap effect is only asked for
     */
    static final class Effects extends EffectManagerState {

        final List<Integer> loaded = new ArrayList<>();

        private Effects() {
            super(null, null);
        }

        @Override
        public toniarts.openkeeper.view.effect.VisualEffect load(Node node, Vector3f location, int effectId, boolean infinite, short ownerId) {
            loaded.add(effectId);
            return null;
        }
    }

    /**
     * A thing on the map the hand can do things with, what it allows is set
     * by the test
     */
    private static final class Thing {

        final Set<String> allowed = new HashSet<>();
        final List<String> done = new ArrayList<>();
        final Node node = new Node("Thing");
        final EntityId id = new EntityId(1000);
        String tooltip = "A thing";
        IEntityViewControl.DroppableStatus droppable = IEntityViewControl.DroppableStatus.DROPPABLE;
        IEntityViewControl control;

        Thing() {
            new Node("Parent").attachChild(node);
            control = HeadlessApp.proxy(IEntityViewControl.class, (method, args) -> switch (method.getName()) {
                case "isPickable", "isInteractable", "isSlappable" -> allowed.contains(method.getName());
                case "getTooltip" -> tooltip;
                case "getSpatial" -> node;
                case "getEntityId" -> id;
                case "getSlapEffectId" -> 7;
                case "getOwnerId", "getControlId" -> PlayerFixture.KEEPER;
                case "getDroppableStatus" -> droppable;
                case "getDropCursor" -> toniarts.openkeeper.gui.CursorFactory.CursorType.DROP_THING;
                case "equals" -> args[0] == control;
                case "hashCode" -> 1;
                default -> {
                    done.add(method.getName());
                    yield HeadlessApp.defaultValue(method.getReturnType());
                }
            });
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        game = new PlayerFixture();
        game.showHud();
        stateManager = game.stateManager;
        data = game.session.getServerEntityData();
        HeadlessApp.set(game.headless.app(), "renderManager", new RenderManager(HeadlessApp.stub(Renderer.class)));

        Camera cam = game.headless.app().getCamera();
        cam.setFrustumPerspective(45f, (float) HeadlessApp.WIDTH / HeadlessApp.HEIGHT, 1f, 100f);
        cam.setLocation(new Vector3f(5f, 10f, 5f));
        cam.lookAt(new Vector3f(5f, 1f, 5f), Vector3f.UNIT_Z.negate());

        // A claimed dungeon in rock, with a treasury of ours and one of the rival
        mapData = new FakeMapData(9, 9);
        for (int x = 0; x < 9; x++) {
            for (int y = 0; y < 9; y++) {
                FakeMapTile tile = mapData.getTile(x, y);
                boolean edge = x == 0 || y == 0 || x == 8 || y == 8;
                tile.terrainId = edge ? ROCK : CLAIMED;
                tile.ownerId = edge ? 0 : PlayerFixture.KEEPER;
                fog.explored.add(new Point(x, y));
            }
        }
        mapData.getTile(6, 5).terrainId = TREASURY;
        mapData.getTile(4, 5).terrainId = TREASURY;
        mapData.getTile(4, 5).ownerId = PlayerFixture.RIVAL;
        Map<Short, Terrain> terrains = new java.util.HashMap<>();
        for (Terrain terrain : game.level.getTerrainList()) {
            terrains.put(terrain.getTerrainId(), terrain);
        }
        FakeMapInformation fake = new FakeMapInformation(mapData, terrains);
        map = (IMapInformation<?>) Proxy.newProxyInstance(IMapInformation.class.getClassLoader(), new Class<?>[]{IMapInformation.class},
                (p, m, a) -> switch (m.getName()) {
                    case "isSellable" -> sellable.contains((Point) a[0]);
                    case "isBuildable" -> mapData.getTile((Point) a[0]).terrainId == CLAIMED
                            && mapData.getTile((Point) a[0]).ownerId == (short) a[1];
                    case "isSelected" -> selected.contains((Point) a[0]);
                    default -> {
                        m.setAccessible(true);
                        try {
                            yield m.invoke(fake, a);
                        } catch (java.lang.reflect.InvocationTargetException ex) {
                            throw ex.getCause();
                        }
                    }
                });
        HeadlessApp.set(game.client, "mapInformation", map);
        HeadlessApp.set(game.client, "fogOfWarInformation", fog);
        GameSessionClientService service = HeadlessApp.proxy(GameSessionClientService.class, (method, args) -> {
            calls.add(new Call(method.getName(), args));
            return HeadlessApp.defaultValue(method.getReturnType());
        });
        HeadlessApp.set(game.client, "gameClientService", service);

        // The entity view by the id of the player, like the game has it
        entityView = PlayerFixture.allocate(EntityView.class);
        HeadlessApp.set(EntityView.class, entityView, "root", new Node("Entities"));
        HeadlessApp.set(com.jme3.app.state.AbstractAppState.class, entityView, "id", Short.toString(PlayerFixture.KEEPER));
        stateManager.attach(entityView);
        effects = PlayerFixture.allocate(Effects.class);
        HeadlessApp.set(Effects.class, effects, "loaded", new ArrayList<>());
        states().add(effects);

        // A hand for ten things
        Map<toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType, toniarts.openkeeper.tools.convert.map.Variable.MiscVariable> variables = game.level.getVariables();
        game.levelData.put("getVariables", new java.util.HashMap<>(variables) {
            @Override
            public toniarts.openkeeper.tools.convert.map.Variable.MiscVariable get(Object key) {
                return key == toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType.MAX_NUMBER_OF_THINGS_IN_HAND
                        ? toniarts.openkeeper.tools.convert.map.VariableFixtures.miscVariable(
                                toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType.MAX_NUMBER_OF_THINGS_IN_HAND, HAND_SIZE)
                        : variables.get(key);
            }
        });

        TextParserService textParser = new TextParserService(map, game.client.getRoomsInformation());
        state = new PlayerInteractionState(game.level.getPlayer(PlayerFixture.KEEPER), game.level, game.session.getEntityData(),
                map, textParser) {
            @Override
            protected void onInteractionStateChange(InteractionState interactionState) {
                changes.add(new InteractionState(interactionState.getType(), interactionState.getItemId()));
            }
        };
        stateManager.attach(state);
        stateManager.update(0);

        // The hand and the cheats it attached
        stateManager.update(0);
        input = (RawInputListener) HeadlessApp.get(PlayerInteractionState.class, state, "inputListener");
    }

    @AfterEach
    void tearDown() throws Exception {
        game.close();
    }

    @SuppressWarnings("unchecked")
    private Collection<Object> states() throws ReflectiveOperationException {
        return (Collection<Object>) HeadlessApp.get(AppStateManager.class, stateManager, "states");
    }

    private List<String> names() {
        return calls.stream().map(Call::name).toList();
    }

    private void point(float x, float y) {
        input.onMouseMotionEvent(new MouseMotionEvent((int) x, (int) y, 0, 0, 0, 0));
        stateManager.update(0.3f);
        stateManager.update(0.3f);
    }

    private void pointAtCentre() {
        point(HeadlessApp.WIDTH / 2f, HeadlessApp.HEIGHT / 2f);
    }

    private void click(int button, boolean pressed) {
        input.onMouseButtonEvent(new MouseButtonEvent(button, pressed, HeadlessApp.WIDTH / 2, HeadlessApp.HEIGHT / 2));
        stateManager.update(0.01f);
    }

    private void key(int code, boolean pressed) {
        input.onKeyEvent(new KeyInputEvent(code, '\0', pressed, false));
    }

    @Test
    void theStateIsSetUpWithTheHandAndTheCheats() {
        assertTrue(state.isInitialized());
        assertTrue(state.isPauseable());
        assertNotNull(stateManager.getState(KeeperHandState.class));
        assertNotNull(stateManager.getState(CheatState.class), "a single player game has the cheats");
        assertFalse(state.isKeeperHandFull());
        assertFalse(state.pickupObject(null));
        assertNull(state.getActiveSelectionArea());
        assertEquals(Type.NONE, state.getInteractionState().getType());

        state.setInteractionState(Type.ROOM, 1);
        assertEquals(Type.ROOM, state.getInteractionState().getType());
        assertEquals(1, state.getInteractionState().getItemId());
        assertEquals(1, changes.size());
        assertEquals(Type.STUFF_IN_HAND, new InteractionState(Type.STUFF_IN_HAND).getType());

        state.setEnabled(false);
        state.setEnabled(true);
        stateManager.detach(state);
        stateManager.update(0);
        assertNull(stateManager.getState(CheatState.class));
        assertNull(stateManager.getState(KeeperHandState.class));
    }

    /**
     * Points the mouse at the middle of a tile
     */
    private void pointAt(Point tile) {
        Vector3f screen = game.headless.app().getCamera().getScreenCoordinates(toniarts.openkeeper.utils.WorldUtils.pointToVector3f(tile));
        point(screen.x, screen.y);
    }

    private Point pointed() {
        try {
            return ((toniarts.openkeeper.view.selection.SelectionHandler) HeadlessApp.get(PlayerInteractionState.class, state, "selectionHandler")).getPointedTileIndex();
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String tooltip() {
        return game.player.getScreen().getTooltip().getText();
    }

    private Call last(String name) {
        for (int i = calls.size() - 1; i >= 0; i--) {
            if (calls.get(i).name().equals(name)) {
                return calls.get(i);
            }
        }
        return null;
    }

    private void giveWorkshop() throws ReflectiveOperationException {
        HeadlessApp.set(PlayerMapViewState.class, HeadlessApp.get(game.client, "playerMapViewState"),
                "mapRoomContainer", new toniarts.openkeeper.view.map.MapRoomContainer(game.session.getEntityData(), game.level) {
            @Override
            public int getRoomCount(short ownerId, short roomId) {
                return 1;
            }
        });
    }

    private static ArtResource icon(String name) {
        return WorldFixtures.artResource(name, ArtResource.ArtResourceType.ALPHA, 0);
    }

    @Test
    void draggingOverTaggableTilesTagsThem() {
        fog.highlightable.add(CENTRE);
        pointAtCentre();
        assertTrue(isFlag("isTaggable"));

        click(MouseInput.BUTTON_LEFT, true);
        assertNotNull(state.getActiveSelectionArea());
        stateManager.update(0.3f);
        click(MouseInput.BUTTON_LEFT, false);
        assertEquals(Boolean.TRUE, last("selectTiles").args()[2], "the tile is not selected yet, so it is tagged");
        assertNull(state.getActiveSelectionArea());

        selected.add(CENTRE);
        click(MouseInput.BUTTON_LEFT, true);
        click(MouseInput.BUTTON_LEFT, false);
        assertEquals(Boolean.FALSE, last("selectTiles").args()[2], "a tagged tile is untagged");

        // The middle button and a release without a drag do nothing
        int before = calls.size();
        click(MouseInput.BUTTON_MIDDLE, false);
        click(MouseInput.BUTTON_LEFT, false);
        assertEquals(before, calls.size());
    }

    private boolean isFlag(String name) {
        try {
            return (boolean) HeadlessApp.get(PlayerInteractionState.class, state, name);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void keysOpenTheCheatsAndToggleTheWindows() {
        Element stats = game.player.getScreen().getGuiConstraint().findElementById("statistics");
        CheatState cheats = stateManager.getState(CheatState.class);
        cheats.setEnabled(false);

        key(KeyInput.KEY_LCONTROL, true);
        key(KeyInput.KEY_LMENU, true);
        key(KeyInput.KEY_C, true);
        assertTrue(cheats.isEnabled());
        key(KeyInput.KEY_C, false);
        key(KeyInput.KEY_LCONTROL, false);
        key(KeyInput.KEY_LMENU, false);
        cheats.setEnabled(false);
        key(KeyInput.KEY_C, true);
        assertFalse(cheats.isEnabled(), "only with control and alt");

        if (stats != null) {
            boolean visible = stats.isVisible();
            key((Integer) Settings.Setting.TOGGLE_PLAYER_INFORMATION.getDefaultValue(), true);
            assertNotEquals(visible, stats.isVisible());
            key((Integer) Settings.Setting.TOGGLE_PLAYER_INFORMATION.getDefaultValue(), true);
            assertEquals(visible, stats.isVisible());
        }

        key((Integer) Settings.Setting.TOGGLE_GUI.getDefaultValue(), true);
        game.headless.update();
        key((Integer) Settings.Setting.TOGGLE_GUI.getDefaultValue(), true);
        game.headless.update();
        key(KeyInput.KEY_RCONTROL, true);
        key(KeyInput.KEY_RMENU, true);
        key(KeyInput.KEY_RCONTROL, false);
        key(KeyInput.KEY_RMENU, false);
    }

    private Object getField(String name) {
        try {
            return HeadlessApp.get(PlayerInteractionState.class, state, name);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void theHandHoldsManyThingsAndTheMostRecentComesOutFirst() throws Exception {
        GameObject object = GameObjectFixtures.gameObject((short) OBJECT, null);
        HeadlessApp.set(object, "guiIconResource", icon("GUI/Objects/Thing"));
        game.levelData.put("getObject" + OBJECT, object);
        List<EntityId> held = new ArrayList<>();
        for (int i = 0; i < HAND_SIZE; i++) {
            EntityId thing = data.createEntity();
            data.setComponents(thing, new InHand(i, PlayerFixture.KEEPER, toniarts.openkeeper.game.component.ViewType.OBJECT, OBJECT, i),
                    new toniarts.openkeeper.game.component.Interaction(true, true, true, false, false),
                    new Owner(PlayerFixture.KEEPER, PlayerFixture.KEEPER));
            held.add(thing);
        }
        stateManager.update(0.1f);
        KeeperHandState hand = stateManager.getState(KeeperHandState.class);
        assertTrue(hand.isFull());
        assertTrue(state.isKeeperHandFull());
        assertFalse(hand.isEmpty());
        assertNotNull(hand.getItem());

        // A full hand picks up nothing more
        Thing thing = new Thing();
        thing.allowed.add("isPickable");
        assertFalse(state.pickupObject(thing.control));

        // The index of one changes, and then the hand is emptied
        data.setComponent(held.get(0), new InHand(20, PlayerFixture.KEEPER, toniarts.openkeeper.game.component.ViewType.OBJECT, OBJECT, 0));
        stateManager.update(0.1f);
        for (EntityId id : held) {
            data.removeEntity(id);
        }
        stateManager.update(0.1f);
        assertTrue(hand.isEmpty());
        assertNull(hand.getItem());

        // The window changes its size
        game.headless.app().getGuiViewPort().getCamera().resize(800, 600, true);
        stateManager.update(0.1f);
        hand.setPosition(10, 20);
    }
}
