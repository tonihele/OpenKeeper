/*
 * Copyright (C) 2014-2025 OpenKeeper
 *
 * This file is part of OpenKeeper.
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import toniarts.openkeeper.game.controller.EventLog;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;

/**
 * Bugs of the event log and of level_wait found while reading the log of a playtest of level 1. The tests
 * are disabled, they fail until the bugs are fixed.
 */
@ExtendWith(Dk2SettingGuard.class)
class EventsAndWaitBugsTest {

    private final McpJsonMapper json = McpWorldServer.jsonMapper();

    /**
     * level_events answers {@code last} with the number of the newest entry of the whole log, sound entries
     * included, but lists no sound entry without 'kind'. A caller that follows {@code last} (after = last) sees an
     * empty list while {@code last} grows, and can't tell that from "nothing happened".
     */
    @Test
    void lastIsTheNumberOfTheNewestEventTheDefaultListShows() {
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(EventsAndWaitBugsTest.class.getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> null);
        EventLog log = new EventLog(level, EventLog.Texts.load(null, null), () -> 1.0, () -> 1L);
        log.speech(21, true);
        GameEvent event = new GameEvent(GameEventType.CREATURE_HURT, GameEvent.ThingFlag.CREATURE, 1, null, 0, null, new Point(1, 1));
        log.logSounds(event, null);
        log.logSounds(event, null);

        List<LevelWorld.Event> shown = log.events(0);
        assertEquals(1, shown.size());
        assertTrue(log.lastEvent() > shown.get(0).seq(), "last runs ahead of the list, that is how the sounds count");
        // lastShown is the number to follow: asking after it lists nothing that was missed
        long lastShown = LevelReadTools.lastShown(shown, 0);
        assertEquals(shown.get(shown.size() - 1).seq(), lastShown);
        assertTrue(log.events(lastShown).isEmpty());
        // an empty list keeps the number the caller asked with
        assertEquals(lastShown, LevelReadTools.lastShown(log.events(lastShown), lastShown));
    }

    /**
     * level_wait with untilUntagged ends with "condition" at once, after 0 ticks, when no tile of the rectangle is
     * tagged: (12,17) of level 1 is Impenetrable Rock, level_tag_tiles tags 0 tiles there, and the wait reports
     * that the area "is dug", as the description says. It never was.
     */
    @Test
    void untilUntaggedDoesNotReportAnUntouchedRectangleAsDug() {
        LevelConfig config = LevelConfig.fromEnvironment();
        LevelConfig.Source source = null;
        try {
            source = config.resolve("1");
        } catch (ToolException e) {
            assumeTrue(false, "SKIPPED, no Dungeon Keeper II data: " + e.getMessage());
        }
        LevelWorld world = new LevelWorld(source.dk2(), source.mapFile(), source.name(), source.textsFolder(), source.textsName(), 1, 1);
        WorldTools tools = WorldTools.forGame(json, () -> world);
        try {
            Map<String, Object> tag = call(tools, "level_tag_tiles", "x1", 12, "y1", 17, "x2", 13, "y2", 17);
            assertEquals(0, ((Number) tag.get("tagged")).intValue(), "the rock can't be tagged: " + tag);
            assertEquals("Impenetrable Rock", call(tools, "level_tile", "x", 12, "y", 17).get("terrain"));

            McpSchema.CallToolResult result = tools.call("level_wait", new HashMap<>(Map.of("ticks", 50, "untilUntagged", true,
                    "x1", 12, "y1", 17, "x2", 13, "y2", 17)));
            String text = ((McpSchema.TextContent) result.content().get(0)).text();
            assertTrue(result.isError(), "nothing was dug, but the wait did not refuse: " + text);
            assertTrue(text.contains("nothing is tagged in the rectangle"), text);
        } finally {
            tools.close();
            world.close();
        }
    }

    private Map<String, Object> call(WorldTools tools, String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return parse(tools.call(name, arguments));
    }

    private Map<String, Object> parse(McpSchema.CallToolResult result) {
        try {
            return json.readValue(((McpSchema.TextContent) result.content().get(0)).text(), new TypeRef<Map<String, Object>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
