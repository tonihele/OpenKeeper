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
package toniarts.openkeeper.game.logic;

import com.badlogic.gdx.math.Vector2;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.SeparationPush;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Creatures walking to the same spot are kept apart like DK II's separation
 * steering does (0x4D2DF0, 0x4D2B80), but never pushed into walls. A
 * creature swinging at its target is pushed too.
 */
class CreatureSeparationTest {

    private static final short KNIGHT = 13;
    private static final short GIANT = 9;
    private static final short IMP = 1;
    private static final short WORKER = 2;
    private static final short REAPER = 27;
    private static final float KNIGHT_WIDTH = 0.33f;
    private static final float KNIGHT_SPEED = 0.5f;

    private final EntityData entityData = new DefaultEntityData();
    private final Map<Short, Creature> creatures = Map.of(
            KNIGHT, ShotFixtures.creature(KNIGHT, KNIGHT_WIDTH, 4),
            GIANT, ShotFixtures.creature(GIANT, 0.9f, 5),
            IMP, ShotFixtures.creature(IMP, 0.9f, 1),
            WORKER, ShotFixtures.creature(WORKER, EnumSet.of(Creature.CreatureFlag.IS_WORKER), EnumSet.noneOf(Creature.CreatureFlag3.class)),
            REAPER, ShotFixtures.creature(REAPER, EnumSet.of(Creature.CreatureFlag.IS_HORNY), EnumSet.noneOf(Creature.CreatureFlag3.class)));
    private final Set<Point> solidTiles = Set.of(new Point(2, 1), new Point(3, 1), new Point(4, 1), new Point(5, 1), new Point(6, 1),
            new Point(2, 3), new Point(3, 3), new Point(4, 3), new Point(5, 3), new Point(6, 3));
    private final Map<Point, IMapTileInformation> tiles = new HashMap<>();
    private final Map<IMapTileInformation, Point> tileLocations = new HashMap<>();
    private IRoomController heartRoom;

    @Test
    void creaturesSentToTheSameSpotEndApartByTheirWidth() {
        EntityId first = creature(KNIGHT, new Point(5, 6), new Point(5, 5), new Point(5, 4));
        EntityId second = creature(KNIGHT, new Point(7, 4), new Point(6, 4), new Point(5, 4));

        run(40, tick -> {});

        assertNull(entityData.getComponent(first, Navigation.class));
        assertNull(entityData.getComponent(second, Navigation.class));
        float distance = position(first).dst(position(second));
        assertEquals(KNIGHT_WIDTH, distance, 0.08f, "DK II keeps them apart by the sum of their radii");
    }

    /**
     * Two fighters a little short of a door take a step up to it. The step is
     * shorter than what a pushed creature may stop short of its end by
     */
    @Test
    void creaturesNextToEachOtherTakeAShortStep() {
        EntityId first = creature(KNIGHT, new Point(4, 5));
        EntityId second = creature(KNIGHT, new Point(4, 5));
        step(first, new Vector2(4.02f, 4.9f), new Vector2(4.25f, 5));
        step(second, new Vector2(4.02f, 5.1f), new Vector2(4.25f, 5));

        run(20, tick -> {});

        assertTrue(position(first).x > 4.15f, "The first one stands still at " + position(first));
        assertTrue(position(second).x > 4.15f, "The second one stands still at " + position(second));
    }

    @Test
    void separationDoesNotPushIntoAWall() {
        CreatureComponent standing = new CreatureComponent();
        standing.creatureId = GIANT;
        entityData.setComponents(entityData.createEntity(), standing, new Position(0, new Vector3f(4, 0, 2.4f)));
        EntityId walker = creature(IMP, new Point(2, 2), new Point(3, 2), new Point(4, 2), new Point(5, 2), new Point(6, 2));

        // The wall starts at 1.5, the imp is 0.9 wide
        run(40, tick -> assertTrue(position(walker).y - 0.45f > 1.45f, "Pushed into the wall at tick " + tick));
    }

    @Test
    void aWalkerKeepsItsEdgeOffTheWallItWalksAlong() {
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = KNIGHT;
        EntityId walker = entityData.createEntity();
        entityData.setComponents(walker, creatureComponent, new Position(0, new Vector3f(2, 0, 2.4f)),
                new Mobile(false, false, false, KNIGHT_SPEED),
                new Navigation(new Point(6, 2), null, List.of(new Vector2(2, 2.4f), new Vector2(6, 2.4f))));

        // The wall starts at 2.5, the line the knight follows takes its edge 0.065 into it
        run(32, tick -> {});

        assertTrue(position(walker).y + KNIGHT_WIDTH / 2 < 2.52f, "Its edge is in the wall: " + position(walker));
    }

    @Test
    void aWalkerBrakesWhereItsWayTakesItOverACorner() {
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = KNIGHT;
        EntityId walker = entityData.createEntity();
        entityData.setComponents(walker, creatureComponent, new Position(0, new Vector3f(0.6f, 0, 1.62f)),
                new Mobile(false, false, false, KNIGHT_SPEED),
                new Navigation(new Point(2, 2), null, List.of(new Vector2(0.6f, 1.62f), new Vector2(2.4f, 1.56f))));

        // The wall's corner is at 1.5, 1.5, the knight's way passes it 0.09 away, nearer than its radius
        Vector2 before = position(walker);
        float[] steps = new float[2];
        boolean[] braked = new boolean[1];
        run(12, tick -> {
            steps[0] = steps[1];
            steps[1] = position(walker).dst(before);
            before.set(position(walker));
            braked[0] |= steps[1] < steps[0] / 2;
        });

        assertTrue(braked[0], "Never lost half its speed in a tick");
        assertTrue(position(walker).x > 1.5f && position(walker).x < 1.9f, "Not past the corner, or at its end: " + position(walker));
    }

    @Test
    void aCreatureStandingToFightPushesHarder() {
        EntityId standing = standing(KNIGHT, 5 + KNIGHT_WIDTH / 4, 5, CreatureState.IDLE);
        EntityId walker = creature(KNIGHT, new Point(5, 5), new Point(5, 4));
        SeparationSystem separationSystem = new SeparationSystem(entityData, kwdFile(), map(), positionLookup());

        separationSystem.processTick(1 / 4f);
        float push = entityData.getComponent(walker, SeparationPush.class).push.length();
        entityData.setComponent(standing, new CreatureAi(0, CreatureState.FIGHT, KNIGHT));
        separationSystem.processTick(1 / 4f);

        // A quarter of the radii apart: 1/(d/R) - 1 = 3 instead of 1/sqrt(d/R) - 1 = 1
        assertEquals(3 * push, entityData.getComponent(walker, SeparationPush.class).push.length(), 0.001f);

        // Only between its blows, while it swings or casts it pushes like any other
        for (CreatureState state : new CreatureState[]{CreatureState.MELEE_ATTACK, CreatureState.CAST_SPELL}) {
            entityData.setComponent(standing, new CreatureAi(0, state, KNIGHT));
            separationSystem.processTick(1 / 4f);
            assertEquals(push, entityData.getComponent(walker, SeparationPush.class).push.length(), 0.001f);
        }
    }

    @Test
    void aCreatureSwingingAtItsTargetIsPushedToo() {
        standing(KNIGHT, 5, 5, CreatureState.IDLE);
        float x = 5 + KNIGHT_WIDTH / 4;
        EntityId fighter = standing(KNIGHT, x, 5, CreatureState.FIGHT);
        entityData.setComponent(fighter, new Mobile(false, false, false, KNIGHT_SPEED));

        // Between its blows it holds its ground
        run(1, tick -> {});
        assertEquals(x, position(fighter).x, 0.0001f);

        // While the blow runs its pilot moves it by the push, no faster than it walks
        entityData.setComponent(fighter, new CreatureAi(0, CreatureState.MELEE_ATTACK, KNIGHT));
        run(1, tick -> {});
        float moved = position(fighter).x - x;
        assertTrue(moved > 0 && moved <= KNIGHT_SPEED / 4 + 0.0001f, "Moved " + moved);
        assertEquals(5, position(fighter).y, 0.0001f);
    }

    @Test
    void aFighterTouchingTheHeartRunsAlongItsEdge() {
        heart();
        EntityId fighter = standing(KNIGHT, 5.3f, 5.4f, CreatureState.FIGHT);
        entityData.setComponent(fighter, new Mobile(false, false, false, KNIGHT_SPEED));

        run(1, tick -> assertTrue(position(fighter).dst(5, 7) > 1.49f, "Inside the heart at tick " + tick));

        // Against the solid Dungeon Heart Obstacle (0x4D12B0) DK II's pilot adds a full force along its edge (0x4D4760)
        assertTrue(position(fighter).x > 5.3f + 0.05f, "Not sliding: " + position(fighter));
    }

    @Test
    void aWalkerIsHeldOffTheHeartAndGoesRoundIt() {
        heart();
        EntityId walker = creature(KNIGHT, new Point(1, 7), new Point(9, 7));

        // A tick's walk can take it a little way in before the pilot finds the obstacle (0x4D31D0)
        run(4 * 60, tick -> assertTrue(position(walker).dst(5, 7) > 1.5f, "Inside the heart at tick " + tick));

        assertNull(entityData.getComponent(walker, Navigation.class), "Still walking");
        assertEquals(0, position(walker).dst(9, 7), 0.1f);
    }

    @Test
    void aWaypointInsideTheHeartIsPassedFromItsEdge() {
        heart();
        EntityId walker = creature(KNIGHT, new Point(5, 4), new Point(5, 6), new Point(8, 4));

        // DK II passes a waypoint inside an obstacle within 0.8 tiles (0x4D3C40, 0x4D2850)
        run(4 * 60, tick -> assertTrue(position(walker).dst(5, 7) > 1.5f, "Inside the heart at tick " + tick));

        assertNull(entityData.getComponent(walker, Navigation.class), "Still walking");
        assertEquals(0, position(walker).dst(8, 4), 0.1f);
    }

    @Test
    void aWalkerHeldUpByTheHeartWalksInToItsEnd() {
        heart();
        EntityId walker = creature(KNIGHT, new Point(5, 4), new Point(5, 6));

        // No headway in 5 of 15 ticks and the obstacles let it through (0x4D3C40)
        run(4 * 60, tick -> {});

        assertNull(entityData.getComponent(walker, Navigation.class), "Still walking");
        assertEquals(0, position(walker).dst(5, 6), 0.1f);
    }

    @Test
    void aWithdrawingCreatureLandsOnItsEndInsideTheHeart() {
        heart();
        EntityId walker = creature(WORKER, new Point(6, 3), new Point(6, 6));
        Navigation navigation = entityData.getComponent(walker, Navigation.class);
        entityData.setComponent(walker, new Navigation(navigation.target, null, navigation.navigationPath, true));

        // A walk asked with 0x20 / 0x40 isn't held off obstacles near its end and lands on it (0x4D31D0, 0x4D4760)
        run(4 * 7, tick -> {});

        assertNull(entityData.getComponent(walker, Navigation.class), "Still walking");
        assertEquals(0, position(walker).dst(6, 6), 0.001f);
    }

    @Test
    void theHornedReaperIsNeverPushed() {
        standing(KNIGHT, 5 + KNIGHT_WIDTH / 4, 5, CreatureState.IDLE);
        EntityId reaper = creature(REAPER, new Point(5, 5), new Point(5, 4));

        new SeparationSystem(entityData, kwdFile(), map(), positionLookup()).processTick(1 / 4f);

        assertNull(entityData.getComponent(reaper, SeparationPush.class));
    }

    /**
     * An intact Dungeon Heart on x 3 to 7 and y 5 to 9, the centre is (5, 7)
     */
    private void heart() {
        RoomInstance heart = new RoomInstance(RoomFixtures.room((short) 14, 0));
        for (int x = 3; x <= 7; x++) {
            for (int y = 5; y <= 9; y++) {
                heart.addCoordinate(new Point(x, y));
            }
        }
        heartRoom = (IRoomController) Proxy.newProxyInstance(IRoomController.class.getClassLoader(), new Class<?>[]{IRoomController.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "isDungeonHeart" -> true;
            case "getRoomInstance" -> heart;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    @Test
    void aCarriedCreatureDoesNotPushTheImpCarryingIt() {
        EntityId imp = creature(IMP, new Point(5, 5), new Point(5, 4));
        EntityId body = standing(KNIGHT, 5, 5, CreatureState.UNCONSCIOUS);
        entityData.setComponent(body, new HauledBy(imp));

        new SeparationSystem(entityData, kwdFile(), map(), positionLookup()).processTick(1 / 4f);

        assertNull(entityData.getComponent(imp, SeparationPush.class));
    }

    /**
     * DK II plans a walk again when it is held up (0x4D3C40 calls 0x4D5100).
     * Here the walker gives its walk up for its AI to plan it again from where
     * it stands, when its next step would take it into a wall
     */
    @Test
    void aWalkerHeldUpByAWallGivesItsWalkUp() {
        EntityId walker = creature(KNIGHT, new Point(3, 2), new Point(3, 4));
        entityData.setComponent(walker, new Mobile(false, false, false, 2));
        ICreatureController controller = (ICreatureController) Proxy.newProxyInstance(ICreatureController.class.getClassLoader(),
                new Class<?>[]{ICreatureController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getOwnerId" -> (short) 3;
            case "getCost" -> solidTiles.contains(tileLocations.get(args[1])) ? null : 1f;
            default -> throw new UnsupportedOperationException(method.getName());
        });
        ICreaturesController creaturesController = (ICreaturesController) Proxy.newProxyInstance(ICreaturesController.class.getClassLoader(),
                new Class<?>[]{ICreaturesController.class}, (proxy, method, args) -> controller);
        MovementSystem movementSystem = new MovementSystem(entityData, map(), kwdFile(), positionLookup(), creaturesController);

        for (int tick = 0; tick < 15 && entityData.getComponent(walker, Navigation.class) != null; tick++) {
            movementSystem.processTick(1 / 4f);
        }

        assertNull(entityData.getComponent(walker, Navigation.class), "Still walking into the wall");
        assertEquals(new Point(3, 2), WorldUtils.vectorToPoint(position(walker)));
    }

    private EntityId standing(short creatureId, float x, float y, CreatureState state) {
        EntityId entityId = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = creatureId;
        entityData.setComponents(entityId, creatureComponent, new Position(0, new Vector3f(x, 0, y)),
                new CreatureAi(0, state, creatureId));
        return entityId;
    }

    private EntityId creature(short creatureId, Point... path) {
        EntityId entityId = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = creatureId;
        List<Vector2> navigationPath = new ArrayList<>();
        for (Point p : path) {
            navigationPath.add(WorldUtils.pointToVector2(p));
        }
        entityData.setComponents(entityId, creatureComponent,
                new Position(0, new Vector3f(path[0].x, 0, path[0].y)),
                new Mobile(false, false, false, KNIGHT_SPEED),
                new Navigation(path[path.length - 1], null, navigationPath));
        return entityId;
    }

    private void step(EntityId entityId, Vector2 from, Vector2 to) {
        entityData.setComponents(entityId, new Position(0, new Vector3f(from.x, 0, from.y)),
                new Navigation(WorldUtils.vectorToPoint(to), null, List.of(from, to)));
    }

    /**
     * Runs the separation and the movement on 4 game ticks a second, like the
     * logic loop does
     */
    private void run(int ticks, IntConsumer afterTick) {
        SeparationSystem separationSystem = new SeparationSystem(entityData, kwdFile(), map(), positionLookup());
        MovementSystem movementSystem = new MovementSystem(entityData, map(), kwdFile());
        for (int tick = 0; tick < ticks; tick++) {
            separationSystem.processTick(1 / 4f);
            movementSystem.processTick(1 / 4f);
            afterTick.accept(tick);
        }
    }

    private Vector2 position(EntityId entityId) {
        Vector3f position = entityData.getComponent(entityId, Position.class).position;
        return new Vector2(position.x, position.z);
    }

    private IKwdFile kwdFile() {
        return (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getCreature" -> creatures.get((Short) args[0]);
            case "getGameLevel" -> ShotFixtures.gameLevel(4);
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private IEntityPositionLookup positionLookup() {
        return (IEntityPositionLookup) Proxy.newProxyInstance(IEntityPositionLookup.class.getClassLoader(), new Class<?>[]{IEntityPositionLookup.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getEntitiesInLocation" -> entitiesIn(new Point((int) args[0], (int) args[1]));
            case "isTileBlocked" -> false;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private List<EntityId> entitiesIn(Point tile) {
        List<EntityId> entities = new ArrayList<>();
        EntitySet positioned = entityData.getEntities(Position.class);
        positioned.forEach(entity -> {
            if (WorldUtils.vectorToPoint(entity.get(Position.class).position).equals(tile)) {
                entities.add(entity.getId());
            }
        });
        positioned.release();
        return entities;
    }

    private IMapController map() {
        Terrain floor = TerrainFixtures.terrain((short) 1, TerrainFixtures.flags(), 0, 0, 0, (short) 0);
        Terrain rock = TerrainFixtures.terrain((short) 2, TerrainFixtures.flags(Terrain.TerrainFlag.SOLID), 0, 0, 0, (short) 0);
        IMapDataInformation<?> mapData = (IMapDataInformation<?>) Proxy.newProxyInstance(IMapDataInformation.class.getClassLoader(),
                new Class<?>[]{IMapDataInformation.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getWidth", "getHeight" -> 10;
            case "getTile" -> tile(args.length == 1 ? (Point) args[0] : new Point((int) args[0], (int) args[1]));
            default -> throw new UnsupportedOperationException(method.getName());
        });

        return (IMapController) Proxy.newProxyInstance(IMapController.class.getClassLoader(), new Class<?>[]{IMapController.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getMapData" -> mapData;
            case "getTerrain" -> solidTiles.contains(tileLocations.get(args[0])) ? rock : floor;
            case "isSolid" -> solidTiles.contains((Point) args[0]);
            case "isWater", "isLava" -> false;
            case "getRoomControllerByCoordinates" -> heartRoom != null && heartRoom.getRoomInstance().getCoordinates().contains((Point) args[0]) ? heartRoom : null;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private IMapTileInformation tile(Point point) {
        return tiles.computeIfAbsent(point, p -> {
            IMapTileInformation tile = (IMapTileInformation) Proxy.newProxyInstance(IMapTileInformation.class.getClassLoader(),
                    new Class<?>[]{IMapTileInformation.class}, (proxy, method, args) -> switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> throw new UnsupportedOperationException(method.getName());
            });
            tileLocations.put(tile, p);
            return tile;
        });
    }
}
