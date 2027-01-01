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

import com.simsilica.es.EntityData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

/**
 * The wake on attack, level_summary and filters on the headless world, see {@link SituationContract}. It needs the Dungeon Keeper II files
 * and is skipped without them.
 */
@ExtendWith(Dk2SettingGuard.class)
class HeadlessSituationTest extends SituationContract {

    private LevelWorld world;
    private WorldTools tools;

    @BeforeEach
    void setUp() {
        LevelConfig config = LevelConfig.fromEnvironment();
        LevelConfig.Source source = null;
        try {
            source = config.resolve("1");
        } catch (ToolException e) {
            assumeTrue(false, "SKIPPED, no Dungeon Keeper II data: " + e.getMessage());
        }
        world = new LevelWorld(source.dk2(), source.mapFile(), source.name(), source.textsFolder(), source.textsName(), 1, 4);
        tools = WorldTools.forGame(json, () -> world);
    }

    @AfterEach
    void tearDown() {
        if (world != null) {
            world.close();
        }
    }

    @Override
    WorldTools tools() {
        return tools;
    }

    @Override
    IGameController game() {
        return world.game();
    }

    @Override
    EntityData entities() {
        return world.entityData();
    }

    @Override
    IKwdFile level() {
        return world.level();
    }

    @Override
    void run(int ticks) {
        world.step(ticks);
    }
}
