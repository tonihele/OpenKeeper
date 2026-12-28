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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.PortalCreatureLimit;
import toniarts.openkeeper.game.controller.player.PlayerHandControl;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.KeeperActions;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.GameResult;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;

/**
 * The read tools of a real level: level_status, level_creatures, level_tile, level_attacks and level_events. They work on a
 * {@link WorldSource}, so the headless {@link LevelWorld} and the running game share them, with the same names,
 * arguments and answers. Each tool reads the whole answer inside {@link WorldSource#read}.
 */
final class LevelReadTools {

    /** The most events a step answers with, see level_events for all of them */
    static final int MAX_STEP_EVENTS = 50;
    static final int DEFAULT_EVENTS = 100;

    private final Supplier<WorldSource> source;

    /**
     * @param source the game to read, throws a {@link ToolException} that says so if there is none
     */
    LevelReadTools(Supplier<WorldSource> source) {
        this.source = source;
    }

    /** Registers level_status, level_creatures, level_tile, level_attacks and level_research, level_events comes last, see {@link #registerLog} */
    static void register(ToolRegistry r) {
        status(r);
        LevelSummary.register(r);
        creatures(r);
        LevelMapTools.register(r);
        LevelLooseGoldTools.register(r);
        LevelBoxTools.register(r);
        tile(r);
        attacks(r);
        research(r);
        LevelTaskTools.register(r);
        LevelAdviceTools.register(r);
    }

    /** Registers level_events, the last tool of every list */
    static void registerLog(ToolRegistry r) {
        events(r);
    }

    private static void status(ToolRegistry r) {
        r.tool("level_status", "The game time, each player's gold, mana and creature count, the result of the level (ended, won), "
                + "the flags of the level that are set (not 0), and the rooms with id, type, owner, tiles, bounds [x1, y1, x2, y2] and use ({what is counted: 'used/maximum'}, "
                + "places, not tiles, see level_summary roomUse; level_room_forecast tells them before building), "
                + "and the tiles the level lets flash for the keeper right now (the tutorial hints, such as 'dig here'). "
                + "Returns level, time, ticks, paused (the running game is paused, see level_pause), players[id, gold, mana, manaIncome, manaExpense (both per game second), creatures], callToArms (the keeper's banner {tile, calls}, null if none is up, see level_call_to_arms), portal ({attracted, capacity, full}: the creatures the portals attracted, how many they support, full = no new creature comes), hand (everything the keeper's hand holds, read from the game, the top first: the one the next level_drop releases; [] when empty. A creature has the fields of level_creatures plus kind 'creature', anything else has kind, type, owner, health and for gold also gold and amount), heartHealth and heartMaxHealth (of the keeper's Dungeon Heart object, the thing creatures attack, null if there is none: destroyed; this is not the 10000 health of a heart tile in level_tile), result{ended, won}, flags, rooms, flashedTiles [[x, y], ...] "
                + "(row by row, at most " + MAX_FLASHED + ", empty when nothing flashes), flashedCount and errors (if any)", Map.of(), List.of(), ToolRegistry.LEVEL_READ, env -> args -> env.reads().status());
    }

    private static void creatures(ToolRegistry r) {
        r.tool("level_creatures", "All creatures of the loaded level: id, type, owner, tile [x, y], inHand, worker, level, state, health, maxHealth, gold and task. "
                + "The keeper's fighters also have satisfaction (normal, unhappy or angry) and, for a reason at "
                + Satisfaction.CLOSE_PERCENT + "% of the unhappy threshold or over, anger {hunger, lair, work, pay, other (slaps, hated "
                + "company, torture), general (Casino losses): percent of that threshold, the biggest first; 100 is unhappy, 200 angry}. "
                + "All filters are optional and combine: 'owner' (the keeper is player 3), 'type' (such as Imp or Goblin), 'state' "
                + "(idle, working, fighting, fleeing, unconscious, captive, hand, unhappy (angry ones too), angry, close (content, "
                + "but getting unhappy), or a state name as listed), 'idle': true, "
                + "the area 'x1', 'y1', 'x2', 'y2' (corners, all four). 'short': true lists only id, type, owner, tile, level, state and "
                + "health ('current/max'), with satisfaction and anger only for those not content. Returns count and creatures",
                Map.of("owner", Map.of("type", "integer", "description", "Only the creatures of this player id"),
                        "type", Map.of("type", "string", "description", "Only creatures of this type, case and spaces do not matter"),
                        "state", Map.of("type", "string", "description", "Only creatures that do this: idle, working, fighting, fleeing, unconscious, captive, hand, unhappy, angry, close, or a state name"),
                        "idle", Map.of("type", "boolean", "description", "true: only the idle ones"),
                        "x1", areaEdge("Left column of the area"), "y1", areaEdge("Top row of the area"),
                        "x2", areaEdge("Right column of the area"), "y2", areaEdge("Bottom row of the area"),
                        "short", Map.of("type", "boolean", "description", "true: the short form")),
                List.of(), ToolRegistry.LEVEL_READ, env -> env.reads()::creatures);
    }

    private static Map<String, Object> areaEdge(String description) {
        return Map.of("type", "integer", "minimum", 0, "description", description);
    }

    private static void tile(ToolRegistry r) {
        Map<String, Object> x = Map.of("type", "integer", "minimum", 0, "description", "Tile column");
        Map<String, Object> y = Map.of("type", "integer", "minimum", 0, "description", "Tile row");
        r.tool("level_tile", "The terrain, owner, health, gold, whether it is tagged for digging, whether it flashes for the keeper, the room (with use, {what is counted: 'used/maximum'}) and the things on a tile of the loaded level (entities: id, kind, type, owner, and health and maxHealth of everything that has health: creatures, doors, traps and the Dungeon Heart object, which is also marked heart: true; a door also has locked. The health of the tile itself is the terrain's, not the heart's). "
                + "Only for one single tile, never in a loop: for an area, a search (gold, rooms, buildable floor) or the whole map use level_map",
                Map.of("x", x, "y", y), List.of("x", "y"), ToolRegistry.LEVEL_READ, env -> env.reads()::tile);
    }

    private static void research(ToolRegistry r) {
        r.tool("level_research", "The research of the keeper: what is researched now (current) and the research order of the level with "
                + "the state of each entry (researched, upgraded, progress, points; type room, door, trap or spell). The order is the game's "
                + "own: the library researches the first entry that is not researched, then upgrades the spells in the same order. A keeper "
                + "can't choose or change it (in DK II neither), so there is no tool to set it. Returns current (an entry or null), "
                + "researchedCount and order [{type, name, researched, upgraded, progress, points, current}]",
                Map.of(), List.of(), ToolRegistry.LEVEL_READ, env -> args -> env.reads().research());
    }

    private static void attacks(ToolRegistry r) {
        r.tool("level_attacks", "Who attacks whom right now: the attack target the creature AI has set (a creature that walks to its target counts). "
                + "Each pair has the attacker and the target, both with id, kind, type, owner and tile [x, y], the target also with health and maxHealth "
                + "(heart: true marks a Dungeon Heart). Optionally only the attacks on the things of one player: 'targetOwner' 3 is the keeper. "
                + "Returns count and attacks [{attacker, target}]",
                Map.of("targetOwner", Map.of("type", "integer", "description", "Only the attacks on the things of this player id")),
                List.of(), ToolRegistry.LEVEL_READ, env -> env.reads()::attacks);
    }

    private static void events(ToolRegistry r) {
        r.tool("level_events", "The log of what the level told the player: messages and speech with their text, flag changes of the "
                + "level's scripts and the end of the game, with the game time. Returns last (the newest number of the whole log), lastShown (give it as 'after' to follow the log), "
                + "skipped (if the limit cut the list) and events [n, time, type, text, ...]. The log keeps the last " + LevelWorld.MAX_EVENTS + " events. "
                + "The sound log is left out unless 'kind' asks for it: 'sound' entries (the sound category and sound event a game event "
                + "would play, event level only, no clip) and 'sound_missing' entries (game events that make no sound), the last "
                + LevelWorld.MAX_SOUNDS + " of them. 'ids' picks the events of single creatures: the attack and knockout events (target or attacker) "
                + "and, with 'kind', the sound entries about them (kind attack,sound,sound_missing also shows hurt, fled and died)",
                Map.of("after", Map.of("type", "integer", "minimum", 0, "description", "Only the events after this number, default all"),
                        "kind", Map.of("type", "string", "description", "Only events of these types, comma separated: message, speech, flag, end, "
                                + "widescreen, flash (tiles), flash_button (running game only), tripwire (an enemy entered the area of level_lightning_guard), attack (something of the keeper is attacked, or destroyed while it was; at most one per target per 5 game seconds), knockout (a creature of the keeper falls unconscious), sound, sound_missing. Default all but sound and sound_missing"),
                        "ids", Map.of("type", "array", "items", Map.of("type", "integer"), "minItems", 1,
                                "description", "Only the events in which one of these creatures takes part, also one that is dead"),
                        "fromTick", Map.of("type", "integer", "minimum", 0, "description", "Only sound entries from this tick on"),
                        "toTick", Map.of("type", "integer", "minimum", 0, "description", "Only sound entries up to this tick"),
                        "limit", Map.of("type", "integer", "minimum", 1, "description", "At most this many of the newest, default " + DEFAULT_EVENTS)),
                List.of(), ToolRegistry.LEVEL_READ, env -> env.reads()::events);
    }

    // ---------------------------------------------------------------- the tools
    private Object status() {
        WorldSource w = source.get();
        return w.read(() -> {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("level", w.name());
            result.put("time", w.time());
            result.put("ticks", w.ticks());
            result.put("paused", w.paused());
            result.put("players", players(w));
            result.put("callToArms", callToArms(w));
            result.put("hand", hand(w));
            result.put("portal", portal(w));
            heart(w, result);
            GameResult gameResult = w.game().getGameResult();
            // The game has no result until the level ends
            Boolean won = gameResult == null ? null : gameResult.getData(GameResult.ResultType.LEVEL_WON);
            result.put("result", Map.of("ended", won != null, "won", Boolean.TRUE.equals(won)));
            if (won != null) {
                w.resultDelivered();
            }
            result.put("flags", w.flags());
            result.put("rooms", rooms(w));
            result.putAll(flashedTiles(w));
            if (!w.errors().isEmpty()) {
                result.put("errors", w.errors());
            }
            return result;
        });
    }

    /** The keeper's Call to Arms banner for level_status: {@code tile} ([x, y], null while the keeper carries it) and {@code calls}, null if none is up */
    static Map<String, Object> callToArms(WorldSource w) {
        KeeperActions.Banner banner = KeeperActions.callToArms(w);
        if (banner == null) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tile", banner.tile() == null ? null : List.of(banner.tile().x, banner.tile().y));
        result.put("calls", banner.calls());
        return result;
    }

    /**
     * Everything in the keeper's hand for level_status, top first (the one the next drop releases), read from the hand
     * of the game. A creature is described like in level_creatures, other things like on a tile; gold also has its amount
     */
    static List<Object> hand(WorldSource w) {
        PlayerHandControl hand = w.game().getPlayerController(LevelWorld.KEEPER).getHandControl();
        List<Object> result = new ArrayList<>();
        for (int i = 0; i < hand.getCount(); i++) {
            EntityId item = hand.peek(i);
            if (w.entityData().getComponent(item, CreatureComponent.class) != null) {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("kind", "creature");
                entry.putAll(creatureInfo(w, item));
                result.add(entry);
            } else {
                Map<String, Object> entry = describeEntity(w, item);
                if (entry.containsKey("gold")) {
                    entry.put("amount", entry.get("gold"));
                }
                result.add(entry);
            }
        }
        return result;
    }

    /**
     * The creature limit of the keeper's portals for level_status: {@code attracted} (living creatures that came through a
     * portal), {@code capacity} (0 without a portal) and {@code full} (attracted >= capacity: no new creature comes). Read
     * from the {@link PortalCreatureLimit} the game keeps for the keeper; without that component all is 0 (and so full)
     */
    static Map<String, Object> portal(WorldSource w) {
        int attracted = 0;
        int capacity = 0;
        for (EntityId entity : w.entityData().findEntities(null, Owner.class, PortalCreatureLimit.class)) {
            Owner owner = w.entityData().getComponent(entity, Owner.class);
            PortalCreatureLimit limit = w.entityData().getComponent(entity, PortalCreatureLimit.class);
            if (owner != null && limit != null && owner.ownerId == LevelWorld.KEEPER) {
                attracted = limit.attracted;
                capacity = limit.capacity;
                break;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("attracted", attracted);
        result.put("capacity", capacity);
        result.put("full", attracted >= capacity);
        return result;
    }

    /** The keeper's Dungeon Heart object health for level_status: {@code heartHealth} and {@code heartMaxHealth}, null without a heart */
    static void heart(WorldSource w, Map<String, Object> into) {
        EntityId heart = Attacks.heartOf(w, LevelWorld.KEEPER);
        Health health = heart == null ? null : w.entityData().getComponent(heart, Health.class);
        into.put("heartHealth", health == null ? null : health.health);
        into.put("heartMaxHealth", health == null ? null : health.maxHealth);
    }

    /** The most flashing tiles an answer lists, the count tells the rest. The levels never flash more at once */
    static final int MAX_FLASHED = 200;

    /**
     * The tiles the level lets flash for the keeper now, row by row: the same ones {@code level_tile} reports as flashed.
     * The key is always there, empty when nothing flashes.
     *
     * @param w the world, read inside {@link WorldSource#read}
     * @return {@code flashedTiles}, as {@code [x, y]} and at most {@link #MAX_FLASHED}, and {@code flashedCount}
     */
    static Map<String, Object> flashedTiles(WorldSource w) {
        IMapController map = w.map();
        List<Object> tiles = new ArrayList<>();
        int count = 0;
        for (int y = 0; y < w.height(); y++) {
            for (int x = 0; x < w.width(); x++) {
                if (map.getMapData().getTile(new Point(x, y)).isFlashed(LevelWorld.KEEPER)) {
                    count++;
                    if (tiles.size() < MAX_FLASHED) {
                        tiles.add(List.of(x, y));
                    }
                }
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("flashedTiles", tiles);
        result.put("flashedCount", count);
        return result;
    }

    static List<Object> players(WorldSource w) {
        List<Object> result = new ArrayList<>();
        for (Map.Entry<Short, Keeper> entry : new java.util.TreeMap<>(w.game().getLevelInfo().getPlayers()).entrySet()) {
            Keeper keeper = entry.getValue();
            short id = entry.getKey();
            long creatures = w.creatures().stream().filter(c -> w.ownerOf(c) == id).count();
            Map<String, Object> player = new LinkedHashMap<>();
            player.put("id", id);
            player.put("gold", keeper.getGold());
            player.put("mana", keeper.getMana());
            player.put("manaIncome", keeper.getManaGain());
            player.put("manaExpense", keeper.getManaLoose());
            player.put("creatures", creatures);
            result.add(player);
        }
        return result;
    }

    private static List<Object> rooms(WorldSource w) {
        IMapController map = w.map();
        List<IRoomController> rooms = new ArrayList<>(map.getRoomControllers());
        rooms.removeIf(room -> room.getRoomInstance().isDestroyed() || room.getRoomInstance().getCoordinates().isEmpty());
        rooms.sort(Comparator.comparingLong(room -> WorldTools.roomId(map, room)));
        List<Object> result = new ArrayList<>();
        for (IRoomController room : rooms) {
            result.add(WorldTools.describeRoom(map, room));
        }
        return result;
    }

    private Object creatures(ToolArgs args) {
        WorldSource w = source.get();
        Short owner = args.has("owner") ? (short) args.integer("owner", Short.MIN_VALUE, Short.MAX_VALUE) : null;
        String type = args.has("type") ? plain(args.string("type")) : null;
        String state = args.has("state") ? plain(args.string("state")) : null;
        boolean idle = args.has("idle") && args.bool("idle");
        boolean brief = args.has("short") && args.bool("short");
        boolean area = args.has("x1") || args.has("y1") || args.has("x2") || args.has("y2");
        Point a = area ? tile(w, args, "x1", "y1") : null;
        Point b = area ? tile(w, args, "x2", "y2") : null;
        return w.read(() -> {
            List<Object> result = new ArrayList<>();
            for (EntityId creature : w.creatures()) {
                if (owner != null && w.ownerOf(creature) != owner) {
                    continue;
                }
                Point at = w.tileOf(creature);
                if (area && (at == null || at.x < Math.min(a.x, b.x) || at.x > Math.max(a.x, b.x)
                        || at.y < Math.min(a.y, b.y) || at.y > Math.max(a.y, b.y))) {
                    continue;
                }
                if (idle && !"idle".equals(LevelSummary.doing(w, creature))) {
                    continue;
                }
                Map<String, Object> info = creatureInfo(w, creature);
                if (type != null && !plain(String.valueOf(info.get("type"))).equals(type)) {
                    continue;
                }
                if (state != null && !inState(w, creature, state, info)) {
                    continue;
                }
                result.add(brief ? brief(info) : info);
            }
            return Map.of("count", result.size(), "creatures", result);
        });
    }

    private static boolean inState(WorldSource w, EntityId creature, String state, Map<String, Object> info) {
        if (state.equals("unhappy")) {
            return LevelSummary.unhappy(w, creature);
        }
        if (state.equals("angry") || state.equals("close")) {
            Satisfaction satisfaction = Satisfaction.of(w, creature);
            return satisfaction != null && (state.equals("close") ? satisfaction.close() : satisfaction.state() == 2);
        }
        return state.equals(LevelSummary.doing(w, creature)) || state.equals(plain(String.valueOf(info.get("state"))));
    }

    private static String plain(String name) {
        return name.replaceAll("[ _-]", "").toLowerCase(java.util.Locale.ROOT);
    }

    private static Map<String, Object> brief(Map<String, Object> info) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (String key : List.of("id", "type", "owner", "tile", "level", "state")) {
            result.put(key, info.get(key));
        }
        result.put("health", info.get("health") + "/" + info.get("maxHealth"));
        // Only for those that are not content
        if (info.containsKey("anger") || !"normal".equals(info.getOrDefault("satisfaction", "normal"))) {
            result.put("satisfaction", info.get("satisfaction"));
            if (info.containsKey("anger")) {
                result.put("anger", info.get("anger"));
            }
        }
        return result;
    }

    static Map<String, Object> creatureInfo(WorldSource w, EntityId id) {
        EntityData data = w.entityData();
        CreatureComponent creature = data.getComponent(id, CreatureComponent.class);
        Creature type = w.level().getCreature(creature.creatureId);
        CreatureAi ai = data.getComponent(id, CreatureAi.class);
        Health health = data.getComponent(id, Health.class);
        Gold gold = data.getComponent(id, Gold.class);
        TaskComponent task = data.getComponent(id, TaskComponent.class);
        CreatureExperience experience = data.getComponent(id, CreatureExperience.class);
        Point tile = w.tileOf(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id.getId());
        result.put("type", type == null ? String.valueOf(creature.creatureId) : type.getName());
        result.put("owner", w.ownerOf(id));
        result.put("tile", tile == null ? null : List.of(tile.x, tile.y));
        result.put("inHand", w.inHand(id));
        result.put("worker", creature.worker);
        result.put("level", experience == null ? null : experience.level);
        result.put("state", ai == null ? null : String.valueOf(ai.getCreatureState()));
        // A dead creature has no Health component (the game removes it on death): it has 0 health, not none
        boolean dead = health == null && data.getComponent(id, Death.class) != null;
        result.put("health", health != null ? (Object) health.health : dead ? 0 : null);
        result.put("maxHealth", health == null ? null : health.maxHealth);
        result.put("gold", gold == null ? null : gold.gold);
        result.put("task", task == null ? null : task.taskType + (task.targetLocation == null ? "" : "@" + task.targetLocation.x + "," + task.targetLocation.y));
        Satisfaction satisfaction = Satisfaction.of(w, id);
        if (satisfaction != null) {
            result.put("satisfaction", satisfaction.word());
            if (!satisfaction.anger().isEmpty()) {
                result.put("anger", satisfaction.anger());
            }
        }
        return result;
    }

    /** A tile argument pair, checked against the map of the game */
    static Point tile(WorldSource w, ToolArgs args, String xName, String yName) {
        return new Point((int) args.integer(xName, 0, w.width() - 1), (int) args.integer(yName, 0, w.height() - 1));
    }

    private Object tile(ToolArgs args) {
        WorldSource w = source.get();
        Point p = tile(w, args, "x", "y");
        return w.read(() -> {
            IMapController map = w.map();
            IMapTileInformation tile = map.getMapData().getTile(p);
            Terrain terrain = map.getTerrain(tile);
            List<Object> entities = new ArrayList<>();
            for (EntityId entity : w.game().getEntityLookupService().getEntitiesInLocation(p)) {
                entities.add(describeEntity(w, entity));
            }
            IRoomController room = map.getRoomControllerByCoordinates(p);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("tile", List.of(p.x, p.y));
            result.put("terrain", terrain.getName() == null ? String.valueOf(terrain.getTerrainId()) : terrain.getName());
            result.put("terrainId", terrain.getTerrainId());
            result.put("solid", terrain.getFlags().contains(Terrain.TerrainFlag.SOLID));
            result.put("owner", tile.getOwnerId());
            result.put("health", tile.getHealth());
            result.put("gold", tile.getGold());
            result.put("tagged", tile.isSelected(LevelWorld.KEEPER));
            result.put("flashed", tile.isFlashed(LevelWorld.KEEPER));
            result.put("room", room == null ? null : WorldTools.describeRoom(map, room));
            result.put("entities", entities);
            return result;
        });
    }

    static Map<String, Object> describeEntity(WorldSource w, EntityId entity) {
        EntityData data = w.entityData();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", entity.getId());
        CreatureComponent creature = data.getComponent(entity, CreatureComponent.class);
        ObjectComponent object = data.getComponent(entity, ObjectComponent.class);
        DoorComponent door = data.getComponent(entity, DoorComponent.class);
        TrapComponent trap = data.getComponent(entity, TrapComponent.class);
        if (creature != null) {
            Creature type = w.level().getCreature(creature.creatureId);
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
            result.put("locked", door.locked);
        } else if (trap != null) {
            result.put("kind", "trap");
            result.put("type", String.valueOf(trap.trapId));
        } else {
            result.put("kind", "other");
        }
        if (Attacks.isHeart(w, entity)) {
            result.put("heart", true);
        }
        result.put("owner", w.ownerOf(entity));
        Attacks.health(w, entity, result);
        return result;
    }

    /** The research order of the level with what the keeper has done of it, for level_research */
    Object research() {
        WorldSource w = source.get();
        return w.read(() -> {
            Keeper keeper = w.game().getLevelInfo().getPlayer(LevelWorld.KEEPER);
            ResearchableEntity current = keeper.getCurrentResearch();
            List<Object> order = new ArrayList<>();
            int researched = 0;
            for (Variable.ResearchOrder entry : w.level().getResearchOrder()) {
                if (entry.getType() == null) {
                    continue;
                }
                String type;
                String name;
                List<ResearchableEntity> available;
                switch (entry.getType()) {
                    case ROOM -> {
                        type = "room";
                        Room room = w.level().getRoomById(entry.getTypeId());
                        name = room == null ? null : room.getName();
                        available = keeper.getAvailableRooms();
                    }
                    case DOOR -> {
                        type = "door";
                        Door door = w.level().getDoorById(entry.getTypeId());
                        name = door == null ? null : door.getName();
                        available = keeper.getAvailableDoors();
                    }
                    case TRAP -> {
                        type = "trap";
                        Trap trap = w.level().getTrapById(entry.getTypeId());
                        name = trap == null ? null : trap.getName();
                        available = keeper.getAvailableTraps();
                    }
                    default -> {
                        type = "spell";
                        KeeperSpell spell = w.level().getKeeperSpellById(entry.getTypeId());
                        name = spell == null ? null : spell.getName();
                        available = keeper.getAvailableSpells();
                    }
                }
                ResearchableEntity state = available.stream().filter(e -> e.getId() == entry.getTypeId()).findFirst().orElse(null);
                boolean done = state != null && state.isDiscovered();
                if (done) {
                    researched++;
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("type", type);
                item.put("name", name);
                item.put("researched", done);
                item.put("upgraded", state != null && state.isUpgraded());
                item.put("progress", state == null ? 0 : state.getResearch());
                item.put("points", entry.getResearchPoints());
                item.put("current", state != null && state.equals(current));
                order.add(item);
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("current", order.stream().filter(o -> Boolean.TRUE.equals(((Map<?, ?>) o).get("current"))).findFirst().orElse(null));
            result.put("researchedCount", researched);
            result.put("order", order);
            return result;
        });
    }

    private Object attacks(ToolArgs args) {
        WorldSource w = source.get();
        Short owner = args.has("targetOwner") ? (short) args.integer("targetOwner", Short.MIN_VALUE, Short.MAX_VALUE) : null;
        return w.read(() -> {
            List<Object> result = new ArrayList<>();
            for (Attacks.Pair pair : Attacks.current(w)) {
                if (owner == null || w.ownerOf(pair.target()) == owner) {
                    Map<String, Object> attack = new LinkedHashMap<>();
                    attack.put("attacker", Attacks.describe(w, pair.attacker()));
                    attack.put("target", Attacks.describe(w, pair.target()));
                    result.add(attack);
                }
            }
            return Map.of("count", result.size(), "attacks", result);
        });
    }

    private Object events(ToolArgs args) {
        WorldSource w = source.get();
        long after = args.integer("after", 0, Long.MAX_VALUE, 0);
        int limit = (int) args.integer("limit", 1, LevelWorld.MAX_SOUNDS, DEFAULT_EVENTS);
        Set<String> kinds = null;
        if (args.has("kind")) {
            kinds = new HashSet<>();
            for (String kind : args.string("kind").split(",")) {
                kinds.add(kind.trim());
            }
        }
        long fromTick = args.integer("fromTick", 0, Long.MAX_VALUE, 0);
        long toTick = args.integer("toTick", 0, Long.MAX_VALUE, Long.MAX_VALUE);
        Set<String> wanted = kinds;
        Set<Long> ids = args.has("ids") ? new HashSet<>(args.integers("ids")) : null;
        return w.read(() -> {
            List<LevelWorld.Event> events = w.events(after, wanted).stream().filter(e -> e.fields() == null
                    || (tick(e) >= fromTick && tick(e) <= toTick)).filter(e -> ids == null || involves(e, ids)).toList();
            int skipped = Math.max(0, events.size() - limit);
            Map<String, Object> result = new LinkedHashMap<>();
            List<LevelWorld.Event> shown = events.stream().skip(skipped).toList();
            result.put("last", w.lastEvent());
            result.put("lastShown", lastShown(shown, after));
            if (skipped > 0) {
                result.put("skipped", skipped);
            }
            result.put("events", shown.stream().map(LevelReadTools::describe).toList());
            return result;
        });
    }

    /**
     * The number to ask the next call with ({@code after}) so that it lists what this one did not. {@code last} counts the
     * sound entries too, which the list leaves out without 'kind', so it can run ahead of everything that was shown.
     *
     * @param shown the events the answer lists, oldest first
     * @param after the {@code after} of the call, which is kept when nothing is listed
     */
    static long lastShown(List<LevelWorld.Event> shown, long after) {
        return shown.isEmpty() ? after : shown.get(shown.size() - 1).seq();
    }

    /**
     * Whether one of the entities takes part in the event: the target or an attacker of an attack or knockout event, the entity of a
     * sound entry (whose target is a thing type, not an entity). No other event names an entity
     */
    private static boolean involves(LevelWorld.Event event, Set<Long> ids) {
        Map<?, ?> fields = event.fields();
        if (fields == null) {
            return false;
        }
        if (event.type().equals("attack") || event.type().equals("knockout")) {
            // A knockout nobody is known for has no attackers
            return isOneOf(((Map<?, ?>) fields.get("target")).get("id"), ids)
                    || (fields.get("attackers") instanceof List<?> attackers
                    && attackers.stream().anyMatch(a -> isOneOf(((Map<?, ?>) a).get("id"), ids)));
        }
        return isOneOf(fields.get("entity"), ids);
    }

    private static boolean isOneOf(Object id, Set<Long> ids) {
        return id instanceof Number number && ids.contains(number.longValue());
    }

    private static long tick(LevelWorld.Event event) {
        return ((Number) event.fields().get("tick")).longValue();
    }

    static Map<String, Object> describe(LevelWorld.Event event) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("n", event.seq());
        result.put("time", Math.round(event.time() * 100) / 100.0);
        result.put("type", event.type());
        result.put("text", event.text());
        if (event.fields() != null) {
            result.putAll(event.fields());
        }
        return result;
    }
}
