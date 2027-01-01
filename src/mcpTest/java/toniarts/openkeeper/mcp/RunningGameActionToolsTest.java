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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import toniarts.openkeeper.game.controller.EventLog;

/**
 * The action tools on the running game, see {@link ActionToolsContract}: a real game on level 1 that a
 * {@link TickHarness} ticks, and that the tools reach through the game's own click path (session, server state,
 * player action queue). The tools wait for the game by letting the harness tick, so a call takes exactly the ticks
 * the game needs. It needs the Dungeon Keeper II files and is skipped without them.
 */
@ExtendWith(Dk2SettingGuard.class)
class RunningGameActionToolsTest extends ActionToolsContract {

    private GameFixture game;
    private WorldTools tools;
    private RunningGameSource source;

    @BeforeEach
    void setUp() {
        // 4 substeps are a workaround, not what the game does: with a tpf that is exactly constant (0.25 or 0.5 s a
        // tick) the imps never arrive at the tile they dig, because of a known oscillation on arrival in
        // MovementSystem, which is a matter of the game. A tick of 4 smaller steps avoids it
        game = GameFixture.level1(true, 4);
        EventLog log = RunningGameSource.newLog(game.loop, EventLog.Texts.load(null, null));
        game.session.addGameSessionListener(McpBridgeState.listener(log));
        source = new RunningGameSource(game.loop, log, game.session, (latch, millis) -> game.ticks.pump(latch, 4));
        tools = WorldTools.forGame(json, () -> source);
    }

    @AfterEach
    void tearDown() {
        if (game != null) {
            game.close();
        }
    }

    @Override
    WorldTools tools() {
        return tools;
    }

    @Override
    WorldSource source() {
        return source;
    }

    @Override
    com.simsilica.es.EntityData entities() {
        return game.loop.getServerEntityData();
    }

    @Override
    void run(int ticks) {
        game.ticks.tick(ticks);
    }
}
