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

import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.mcp.ToolRegistry.Surface;

/**
 * The tool registry is the one list of the tools: the servers, the documentation and these tests take their lists from
 * it. The lists below are written out on purpose, they are what a change of the registry has to update knowingly. No
 * game is needed, the tools are only bound.
 */
class ToolRegistryTest {

    private static final List<String> SYNTHETIC = List.of("new_world", "reset", "step", "world_summary", "list_creatures",
            "creature_info", "tile_info", "spawn_creature", "drop_creature", "build_room");
    private static final List<String> HEADLESS = List.of("new_world", "reset", "step", "world_summary", "list_creatures",
            "creature_info", "tile_info", "spawn_creature", "drop_creature", "build_room", "load_level", "level_step",
            "level_status", "level_summary", "level_creatures", "level_map", "level_loose_gold", "level_boxes", "level_tile", "level_attacks", "level_research", "level_tasks", "level_compare_strength", "level_can_dig", "level_dig_path", "level_line_of_sight", "level_portal_creatures", "level_available", "level_room_forecast", "level_tag_tiles", "level_build_room",
            "level_pick_up", "level_drop", "level_move_creature", "level_open_box", "level_drop_gold", "level_drop_chicken", "level_drop_all", "level_gather_fighters", "level_dismiss", "level_slap", "level_camera", "level_pause", "level_resume",
            "level_call_to_arms", "level_cancel_call_to_arms", "level_cast_spell", "level_place_door", "level_place_trap", "level_sell", "level_lock_door", "level_prison_intake", "level_wait", "level_events",
            "level_heal_fighters", "level_thunderbolt", "level_lightning_guard", "level_orders", "level_possess", "level_possessed", "level_release", "level_possessed_walk", "level_possessed_attack", "level_possessed_cast");
    private static final List<String> GAME = List.of("level_status", "level_summary", "level_creatures", "level_map", "level_loose_gold", "level_boxes", "level_tile", "level_attacks", "level_research", "level_tasks", "level_compare_strength", "level_can_dig", "level_dig_path", "level_line_of_sight", "level_portal_creatures", "level_available", "level_room_forecast",
            "level_tag_tiles", "level_build_room", "level_pick_up", "level_drop", "level_move_creature", "level_open_box", "level_drop_gold", "level_drop_chicken", "level_drop_all", "level_gather_fighters", "level_dismiss", "level_slap", "level_camera", 
            "level_pause", "level_resume", "level_call_to_arms", "level_cancel_call_to_arms", "level_cast_spell", "level_place_door", "level_place_trap", "level_sell", "level_lock_door", "level_prison_intake", "level_wait", "level_events", "level_heal_fighters", "level_thunderbolt", "level_lightning_guard", "level_orders", "level_possess", "level_possessed", "level_release", "level_possessed_walk", "level_possessed_attack", "level_possessed_cast");
    private static final List<String> READ = List.of("level_status", "level_summary", "level_creatures", "level_map", "level_loose_gold", "level_boxes", "level_tile", "level_attacks", "level_research", "level_tasks", "level_compare_strength", "level_can_dig", "level_dig_path", "level_line_of_sight", "level_portal_creatures", "level_available", "level_room_forecast", "level_events");

    private final ToolRegistry registry = ToolRegistry.standard();

    private static List<String> names(WorldTools tools) {
        return tools.definitions().stream().map(McpSchema.Tool::name).toList();
    }

    private static Supplier<WorldSource> noGame() {
        return () -> {
            throw new ToolException("no game is running yet");
        };
    }

    // ------------------------------------------------------------ the lists
    @Test
    void theListsOfTheSurfacesAreTheExpectedOnes() {
        assertEquals(HEADLESS, registry.names(Surface.HEADLESS));
        assertEquals(GAME, registry.names(Surface.GAME));
        assertEquals(READ, registry.names(Surface.READ));
        assertEquals(SYNTHETIC, registry.names(Surface.HEADLESS).subList(0, SYNTHETIC.size()));
    }

    @Test
    void theServersServeWhatTheRegistryListsForThem() {
        assertEquals(registry.names(Surface.HEADLESS), names(new WorldTools(McpWorldServer.jsonMapper())));
        assertEquals(registry.names(Surface.GAME), names(WorldTools.forGame(McpWorldServer.jsonMapper(), noGame())));
        assertEquals(registry.names(Surface.READ), names(WorldTools.forSource(McpWorldServer.jsonMapper(), noGame())));
    }

    @Test
    void theNumberOfToolsComesFromTheRegistry() {
        WorldTools headless = new WorldTools(McpWorldServer.jsonMapper());
        assertEquals(registry.tools(Surface.HEADLESS).size(), headless.definitions().size());
        assertEquals(headless.definitions().size(), headless.specifications().size());
        assertEquals(HEADLESS.size(), registry.all().size(),
                "every tool is in the headless server");
    }

    @Test
    void everyToolIsServedBySomeoneAndEveryNameIsUnique() {
        Set<String> seen = new HashSet<>();
        for (ToolRegistry.Tool tool : registry.all()) {
            assertTrue(seen.add(tool.name()), () -> "twice: " + tool.name());
            assertFalse(tool.surfaces().isEmpty(), tool.name());
        }
    }

    @Test
    void theLevelToolsOfTheBridgeAreTheSameObjectsAsInTheHeadlessServer() {
        // What the game and the headless level share is declared once: the definition is one and the same
        Map<String, McpSchema.Tool> headless = new HashMap<>();
        new WorldTools(McpWorldServer.jsonMapper()).definitions().forEach(t -> headless.put(t.name(), t));
        for (McpSchema.Tool tool : WorldTools.forGame(McpWorldServer.jsonMapper(), noGame()).definitions()) {
            if (headless.containsKey(tool.name())) {
                assertEquals(headless.get(tool.name()), tool, tool.name());
            }
        }
        assertTrue(headless.containsKey("level_wait"));
    }

    // ------------------------------------------------------------ the contract of every tool
    @Test
    void everyToolHasASchemaAndADescription() {
        for (ToolRegistry.Tool tool : registry.all()) {
            McpSchema.Tool definition = tool.definition();
            assertEquals("object", definition.inputSchema().get("type"), tool.name());
            assertEquals(false, definition.inputSchema().get("additionalProperties"), tool.name());
            assertFalse(definition.description().isBlank(), tool.name());
            @SuppressWarnings("unchecked")
            List<String> required = (List<String>) definition.inputSchema().get("required");
            assertTrue(tool.arguments().containsAll(required), () -> tool.name() + " requires an argument it does not have");
        }
    }

    @Test
    void everyToolOfEveryServerRefusesAnUnknownArgument() {
        for (WorldTools tools : List.of(new WorldTools(McpWorldServer.jsonMapper()), WorldTools.forGame(McpWorldServer.jsonMapper(), noGame()),
                WorldTools.forSource(McpWorldServer.jsonMapper(), noGame()))) {
            for (McpSchema.Tool tool : tools.definitions()) {
                McpSchema.CallToolResult result = tools.call(tool.name(), Map.of("noSuchArgument", 1));
                assertTrue(result.isError(), tool.name());
                assertTrue(text(result).contains("unknown argument 'noSuchArgument'"), () -> tool.name() + ": " + text(result));
                // the error lists the valid arguments of the tool (or says it takes none), so no discovery by trial is needed
                assertTrue(text(result).endsWith(ToolRegistry.usage(tool)) || text(result).contains("takes none"),
                        () -> tool.name() + " does not name its arguments: " + text(result));
            }
        }
    }

    @Test
    void withoutAGameEveryLevelToolSaysSoAsAToolError() {
        for (WorldTools tools : List.of(WorldTools.forGame(McpWorldServer.jsonMapper(), noGame()), WorldTools.forSource(McpWorldServer.jsonMapper(), noGame()))) {
            for (McpSchema.Tool tool : tools.definitions()) {
                McpSchema.CallToolResult result = tools.call(tool.name(), validArguments(tool));
                assertTrue(result.isError(), tool.name());
                assertEquals("no game is running yet", text(result), tool.name());
            }
        }
    }

    @Test
    void anUnknownToolIsAToolErrorThatListsTheTools() {
        WorldTools tools = WorldTools.forSource(McpWorldServer.jsonMapper(), noGame());
        McpSchema.CallToolResult result = tools.call("level_wait", Map.of());
        assertTrue(result.isError());
        assertTrue(text(result).startsWith("unknown tool 'level_wait', the tools are [level_status"), () -> text(result));
    }

    @Test
    void everyArgumentOfEveryToolHasATypeAndAMeaning() {
        // What the agent sees in tools/list: name (the key), type and a short description of each argument
        List<String> bare = new ArrayList<>();
        for (ToolRegistry.Tool tool : registry.all()) {
            @SuppressWarnings("unchecked")
            Map<String, Map<String, Object>> properties = (Map<String, Map<String, Object>>) tool.definition().inputSchema().get("properties");
            properties.forEach((name, schema) -> {
                Object description = schema.get("description");
                if (schema.get("type") == null || !(description instanceof String text) || text.isBlank()) {
                    bare.add(tool.name() + "." + name);
                }
            });
        }
        assertEquals(List.of(), bare, "arguments without type or description");
    }

    @Test
    void theArgumentsTheToolsReadAreTheOnesTheSchemasDeclare() throws IOException {
        // Every args.string("x") / integer / number / bool / given / has in the tool code names a declared argument,
        // and every declared argument is read somewhere
        Set<String> declared = new HashSet<>();
        registry.all().forEach(tool -> declared.addAll(tool.arguments()));
        java.util.regex.Pattern read = java.util.regex.Pattern.compile("\\b(?:args|a)\\.(?:string|integer|integers|number|bool|given|has)\\(\"(\\w+)\"");
        Set<String> reads = new HashSet<>();
        try (java.util.stream.Stream<Path> files = Files.list(Path.of("src", "mcp", "java", "toniarts", "openkeeper", "mcp"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String code = Files.readString(file);
                java.util.regex.Matcher m = read.matcher(code);
                while (m.find()) {
                    reads.add(m.group(1));
                }
                // the helper that reads a tile from two arguments: tile(world, args, "x1", "y1")
                java.util.regex.Matcher tile = java.util.regex.Pattern.compile("\\btile\\(\\w+, args, \"(\\w+)\", \"(\\w+)\"").matcher(code);
                while (tile.find()) {
                    reads.add(tile.group(1));
                    reads.add(tile.group(2));
                }
            }
        }
        assertFalse(reads.isEmpty(), "the pattern finds no argument reads, it is out of date");
        Set<String> undeclared = new HashSet<>(reads);
        undeclared.removeAll(declared);
        assertEquals(Set.of(), undeclared, "arguments that a tool reads but no schema declares");
        Set<String> unread = new HashSet<>(declared);
        unread.removeAll(reads);
        assertEquals(Set.of(), unread, "arguments that a schema declares but no tool reads");
    }

    @Test
    void aToolCannotReadAnArgumentItsSchemaDoesNotDeclare() {
        ToolArgs args = new ToolArgs(Map.of(), Set.of("x"), "x (integer)");
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> args.integer("y", 0, 1));
        assertTrue(e.getMessage().contains("'y'"), e.getMessage());
    }

    @Test
    void aProblemWithAnArgumentNamesTheArgumentsOfTheTool() {
        McpSchema.Tool drop = registry.all().stream().filter(t -> t.name().equals("level_drop")).findFirst().orElseThrow().definition();
        String usage = ToolRegistry.usage(drop);
        assertEquals("id (integer), x (integer), y (integer)", usage);
        ToolException missing = assertThrows(ToolException.class, () -> new ToolArgs(Map.of(), Set.of("id", "x", "y"), usage).integer("id", 0, 9));
        assertTrue(missing.getMessage().contains("missing argument 'id'") && missing.getMessage().endsWith("Arguments: " + usage), missing.getMessage());
        ToolException unknown = assertThrows(ToolException.class, () -> new ToolArgs(Map.of("type", 1), Set.of("id", "x", "y"), usage));
        assertTrue(unknown.getMessage().contains("unknown argument 'type'") && unknown.getMessage().endsWith(usage), unknown.getMessage());
        assertEquals("none", ToolRegistry.usage(registry.all().stream().filter(t -> t.name().equals("reset")).findFirst().orElseThrow().definition()));
        assertTrue(ToolRegistry.usage(registry.all().stream().filter(t -> t.name().equals("level_tag_tiles")).findFirst().orElseThrow().definition())
                .endsWith("[tag (boolean)]"));
    }

    // ------------------------------------------------------------ adding a tool
    @Test
    void aNewToolIsOneEntryOfOneRegistry() {
        ToolRegistry r = new ToolRegistry();
        r.tool("level_example", "An example", Map.of("x", Map.of("type", "integer")), List.of("x"), ToolRegistry.LEVEL,
                env -> args -> Map.of("x", args.integer("x", 0, 10)));
        assertEquals(List.of("level_example"), r.names(Surface.HEADLESS));
        assertEquals(List.of("level_example"), r.names(Surface.GAME));
        assertEquals(List.of(), r.names(Surface.READ));
        assertEquals(Set.of("x"), r.all().get(0).arguments());
        assertTrue(r.overview().contains("| `level_example` | headless, game | `x` |"), r.overview());
        assertThrows(IllegalStateException.class,
                () -> r.tool("level_example", "Twice", Map.of(), List.of(), ToolRegistry.LEVEL, env -> args -> null));
    }

    // ------------------------------------------------------------ the documentation
    @Test
    void theToolTableOfTheDocumentationIsTheOneOfTheRegistry() throws IOException {
        // Git checks the file out with the line endings of the system
        String doc = Files.readString(Path.of("docs", "mcp-world.md")).replace("\r\n", "\n");
        String begin = "<!-- tools:begin -->\n";
        int from = doc.indexOf(begin);
        int to = doc.indexOf("<!-- tools:end -->");
        assertTrue(from >= 0 && to > from, "docs/mcp-world.md needs the markers tools:begin and tools:end around the tool table");
        assertEquals(registry.overview(), doc.substring(from + begin.length(), to),
                "the tool table of docs/mcp-world.md is out of date, it is:\n" + registry.overview());
    }

    @Test
    void everyToolHasASectionInTheDocumentation() throws IOException {
        List<String> headings = Files.readAllLines(Path.of("docs", "mcp-world.md")).stream().filter(l -> l.startsWith("###")).toList();
        List<String> missing = new ArrayList<>();
        for (ToolRegistry.Tool tool : registry.all()) {
            if (headings.stream().noneMatch(h -> h.contains(tool.name()))) {
                missing.add(tool.name());
            }
        }
        assertEquals(List.of(), missing, "tools without a heading in docs/mcp-world.md");
    }

    @Test
    void everyToolIsInTheCheatsheetOfThePlaytestSkill() throws IOException {
        Path sheet = Path.of(".claude", "skills", "openkeeper-playtest", "mcp-cheatsheet.md");
        String text = Files.readString(sheet);
        List<String> missing = new ArrayList<>();
        for (ToolRegistry.Tool tool : registry.tools(Surface.GAME)) {
            if (!text.contains(tool.name())) {
                missing.add(tool.name());
            }
        }
        assertEquals(List.of(), missing, "tools of the game missing in " + sheet);
    }

    // ------------------------------------------------------------ helpers
    /** Arguments that pass the checks of the tool, whatever it does with them */
    private static Map<String, Object> validArguments(McpSchema.Tool tool) {
        Map<String, Object> arguments = new HashMap<>();
        @SuppressWarnings("unchecked")
        Map<String, Map<String, Object>> properties = (Map<String, Map<String, Object>>) tool.inputSchema().get("properties");
        @SuppressWarnings("unchecked")
        List<String> required = (List<String>) tool.inputSchema().get("required");
        for (String name : required) {
            arguments.put(name, "string".equals(properties.get(name).get("type")) ? "Lair" : 0);
        }
        if (tool.name().equals("level_wait")) {
            arguments.put("ticks", 1);
        }
        return arguments;
    }

    private static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }
}
