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

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.RoomPlacementValidator;
import toniarts.openkeeper.game.controller.SyntheticWorld;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.Point;

/**
 * The tools of the synthetic world: a small map with two keepers, made by {@link SyntheticWorld}, that new_world creates.
 * It is the state of the headless server that the synthetic tools work on, the tools themselves are declared in
 * {@link #register}.
 */
final class SyntheticTools {

    private static final Map<Short, String> ROLES = Map.of(SyntheticWorld.KEEPER, "keeper", SyntheticWorld.RIVAL, "rival");

    private SyntheticWorld world;
    private int width = WorldTools.DEFAULT_WIDTH;
    private int height = WorldTools.DEFAULT_HEIGHT;
    private long seed = WorldTools.DEFAULT_SEED;

    /** Registers new_world, reset, step, world_summary, list_creatures, creature_info, tile_info, spawn_creature, drop_creature and build_room */
    static void register(ToolRegistry r) {
        Map<String, Object> owner = Map.of("type", "integer", "enum", List.of(SyntheticWorld.KEEPER, SyntheticWorld.RIVAL),
                "description", "The player id of a keeper: " + SyntheticWorld.KEEPER + " the keeper, " + SyntheticWorld.RIVAL + " the rival");
        Map<String, Object> x = Map.of("type", "integer", "minimum", 0, "description", "Tile column");
        Map<String, Object> y = Map.of("type", "integer", "minimum", 0, "description", "Tile row");
        Map<String, Object> id = Map.of("type", "integer", "minimum", 0, "description", "The entity id of a creature");
        Set<ToolRegistry.Surface> on = ToolRegistry.HEADLESS_ONLY;

        r.tool("new_world", "Creates a new synthetic world and makes it the current one: a map with two keepers (ids 3 and 4) "
                + "split by a wall of earth, the keeper's rooms, imps and a few creatures, " + SyntheticWorld.TICKS_PER_SECOND
                + " ticks a second. Returns the keepers, the map size, the rooms and the creature and room types",
                Map.of("seed", Map.of("type", "integer", "description", "Seed of the game's shared random, default " + WorldTools.DEFAULT_SEED),
                        "width", Map.of("type", "integer", "minimum", SyntheticWorld.MIN_SIZE, "maximum", SyntheticWorld.MAX_SIZE, "description", "Map width in tiles, default " + WorldTools.DEFAULT_WIDTH),
                        "height", Map.of("type", "integer", "minimum", SyntheticWorld.MIN_SIZE, "maximum", SyntheticWorld.MAX_SIZE, "description", "Map height in tiles, default " + WorldTools.DEFAULT_HEIGHT)),
                List.of(), on, env -> env.synthetic()::newWorld);
        r.tool("reset", "Recreates the current world from scratch with its seed and size", Map.of(), List.of(), on, env -> args -> {
            env.synthetic().createWorld();
            return env.synthetic().describeWorld();
        });
        r.tool("step", "Lets the game time run. Give ticks or seconds (" + SyntheticWorld.TICKS_PER_SECOND
                + " ticks a second), at most " + WorldTools.MAX_STEP_TICKS + " ticks a call; more is capped. Returns the game time, "
                + "the game events of the step by type and the errors of the game logic, if any",
                Map.of("ticks", Map.of("type", "integer", "minimum", 1, "description", "Logic ticks to run"),
                        "seconds", Map.of("type", "number", "exclusiveMinimum", 0, "description", "Game seconds to run")),
                List.of(), on, env -> env.synthetic()::step);
        r.tool("world_summary", "The game time, each keeper's gold, mana and creature count, and the rooms with their id, "
                + "type, owner, tiles, bounds and use (stored or used / capacity)", Map.of(), List.of(), on, env -> args -> env.synthetic().summary());
        r.tool("list_creatures", "All creatures: id, type, owner, tile, state, health, gold and task. Optionally of one owner",
                Map.of("owner", Map.of("type", "integer", "description", "Only the creatures of this player id")),
                List.of(), on, env -> env.synthetic()::listCreatures);
        r.tool("creature_info", "One creature in detail", Map.of("id", id), List.of("id"), on,
                env -> args -> env.synthetic().creatureInfo(env.synthetic().creature(args), true));
        r.tool("tile_info", "The terrain, owner, room and the things on a tile", Map.of("x", x, "y", y), List.of("x", "y"), on,
                env -> env.synthetic()::tileInfo);
        r.tool("spawn_creature", "Places a new level 1 creature of a keeper on a tile, like a level script does",
                Map.of("type", Map.of("type", "string", "description", "Creature type name, see new_world"), "owner", owner, "x", x, "y", y),
                List.of("type", "owner", "x", "y"), on, env -> env.synthetic()::spawnCreature);
        r.tool("drop_creature", "Picks a creature up with its keeper's hand and drops it on a tile, by the rules of the hand: "
                + "only the keeper's own creatures, dropped on its own claimed land (workers also on unclaimed floor). "
                + "The game handles the drop as a drop from the hand",
                Map.of("id", id, "x", x, "y", y), List.of("id", "x", "y"), on, env -> env.synthetic()::dropCreature);
        r.tool("build_room", "Builds a room on a rectangle of a keeper's own claimed floor, paid from its gold like the "
                + "keeper does. The corners are inclusive",
                Map.of("type", Map.of("type", "string", "description", "Room type name, see new_world"), "owner", owner,
                        "x1", x, "y1", y, "x2", x, "y2", y),
                List.of("type", "owner", "x1", "y1", "x2", "y2"), on, env -> env.synthetic()::buildRoom);
    }

    // ---------------------------------------------------------------- the world
    SyntheticWorld world() {
        if (world == null) {
            createWorld();
        }
        return world;
    }

    private void createWorld() {
        if (world != null) {
            world.close();
        }
        world = null;
        world = new SyntheticWorld(width, height, seed);
    }

    private Object newWorld(ToolArgs args) {
        seed = args.integer("seed", Long.MIN_VALUE, Long.MAX_VALUE, WorldTools.DEFAULT_SEED);
        width = (int) args.integer("width", SyntheticWorld.MIN_SIZE, SyntheticWorld.MAX_SIZE, WorldTools.DEFAULT_WIDTH);
        height = (int) args.integer("height", SyntheticWorld.MIN_SIZE, SyntheticWorld.MAX_SIZE, WorldTools.DEFAULT_HEIGHT);
        createWorld();
        return describeWorld();
    }

    private Map<String, Object> describeWorld() {
        SyntheticWorld w = world();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("seed", w.seed());
        result.put("map", Map.of("width", w.width(), "height", w.height()));
        result.put("ticksPerSecond", SyntheticWorld.TICKS_PER_SECOND);
        result.put("keepers", keepers());
        result.put("rooms", rooms());
        result.put("creatureTypes", w.level().getCreatureList().stream().map(Creature::getName).sorted().toList());
        result.put("roomTypes", buildableRooms().stream().map(Room::getName).toList());
        return result;
    }

    private Object step(ToolArgs args) {
        if (args.has("ticks") && args.has("seconds")) {
            throw new ToolException("give either 'ticks' or 'seconds', not both");
        }
        long ticks;
        if (args.has("seconds")) {
            ticks = Math.max(1, Math.round(args.number("seconds", 0, Double.MAX_VALUE) * SyntheticWorld.TICKS_PER_SECOND));
        } else {
            ticks = args.integer("ticks", 1, Long.MAX_VALUE, 1);
        }
        boolean capped = ticks > WorldTools.MAX_STEP_TICKS;
        ticks = Math.min(ticks, WorldTools.MAX_STEP_TICKS);
        SyntheticWorld w = world();
        Map<String, String> errorsBefore = new LinkedHashMap<>(w.errors());
        w.drainEvents();
        w.step((int) ticks);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ticks", ticks);
        if (capped) {
            result.put("capped", true);
        }
        result.put("elapsed", ticks / (double) SyntheticWorld.TICKS_PER_SECOND);
        result.put("time", w.game().getGameTimer().getGameTime());
        result.put("events", w.drainEvents());
        Map<String, String> errors = new LinkedHashMap<>(w.errors());
        errors.keySet().removeAll(errorsBefore.keySet());
        if (!errors.isEmpty()) {
            result.put("errors", errors);
        }
        return result;
    }

    private Object summary() {
        SyntheticWorld w = world();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("time", w.game().getGameTimer().getGameTime());
        result.put("ticks", w.ticks());
        result.put("keepers", keepers());
        result.put("rooms", rooms());
        if (!w.errors().isEmpty()) {
            result.put("errors", w.errors());
        }
        return result;
    }

    private List<Object> keepers() {
        SyntheticWorld w = world();
        List<Object> result = new ArrayList<>();
        for (short id : new short[]{SyntheticWorld.KEEPER, SyntheticWorld.RIVAL}) {
            Keeper keeper = w.game().getLevelInfo().getPlayer(id);
            long creatures = creatures().stream().filter(c -> ownerOf(c) == id).count();
            result.add(WorldTools.map("id", id, "role", ROLES.get(id), "gold", keeper.getGold(), "mana", keeper.getMana(), "creatures", creatures));
        }
        return result;
    }

    private List<Object> rooms() {
        IMapController map = world().world().getMapController();
        List<IRoomController> rooms = new ArrayList<>(map.getRoomControllers());
        rooms.removeIf(room -> room.getRoomInstance().isDestroyed() || room.getRoomInstance().getCoordinates().isEmpty());
        rooms.sort(Comparator.comparingLong(room -> WorldTools.roomId(map, room)));
        List<Object> result = new ArrayList<>();
        for (IRoomController room : rooms) {
            result.add(WorldTools.describeRoom(map, room));
        }
        return result;
    }

    private List<EntityId> creatures() {
        List<EntityId> result = new ArrayList<>(world().entityData().findEntities(null, CreatureComponent.class));
        result.sort(Comparator.comparingLong(EntityId::getId));
        return result;
    }

    private short ownerOf(EntityId entity) {
        Owner owner = world().entityData().getComponent(entity, Owner.class);
        return owner == null ? -1 : owner.ownerId;
    }

    private Object listCreatures(ToolArgs args) {
        Short owner = args.has("owner") ? (short) args.integer("owner", Short.MIN_VALUE, Short.MAX_VALUE) : null;
        List<Object> result = new ArrayList<>();
        for (EntityId creature : creatures()) {
            if (owner == null || ownerOf(creature) == owner) {
                result.add(creatureInfo(creature, false));
            }
        }
        return WorldTools.map("count", result.size(), "creatures", result);
    }

    private EntityId creature(ToolArgs args) {
        EntityId id = new EntityId(args.integer("id", 0, Long.MAX_VALUE));
        if (world().entityData().getComponent(id, CreatureComponent.class) == null) {
            throw new ToolException("no creature with id " + id.getId() + ", see list_creatures");
        }
        return id;
    }

    private Map<String, Object> creatureInfo(EntityId id, boolean detailed) {
        SyntheticWorld w = world();
        EntityData data = w.entityData();
        CreatureComponent creature = data.getComponent(id, CreatureComponent.class);
        Creature type = w.level().getCreature(creature.creatureId);
        CreatureAi ai = data.getComponent(id, CreatureAi.class);
        Health health = data.getComponent(id, Health.class);
        Gold gold = data.getComponent(id, Gold.class);
        TaskComponent task = data.getComponent(id, TaskComponent.class);
        Point tile = w.tileOf(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id.getId());
        result.put("type", type == null ? String.valueOf(creature.creatureId) : type.getName());
        result.put("owner", ownerOf(id));
        result.put("tile", tile == null ? null : List.of(tile.x, tile.y));
        result.put("state", ai == null ? null : String.valueOf(ai.getCreatureState()));
        result.put("health", health == null ? null : health.health);
        result.put("gold", gold == null ? null : gold.gold);
        result.put("task", task == null ? null : task.taskType + (task.targetLocation == null ? "" : "@" + task.targetLocation.x + "," + task.targetLocation.y));
        if (detailed) {
            Position position = data.getComponent(id, Position.class);
            CreatureExperience experience = data.getComponent(id, CreatureExperience.class);
            result.put("worker", creature.worker);
            result.put("position", position == null ? null : List.of(round(position.position.x), round(position.position.z)));
            result.put("targetState", ai == null || ai.getTargetState() == null ? null : String.valueOf(ai.getTargetState()));
            result.put("maxHealth", health == null ? null : health.maxHealth);
            result.put("maxGold", gold == null ? null : gold.maxGold);
            result.put("level", experience == null ? null : experience.level);
            result.put("experience", experience == null ? null : experience.experience);
            result.put("taskTarget", task == null || task.targetEntity == null ? null : task.targetEntity.getId());
            result.put("inHand", data.getComponent(id, InHand.class) != null);
            IRoomController room = tile == null ? null : w.world().getMapController().getRoomControllerByCoordinates(tile);
            result.put("room", room == null ? null : room.getRoom().getName());
        }
        return result;
    }

    private static double round(float value) {
        return Math.round(value * 100) / 100.0;
    }

    private Point tile(ToolArgs args, String xName, String yName) {
        SyntheticWorld w = world();
        int tx = (int) args.integer(xName, 0, w.width() - 1);
        int ty = (int) args.integer(yName, 0, w.height() - 1);
        return new Point(tx, ty);
    }

    private Object tileInfo(ToolArgs args) {
        SyntheticWorld w = world();
        Point p = tile(args, "x", "y");
        IMapController map = w.world().getMapController();
        IMapTileInformation tile = map.getMapData().getTile(p);
        Terrain terrain = map.getTerrain(tile);
        EntityData data = w.entityData();
        List<Object> entities = new ArrayList<>();
        for (EntityId entity : w.game().getEntityLookupService().getEntitiesInLocation(p)) {
            entities.add(describeEntity(data, entity));
        }
        IRoomController room = map.getRoomControllerByCoordinates(p);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tile", List.of(p.x, p.y));
        result.put("terrain", terrain.getName() == null ? String.valueOf(terrain.getTerrainId()) : terrain.getName());
        result.put("terrainId", terrain.getTerrainId());
        result.put("solid", terrain.getFlags().contains(Terrain.TerrainFlag.SOLID));
        result.put("owner", tile.getOwnerId());
        result.put("health", tile.getHealth());
        result.put("room", room == null ? null : WorldTools.describeRoom(map, room));
        result.put("entities", entities);
        return result;
    }

    private Map<String, Object> describeEntity(EntityData data, EntityId entity) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", entity.getId());
        CreatureComponent creature = data.getComponent(entity, CreatureComponent.class);
        ObjectComponent object = data.getComponent(entity, ObjectComponent.class);
        DoorComponent door = data.getComponent(entity, DoorComponent.class);
        TrapComponent trap = data.getComponent(entity, TrapComponent.class);
        if (creature != null) {
            Creature type = world().level().getCreature(creature.creatureId);
            result.put("kind", "creature");
            result.put("type", type == null ? String.valueOf(creature.creatureId) : type.getName());
        } else if (object != null) {
            result.put("kind", "object");
            result.put("type", object.objectType == null ? String.valueOf(object.objectId) : object.objectType.name().toLowerCase());
            Gold gold = data.getComponent(entity, Gold.class);
            if (gold != null) {
                result.put("gold", gold.gold);
            }
        } else if (door != null) {
            result.put("kind", "door");
            result.put("type", String.valueOf(door.doorId));
        } else if (trap != null) {
            result.put("kind", "trap");
            result.put("type", String.valueOf(trap.trapId));
        } else {
            result.put("kind", "other");
        }
        result.put("owner", ownerOf(entity));
        return result;
    }

    private Object spawnCreature(ToolArgs args) {
        SyntheticWorld w = world();
        String name = args.string("type");
        Creature type = w.level().getCreatureList().stream().filter(c -> c.getName().equalsIgnoreCase(name)).findFirst()
                .orElseThrow(() -> new ToolException("unknown creature type '" + name + "', the types are "
                + w.level().getCreatureList().stream().map(Creature::getName).sorted().toList()));
        short owner = keeper(args);
        Point p = tile(args, "x", "y");
        IMapController map = w.world().getMapController();
        Terrain terrain = map.getTerrain(map.getMapData().getTile(p));
        if (terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
            throw new ToolException("tile " + p.x + "," + p.y + " is solid (" + terrain.getName() + "), place creatures on floor");
        }
        EntityId id = w.spawn(type.getCreatureId(), owner, p.x, p.y);
        if (id == null) {
            throw new ToolException("the game did not place the creature");
        }
        return creatureInfo(id, true);
    }

    private Object dropCreature(ToolArgs args) {
        EntityId id = creature(args);
        Point p = tile(args, "x", "y");
        String failure = world().dropCreature(id, p.x, p.y);
        if (failure != null) {
            throw new ToolException(failure);
        }
        return creatureInfo(id, true);
    }

    private Object buildRoom(ToolArgs args) {
        SyntheticWorld w = world();
        String name = args.string("type");
        Room room = buildableRooms().stream().filter(r -> r.getName().equalsIgnoreCase(name)).findFirst()
                .orElseThrow(() -> new ToolException("unknown room type '" + name + "', the types are "
                + buildableRooms().stream().map(Room::getName).toList()));
        short owner = keeper(args);
        Point a = tile(args, "x1", "y1");
        Point b = tile(args, "x2", "y2");
        Keeper keeper = w.game().getLevelInfo().getPlayer(owner);
        int goldBefore = keeper.getGold();
        RoomPlacementValidator.Failure failure = w.buildRoom(room.getRoomId(), owner, a.x, a.y, b.x, b.y);
        Rejections.requireRoomPlacement(failure, room, goldBefore);
        IMapController map = w.world().getMapController();
        IRoomController built = map.getRoomControllerByCoordinates(a);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("cost", goldBefore - keeper.getGold());
        result.put("gold", keeper.getGold());
        result.put("room", built == null ? null : WorldTools.describeRoom(map, built));
        return result;
    }

    private List<Room> buildableRooms() {
        return world().level().getRooms().stream().filter(r -> r.getFlags().contains(Room.RoomFlag.BUILDABLE))
                .sorted(Comparator.comparingInt(Room::getRoomId)).toList();
    }

    private static short keeper(ToolArgs args) {
        long owner = args.integer("owner", Short.MIN_VALUE, Short.MAX_VALUE);
        if (!ROLES.containsKey((short) owner)) {
            throw new ToolException("'owner' must be a keeper: " + SyntheticWorld.KEEPER + " or " + SyntheticWorld.RIVAL);
        }
        return (short) owner;
    }

}
