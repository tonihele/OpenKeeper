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

import com.simsilica.es.EntityData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import toniarts.openkeeper.game.controller.EventLog;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

/**
 * The wake on attack, level_summary and filters on the running game, see {@link SituationContract}: a real game on level 1 that a
 * {@link TickHarness} ticks, and that the tools reach through the game's own click path (session, server state,
 * player action queue). It needs the Dungeon Keeper II files and is skipped without them.
 */
@ExtendWith(Dk2SettingGuard.class)
class RunningGameSituationTest extends SituationContract {

    private GameFixture game;
    private WorldTools tools;

    @BeforeEach
    void setUp() {
        game = GameFixture.level1(true, 4);
        EventLog log = RunningGameSource.newLog(game.loop, EventLog.Texts.load(null, null));
        game.session.addGameSessionListener(McpBridgeState.listener(log));
        RunningGameSource source = new RunningGameSource(game.loop, log, game.session, (latch, millis) -> game.ticks.pump(latch, 4));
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
    IGameController game() {
        return game.loop.getGameController();
    }

    @Override
    EntityData entities() {
        return game.loop.getServerEntityData();
    }

    @Override
    IKwdFile level() {
        return game.level;
    }

    @Override
    void run(int ticks) {
        game.ticks.tick(ticks);
    }
}
