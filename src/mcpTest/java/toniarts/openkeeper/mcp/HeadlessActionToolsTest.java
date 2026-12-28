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
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import toniarts.openkeeper.game.controller.LevelWorld;

/**
 * The action tools on the headless world ({@link LevelWorld}), see {@link ActionToolsContract}. It needs the
 * Dungeon Keeper II files and is skipped without them.
 */
@ExtendWith(Dk2SettingGuard.class)
class HeadlessActionToolsTest extends ActionToolsContract {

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
        // 4 substeps: the imps dig as they do in the game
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
    WorldSource source() {
        return world;
    }

    @Override
    com.simsilica.es.EntityData entities() {
        return world.entityData();
    }

    @Override
    void run(int ticks) {
        world.step(ticks);
    }

    @Test
    void theErrorsOfTheGameLogicAreInTheStatusAndTheWait() {
        world.logicManager().enqueueAction(() -> {
            throw new IllegalStateException("broken on purpose");
        });
        Map<String, Object> waited = ok("level_wait", "ticks", 1);
        assertTrue(get(waited, "errors").toString().contains("broken on purpose"), () -> String.valueOf(waited));
        assertTrue(get(ok("level_status"), "errors").toString().contains("broken on purpose"));
    }

    @Test
    void theTilesALevelLetsFlashAreInTheStatusAndTheEventsUntilTheyAreSwitchedOff() {
        java.util.List<toniarts.openkeeper.utils.Point> points = java.util.List.of(new toniarts.openkeeper.utils.Point(SEAM_X, SEAM_Y),
                new toniarts.openkeeper.utils.Point(SEAM_X + 1, SEAM_Y));
        // What the script action FLASH_ACTION_POINT does: for the keeper, one for another player, a timed one
        world.logicManager().enqueueAction(() -> {
            world.map().flashTiles(points, (short) KEEPER, 0);
            world.map().flashTiles(java.util.List.of(new toniarts.openkeeper.utils.Point(SEAM_X, SEAM_Y + 3)), (short) (KEEPER + 1), 0);
            world.map().flashTiles(java.util.List.of(new toniarts.openkeeper.utils.Point(SEAM_X, SEAM_Y + 1)), (short) KEEPER, 1);
        });
        run(1);
        Map<String, Object> status = ok("level_status");
        assertEquals(3, ((Number) status.get("flashedCount")).intValue(), () -> String.valueOf(status));
        List<Map<String, Object>> flashes = get(ok("level_events", "kind", "flash"), "events");
        assertEquals(2, flashes.size(), flashes::toString);
        assertTrue(flashes.get(0).get("text").toString().startsWith("on for player 3: 2 tiles"), flashes::toString);

        // The timed flash wears off by itself (a second of game time), the other is switched off by the script
        world.logicManager().enqueueAction(() -> world.map().unFlashTiles(points, (short) KEEPER));
        ok("level_wait", "seconds", 3);
        Map<String, Object> after = ok("level_status");
        assertEquals(0, ((Number) after.get("flashedCount")).intValue(), () -> String.valueOf(after));
        assertEquals(List.of(), after.get("flashedTiles"));
        List<Map<String, Object>> all = get(ok("level_events", "kind", "flash"), "events");
        assertEquals(4, all.size(), all::toString);
        assertTrue(all.get(3).get("text").toString().startsWith("off for player 3"), all::toString);
    }

    @Test
    void whatTheGameTellsThePlayerIsLogged() throws ReflectiveOperationException {
        java.lang.reflect.Field field = toniarts.openkeeper.game.controller.GameController.class.getDeclaredField("playerService");
        field.setAccessible(true);
        toniarts.openkeeper.game.state.session.PlayerService service = (toniarts.openkeeper.game.state.session.PlayerService) field.get(world.game());
        service.showMessage(5, (short) 3);
        service.playSpeech(1, false, false, 0, (short) 3);
        service.endGame(true, (short) 3);
        List<Map<String, Object>> events = get(ok("level_events"), "events");
        List<Object> types = events.stream().map(e -> e.get("type")).toList();
        assertTrue(types.containsAll(List.of("message", "speech", "end")), types::toString);

        // What it tells another player is not
        service.showMessage(5, (short) 4);
        service.playSpeech(1, false, false, 0, (short) 4);
        service.endGame(false, (short) 4);
        assertEquals(events, get(ok("level_events"), "events"));
    }
}
