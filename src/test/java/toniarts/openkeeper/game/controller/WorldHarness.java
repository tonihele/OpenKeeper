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
package toniarts.openkeeper.game.controller;

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * A small synthetic world with the real controllers: the map, the rooms, the player controllers and the
 * {@link GameWorldController} on top of them. Only the level file and the services around the game are faked.
 * <p>
 * The map is 9x9. Rock around the edges, claimed path (owned by the keepers) in the middle, a stripe of
 * treasury/lair terrain can be added by the tests with {@link #setTile}.
 */
final class WorldHarness {

    static final short KEEPER = Player.KEEPER1_ID;
    static final short RIVAL = Player.KEEPER2_ID;
    static final short NEUTRAL = Player.NEUTRAL_PLAYER_ID;
    static final short HERO = Player.GOOD_PLAYER_ID;

    static final short ROCK = 1;
    static final short CLAIMED = 3;
    static final short TREASURY_TERRAIN = 4;
    static final short WATER = 5;
    static final short LAVA = 6;
    static final short WALL = 8;
    static final short WORKSHOP_TERRAIN = 9;
    static final short BRIDGE_TERRAIN = 7;
    static final short TREASURY_ROOM = 1;
    static final short BRIDGE_ROOM = 8;
    static final short MAX_GOLD_PER_TILE = 1000;
    static final int TREASURY_COST = 100;

    /** What a call to a stubbed interface returns when nothing was set for the method */
    @FunctionalInterface
    interface Answer extends Function<Object[], Object> {
    }

    final EntityData entityData = new DefaultEntityData();
    final List<Object[]> events = new ArrayList<>();
    final Map<Short, Terrain> terrains = new HashMap<>();
    final Map<EntityId, java.util.Set<EntityId>> sensed = new HashMap<>();
    final Map<Short, Room> rooms = new HashMap<>();
    final Map<Short, Room> roomsByTerrain = new HashMap<>();
    final Map<Integer, GameObject> objects = new HashMap<>();
    final Map<Integer, Trap> traps = new HashMap<>();
    final List<toniarts.openkeeper.tools.convert.map.KeeperSpell> keeperSpells = new ArrayList<>();
    final Map<Short, toniarts.openkeeper.tools.convert.map.Shot> shots = new HashMap<>();
    final toniarts.openkeeper.game.task.ITaskManager taskManagerStub = proxy(toniarts.openkeeper.game.task.ITaskManager.class, (m, a) -> NOTHING);
    /** What the creatures navigate with, set it before creating the controllers that should use it */
    toniarts.openkeeper.game.navigation.INavigationService navigation = proxy(toniarts.openkeeper.game.navigation.INavigationService.class, (m, a) -> NOTHING);
    final List<toniarts.openkeeper.tools.convert.map.Variable.Availability> availabilities = new ArrayList<>();
    final List<toniarts.openkeeper.tools.convert.map.Variable.PlayerAlliance> alliances = new ArrayList<>();
    final Map<Integer, toniarts.openkeeper.game.data.ActionPoint> actionPoints = new HashMap<>();
    final List<Object[]> endedGames = new ArrayList<>();
    final Map<Short, Creature> creatures = new HashMap<>();
    final Map<Integer, Door> doors = new HashMap<>();
    final Map<Short, Keeper> keepers = new HashMap<>();
    final Map<Short, Player> playersById = new HashMap<>();
    final Map<Short, IPlayerController> playerControllers = new HashMap<>();
    final Map<MiscType, MiscVariable> settings = new DefaultingSettings();
    final List<Thing.Room> roomThings = new ArrayList<>();
    /** The things of the level by their type, the rooms are the room things */
    final Map<Class<?>, List<?>> things = new HashMap<>();
    final List<EntityId> positioned = new ArrayList<>();
    final GameMap map;
    final IKwdFile kwd;
    final ILevelInfo levelInfo;
    final IGameController gameController;
    final GameEventService eventService;
    final List<Short> enemyBreaches = new ArrayList<>();
    /** The level script records, by id */
    final Map<Integer, toniarts.openkeeper.tools.convert.map.Trigger> triggers = new HashMap<>();
    /** The level flags the scripts read and set, zero unless set */
    final Map<Integer, Integer> flags = new HashMap<>();
    final double[] time = {0};
    GameWorldController world;
    IEntityPositionLookup lookup;

    WorldHarness() {
        this(9, 9);
    }

    WorldHarness(int width, int height) {
        things.put(Thing.Room.class, roomThings);
        short[][] terrainIds = new short[height][width];
        short[][] owners = new short[height][width];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                boolean edge = x == 0 || y == 0 || x == width - 1 || y == height - 1;
                terrainIds[y][x] = edge ? ROCK : CLAIMED;
                owners[y][x] = edge ? NEUTRAL : KEEPER;
            }
        }
        map = toniarts.openkeeper.tools.convert.map.TerrainFixtures.map(terrainIds, owners);

        terrains.put(ROCK, toniarts.openkeeper.tools.convert.map.TerrainFixtures.terrain(ROCK,
                toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags(Terrain.TerrainFlag.SOLID, Terrain.TerrainFlag.TAGGABLE),
                0, 165, 660, WALL));
        terrains.put(WALL, WorldFixtures.terrain(WALL, WALL, 900, Terrain.TerrainFlag.SOLID, Terrain.TerrainFlag.OWNABLE, Terrain.TerrainFlag.TAGGABLE));
        terrains.put(CLAIMED, WorldFixtures.terrain(CLAIMED, CLAIMED, 0, Terrain.TerrainFlag.OWNABLE));
        terrains.put(TREASURY_TERRAIN, WorldFixtures.terrain(TREASURY_TERRAIN, CLAIMED, 0,
                Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE));
        terrains.put(WATER, WorldFixtures.terrain(WATER, WATER, 0, Terrain.TerrainFlag.WATER));
        terrains.put(LAVA, WorldFixtures.terrain(LAVA, LAVA, 0, Terrain.TerrainFlag.LAVA));
        terrains.put(BRIDGE_TERRAIN, WorldFixtures.terrain(BRIDGE_TERRAIN, WATER, 0,
                Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE));
        WorldFixtures.setLiquids(map, terrains.get(WATER), terrains.get(LAVA));

        Room treasury = WorldFixtures.room(TREASURY_ROOM, "Treasury", TREASURY_TERRAIN, TREASURY_COST, 50,
                Room.TileConstruction.NORMAL, Room.RoomFlag.BUILDABLE, Room.RoomFlag.PLACEABLE_ON_LAND);
        addRoom(treasury);
        terrains.put(WORKSHOP_TERRAIN, WorldFixtures.terrain(WORKSHOP_TERRAIN, CLAIMED, 0, Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE));
        addRoom(WorldFixtures.room(TrapPlacementValidator.WORKSHOP_ROOM_ID, "Workshop", WORKSHOP_TERRAIN, 150, 50,
                Room.TileConstruction.NORMAL, Room.RoomFlag.BUILDABLE, Room.RoomFlag.PLACEABLE_ON_LAND));

        // The gold pile object stored in the treasuries and the loose gold
        GameObject pile = GameObjectFixtures.gameObject((short) 3, new ArtResource(),
                new ArtResource(), new ArtResource(), new ArtResource());
        pile.getFlags().add(GameObject.ObjectFlag.OBJECT_TYPE_GOLD);
        objects.put(3, pile);
        GameObject loose = GameObjectFixtures.gameObject((short) 1, new ArtResource());
        loose.getFlags().add(GameObject.ObjectFlag.OBJECT_TYPE_GOLD);
        loose.getFlags().add(GameObject.ObjectFlag.CAN_BE_PICKED_UP);
        loose.getFlags().add(GameObject.ObjectFlag.PLACEABLE);
        objects.put(1, loose);

        settings.put(MiscType.MAX_GOLD_PER_TREASURY_TILE, VariableFixtures.miscVariable(MiscType.MAX_GOLD_PER_TREASURY_TILE, MAX_GOLD_PER_TILE));
        settings.put(MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST, VariableFixtures.miscVariable(MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST, 50));
        settings.put(MiscType.TRAP_SELL_VALUE_PERCENTAGE_OF_COST, VariableFixtures.miscVariable(MiscType.TRAP_SELL_VALUE_PERCENTAGE_OF_COST, 50));
        settings.put(MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY, VariableFixtures.miscVariable(MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY, 500));
        settings.put(MiscType.MAX_NUMBER_OF_THINGS_IN_HAND, VariableFixtures.miscVariable(MiscType.MAX_NUMBER_OF_THINGS_IN_HAND, 8));

        Creature imp = WorldFixtures.creature((short) 1, Creature.CreatureFlag.IS_WORKER, Creature.CreatureFlag.CAN_BE_PICKED_UP, Creature.CreatureFlag.CAN_BE_SLAPPED);
        creatures.put((short) 1, imp);

        for (short id : new short[]{HERO, NEUTRAL, KEEPER, RIVAL}) {
            Keeper keeper = new Keeper(false, id);
            keepers.put(id, keeper);
            playersById.put(id, WorldFixtures.player(id, 0));
        }

        kwd = proxy(IKwdFile.class, (method, args) -> {
            return switch (method.getName()) {
                case "getMap" -> map;
                case "getTerrain" -> terrains.get((Short) args[0]);
                case "getTerrainList" -> terrains.values();
                case "getRoomById" -> rooms.get(((Number) args[0]).shortValue());
                case "getRoomByTerrain" -> roomsByTerrain.get((Short) args[0]);
                case "getDoors" -> new ArrayList<>(doors.values());
                case "getTraps" -> new ArrayList<>(traps.values());
                case "getCreature" -> creatures.get((Short) args[0]);
                case "getCreatureList" -> creatures.values();
                case "getCreatureStats" -> toniarts.openkeeper.tools.convert.map.ResearchFixtures.levelStats(100);
                case "getKeeperSpells" -> new ArrayList<>(keeperSpells);
                case "getShotById" -> shots.get((Short) args[0]);
                case "getKeeperSpellById" -> keeperSpells.stream().filter(k -> k.getKeeperSpellId() == ((Number) args[0]).shortValue()).findFirst().orElse(null);
                case "getAvailabilities" -> new ArrayList<>(availabilities);
                case "getPlayerAlliances" -> new java.util.HashSet<>(alliances);
                case "getRooms" -> new ArrayList<>(rooms.values());
                case "getObject" -> objects.get(((Number) args[0]).intValue());
                case "getTrapById" -> traps.get(((Number) args[0]).intValue());
                case "getDoorById" -> doors.get(((Number) args[0]).intValue());
                case "getPlayer" -> playersById.get((Short) args[0]);
                case "getPlayers" -> playersById;
                case "getVariables" -> settings;
                case "getGameLevel" -> WorldFixtures.level(4);
                case "getThings" -> things.getOrDefault(args[0], List.of());
                case "getImp" -> creatures.get((short) 1);
                case "getTriggers" -> triggers;
                default -> NOTHING;
            };
        });
        levelInfo = proxy(ILevelInfo.class, (method, args) -> switch (method.getName()) {
            case "getLevelData" -> kwd;
            case "getPlayers" -> keepers;
            case "getPlayer" -> keepers.get((Short) args[0]);
            case "getActionPoint" -> actionPoints.get(((Number) args[0]).intValue());
            case "getActionPoints" -> new ArrayList<>(actionPoints.values());
            case "getFlag" -> flags.getOrDefault(((Number) args[0]).intValue(), 0);
            case "setFlag" -> {
                flags.put(((Number) args[0]).intValue(), ((Number) args[1]).intValue());
                yield NOTHING;
            }
            default -> NOTHING;
        });
        eventService = proxy(GameEventService.class, (method, args) -> {
            events.add(prepend(method.getName(), args));
            return NOTHING;
        });
        gameController = proxy(IGameController.class, (method, args) -> switch (method.getName()) {
            case "getPlayerControllers" -> playerControllers;
            case "getPlayerController" -> playerControllers.get((Short) args[0]);
            case "getLevelInfo" -> levelInfo;
            case "getGameWorldController" -> world;
            case "getEntityLookupService" -> positions();
            case "getTaskManager" -> taskManagerStub;
            case "getNavigationService" -> navigation;
            case "getGameEventService" -> eventService;
            case "endGame" -> {
                endedGames.add(args);
                yield NOTHING;
            }
            case "onEnemyBreached" -> {
                enemyBreaches.add((Short) args[0]);
                yield NOTHING;
            }
            default -> NOTHING;
        });
    }

    static final Object NOTHING = new Object();

    static Object[] prepend(Object first, Object[] rest) {
        Object[] result = new Object[(rest == null ? 0 : rest.length) + 1];
        result[0] = first;
        if (rest != null) {
            System.arraycopy(rest, 0, result, 1, rest.length);
        }
        return result;
    }

    /** A fighting creature type */
    Creature addCreature(int creatureId) {
        Creature creature = WorldFixtures.creature((short) creatureId, Creature.CreatureFlag.CAN_BE_SLAPPED, Creature.CreatureFlag.CAN_BE_PICKED_UP);
        creatures.put((short) creatureId, creature);
        return creature;
    }

    /** Defines a game object of the given kind, the special ones are the ones the keepers click */
    GameObject addObject(int objectId, GameObject.ObjectFlag... flags) {
        GameObject object = GameObjectFixtures.gameObject((short) objectId, new ArtResource());
        object.getFlags().addAll(java.util.List.of(flags));
        objects.put(objectId, object);
        return object;
    }

    /** A pickable object entity of the keeper, standing on a tile */
    EntityId objectEntity(int objectId, toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType type,
            short owner, int x, int y) {
        EntityId entity = entityData.createEntity();
        entityData.setComponent(entity, new toniarts.openkeeper.game.component.ObjectComponent((short) objectId, type));
        entityData.setComponent(entity, new toniarts.openkeeper.game.component.Owner(owner, owner));
        entityData.setComponent(entity, new toniarts.openkeeper.game.component.Position(0, WorldUtils.pointToVector3f(x, y)));
        entityData.setComponent(entity, new toniarts.openkeeper.game.component.Interaction(true, true, true, false, false));
        entityData.setComponent(entity, new toniarts.openkeeper.game.component.Health(100, 100));
        positioned.add(entity);
        return entity;
    }

    void addRoom(Room room) {
        rooms.put(room.getRoomId(), room);
        roomsByTerrain.put(room.getTerrainId(), room);
    }

    void setTile(int x, int y, short terrainId, short owner) {
        WorldFixtures.setTile(map, x, y, terrainId, owner);
    }

    void fill(int x1, int y1, int x2, int y2, short terrainId, short owner) {
        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                setTile(x, y, terrainId, owner);
            }
        }
    }

    /** Creates the controllers, call after the map and the rooms have been set */
    GameWorldController start() {
        for (short id : keepers.keySet()) {
            playerControllers.put(id, new PlayerController(kwd, keepers.get(id), kwd.getImp(), entityData, settings));
        }
        IGameTimer timer = () -> time[0];
        world = new GameWorldController(gameController, levelInfo, entityData, settings, playerControllers, timer, eventService);
        world.setEntityPositionLookup(positions());
        return world;
    }

    IEntityPositionLookup positions() {
        if (lookup != null) {
            return lookup;
        }
        return proxy(IEntityPositionLookup.class, (method, args) -> {
            if (method.getName().equals("getEntitiesInLocation")) {
                Point tile = args.length == 1 ? (args[0] instanceof toniarts.openkeeper.game.map.IMapTileInformation info ? info.getLocation() : (Point) args[0]) : new Point(((Number) args[0]).intValue(), ((Number) args[1]).intValue());
                List<EntityId> result = new ArrayList<>();
                for (EntityId entityId : positioned) {
                    toniarts.openkeeper.game.component.Position position = entityData.getComponent(entityId, toniarts.openkeeper.game.component.Position.class);
                    if (position != null && tile.equals(WorldUtils.vectorToPoint(position.position))) {
                        result.add(entityId);
                    }
                }
                return result;
            }
            if (method.getName().equals("getSensedEntities")) {
                return sensed.getOrDefault((EntityId) args[0], java.util.Set.of());
            }
            if (method.getName().equals("getEntityLocation")) {
                toniarts.openkeeper.game.component.Position position = entityData.getComponent((EntityId) args[0], toniarts.openkeeper.game.component.Position.class);
                return position == null ? null : world.getMapController().getMapData().getTile(WorldUtils.vectorToPoint(position.position));
            }
            return NOTHING;
        });
    }

    IMapTileController tile(int x, int y) {
        return world.getMapController().getMapData().getTile(x, y);
    }

    IRoomController roomAt(int x, int y) {
        return world.getMapController().getRoomControllerByCoordinates(new Point(x, y));
    }

    void build(int x1, int y1, int x2, int y2, short playerId, short roomId) {
        world.build(new Vector2f(x1, y1), new Vector2f(x2, y2), playerId, roomId);
        drainRoomActions();
    }

    void sell(int x1, int y1, int x2, int y2, short playerId) {
        world.sell(new Vector2f(x1, y1), new Vector2f(x2, y2), playerId);
        drainRoomActions();
    }

    void drainRoomActions() {
        for (int i = 0; i < 50; i++) {
            world.processRoomActions();
        }
    }

    long eventCount(String method) {
        return events.stream().filter(e -> e[0].equals(method)).count();
    }

    @SuppressWarnings("unchecked")
    static <T> T proxy(Class<T> type, Handler handler) {
        InvocationHandler invocationHandler = (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> type.getSimpleName() + " stub";
                };
            }
            Object result = handler.handle(method, args);
            if (result == NOTHING) {
                return defaultValue(method.getReturnType());
            }
            return result;
        };
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, invocationHandler);
    }

    @FunctionalInterface
    interface Handler {

        Object handle(Method method, Object[] args) throws Throwable;
    }

    private static Object defaultValue(Class<?> type) {
        if (type == void.class || !type.isPrimitive() && !Collection.class.isAssignableFrom(type) && !Map.class.isAssignableFrom(type)) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        } else if (type == int.class) {
            return 0;
        } else if (type == short.class) {
            return (short) 0;
        } else if (type == float.class) {
            return 0f;
        } else if (type == double.class) {
            return 0d;
        } else if (type == long.class) {
            return 0L;
        } else if (type == List.class || type == Collection.class) {
            return List.of();
        } else if (type == Set.class) {
            return Set.of();
        } else if (type == Map.class) {
            return Map.of();
        }
        return null;
    }

    /** Game settings that are zero unless set */
    private static final class DefaultingSettings extends HashMap<MiscType, MiscVariable> {

        @Override
        public MiscVariable get(Object key) {
            MiscVariable value = super.get(key);
            if (value == null) {
                value = VariableFixtures.miscVariable((MiscType) key, 0);
            }
            return value;
        }
    }
}
