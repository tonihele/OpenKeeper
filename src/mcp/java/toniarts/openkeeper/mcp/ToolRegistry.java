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

import io.modelcontextprotocol.spec.McpSchema;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * The one list of all MCP tools. A tool is declared here once, with its name, description, arguments, the
 * {@link Surface}s that serve it and how it binds to a game ({@link Env}). Everything else is derived from this list:
 * the tool lists of the headless server ({@link WorldTools#WorldTools(io.modelcontextprotocol.json.McpJsonMapper)}),
 * the bridge into the running game ({@link WorldTools#forGame}) and the read only variant
 * ({@link WorldTools#forSource}), their order, the tool tables in the documentation and the tests that go through
 * every tool of a surface.
 * <p>
 * To add a tool, add one {@link #tool} call to the {@code register} method of the group it belongs to
 * ({@link SyntheticTools}, {@link LevelTools}, {@link LevelReadTools}, {@link LevelActionTools}, {@link LevelOrderTools}, {@link LevelPossessionTools}), see docs/mcp-world.md.
 * The order of the calls is the order of the tool lists.
 */
final class ToolRegistry {

    /** The servers that serve tools, each of them gets the tools that name it */
    enum Surface {
        /** The stdio server of the headless worlds: the synthetic world and the levels that load_level loads */
        HEADLESS,
        /** The bridge into the game that runs in the GUI */
        GAME,
        /** The read tools of a game and nothing else */
        READ
    }

    /** Tools of the synthetic world and of loading and stepping a level: the headless server only */
    static final Set<Surface> HEADLESS_ONLY = EnumSet.of(Surface.HEADLESS);
    /** Tools that work on a {@link WorldSource}, the headless level and the running game alike */
    static final Set<Surface> LEVEL = EnumSet.of(Surface.HEADLESS, Surface.GAME);
    /** Read tools of a {@link WorldSource}, also served on their own */
    static final Set<Surface> LEVEL_READ = EnumSet.of(Surface.HEADLESS, Surface.GAME, Surface.READ);
    /** Tools of the running game only */
    static final Set<Surface> GAME_ONLY = EnumSet.of(Surface.GAME);

    /** What a tool does with the checked arguments of a call, the answer is written as JSON */
    @FunctionalInterface
    interface Handler {

        Object handle(ToolArgs args);
    }

    /**
     * The things a tool can bind to when a server is set up: the game it works on, and the state of the headless
     * server that its own tools need. A tool takes what it needs and the server only gives what its surface has.
     */
    static final class Env {

        private final java.util.function.Supplier<WorldSource> source;
        private final SyntheticTools synthetic;
        private final LevelTools level;
        private LevelReadTools reads;
        private LevelActionTools actions;
        private LevelOrderTools orders;
        private LevelPossessionTools possessions;

        /**
         * @param source the game of the level tools, throws a {@link ToolException} that says so while there is none
         * @param synthetic the synthetic world, {@code null} outside the headless server
         * @param level the loaded level, {@code null} outside the headless server
         */
        Env(java.util.function.Supplier<WorldSource> source, SyntheticTools synthetic, LevelTools level) {
            this.source = source;
            this.synthetic = synthetic;
            this.level = level;
        }

        java.util.function.Supplier<WorldSource> source() {
            return source;
        }

        SyntheticTools synthetic() {
            return synthetic;
        }

        LevelTools level() {
            return level;
        }

        LevelReadTools reads() {
            if (reads == null) {
                reads = new LevelReadTools(source);
            }
            return reads;
        }

        LevelOrderTools orders() {
            if (orders == null) {
                orders = new LevelOrderTools(source);
            }
            return orders;
        }

        LevelPossessionTools possessions() {
            if (possessions == null) {
                possessions = new LevelPossessionTools(source);
            }
            return possessions;
        }

        LevelActionTools actions() {
            if (actions == null) {
                actions = new LevelActionTools(source);
            }
            return actions;
        }
    }

    /**
     * One tool
     *
     * @param definition name, description and schema as MCP lists them
     * @param surfaces the servers that serve it
     * @param binder makes the handler for the game of one server
     */
    record Tool(McpSchema.Tool definition, Set<Surface> surfaces, Function<Env, Handler> binder) {

        String name() {
            return definition.name();
        }

        Set<String> arguments() {
            @SuppressWarnings("unchecked")
            Map<String, Object> properties = (Map<String, Object>) definition.inputSchema().get("properties");
            return properties.keySet();
        }
    }

    private final Map<String, Tool> tools = new LinkedHashMap<>();

    /**
     * The registry with all tools, in the order of the tool lists
     */
    static ToolRegistry standard() {
        ToolRegistry registry = new ToolRegistry();
        SyntheticTools.register(registry);
        LevelTools.register(registry);
        LevelReadTools.register(registry);
        RoomForecast.register(registry);
        LevelActionTools.register(registry);
        LevelReadTools.registerLog(registry);
        LevelOrderTools.register(registry);
        LevelPossessionTools.register(registry);
        return registry;
    }

    /**
     * Adds a tool
     *
     * @param name the name, unique
     * @param description what it does and returns
     * @param properties the JSON schema of each argument, no other argument is accepted
     * @param required the arguments that must be given
     * @param surfaces the servers that serve it
     * @param binder makes the handler of the tool for one server
     */
    void tool(String name, String description, Map<String, Object> properties, List<String> required, Set<Surface> surfaces,
            Function<Env, Handler> binder) {
        if (tools.containsKey(name)) {
            throw new IllegalStateException("tool '" + name + "' is registered twice");
        }
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", required);
        schema.put("additionalProperties", false);
        McpSchema.Tool definition = McpSchema.Tool.builder(name, schema).description(description).build();
        tools.put(name, new Tool(definition, Set.copyOf(surfaces), binder));
    }

    /**
     * The arguments of a tool in one line for an error message: required ones first, optional ones in brackets, each
     * with its type, e.g. {@code id (integer), x (integer), y (integer)} or {@code [tag (boolean)]}
     */
    static String usage(McpSchema.Tool tool) {
        @SuppressWarnings("unchecked")
        Map<String, Object> properties = (Map<String, Object>) tool.inputSchema().get("properties");
        @SuppressWarnings("unchecked")
        List<String> required = (List<String>) tool.inputSchema().get("required");
        if (properties.isEmpty()) {
            return "none";
        }
        List<String> parts = new ArrayList<>();
        for (boolean wanted : new boolean[]{true, false}) {
            for (Map.Entry<String, Object> property : new java.util.TreeMap<>(properties).entrySet()) {
                if (required.contains(property.getKey()) == wanted) {
                    @SuppressWarnings("unchecked")
                    Object type = ((Map<String, Object>) property.getValue()).get("type");
                    String text = property.getKey() + " (" + (type instanceof List<?> list ? String.join("|", list.stream().map(String::valueOf).toList()) : type) + ")";
                    parts.add(wanted ? text : "[" + text + "]");
                }
            }
        }
        return String.join(", ", parts);
    }

    /** All tools, in the order of registration */
    List<Tool> all() {
        return List.copyOf(tools.values());
    }

    /** The tools a server serves, in order */
    List<Tool> tools(Surface surface) {
        List<Tool> result = new ArrayList<>();
        for (Tool tool : tools.values()) {
            if (tool.surfaces().contains(surface)) {
                result.add(tool);
            }
        }
        return result;
    }

    /** The names of the tools a server serves, in order */
    List<String> names(Surface surface) {
        return tools(surface).stream().map(Tool::name).toList();
    }

    /**
     * A markdown table of the tools, one row each: the name, the servers that serve it, the arguments. The
     * documentation shows it between two markers and a test keeps it equal to this
     */
    String overview() {
        StringBuilder sb = new StringBuilder("| Tool | Served by | Arguments |\n|---|---|---|\n");
        for (Tool tool : tools.values()) {
            List<String> served = new ArrayList<>();
            if (tool.surfaces().contains(Surface.HEADLESS)) {
                served.add("headless");
            }
            if (tool.surfaces().contains(Surface.GAME)) {
                served.add("game");
            }
            if (tool.surfaces().contains(Surface.READ)) {
                served.add("read only");
            }
            sb.append("| `").append(tool.name()).append("` | ").append(String.join(", ", served)).append(" | ");
            sb.append(tool.arguments().isEmpty() ? "none" : "`" + String.join("`, `", tool.arguments().stream().sorted().toList()) + "`");
            sb.append(" |\n");
        }
        return sb.toString();
    }
}
