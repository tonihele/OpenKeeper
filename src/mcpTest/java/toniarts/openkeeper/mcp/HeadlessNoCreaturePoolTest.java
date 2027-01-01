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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.modelcontextprotocol.spec.McpSchema;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import toniarts.openkeeper.game.controller.LevelWorld;

/**
 * level_portal_creatures on a level without a creature pool for the keeper (campaign level 6a). It needs the
 * Dungeon Keeper II files and is skipped without them.
 */
@ExtendWith(Dk2SettingGuard.class)
class HeadlessNoCreaturePoolTest {

    @Test
    void thePortalAdviceSaysThatALevelWithoutAPoolBringsNothing() {
        LevelConfig.Source source = null;
        try {
            source = LevelConfig.fromEnvironment().resolve("level6a");
        } catch (ToolException e) {
            assumeTrue(false, "SKIPPED, no Dungeon Keeper II data: " + e.getMessage());
        }
        LevelWorld world = new LevelWorld(source.dk2(), source.mapFile(), source.name(), source.textsFolder(),
                source.textsName(), 1, 1);
        try {
            assertNull(world.level().getCreaturePool(LevelWorld.KEEPER), "level 6a has no creature pool");
            WorldTools tools = WorldTools.forGame(McpWorldServer.jsonMapper(), () -> world);

            McpSchema.CallToolResult result = tools.call("level_portal_creatures", Map.of());

            String text = ((McpSchema.TextContent) result.content().get(0)).text();
            assertFalse(result.isError(), text);
            assertTrue(text.contains("no creature pool"), text);
        } finally {
            world.close();
        }
    }
}
