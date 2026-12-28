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

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import toniarts.openkeeper.game.state.GameServerState;
import toniarts.openkeeper.game.state.loop.GameLoopManager;
import toniarts.openkeeper.game.state.session.LocalGameSession;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KwdFile;
import toniarts.openkeeper.utils.PathUtils;

/**
 * A single player game as the GUI starts it, minus the GUI: the {@link LocalGameSession} that the client talks
 * to, and the real {@link GameServerState} with the glue from the session to the game loops (the game's own click
 * path). The loops are not started, a {@link TickHarness} runs them tick by tick.
 */
final class GameFixture implements AutoCloseable {

    private static final long LOAD_TIMEOUT_SECONDS = 120;

    final LocalGameSession session = new LocalGameSession();
    final GameServerState server;
    final GameLoopManager loop;
    final IKwdFile level;
    final TickHarness ticks;

    /**
     * Loads a campaign level and waits for the game to load
     *
     * @param level the level
     */
    GameFixture(IKwdFile level) {
        this(level, true, 1);
    }

    /**
     * @param level the level
     * @param manual whether a {@link TickHarness} runs the loops, otherwise the loops run on their own threads,
     * as in the GUI, and {@link #ticks} is {@code null}
     * @param substeps the substeps of a tick of the harness, see {@link TickHarness}
     */
    GameFixture(IKwdFile level, boolean manual, int substeps) {
        this.level = level;
        server = new GameServerState(level, null, true, session, null);
        await(() -> server.getGameLoop() != null, LOAD_TIMEOUT_SECONDS, "the game to load");
        loop = server.getGameLoop();
        if (manual) {
            ticks = new TickHarness(loop, level.getGameLevel().getTicksPerSec(), substeps);
        } else {
            ticks = null;
            loop.start();
        }
    }

    /**
     * Level 1 of the user's Dungeon Keeper II files, the test is skipped (with the reason) when they are not
     * configured, see docs/mcp-world.md
     */
    static GameFixture level1() {
        return level1(true, 1);
    }

    /** Level 1, see {@link #level1()} */
    static GameFixture level1(boolean manual, int substeps) {
        LevelConfig config = LevelConfig.fromEnvironment();
        LevelConfig.Source source = null;
        try {
            source = config.resolve("1");
        } catch (ToolException e) {
            assumeTrue(false, "SKIPPED, no Dungeon Keeper II data: DK2 folder = " + config.dk2Folder() + " (set "
                    + LevelConfig.DK2_PROPERTY + " or " + LevelConfig.DK2_ENVIRONMENT + "), converted assets = "
                    + config.assetsFolder() + " (set " + LevelConfig.ASSETS_PROPERTY + " or " + LevelConfig.ASSETS_ENVIRONMENT
                    + "): " + e.getMessage());
        }
        return new GameFixture(KwdFile.load(PathUtils.fixFilePath(source.dk2().toString()), source.mapFile()), manual, substeps);
    }

    /**
     * Waits for a condition that another thread brings about, by yielding the processor, never by sleeping for a
     * fixed time
     */
    static void await(BooleanSupplier condition, long timeoutSeconds, String what) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("timed out waiting for " + what);
            }
            LockSupport.parkNanos(100_000);
        }
    }

    @Override
    public void close() {
        if (ticks != null) {
            ticks.close();
        }
        loop.stop();
    }
}
