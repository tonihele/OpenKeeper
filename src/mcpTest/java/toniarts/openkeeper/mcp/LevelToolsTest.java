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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

/**
 * The level tools without any Dungeon Keeper II data: what they register and how they fail when a level can't
 * be loaded. The tests with the real data are in {@link RealLevelTest}.
 */
@ExtendWith(Dk2SettingGuard.class)
class LevelToolsTest {

    private static final List<String> LEVEL_TOOLS = List.of("load_level", "level_step", "level_status", "level_summary", "level_creatures",
            "level_map", "level_loose_gold", "level_boxes", "level_tile", "level_attacks", "level_research", "level_tasks", "level_compare_strength", "level_can_dig", "level_dig_path", "level_line_of_sight", "level_portal_creatures", "level_available", "level_room_forecast", "level_tag_tiles", "level_build_room", "level_pick_up", "level_drop", "level_move_creature", "level_open_box", "level_drop_gold", "level_drop_chicken", "level_drop_all", "level_gather_fighters", "level_dismiss", "level_slap", "level_camera", "level_pause", "level_resume", "level_call_to_arms", "level_cancel_call_to_arms", "level_cast_spell", "level_place_door", "level_place_trap", "level_sell", "level_lock_door", "level_prison_intake", "level_wait", "level_events", "level_heal_fighters", "level_thunderbolt", "level_lightning_guard", "level_orders", "level_possess", "level_possessed", "level_release", "level_possessed_walk", "level_possessed_attack", "level_possessed_cast");

    private WorldTools tools(String dk2, String assets) {
        return new WorldTools(McpWorldServer.jsonMapper(), () -> new LevelConfig(dk2, assets));
    }

    private static McpSchema.CallToolResult call(WorldTools tools, String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return tools.call(name, arguments);
    }

    private static String error(WorldTools tools, String name, Object... keysAndValues) {
        McpSchema.CallToolResult result = call(tools, name, keysAndValues);
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        assertTrue(result.isError(), () -> name + " should fail: " + text);
        return text;
    }

    // ------------------------------------------------------------ registration
    @Test
    void theLevelToolsAreRegisteredWithSchemas() {
        WorldTools tools = tools(null, null);
        List<McpSchema.Tool> definitions = tools.definitions();
        assertEquals(LEVEL_TOOLS, definitions.stream().map(McpSchema.Tool::name).skip(10).toList());
        for (McpSchema.Tool tool : definitions.subList(10, definitions.size())) {
            assertEquals("object", tool.inputSchema().get("type"));
            assertEquals(false, tool.inputSchema().get("additionalProperties"));
            assertFalse(tool.description().isBlank(), tool.name());
        }
        assertEquals(definitions.size(), tools.specifications().size());
        assertEquals(List.of("level"), definitions.get(10).inputSchema().get("required"));
    }

    @Test
    void theLevelToolsNeedALoadedLevel() {
        WorldTools tools = tools(null, null);
        for (String tool : List.of("level_step", "level_status", "level_summary", "level_creatures", "level_events")) {
            assertTrue(error(tools, tool).contains("no level is loaded, call load_level first"), tool);
        }
        assertTrue(error(tools, "level_tile", "x", 1, "y", 1).contains("no level is loaded"));
        assertTrue(error(tools, "level_tag_tiles", "x1", 1, "y1", 1, "x2", 2, "y2", 2).contains("no level is loaded"));
        assertTrue(error(tools, "level_build_room", "type", "Lair", "x1", 1, "y1", 1, "x2", 2, "y2", 2).contains("no level is loaded"));
        assertTrue(error(tools, "level_pick_up", "id", 1).contains("no level is loaded"));
        assertTrue(error(tools, "level_drop", "id", 1, "x", 1, "y", 1).contains("no level is loaded"));
    }

    @Test
    void theArgumentsAreChecked() {
        WorldTools tools = tools(null, null);
        assertTrue(error(tools, "load_level").contains("missing argument 'level'"));
        assertTrue(error(tools, "load_level", "level", "1", "world", 2).contains("unknown argument 'world'"));
        assertTrue(error(tools, "load_level", "level", "1", "substeps", 0).contains("'substeps' must be from 1 to 8"));
        assertTrue(error(tools, "level_step", "ticks", 1, "seconds", 1).contains("either 'ticks' or 'seconds'")
                || error(tools, "level_step", "ticks", 1, "seconds", 1).contains("no level is loaded"));
    }

    // ------------------------------------------------------------ a level that can't be loaded
    @Test
    void noDk2FolderIsAClearError() {
        String message = error(tools(null, "assets/Converted"), "load_level", "level", "1");
        assertTrue(message.contains("no Dungeon Keeper II folder is configured"), message);
        assertTrue(message.contains(LevelConfig.DK2_PROPERTY) && message.contains(LevelConfig.DK2_ENVIRONMENT), message);
    }

    @Test
    void aMissingDk2FolderIsAClearError(@TempDir Path dir) {
        String message = error(tools(dir.resolve("nowhere").toString(), dir.toString()), "load_level", "level", "1");
        assertTrue(message.contains("is not a folder"), message);
    }

    @Test
    void aFolderWithoutTheLevelIsAClearError(@TempDir Path dir) {
        String message = error(tools(dir.toString(), dir.toString()), "load_level", "level", "level1");
        assertTrue(message.contains("has no level 'level1'"), message);
    }

    @Test
    void missingConvertedAssetsAreAClearError(@TempDir Path dir) throws IOException {
        // A file with the name of a level is enough for the check, it is not read before the assets are checked
        Path maps = Files.createDirectories(dir.resolve("Data").resolve("editor").resolve("maps"));
        Files.writeString(maps.resolve("Level1.kwd"), "not a level");
        String message = error(tools(dir.toString(), dir.resolve("assets").toString()), "load_level", "level", "Level 1");
        assertTrue(message.contains("the converted assets are missing"), message);
        assertTrue(message.contains(LevelConfig.ASSETS_PROPERTY), message);
        message = error(tools(dir.toString(), null), "load_level", "level", "1");
        assertTrue(message.contains("no converted assets are configured"), message);
    }

    @Test
    void aBrokenLevelFileIsAToolErrorNotACrash(@TempDir Path dir) throws IOException {
        Path maps = Files.createDirectories(dir.resolve("data").resolve("EDITOR").resolve("maps"));
        Files.writeString(maps.resolve("level1.kwd"), "not a level");
        Path texts = Files.createDirectories(dir.resolve("assets").resolve("Interface").resolve("Texts"));
        Files.writeString(texts.resolve("Text.properties"), "1=a\n");
        WorldTools tools = tools(dir.toString(), dir.resolve("assets").toString());
        String message = error(tools, "load_level", "level", "1");
        assertTrue(message.contains("the level 'level1' can't be loaded"), message);
        // The tools keep working, and there is still no level
        assertTrue(error(tools, "level_status").contains("no level is loaded"));
        assertFalse(call(tools, "new_world").isError());
    }

    @Test
    void badLevelNamesAreRefused(@TempDir Path dir) {
        WorldTools tools = tools(dir.toString(), dir.toString());
        for (String name : List.of("../level1", "a/b", "", "  ", "level1.kwd", "x".repeat(50))) {
            assertTrue(error(tools, "load_level", "level", name).length() > 0, name);
        }
        assertTrue(error(tools, "load_level", "level", "../level1").contains("is not a level name"));
    }

    // ------------------------------------------------------------ the configuration
    @Test
    void levelNamesAreNormalised(@TempDir Path dir) throws IOException {
        Path maps = Files.createDirectories(dir.resolve("Data").resolve("editor").resolve("maps"));
        Files.writeString(maps.resolve("Level6a.kwd"), "x");
        Files.writeString(maps.resolve("Alcatraz.kwd"), "x");
        Path texts = Files.createDirectories(dir.resolve("assets").resolve("Interface").resolve("Texts"));
        Files.writeString(texts.resolve("Text.properties"), "1=a\n");
        Files.writeString(texts.resolve("LEVEL6A.properties"), "1=a\n");
        LevelConfig config = new LevelConfig(dir.toString(), dir.resolve("assets").toString());
        for (String name : List.of("6a", "level6a", "Level 6A", "LEVEL_6a")) {
            LevelConfig.Source source = config.resolve(name);
            assertEquals("level6a", source.name(), name);
            assertEquals("Level6a.kwd", source.mapFile().getFileName().toString(), name);
            assertEquals("LEVEL6A", source.textsName());
        }
        LevelConfig.Source map = config.resolve("alcatraz");
        assertEquals("Alcatraz.kwd", map.mapFile().getFileName().toString());
        // No texts of its own is fine
        assertEquals(null, map.textsName());
        assertThrows(ToolException.class, () -> config.resolve("level7"));
    }
}
