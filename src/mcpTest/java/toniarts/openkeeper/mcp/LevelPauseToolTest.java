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
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/**
 * level_pause and level_resume on a game that is a {@link Proxy}, and the {@link ClientPause} that asks the player's
 * pause. No level, no screen.
 */
class LevelPauseToolTest {

    /** A game whose pause the control sets, and that records the requests */
    private static final class FakeGame implements PauseControl {

        boolean paused;
        final List<Boolean> requests = new ArrayList<>();

        @Override
        public void request(boolean wanted) {
            requests.add(wanted);
            paused = wanted;
        }
    }

    private final FakeGame game = new FakeGame();

    private WorldTools tools(PauseControl control) {
        InvocationHandler handler = (proxy, method, args) -> {
            switch (method.getName()) {
                case "pauseControl":
                    return control;
                case "paused":
                    return game.paused;
                default:
                    if (method.isDefault()) {
                        return InvocationHandler.invokeDefault(proxy, method, args);
                    }
                    throw new UnsupportedOperationException(method.getName());
            }
        };
        WorldSource source = (WorldSource) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{WorldSource.class}, handler);
        return WorldTools.forGame(McpWorldServer.jsonMapper(), () -> source);
    }

    private static McpSchema.CallToolResult call(WorldTools tools, String name) {
        return tools.call(name, new HashMap<>());
    }

    private static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    private static String ok(WorldTools tools, String name) {
        McpSchema.CallToolResult result = call(tools, name);
        assertFalse(result.isError(), () -> name + " failed: " + text(result));
        return text(result);
    }

    private static String error(WorldTools tools, String name) {
        McpSchema.CallToolResult result = call(tools, name);
        assertTrue(result.isError(), () -> name + " should fail: " + text(result));
        return text(result);
    }

    // ------------------------------------------------------------ the tools
    @Test
    void pauseAndResumeAnswerWithTheNewState() {
        WorldTools tools = tools(game);

        assertTrue(ok(tools, "level_pause").contains("\"paused\":true"));
        assertEquals(List.of(true), game.requests);
        assertTrue(ok(tools, "level_resume").contains("\"paused\":false"));
        assertEquals(List.of(true, false), game.requests);
    }

    @Test
    void doubleCallsAreHarmlessAndAnswerWithTheState() {
        WorldTools tools = tools(game);

        assertTrue(ok(tools, "level_resume").contains("\"paused\":false"));
        assertTrue(ok(tools, "level_pause").contains("\"paused\":true"));
        assertTrue(ok(tools, "level_pause").contains("\"paused\":true"));
        assertTrue(game.paused);
    }

    @Test
    void withoutAPauseTheToolsSayClearlyThatTheHeadlessWorldHasNone() {
        String message = error(tools(null), "level_pause");
        assertTrue(message.contains("there is no pause"), message);
        assertTrue(message.contains("headless"), message);
        assertTrue(error(tools(null), "level_resume").contains("there is no pause"));
    }

    @Test
    void theHeadlessWorldServerHasTheToolsAndAnswersWithTheError() {
        WorldTools headless = new WorldTools(McpWorldServer.jsonMapper());
        assertTrue(headless.definitions().stream().anyMatch(t -> t.name().equals("level_pause")));
        assertTrue(headless.definitions().stream().anyMatch(t -> t.name().equals("level_resume")));
        assertTrue(error(headless, "level_pause").contains("no level is loaded"));
        assertTrue(error(headless, "level_resume").contains("no level is loaded"));
    }

    @Test
    void theToolsTakeNoArguments() {
        McpSchema.CallToolResult result = tools(game).call("level_pause", Map.of("paused", true));
        assertTrue(result.isError());
        assertTrue(text(result).contains("unknown argument 'paused'"), text(result));
        assertTrue(game.requests.isEmpty());
    }

    // ------------------------------------------------------------ ClientPause
    @Test
    void theClientPauseAsksTheMenuOnTheRenderThreadAndWaitsForTheGame() {
        AtomicBoolean loops = new AtomicBoolean();
        List<String> log = new ArrayList<>();
        ClientPause pause = new ClientPause(task -> {
            log.add("render thread");
            task.run();
        }, wanted -> {
            log.add("menu " + wanted);
            loops.set(wanted);
        }, loops::get);

        pause.request(true);
        assertTrue(loops.get());
        pause.request(false);
        assertFalse(loops.get());
        assertEquals(List.of("render thread", "menu true", "render thread", "menu false"), log);
    }

    @Test
    void theClientPauseDoesNothingIfTheGameIsAlreadyThere() {
        List<String> log = new ArrayList<>();
        ClientPause pause = new ClientPause(task -> log.add("render thread"), wanted -> log.add("menu"), () -> true);

        pause.request(true);
        assertTrue(log.isEmpty());
    }

    @Test
    void theClientPauseGivesUpWhenTheGameDoesNotFollow() {
        ClientPause pause = new ClientPause(Runnable::run, wanted -> {
        }, () -> false, 50);

        ToolException e = assertThrows(ToolException.class, () -> pause.request(true));
        assertTrue(e.getMessage().contains("did not pause"), e.getMessage());
    }

    @Test
    void theClientPauseReportsWhatTheMenuThrew() {
        ClientPause pause = new ClientPause(Runnable::run, wanted -> {
            throw new IllegalStateException("the player is not there yet");
        }, () -> false, 1000);

        ToolException e = assertThrows(ToolException.class, () -> pause.request(true));
        assertTrue(e.getMessage().contains("the player is not there yet"), e.getMessage());
    }
}
