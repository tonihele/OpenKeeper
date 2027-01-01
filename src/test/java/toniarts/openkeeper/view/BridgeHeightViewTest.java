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

import com.jme3.app.SimpleApplication;
import com.jme3.app.state.AppStateManager;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.ShotViewState;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.BridgeRoomFixtures;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.PortalGemEffectFixtures;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.control.CreatureViewControl;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The deck of a bridge is the floor there, like in DK II (DKII.EXE 0x4545C0):
 * creatures and objects are drawn on it, not in it
 */
class BridgeHeightViewTest {

    private static final short WATER_TERRAIN_ID = 4;
    private static final Point BANK = new Point(4, 5);
    private static final Point WATER = new Point(5, 5);
    private static final float DELTA = 0.0001f;

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final Map<Point, Short> terrain = new HashMap<>();
    private final Node scene = new Node();
    private final PlayerEntityViewState view = new PlayerEntityViewState(kwdFile(), null, entityData, (short) 3, null,
            scene, mapData());

    @BeforeEach
    void start() {
        SimpleApplication app = new SimpleApplication() {
            @Override
            public void simpleInitApp() {
            }
        };
        view.initialize(new AppStateManager(app), app);
    }

    @AfterEach
    void close() {
        view.cleanup();
        entityData.close();
    }

    @Test
    void aBodyInTheWaterComesUpWithABridgeAndDownWhenItIsSold() throws Exception {
        terrain.put(WATER, WATER_TERRAIN_ID);
        EntityId creature = entityData.createEntity();
        Node model = creatureModel(creature);
        place("creatureModelContainer", model, creature, WorldUtils.pointToVector3f(WATER).setY(WorldUtils.FLOOR_HEIGHT),
                new CreatureViewState((short) 1, 0, Creature.AnimationType.DIE));
        assertEquals(WorldUtils.FLOOR_HEIGHT, height(model), DELTA);

        // A bridge next to the body is not under it
        terrain.put(BANK, BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID);
        view.onTilesDirty(new Point[]{BANK});
        assertEquals(WorldUtils.FLOOR_HEIGHT, height(model), DELTA);

        terrain.put(WATER, BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID);
        view.onTilesDirty(new Point[]{WATER});
        assertEquals(WorldUtils.BRIDGE_HEIGHT, height(model), DELTA);

        // Told of the same tile once more, the body stays where it is
        view.onTilesDirty(new Point[]{WATER});
        assertEquals(WorldUtils.BRIDGE_HEIGHT, height(model), DELTA);

        terrain.put(WATER, WATER_TERRAIN_ID);
        view.onTilesDirty(new Point[]{WATER});
        assertEquals(WorldUtils.FLOOR_HEIGHT, height(model), DELTA);
    }

    @Test
    void aCreatureWalksOnToTheDeckAndOffIt() throws Exception {
        terrain.put(WATER, BridgeRoomFixtures.STONE_BRIDGE_TERRAIN_ID);
        EntityId creature = entityData.createEntity();
        Node model = creatureModel(creature);
        CreatureViewState walking = new CreatureViewState((short) 1, 0, Creature.AnimationType.WALK);

        place("creatureModelContainer", model, creature, new Vector3f(4.4f, WorldUtils.FLOOR_HEIGHT, 5), walking);
        assertEquals(WorldUtils.FLOOR_HEIGHT, height(model), DELTA);

        place("creatureModelContainer", model, creature, new Vector3f(4.6f, WorldUtils.FLOOR_HEIGHT, 5), walking);
        assertEquals(WorldUtils.BRIDGE_HEIGHT, height(model), DELTA);

        place("creatureModelContainer", model, creature, new Vector3f(5.6f, WorldUtils.FLOOR_HEIGHT, 5), walking);
        assertEquals(WorldUtils.FLOOR_HEIGHT, height(model), DELTA);
    }

    @Test
    void goldDroppedOnABridgeLandsOnTheDeck() throws Exception {
        terrain.put(WATER, BridgeRoomFixtures.HERO_STONE_BRIDGE_TERRAIN_ID);
        EntityId gold = entityData.createEntity();
        Node model = new Node();
        attach("nodeObjects", model);
        ObjectViewState viewState = new ObjectViewState((short) 1, null, null, true);

        // On its way down it is as high over the deck as the game has it over the floor
        place("objectModelContainer", model, gold, WorldUtils.pointToVector3f(WATER).setY(WorldUtils.DROP_HEIGHT), viewState);
        assertEquals(WorldUtils.DROP_HEIGHT + WorldUtils.BRIDGE_HEIGHT - WorldUtils.FLOOR_HEIGHT,
                height(model), DELTA);

        place("objectModelContainer", model, gold, WorldUtils.pointToVector3f(WATER).setY(WorldUtils.FLOOR_HEIGHT), viewState);
        assertEquals(WorldUtils.BRIDGE_HEIGHT, height(model), DELTA);
    }

    @Test
    void aShotFliesOverABridgeAtItsOwnHeight() throws Exception {
        terrain.put(WATER, BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID);
        EntityId shot = entityData.createEntity();
        Node model = new Node();

        place("shotModelContainer", model, shot, WorldUtils.pointToVector3f(WATER).setY(1.5f), new ShotViewState((short) 1));

        assertEquals(1.5f, height(model), DELTA);
    }

    /**
     * Gives the model its place like the view does when the server moved the entity
     */
    private void place(String container, Spatial model, EntityId entityId, Vector3f position, EntityComponent viewState)
            throws Exception {
        entityData.setComponents(entityId, new Position(0, position), viewState);
        var field = PlayerEntityViewState.class.getDeclaredField(container);
        field.setAccessible(true);
        Object models = field.get(view);
        Method updateObject = models.getClass().getDeclaredMethod("updateObject", Spatial.class, Entity.class);
        updateObject.setAccessible(true);
        updateObject.invoke(models, model, entityData.getEntity(entityId, Position.class, viewState.getClass()));

        // A model that is drawn between the game turns gets there
        model.updateLogicalState(1);
    }

    /**
     * Hangs the model where the view hangs the ones it makes
     */
    private void attach(String node, Node model) throws Exception {
        var field = PlayerEntityViewState.class.getDeclaredField(node);
        field.setAccessible(true);
        ((Node) field.get(view)).attachChild(model);
    }

    /**
     * How high the model is drawn
     */
    private float height(Node model) {
        scene.updateGeometricState();
        return model.getWorldTranslation().y;
    }

    /**
     * A creature's model, known to the view like one it has made itself
     */
    @SuppressWarnings("unchecked")
    private Node creatureModel(EntityId creature) throws Exception {
        entityData.setComponent(creature, new Owner((short) 3, (short) 3));
        Node model = new Node();
        CreatureViewControl control = new CreatureViewControl(creature, entityData, PortalGemEffectFixtures.creature(),
                null, null, null, null);
        model.addControl(control);
        attach("nodeCreatures", model);
        var controls = PlayerEntityViewState.class.getDeclaredField("entityViewControls");
        controls.setAccessible(true);
        ((Map<EntityId, Object>) controls.get(view)).put(creature, control);
        return model;
    }

    private IKwdFile kwdFile() {
        Map<Short, Room> bridges = Map.of(
                BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID, BridgeRoomFixtures.woodenBridge(),
                BridgeRoomFixtures.STONE_BRIDGE_TERRAIN_ID, BridgeRoomFixtures.stoneBridge(),
                BridgeRoomFixtures.HERO_STONE_BRIDGE_TERRAIN_ID, BridgeRoomFixtures.heroStoneBridge());
        GameObject gold = GameObjectFixtures.gameObject("Gold", (short) 1, 0);
        return (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getGameLevel" -> CreatureSleepFixtures.level(4);
                    case "getRoomByTerrain" -> bridges.get((Short) args[0]);
                    case "getCreature" -> PortalGemEffectFixtures.creature();
                    case "getObject" -> gold;
                    default -> null;
                });
    }

    /**
     * A map of ground, with the terrain the test gave some of its tiles
     */
    @SuppressWarnings("unchecked")
    private IMapDataInformation<IMapTileInformation> mapData() {
        return (IMapDataInformation<IMapTileInformation>) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IMapDataInformation.class}, (proxy, method, args) -> {
                    Point point = args.length == 1 ? (Point) args[0] : new Point((int) args[0], (int) args[1]);
                    return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IMapTileInformation.class},
                            (tile, tileMethod, tileArgs) -> terrain.getOrDefault(point, (short) 0));
                });
    }
}
