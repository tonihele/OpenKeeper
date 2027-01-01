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
package toniarts.openkeeper.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Placeable;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.object.ObjectController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * level_loose_gold on a faked game of 10x10 tiles: the entities are real, the map and the path finding are stand-ins.
 * The rules it asks are the game's own: the fetch task's reach and whether a creature may pick an object up.
 */
class LooseGoldToolTest {

    private static final short KEEPER = 3;
    private static final short ENEMY = 4;
    private static final short NOBODY = 0;

    private final EntityData entityData = new DefaultEntityData();
    private final Map<Point, Short> owners = new HashMap<>();
    private final Set<Point> noPath = new HashSet<>();
    private final Set<Point> water = new HashSet<>();

    // ------------------------------------------------------------ the answers
    @Test
    void noGoldGivesEmptyTotals() {
        worker(1, 1);
        Map<String, Object> answer = call();
        assertEquals("off", answer.get("fog"));
        assertEquals(1, answer.get("workers"));
        assertEquals(0, answer.get("count"));
        assertEquals(0, answer.get("gold"));
        assertEquals(0, answer.get("fetchableGold"));
        assertEquals(List.of(), answer.get("piles"));
        assertFalse(answer.containsKey("cut"));
    }

    @Test
    void pilesComeTheLargestFirstWithOwnerIdAndReach() {
        worker(1, 1);
        own(new Point(2, 2), KEEPER);
        own(new Point(5, 5), KEEPER);
        EntityId small = gold(2, 2, 100);
        EntityId large = gold(5, 5, 900);
        Map<String, Object> answer = call();
        assertEquals(2, answer.get("count"));
        assertEquals(1000, answer.get("gold"));
        assertEquals(1000, answer.get("fetchableGold"));
        assertEquals(List.of(
                pile(5, 5, 900, KEEPER, true, true, large),
                pile(2, 2, 100, KEEPER, true, true, small)), answer.get("piles"));
    }

    @Test
    void twoPilesOnOneTileAreOne() {
        worker(1, 1);
        own(new Point(4, 4), KEEPER);
        EntityId first = gold(4, 4, 100);
        EntityId second = gold(4, 4, 250);
        Map<String, Object> answer = call();
        assertEquals(1, answer.get("count"));
        assertEquals(350, answer.get("gold"));
        assertEquals(List.of(pile(4, 4, 350, KEEPER, true, true, first, second)), answer.get("piles"));
    }

    @Test
    void storedGoldCarriedGoldAndGoldInTheHandAreNotLoose() {
        EntityId imp = worker(1, 1);
        entityData.setComponent(imp, new Gold(75, 300));
        EntityId stored = gold(2, 2, 500);
        entityData.setComponent(stored, new Stored(entityData.createEntity(), ObjectType.GOLD));
        EntityId held = gold(3, 3, 500);
        entityData.removeComponent(held, Position.class);
        assertEquals(0, call().get("count"));
    }

    @Test
    void aPileWithoutAPathIsNotReachable() {
        worker(1, 1);
        own(new Point(6, 6), KEEPER);
        noPath.add(new Point(6, 6));
        EntityId id = gold(6, 6, 300);
        Map<String, Object> answer = call();
        assertEquals(300, answer.get("gold"));
        assertEquals(0, answer.get("fetchableGold"));
        assertEquals(List.of(pile(6, 6, 300, KEEPER, false, true, id)), answer.get("piles"));
    }

    @Test
    void aPileOffOurFloorIsNotFetchedButOneOnWaterIs() {
        worker(1, 1);
        own(new Point(2, 2), ENEMY);
        water.add(new Point(3, 3));
        EntityId foreign = gold(2, 2, 200);
        EntityId wet = gold(3, 3, 100);
        Map<String, Object> answer = call();
        assertEquals(100, answer.get("fetchableGold"));
        assertEquals(List.of(
                pile(2, 2, 200, ENEMY, true, false, foreign),
                pile(3, 3, 100, null, true, true, wet)), answer.get("piles"));
    }

    @Test
    void withoutAWorkerNothingIsReachable() {
        own(new Point(2, 2), KEEPER);
        gold(2, 2, 200);
        Map<String, Object> answer = call();
        assertEquals(0, answer.get("workers"));
        assertEquals(0, answer.get("fetchableGold"));
    }

    // ------------------------------------------------------------ fog, filters, limit
    @Test
    void theFogHidesWhatTheKeeperDoesNotSee() {
        worker(1, 1);
        gold(2, 2, 200);
        gold(8, 8, 900);
        Predicate<Point> near = p -> p.x < 5;
        Map<String, Object> answer = call(true, near, Map.of());
        assertEquals("on", answer.get("fog"));
        assertEquals(1, answer.get("count"));
        assertEquals(200, answer.get("gold"));
        assertEquals(1, ((List<?>) answer.get("piles")).size());
        // off, the same rule does not apply
        assertEquals(1100, call(false, near, Map.of()).get("gold"));
    }

    @Test
    void theLimitCutsAndSaysSoTheTotalsCountAll() {
        worker(1, 1);
        gold(2, 2, 100);
        gold(3, 3, 300);
        gold(4, 4, 200);
        Map<String, Object> answer = call(false, p -> true, Map.of("limit", 1));
        assertEquals(3, answer.get("count"));
        assertEquals(600, answer.get("gold"));
        assertEquals(1, ((List<?>) answer.get("piles")).size());
        assertEquals("2 more tiles not listed (limit 1)", answer.get("cut"));

        Map<String, Object> numbers = call(false, p -> true, Map.of("countOnly", true));
        assertEquals(600, numbers.get("gold"));
        assertFalse(numbers.containsKey("piles"));
    }

    @Test
    void theAreaTheOwnerAndNearFilter() {
        worker(1, 1);
        own(new Point(2, 2), KEEPER);
        own(new Point(8, 8), ENEMY);
        gold(2, 2, 100);
        gold(8, 8, 900);
        assertEquals(100, call(false, p -> true, Map.of("x1", 4, "y1", 4, "x2", 0, "y2", 0)).get("gold"));
        assertEquals(900, call(false, p -> true, Map.of("owner", "enemy")).get("gold"));
        assertEquals(100, call(false, p -> true, Map.of("near", List.of(0, 0), "radius", 2)).get("gold"));

        Map<String, Object> closest = call(false, p -> true, Map.of("near", List.of(0, 0)));
        List<Map<String, Object>> piles = piles(closest);
        assertEquals(List.of(2, 2), piles.get(0).get("tile"), "with near the closest first, not the largest");
        assertEquals(2, piles.get(0).get("distance"));
    }

    @Test
    void badArgumentsAreRefused() {
        for (Map<String, Object> bad : List.<Map<String, Object>>of(
                Map.of("limit", 0), Map.of("x1", 1), Map.of("x1", 0, "y1", 0, "x2", 10, "y2", 0),
                Map.of("owner", "nobody"), Map.of("near", List.of(10, 0)), Map.of("radius", 3),
                Map.of("countOnly", "yes"), Map.of("colour", "gold"))) {
            assertThrows(ToolException.class, () -> call(false, p -> true, bad), bad::toString);
        }
    }

    @Test
    void theRegisteredToolAnswers() {
        worker(1, 1);
        gold(2, 2, 200);
        WorldTools tools = WorldTools.forSource(McpWorldServer.jsonMapper(), () -> source());
        var result = tools.call("level_loose_gold", Map.of());
        assertFalse(result.isError(), () -> result.content().toString());
        assertTrue(result.content().toString().contains("\"gold\":200"), () -> result.content().toString());
    }

    // ------------------------------------------------------------ helpers
    private Map<String, Object> call() {
        return call(false, p -> true, Map.of());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> call(boolean fog, Predicate<Point> sees, Map<String, Object> arguments) {
        WorldSource source = source();
        LevelLooseGoldTools tool = new LevelLooseGoldTools(() -> source, fog, w -> sees);
        return (Map<String, Object>) tool.looseGold(new ToolArgs(arguments, LevelLooseGoldTools.ARGUMENTS));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> piles(Map<String, Object> answer) {
        return (List<Map<String, Object>>) answer.get("piles");
    }

    private static Map<String, Object> pile(int x, int y, int gold, Short owner, boolean reachable, boolean fetch,
            EntityId... ids) {
        Map<String, Object> result = new HashMap<>();
        result.put("tile", List.of(x, y));
        result.put("gold", gold);
        result.put("ids", java.util.Arrays.stream(ids).map(EntityId::getId).toList());
        if (owner != null) {
            result.put("owner", owner);
        }
        result.put("reachable", reachable);
        result.put("workersFetch", fetch);
        return result;
    }

    private void own(Point p, short owner) {
        owners.put(p, owner);
    }

    private EntityId gold(int x, int y, int amount) {
        EntityId id = entityData.createEntity();
        entityData.setComponent(id, new ObjectComponent((short) 1, ObjectType.GOLD));
        entityData.setComponent(id, new Gold(amount, 3000));
        entityData.setComponent(id, new Placeable());
        entityData.setComponent(id, new Position(0, WorldUtils.pointToVector3f(new Point(x, y))));
        return id;
    }

    private EntityId worker(int x, int y) {
        EntityId id = entityData.createEntity();
        CreatureComponent creature = new CreatureComponent();
        creature.worker = true;
        entityData.setComponent(id, creature);
        entityData.setComponent(id, new Owner(KEEPER, KEEPER));
        entityData.setComponent(id, new Health(100, 100));
        entityData.setComponent(id, new Position(0, WorldUtils.pointToVector3f(new Point(x, y))));
        return id;
    }

    // ------------------------------------------------------------ the stand-ins
    private static <T> T fake(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                case "toString":
                    return type.getSimpleName();
                default:
                    return handler.invoke(proxy, method, args);
            }
        }));
    }

    private static Object unexpected(java.lang.reflect.Method method) {
        throw new UnsupportedOperationException(method.getName());
    }

    private IMapTileController tile(Point p) {
        return fake(IMapTileController.class, (proxy, method, args) -> switch (method.getName()) {
            case "getOwnerId" -> owners.getOrDefault(p, NOBODY);
            case "getLocation" -> p;
            case "getX" -> p.x;
            case "getY" -> p.y;
            default -> unexpected(method);
        });
    }

    private IMapController map() {
        IMapDataInformation<?> data = fake(IMapDataInformation.class, (proxy, method, args) -> switch (method.getName()) {
            case "getWidth", "getHeight" -> 10;
            case "getTile" -> tile(args.length == 1 ? (Point) args[0] : new Point((int) args[0], (int) args[1]));
            default -> unexpected(method);
        });
        return fake(IMapController.class, (proxy, method, args) -> switch (method.getName()) {
            case "getMapData" -> data;
            case "isWater" -> water.contains((Point) args[0]);
            default -> unexpected(method);
        });
    }

    private WorldSource source() {
        IMapController map = map();
        INavigationService navigation = fake(INavigationService.class, (proxy, method, args) -> switch (method.getName()) {
            case "isAccessible" -> !noPath.contains(((IMapTileInformation) args[1]).getLocation());
            case "isReachable" -> !noPath.contains((Point) args[1]);
            default -> unexpected(method);
        });
        IObjectsController objects = fake(IObjectsController.class, (proxy, method, args) -> method.getName().equals("createController")
                ? new ObjectController((EntityId) args[0], entityData, null, null, map, null, 4) : unexpected(method));
        IGameWorldController world = fake(IGameWorldController.class, (proxy, method, args)
                -> method.getName().equals("getObjectsController") ? objects : unexpected(method));
        IGameController game = fake(IGameController.class, (proxy, method, args) -> switch (method.getName()) {
            case "getNavigationService" -> navigation;
            case "getGameWorldController" -> world;
            default -> unexpected(method);
        });
        return fake(WorldSource.class, (proxy, method, args) -> switch (method.getName()) {
            case "read" -> ((java.util.function.Supplier<?>) args[0]).get();
            case "width", "height" -> 10;
            case "entityData" -> entityData;
            case "map" -> map;
            case "game" -> game;
            case "creatureController" -> creature((EntityId) args[0]);
            default -> method.isDefault() ? InvocationHandler.invokeDefault(proxy, method, args) : unexpected(method);
        });
    }

    private ICreatureController creature(EntityId id) {
        return fake(ICreatureController.class, (proxy, method, args) -> switch (method.getName()) {
            case "getEntityId" -> id;
            case "getPosition" -> {
                Point p = WorldUtils.vectorToPoint(entityData.getComponent(id, Position.class).position);
                yield WorldUtils.pointToVector3f(p);
            }
            default -> unexpected(method);
        });
    }
}
