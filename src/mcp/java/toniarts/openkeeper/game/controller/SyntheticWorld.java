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

import toniarts.openkeeper.mcp.Rejections;
import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.OptionLevel;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.BattleSystem;
import toniarts.openkeeper.game.logic.CasinoSystem;
import toniarts.openkeeper.game.logic.ChickenAiSystem;
import toniarts.openkeeper.game.logic.CreatureAiSystem;
import toniarts.openkeeper.game.logic.CreatureDisturbanceSystem;
import toniarts.openkeeper.game.logic.CreatureExperienceSystem;
import toniarts.openkeeper.game.logic.CreatureFallSystem;
import toniarts.openkeeper.game.logic.CreatureMoodSystem;
import toniarts.openkeeper.game.logic.CreatureSleepSystem;
import toniarts.openkeeper.game.logic.CreatureViewSystem;
import toniarts.openkeeper.game.logic.DeathSystem;
import toniarts.openkeeper.game.logic.DecaySystem;
import toniarts.openkeeper.game.logic.GraveyardSystem;
import toniarts.openkeeper.game.logic.HaulingSystem;
import toniarts.openkeeper.game.logic.HealthSystem;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.logic.IGameLogicUpdatable;
import toniarts.openkeeper.game.logic.LooseObjectSystem;
import toniarts.openkeeper.game.logic.ManaCalculatorLogic;
import toniarts.openkeeper.game.logic.MovementSystem;
import toniarts.openkeeper.game.logic.PayDaySystem;
import toniarts.openkeeper.game.logic.SlapSystem;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.game.task.ITaskManager;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.SyntheticLevel;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * A headless game on the synthetic level of the {@link WorldHarness}: the real {@link GameController} with its
 * world, navigation, positions and task manager, plus the game logic systems that work without the original
 * game files. Time only moves when {@link #step} is called, on the calling thread.
 */
public final class SyntheticWorld {

    public static final short KEEPER = WorldHarness.KEEPER;
    public static final short RIVAL = WorldHarness.RIVAL;
    public static final int MIN_SIZE = 9;
    public static final int MAX_SIZE = 64;
    /** The logic ticks per second of the synthetic level */
    public static final int TICKS_PER_SECOND = 4;
    /** Movement runs this many times per logic tick, like the 60 fps steering loop */
    static final int STEERING_STEPS_PER_TICK = 15;
    static final int STARTING_GOLD = 5000;

    private final WorldHarness w;
    private final GameController game;
    private final List<IGameLogicUpdatable> logic = new ArrayList<>();
    private final List<IGameLogicUpdatable> steering = new ArrayList<>();
    private final Map<String, String> errors = new LinkedHashMap<>();
    private final Map<String, Integer> events = new TreeMap<>();
    private final long seed;
    private long ticks;

    public SyntheticWorld(int width, int height, long seed) {
        if (width < MIN_SIZE || height < MIN_SIZE || width > MAX_SIZE || height > MAX_SIZE) {
            throw new IllegalArgumentException("The map size must be from " + MIN_SIZE + " to " + MAX_SIZE + " tiles a side");
        }
        this.seed = seed;
        // The game logic draws from the shared random of jME
        FastMath.rand.setSeed(seed);
        w = new WorldHarness(width, height);
        defineLevel();
        w.settings.put(MiscType.MAXIMUM_MANA_THRESHOLD, VariableFixtures.miscVariable(MiscType.MAXIMUM_MANA_THRESHOLD, 200000));
        w.settings.put(MiscType.PAY_DAY_FREQUENCY_SECONDS, VariableFixtures.miscVariable(MiscType.PAY_DAY_FREQUENCY_SECONDS, 300));
        w.settings.put(MiscType.MODIFY_ANGER_IN_COMPANY_OF_HATED_CREATURES_PER_SECOND, VariableFixtures.miscVariable(MiscType.MODIFY_ANGER_IN_COMPANY_OF_HATED_CREATURES_PER_SECOND, 150));
        layOut(width, height);

        // The game events go to the players through the player service, here they are only counted
        PlayerService playerService = WorldHarness.proxy(PlayerService.class, (method, args) -> {
            if (method.getName().equals("sendEvent")) {
                events.merge(String.valueOf(args[0]), 1, Integer::sum);
            }
            return WorldHarness.NOTHING;
        });
        game = new GameController(w.kwd, (java.util.List<toniarts.openkeeper.game.data.Keeper>) null, false, w.entityData, w.settings, playerService);
        GameWorldController world = (GameWorldController) game.getGameWorldController();
        ITaskManager taskManager = game.getTaskManager();
        addSystems(world, taskManager);
        game.start();
        for (IGameLogicUpdatable updatable : logic) {
            if (updatable != game) {
                updatable.start();
            }
        }
        for (IGameLogicUpdatable updatable : steering) {
            updatable.start();
        }
        world.processRoomActions();
        for (short keeper : new short[]{KEEPER, RIVAL}) {
            world.addGold(keeper, STARTING_GOLD);
            // The keepers of the synthetic level can build all its rooms
            for (Room room : w.kwd.getRooms()) {
                game.getPlayerControllers().get(keeper).getRoomControl().setTypeAvailable(room, true);
            }
        }
        populate(width, height);
    }

    /** The room types: id, name and how they are built */
    static final Object[][] ROOM_TYPES = {
        {1, "Treasury", Room.TileConstruction.NORMAL},
        {2, "Lair", Room.TileConstruction.NORMAL},
        {4, "Hatchery", Room.TileConstruction.NORMAL},
        {6, "Library", Room.TileConstruction.NORMAL},
        {7, "Training Room", Room.TileConstruction.NORMAL},
        {10, "Work Shop", Room.TileConstruction.NORMAL},
        {11, "Prison", Room.TileConstruction.DOUBLE_QUAD},
        {12, "Torture Chamber", Room.TileConstruction.NORMAL},
        {14, "Graveyard", Room.TileConstruction.NORMAL},
        {15, "Casino", Room.TileConstruction.NORMAL},};

    static final Object[][] TERRAIN_NAMES = {
        {WorldHarness.ROCK, "Earth"},
        {WorldHarness.CLAIMED, "Claimed Path"},
        {WorldHarness.TREASURY_TERRAIN, "Treasury"},
        {WorldHarness.WATER, "Water"},
        {WorldHarness.LAVA, "Lava"},
        {WorldHarness.WALL, "Wall"},
        {WorldHarness.BRIDGE_TERRAIN, "Bridge"},
        {WorldHarness.WORKSHOP_TERRAIN, "Workshop"},};

    static final short IMP = 1;
    static final short LAIR_OBJECT = 20;
    static final short HATCHERY_COOP_OBJECT = 33;

    private void defineLevel() {
        w.rooms.clear();
        w.roomsByTerrain.clear();
        // Rooms are built on player coloured land, which is what claimed floor is
        w.terrains.get(WorldHarness.CLAIMED).getFlags().add(Terrain.TerrainFlag.PLAYER_COLOURED_PATH);
        for (Object[] type : ROOM_TYPES) {
            short roomId = ((Integer) type[0]).shortValue();
            short terrainId = roomId == 1 ? WorldHarness.TREASURY_TERRAIN : (short) (20 + roomId);
            if (roomId != 1) {
                w.terrains.put(terrainId, WorldFixtures.terrain(terrainId, WorldHarness.CLAIMED, 0, Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE));
            }
            if (roomId != 1) {
                SyntheticLevel.name(w.terrains.get(terrainId), (String) type[1]);
            }
            Room room = WorldFixtures.room(roomId, (String) type[1], terrainId, 100, 50, (Room.TileConstruction) type[2],
                    Room.RoomFlag.BUILDABLE, Room.RoomFlag.PLACEABLE_ON_LAND);
            if (roomId == 4) {
                WorldFixtures.roomObjects(room, HATCHERY_COOP_OBJECT);
            }
            w.addRoom(room);
        }
        w.addObject(LAIR_OBJECT);
        w.addObject(HATCHERY_COOP_OBJECT);
        // The pillars of the rooms
        for (int pillar : new int[]{76, 78, 80, 82, 84, 85}) {
            w.addObject(pillar);
        }
        // The furniture of the prison (door, bars), torture chamber (wheel, coals, water), graveyard (crypt) and
        // casino (roulette wheel and table, pay out adjuster)
        for (int furniture : new int[]{109, 116, 8, 62, 63, 75, 30, 87, 95}) {
            w.addObject(furniture);
        }
        for (Object[] terrain : TERRAIN_NAMES) {
            Terrain t = w.terrains.get((Short) terrain[0]);
            if (t != null) {
                SyntheticLevel.name(t, (String) terrain[1]);
            }
        }
        w.creatures.put(IMP, SyntheticLevel.creature(IMP, "Imp", true, (short) 0));
        w.creatures.put((short) 2, SyntheticLevel.creature((short) 2, "Goblin", false, LAIR_OBJECT, Creature.JobType.TRAIN));
        w.creatures.put((short) 3, SyntheticLevel.creature((short) 3, "Warlock", false, LAIR_OBJECT, Creature.JobType.RESEARCH));
        w.creatures.put((short) 4, SyntheticLevel.creature((short) 4, "Troll", false, LAIR_OBJECT, Creature.JobType.MANUFACTURE));
        for (short keeper : new short[]{KEEPER, RIVAL}) {
            w.playersById.put(keeper, WorldFixtures.player(keeper, 0));
        }
    }

    /**
     * The game logic of {@code GameLoopManager} that runs on the synthetic level, in the same order. Left out:
     * the keeper AI, the triggers of a real level, the dungeon heart construction and the possession
     */
    private void addSystems(GameWorldController world, ITaskManager taskManager) {
        EntityData entityData = w.entityData;
        IKwdFile level = w.kwd;
        ILevelInfo levelInfo = game.getLevelInfo();
        Map<Short, IPlayerController> players = game.getPlayerControllers();
        IGameTimer timer = game.getGameTimer();
        IEntityPositionLookup positions = game.getEntityLookupService();
        GameEventService events = game.getGameEventService();
        IMapController map = world.getMapController();
        ICreaturesController creatures = world.getCreaturesController();
        logic.add(new DecaySystem(entityData));
        logic.add(new CreatureExperienceSystem(entityData, level, w.settings, creatures));
        logic.add(new CreatureSleepSystem(entityData, level, timer));
        logic.add(new CreatureMoodSystem(entityData, level, players.values(), timer, w.settings, map));
        logic.add(new CreatureDisturbanceSystem(entityData, level, map, creatures, timer));
        logic.add(new PayDaySystem(entityData, level, timer, players.values(), w.settings, events));
        logic.add(new SlapSystem(entityData, level, players.values(), w.settings, world.getObjectsController()));
        logic.add(new HealthSystem(entityData, positions, w.settings, creatures, levelInfo, players.values(), map, timer, events));
        logic.add(new DeathSystem(entityData, w.settings, positions));
        logic.add(new GraveyardSystem(entityData, level, w.settings, map, creatures, events));
        logic.add(game);
        logic.add(new ManaCalculatorLogic(players.values(), entityData, OptionLevel.NORMAL));
        logic.add(new CreatureAiSystem(entityData, creatures, taskManager));
        logic.add(new CasinoSystem(entityData, creatures, map, positions, timer, events, w.settings));
        logic.add(new ChickenAiSystem(entityData, world.getObjectsController()));
        logic.add(new CreatureViewSystem(entityData, level));
        logic.add(new BattleSystem(entityData, timer));
        logic.add(new LooseObjectSystem(entityData, map, players, positions));
        logic.add(new HaulingSystem(entityData));
        logic.add((IGameLogicUpdatable) taskManager);
        steering.add(new CreatureFallSystem(entityData, timer, events, creatures));
        steering.add(new MovementSystem(entityData, map));
    }

    private void layOut(int width, int height) {
        // Two dungeons, a wall of earth between them
        int middle = width / 2;
        for (int y = 1; y < height - 1; y++) {
            w.setTile(middle, y, WorldHarness.ROCK, WorldHarness.NEUTRAL);
            for (int x = middle + 1; x < width - 1; x++) {
                w.setTile(x, y, WorldHarness.CLAIMED, RIVAL);
            }
        }
        // The rooms of the keeper, 3x3 each, in rows on its side
        int x = 2;
        int y = 2;
        for (Object[] type : ROOM_TYPES) {
            if (x + 2 >= middle) {
                x = 2;
                y += 4;
            }
            if (y + 2 >= height - 1) {
                break;
            }
            short roomId = ((Integer) type[0]).shortValue();
            w.fill(x, y, x + 2, y + 2, w.rooms.get(roomId).getTerrainId(), KEEPER);
            x += 4;
        }
        // The rival has a treasury and a lair
        w.fill(middle + 2, 2, middle + 3, 3, WorldHarness.TREASURY_TERRAIN, RIVAL);
        w.fill(middle + 2, 5, middle + 3, 6, w.rooms.get((short) 2).getTerrainId(), RIVAL);
    }

    private void populate(int width, int height) {
        int middle = width / 2;
        int cy = height / 2;
        for (int i = 0; i < 4; i++) {
            spawn(IMP, KEEPER, 2 + i, height - 3);
        }
        spawn((short) 2, KEEPER, middle - 2, cy);
        spawn((short) 3, KEEPER, middle - 2, cy + 1);
        spawn((short) 4, KEEPER, middle - 3, cy + 1);
        spawn(IMP, RIVAL, middle + 2, height - 3);
        spawn(IMP, RIVAL, middle + 3, height - 3);
        spawn((short) 2, RIVAL, middle + 3, cy);
    }

    public void step(int count) {
        float tpf = 1f / TICKS_PER_SECOND;
        for (int i = 0; i < count; i++) {
            for (int s = 0; s < STEERING_STEPS_PER_TICK; s++) {
                run(steering, tpf / STEERING_STEPS_PER_TICK);
            }
            run(logic, tpf);
            ticks++;
        }
    }

    private void run(List<IGameLogicUpdatable> updatables, float tpf) {
        for (IGameLogicUpdatable updatable : updatables) {
            try {
                updatable.processTick(tpf);
            } catch (RuntimeException e) {
                errors.merge(updatable.getClass().getSimpleName(), String.valueOf(e), (a, b) -> a);
                e.printStackTrace();
            }
        }
    }

    public EntityData entityData() {
        return w.entityData;
    }

    public GameController game() {
        return game;
    }

    public GameWorldController world() {
        return (GameWorldController) game.getGameWorldController();
    }

    public Map<String, String> errors() {
        return Collections.unmodifiableMap(errors);
    }

    public long ticks() {
        return ticks;
    }

    /**
     * Places a creature of the level
     *
     * @return the creature, {@code null} if it could not be placed
     */
    public EntityId spawn(short creatureId, short owner, int x, int y) {
        return world().getCreaturesController().spawnCreature(creatureId, owner, 1, new Vector2f(x, y),
                ICreaturesController.SpawnType.PLACE);
    }

    /** The game events of the players since the last call, by type */
    public Map<String, Integer> drainEvents() {
        Map<String, Integer> result = new TreeMap<>(events);
        events.clear();
        return result;
    }

    public long seed() {
        return seed;
    }

    public int width() {
        return w.map.getWidth();
    }

    public int height() {
        return w.map.getHeight();
    }

    public IKwdFile level() {
        return w.kwd;
    }

    /**
     * Builds a room like a keeper does: validated, paid tile by tile and built over the queued room actions,
     * which run here until they are done
     *
     * @return why the room can't be built there, {@link RoomPlacementValidator.Failure#NONE} if it was built
     */
    public RoomPlacementValidator.Failure buildRoom(short roomId, short owner, int x1, int y1, int x2, int y2) {
        Vector2f start = new Vector2f(x1, y1);
        Vector2f end = new Vector2f(x2, y2);
        RoomPlacementValidator.Result placement = RoomPlacementValidator.validate(w.kwd, world().getMapController(),
                this::isConstructionBlocked, start, end, owner, roomId, game.getLevelInfo().getPlayer(owner).getGold());
        if (!placement.isValid()) {
            return placement.failure();
        }
        world().build(start, end, owner, roomId);
        for (int i = 0; i < 2 * (width() + height()); i++) {
            world().processRoomActions();
        }
        return RoomPlacementValidator.Failure.NONE;
    }

    /** The same as the private check of the game world, objects that are obstacles, doors and traps */
    private boolean isConstructionBlocked(Point tile) {
        for (EntityId entityId : game.getEntityLookupService().getEntitiesInLocation(tile)) {
            Entity entity = w.entityData.getEntity(entityId, ObjectComponent.class, DoorComponent.class, TrapComponent.class);
            ObjectComponent object = entity.get(ObjectComponent.class);
            if (entity.get(DoorComponent.class) != null || entity.get(TrapComponent.class) != null
                    || (object != null && RoomPlacementValidator.isConstructionBlockingObject(w.kwd.getObject(object.objectId)))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Picks a creature up and drops it on a tile with the keeper's hand, by the rules of the hand
     *
     * @return why it could not be dropped, {@code null} if it was
     */
    public String dropCreature(EntityId creature, int x, int y) {
        Owner owner = w.entityData.getComponent(creature, Owner.class);
        if (owner == null || w.entityData.getComponent(creature, CreatureComponent.class) == null) {
            return "no such creature";
        }
        short keeper = owner.ownerId;
        if (keeper != KEEPER && keeper != RIVAL) {
            return "only the keepers' creatures can be picked up";
        }
        Point tile = new Point(x, y);
        IMapTileInformation mapTile = world().getMapController().getMapData().getTile(tile);
        if (mapTile == null) {
            return "the tile is outside the map";
        }
        Interaction interaction = w.entityData.getComponent(creature, Interaction.class);
        String landReason = Rejections.dropLand(DropValidator.landRefusal(interaction, false, mapTile, world().getMapController().getTerrain(mapTile), keeper));
        if (landReason != null) {
            return landReason;
        }
        Set<Point> doorTiles = new HashSet<>();
        for (EntityId entityId : game.getEntityLookupService().getEntitiesInLocation(tile)) {
            if (w.entityData.getComponent(entityId, DoorComponent.class) != null) {
                doorTiles.add(tile);
            }
        }
        CreatureComponent creatureComponent = w.entityData.getComponent(creature, CreatureComponent.class);
        String blocker = Rejections.dropBlocker(DropValidator.blockRefusal(w.kwd, world().getMapController().getMapData(), doorTiles, tile, !creatureComponent.worker));
        if (blocker != null) {
            return blocker;
        }
        world().pickUp(creature, keeper);
        if (w.entityData.getComponent(creature, InHand.class) == null) {
            return "the keeper can't pick the creature up (busy, incapacitated or not on its own land)";
        }
        world().drop(creature, tile, WorldUtils.pointToVector2f(tile), null, keeper);
        if (w.entityData.getComponent(creature, InHand.class) != null) {
            // Not expected after the checks above, put it back where it was taken from
            return "the drop was refused, the creature is still in the hand";
        }
        return null;
    }

    /** The tile a creature or other thing stands on, {@code null} if it has no place (in the hand) */
    public Point tileOf(EntityId entity) {
        Position position = w.entityData.getComponent(entity, Position.class);
        return position == null ? null : WorldUtils.vectorToPoint(position.position);
    }

    /** Stops the game logic, the world can't be stepped afterwards */
    public void close() {
        for (IGameLogicUpdatable updatable : steering) {
            updatable.stop();
        }
        for (IGameLogicUpdatable updatable : logic) {
            updatable.stop();
        }
        logic.clear();
        steering.clear();
    }
}
