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
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.modelcontextprotocol.spec.McpSchema;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import toniarts.openkeeper.game.controller.EventLog;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.tools.convert.map.Player;

/**
 * What only the running game does with the actions: it refuses them while paused, it says when the game logic does
 * not process them, and with the loops on their own threads, as in the GUI, it waits for the real ticks.
 */
@ExtendWith(Dk2SettingGuard.class)
class RunningGameActionsTest {

    private final io.modelcontextprotocol.json.McpJsonMapper json = McpWorldServer.jsonMapper();
    private GameFixture game;

    @AfterEach
    void tearDown() {
        if (game != null) {
            game.close();
        }
    }

    private WorldTools tools(boolean manual, RunningGameSource.Waiter waiter) {
        game = GameFixture.level1(manual, 1);
        EventLog log = RunningGameSource.newLog(game.loop, EventLog.Texts.load(null, null));
        RunningGameSource source = waiter == null ? new RunningGameSource(game.loop, log, game.session)
                : new RunningGameSource(game.loop, log, game.session, waiter);
        return WorldTools.forGame(json, () -> source);
    }

    private static McpSchema.CallToolResult call(WorldTools tools, String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return tools.call(name, arguments);
    }

    private static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    @Test
    void theKeeperIsTheKeeperOfTheLocalSession() {
        assertEquals(Player.KEEPER1_ID, LevelWorld.KEEPER);
        assertEquals(LevelWorld.KEEPER, McpBridgeState.KEEPER);
    }

    @Test
    void aPausedGameRefusesEveryActionAndTheWait() {
        WorldTools tools = tools(true, (latch, millis) -> game.ticks.pump(latch, 4));
        game.loop.pause();
        for (McpSchema.CallToolResult result : new McpSchema.CallToolResult[]{
            call(tools, "level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24),
            call(tools, "level_build_room", "type", "Lair", "x1", 8, "y1", 26, "x2", 10, "y2", 28),
            call(tools, "level_pick_up", "id", 1),
            call(tools, "level_drop", "id", 1, "x", 1, "y", 1),
            call(tools, "level_wait", "ticks", 1)}) {
            assertTrue(result.isError(), () -> text(result));
            assertTrue(text(result).contains("the game is paused"), () -> text(result));
        }
        // Nothing was queued, the tile is not tagged when the game goes on
        game.loop.resume();
        game.ticks.tick(2);
        assertFalse(call(tools, "level_tile", "x", 14, "y", 24).isError());
        assertTrue(text(call(tools, "level_tile", "x", 14, "y", 24)).contains("\"tagged\":false"));
        assertFalse(call(tools, "level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24).isError());
    }

    @Test
    void aGameThatDoesNotProcessTheActionIsAToolError() {
        AtomicBoolean answer = new AtomicBoolean();
        WorldTools tools = tools(true, (latch, millis) -> answer.get());
        McpSchema.CallToolResult result = call(tools, "level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24);
        assertTrue(result.isError());
        assertTrue(text(result).contains("did not process the action"), () -> text(result));

        // A wait whose ticks do not come ends with the timeout
        McpSchema.CallToolResult timeout = call(tools, "level_wait", "ticks", 5);
        assertFalse(timeout.isError(), () -> text(timeout));
        assertTrue(text(timeout).contains("\"reason\":\"timeout\""), () -> text(timeout));
        assertTrue(text(timeout).contains("\"ticks\":0"), () -> text(timeout));
    }

    @Test
    void anActionTheGameDidNotProcessDoesNotRunWhenTheGameGoesOn() {
        // The keeper clicks, then the player pauses before the logic took the click: the tool fails after its wait
        WorldTools tools = tools(true, (latch, millis) -> {
            game.loop.pause();
            return false;
        });
        McpSchema.CallToolResult result = call(tools, "level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24);
        assertTrue(result.isError(), () -> text(result));
        assertTrue(text(result).contains("did not process the action") || text(result).contains("paused"), () -> text(result));

        // The tool said it failed, so the click must not happen behind its back
        game.loop.resume();
        game.ticks.tick(3);
        assertTrue(text(call(tools, "level_tile", "x", 14, "y", 24)).contains("\"tagged\":false"),
                "the refused click was done when the game went on");
    }

    @Test
    void aGamePausedInTheMiddleOfTheWaitEndsItWithThePausedReason() throws InterruptedException {
        WorldTools tools = tools(false, null);
        Thread pauser = new Thread(() -> {
            GameFixture.await(() -> game.loop.getGameController().getGameTimer().getGameTime() > 0.2, 30, "the game to tick");
            game.loop.pause();
        }, "test pauser");
        pauser.start();
        long start = System.nanoTime();
        McpSchema.CallToolResult waited = call(tools, "level_wait", "ticks", 2400, "timeoutSeconds", 5);
        long seconds = java.util.concurrent.TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - start);
        pauser.join();
        assertFalse(waited.isError(), () -> text(waited));
        assertTrue(text(waited).contains("\"reason\":\"paused\""), () -> text(waited));
        assertTrue(seconds < 4, "the wait ran into its timeout: " + seconds + " s");
    }

    @Test
    void aGameThatHasEndedEndsTheWaitAtOnce() {
        WorldTools tools = tools(false, null);
        game.loop.stop();
        long start = System.nanoTime();
        McpSchema.CallToolResult waited = call(tools, "level_wait", "ticks", 5, "timeoutSeconds", 3);
        long seconds = java.util.concurrent.TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - start);
        assertTrue(waited.isError() || text(waited).contains("stopped"), () -> text(waited));
        assertTrue(seconds < 2, "the wait ran into its timeout: " + seconds + " s");
        assertTrue(text(call(tools, "level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24)).contains("ended"));
    }

    @Test
    void aWaitCountsTheTicksTheGameRanAndNotTheMarkersItQueued() {
        // The game runs two ticks for each marker the wait queues
        WorldTools tools = tools(true, (latch, millis) -> {
            boolean down = game.ticks.pump(latch, 4);
            game.ticks.tick(1);
            return down;
        });
        long before = game.ticks.ticks();
        McpSchema.CallToolResult waited = call(tools, "level_wait", "ticks", 8);
        assertFalse(waited.isError(), () -> text(waited));
        assertTrue(text(waited).contains("\"ticks\":8"), () -> text(waited));
        assertTrue(text(waited).contains("\"reason\":\"ticks\""), () -> text(waited));
        assertEquals(8, game.ticks.ticks() - before, "the game ran what was asked for, no more");
    }

    @Test
    void aGamePausedInTheMiddleOfTheWaitReportsHowFarItGot() {
        int[] calls = new int[1];
        WorldTools tools = tools(true, (latch, millis) -> {
            if (++calls[0] == 3) {
                game.loop.pause();
            }
            return game.ticks.pump(latch, 4);
        });
        McpSchema.CallToolResult waited = call(tools, "level_wait", "ticks", 10);
        assertFalse(waited.isError(), () -> text(waited));
        assertTrue(text(waited).contains("\"ticks\":2"), () -> text(waited));
        assertTrue(text(waited).contains("\"reason\":\"paused\""), () -> text(waited));
    }

    @Test
    void aGameThatEndsInTheMiddleOfTheWaitOrOfAnActionSaysSo() {
        int[] calls = new int[1];
        WorldTools tools = tools(true, (latch, millis) -> {
            if (++calls[0] == 2) {
                game.loop.stop();
                return false;
            }
            return game.ticks.pump(latch, 4);
        });
        McpSchema.CallToolResult waited = call(tools, "level_wait", "ticks", 10);
        assertFalse(waited.isError(), () -> text(waited));
        assertTrue(text(waited).contains("\"ticks\":1"), () -> text(waited));
        assertTrue(text(waited).contains("\"reason\":\"stopped\""), () -> text(waited));
        assertTrue(game.loop.isStopped());
        assertFalse(game.loop.isPaused());

        // An action of the ended game is refused, and one that was sent when it ended fails at the wait
        McpSchema.CallToolResult refused = call(tools, "level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24);
        assertTrue(refused.isError());
        assertTrue(text(refused).contains("has ended"), () -> text(refused));
    }

    @Test
    void anActionSentAsTheGameEndsFailsAtTheWait() {
        WorldTools tools = tools(true, (latch, millis) -> {
            game.loop.stop();
            return false;
        });
        McpSchema.CallToolResult result = call(tools, "level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24);
        assertTrue(result.isError());
        assertTrue(text(result).contains("did not process the action, it has ended"), () -> text(result));
    }

    @Test
    void anActionThatWasProcessedInTimeIsNotCancelled() {
        WorldTools tools = tools(true, (latch, millis) -> game.ticks.pump(latch, 4));
        McpSchema.CallToolResult result = call(tools, "level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24);
        assertFalse(result.isError(), () -> text(result));
        game.ticks.tick(3);
        assertTrue(text(call(tools, "level_tile", "x", 14, "y", 24)).contains("\"tagged\":true"));
    }

    @Test
    void theSourceAnswersForACreatureThatIsNotThereAndATileOutsideTheMap() {
        game = GameFixture.level1(true, 1);
        EventLog log = RunningGameSource.newLog(game.loop, EventLog.Texts.load(null, null));
        RunningGameSource source = new RunningGameSource(game.loop, log, game.session, (latch, millis) -> game.ticks.pump(latch, 4));
        assertEquals("no such creature", source.pickUp(new com.simsilica.es.EntityId(999_999)));
        com.simsilica.es.EntityId imp = source.creatures().stream().filter(c -> source.ownerOf(c) == LevelWorld.KEEPER && source.tileOf(c) != null)
                .findFirst().orElseThrow();
        assertEquals(null, source.pickUp(imp));
        assertEquals("the tile is outside the map", source.drop(imp, -1, -1));
    }

    @Test
    void anInterruptedWaitIsNotDone() {
        Thread.currentThread().interrupt();
        try {
            assertFalse(RunningGameSource.awaitLatch(new java.util.concurrent.CountDownLatch(1), 10));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void aSourceWithoutASessionCanOnlyRead() {
        game = GameFixture.level1();
        EventLog log = RunningGameSource.newLog(game.loop, EventLog.Texts.load(null, null));
        WorldTools tools = WorldTools.forGame(json, () -> new RunningGameSource(game.loop, log));
        McpSchema.CallToolResult result = call(tools, "level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24);
        assertTrue(result.isError());
        assertTrue(text(result).contains("can only read"), () -> text(result));
        assertFalse(call(tools, "level_status").isError());
    }

    @Test
    void withTheLoopsOnTheirOwnThreadsTheToolsWaitForTheRealTicks() {
        WorldTools tools = tools(false, null);
        McpSchema.CallToolResult tagged = call(tools, "level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24);
        assertFalse(tagged.isError(), () -> text(tagged));
        assertTrue(text(tagged).contains("\"tagged\":1"), () -> text(tagged));

        McpSchema.CallToolResult waited = call(tools, "level_wait", "ticks", 3);
        assertFalse(waited.isError(), () -> text(waited));
        assertTrue(text(waited).contains("\"ticks\":3"), () -> text(waited));

        // A game that is already paused refuses the wait, see aGamePausedInTheMiddleOfTheWaitEndsItWithThePausedReason
        // for a pause during the wait
        game.loop.pause();
        assertTrue(call(tools, "level_wait", "ticks", 3).isError());
        game.loop.resume();
        McpSchema.CallToolResult again = call(tools, "level_wait", "ticks", 1);
        assertFalse(again.isError(), () -> text(again));
    }
}
