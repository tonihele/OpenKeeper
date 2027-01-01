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

import com.simsilica.es.EntityId;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.PrisonController;
import toniarts.openkeeper.game.controller.room.storage.IRoomObjectControl;
import toniarts.openkeeper.utils.Point;

/**
 * The tools of one MCP server and their dispatcher. What a server serves is not decided here but by the
 * {@link ToolRegistry}, which lists every tool once with the {@link ToolRegistry.Surface}s that serve it: this class
 * binds the tools of a surface to the game of the server and runs them. Each tool checks its arguments, works on
 * the game and answers with compact JSON. Calls are serialized, the games are not thread safe.
 */
public final class WorldTools {

    private static final Logger LOGGER = Logger.getLogger(WorldTools.class.getName());

    public static final int DEFAULT_WIDTH = 32;
    public static final int DEFAULT_HEIGHT = 24;
    public static final long DEFAULT_SEED = 1;
    /** The most ticks one step runs, 10 minutes of game time */
    public static final int MAX_STEP_TICKS = 2400;

    private record Bound(McpSchema.Tool definition, java.util.Set<String> arguments, ToolRegistry.Handler handler) {

    }

    private final McpJsonMapper json;
    private final Map<String, Bound> tools = new LinkedHashMap<>();
    private final LevelTools levelTools;

    /**
     * The tools of the headless server: the synthetic world and the levels that load_level loads
     *
     * @param json the JSON mapper
     */
    public WorldTools(McpJsonMapper json) {
        this(json, LevelConfig::fromEnvironment);
    }

    /**
     * @param json the JSON mapper
     * @param levelConfig where the Dungeon Keeper II files are, asked when a level is loaded
     */
    WorldTools(McpJsonMapper json, Supplier<LevelConfig> levelConfig) {
        this.json = json;
        this.levelTools = new LevelTools(levelConfig);
        bind(ToolRegistry.Surface.HEADLESS, new ToolRegistry.Env(levelTools::level, new SyntheticTools(), levelTools));
    }

    private WorldTools(McpJsonMapper json, ToolRegistry.Surface surface, Supplier<WorldSource> source) {
        this.json = json;
        this.levelTools = null;
        bind(surface, new ToolRegistry.Env(source, null, null));
    }

    private void bind(ToolRegistry.Surface surface, ToolRegistry.Env env) {
        for (ToolRegistry.Tool tool : ToolRegistry.standard().tools(surface)) {
            tools.put(tool.name(), new Bound(tool.definition(), tool.arguments(), tool.binder().apply(env)));
        }
    }

    /**
     * The read tools of a running game and nothing else: level_status, level_creatures, level_tile, level_attacks and level_events
     *
     * @param json the JSON mapper
     * @param source the game to read, throws a {@link ToolException} that says so while there is none
     * @return the tools
     */
    public static WorldTools forSource(McpJsonMapper json, Supplier<WorldSource> source) {
        return new WorldTools(json, ToolRegistry.Surface.READ, source);
    }

    /**
     * The tools of a running game: the read tools of {@link #forSource}, the keeper's actions level_tag_tiles,
     * level_build_room, level_pick_up, level_drop, level_call_to_arms and level_cancel_call_to_arms, the camera, speed and
     * pause of the game that is shown, and level_wait, which lets the game run (the headless server has it too)
     *
     * @param json the JSON mapper
     * @param source the game, throws a {@link ToolException} that says so while there is none
     * @return the tools
     */
    public static WorldTools forGame(McpJsonMapper json, Supplier<WorldSource> source) {
        return new WorldTools(json, ToolRegistry.Surface.GAME, source);
    }

    // ---------------------------------------------------------------- the tools
    public List<McpSchema.Tool> definitions() {
        return tools.values().stream().map(Bound::definition).toList();
    }

    public List<McpServerFeatures.SyncToolSpecification> specifications() {
        List<McpServerFeatures.SyncToolSpecification> result = new ArrayList<>();
        for (Bound tool : tools.values()) {
            result.add(McpServerFeatures.SyncToolSpecification.builder().tool(tool.definition())
                    .callHandler((exchange, request) -> call(request.name(), request.arguments())).build());
        }
        return result;
    }

    /** Stops the real level, if one is loaded */
    public synchronized void close() {
        if (levelTools != null) {
            levelTools.close();
        }
    }

    /** Returns once no call is running, the server waits for that before it exits */
    public synchronized void awaitIdle() {
        // Synchronized with the calls
    }

    /**
     * Runs a tool
     *
     * @param name the tool
     * @param arguments its arguments, may be {@code null}
     * @return the JSON answer, or a tool error with the reason
     */
    public synchronized McpSchema.CallToolResult call(String name, Map<String, Object> arguments) {
        try {
            Bound tool = tools.get(name);
            if (tool == null) {
                throw new ToolException("unknown tool '" + name + "', the tools are " + tools.keySet());
            }
            Object result = tool.handler().handle(new ToolArgs(arguments, tool.arguments(), ToolRegistry.usage(tool.definition())));
            return McpSchema.CallToolResult.builder().addTextContent(json.writeValueAsString(result)).isError(false).build();
        } catch (ToolException e) {
            return error(e.getMessage());
        } catch (IOException | RuntimeException e) {
            LOGGER.log(Level.WARNING, "Tool " + name + " failed", e);
            return error("internal error: " + e);
        }
    }

    private static McpSchema.CallToolResult error(String message) {
        return McpSchema.CallToolResult.builder().addTextContent(message).isError(true).build();
    }

    // ---------------------------------------------------------------- shared by the world and level tools
    static long roomId(IMapController map, IRoomController room) {
        EntityId id = map.getMapData().getTile(room.getRoomInstance().getCoordinates().get(0)).getRoomId();
        return id == null ? -1 : id.getId();
    }

    static Map<String, Object> describeRoom(IMapController map, IRoomController room) {
        List<Point> tiles = room.getRoomInstance().getCoordinates();
        int x1 = Integer.MAX_VALUE, y1 = Integer.MAX_VALUE, x2 = Integer.MIN_VALUE, y2 = Integer.MIN_VALUE;
        for (Point p : tiles) {
            x1 = Math.min(x1, p.x);
            y1 = Math.min(y1, p.y);
            x2 = Math.max(x2, p.x);
            y2 = Math.max(y2, p.y);
        }
        Map<String, Object> use = use(room);
        Map<String, Object> result = map("id", roomId(map, room), "type", room.getRoom().getName(), "owner",
                room.getRoomInstance().getOwnerId(), "tiles", tiles.size(), "bounds", List.of(x1, y1, x2, y2), "use", use);
        putPrisonState(result, room);
        return result;
    }

    /** {@code used/maximum} of the room by what is counted, in the order of the types */
    static Map<String, Object> use(IRoomController room) {
        Map<String, Object> use = new LinkedHashMap<>();
        for (AbstractRoomController.ObjectType type : AbstractRoomController.ObjectType.values()) {
            if (room.hasObjectControl(type)) {
                IRoomObjectControl<?> control = room.getObjectControl(type);
                use.put(type.name().toLowerCase(Locale.ROOT), control.getCurrentCapacity() + "/" + control.getMaxCapacity());
            }
        }
        return use;
    }

    /** The maximum of the room by what is counted, in the order of the types */
    static Map<String, Integer> maxPlaces(IRoomController room) {
        Map<String, Integer> places = new LinkedHashMap<>();
        for (AbstractRoomController.ObjectType type : AbstractRoomController.ObjectType.values()) {
            if (room.hasObjectControl(type)) {
                IRoomObjectControl<?> control = room.getObjectControl(type);
                places.put(type.name().toLowerCase(Locale.ROOT), control.getMaxCapacity());
            }
        }
        return places;
    }

    /** Adds {@code open} for a Prison of the keeper, what another keeper's Prison is set to is not told */
    static void putPrisonState(Map<String, Object> result, IRoomController room) {
        if (room instanceof PrisonController prison && room.getRoomInstance().getOwnerId() == LevelWorld.KEEPER) {
            result.put("open", prison.isPrisonOpen());
        }
    }

    static Map<String, Object> map(Object... keysAndValues) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            result.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return result;
    }
}
