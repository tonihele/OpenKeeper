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

/** level_dismiss and the guard of the drops on the running game of level 1, see {@link DismissContract} */
@ExtendWith(Dk2SettingGuard.class)
class RunningGameDismissTest extends DismissContract {

    private GameFixture game;
    private WorldTools tools;
    private RunningGameSource source;

    @BeforeEach
    void setUp() {
        // 4 substeps, as in RunningGameActionToolsTest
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
}
