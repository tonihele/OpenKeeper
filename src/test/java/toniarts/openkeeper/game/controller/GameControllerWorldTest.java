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
package toniarts.openkeeper.game.controller;

import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.GameResult;
import toniarts.openkeeper.game.data.GameTimer;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.RIVAL;

/**
 * The real game controller over the synthetic level
 */
class GameControllerWorldTest {

    private final List<String> playerCalls = new ArrayList<>();
    private WorldHarness w;
    private GameController game;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.settings.put(MiscType.MAX_NUMBER_OF_THINGS_IN_HAND, VariableFixtures.miscVariable(MiscType.MAX_NUMBER_OF_THINGS_IN_HAND, 8));
        w.settings.put(MiscType.MAXIMUM_MANA_THRESHOLD, VariableFixtures.miscVariable(MiscType.MAXIMUM_MANA_THRESHOLD, 1000));
        w.settings.put(MiscType.PAY_DAY_FREQUENCY_SECONDS, VariableFixtures.miscVariable(MiscType.PAY_DAY_FREQUENCY_SECONDS, 60));
        w.playersById.put(KEEPER, WorldFixtures.player(KEEPER, 0));
        PlayerService playerService = WorldHarness.proxy(PlayerService.class, (method, args) -> {
            playerCalls.add(method.getName() + (args == null ? "" : java.util.Arrays.deepToString(args)));
            return Boolean.FALSE;
        });
        game = new GameController(w.kwd, null, false, w.entityData, w.settings, playerService);
    }

    @Test
    void allThePlayersOfTheLevelGetControllersAndKeepers() {
        assertEquals(4, game.getPlayerControllers().size());
        assertNotNull(game.getPlayerController(KEEPER));
        assertEquals(KEEPER, game.getPlayerController(KEEPER).getKeeper().getId());
        assertEquals(4, game.getLevelInfo().getPlayers().size());
        assertSame(game.getLevelInfo().getPlayer(KEEPER), game.getPlayerController(KEEPER).getKeeper());
        assertNull(game.getPlayerController((short) 99));
    }

    @Test
    void theGameHasItsServices() {
        assertNotNull(game.getGameWorldController());
        assertNotNull(game.getGameEventService());
        assertNotNull(game.getNavigationService());
        assertNotNull(game.getEntityLookupService());
        assertNotNull(game.getTaskManager());
        assertNotNull(game.getGameTimer());
        assertSame(game.getGameWorldController(), game.getGameWorldController());
        assertNull(game.getGameResult());
        assertEquals(0, game.getLevelInfo().getLevelScore());
        assertEquals(w.kwd, game.getLevelInfo().getLevelData());
    }

    @Test
    void levelInformationKeepsFlagsTimersScoreAndTimeLimit() {
        ILevelInfo info = game.getLevelInfo();

        assertEquals(0, info.getFlag(5));
        info.setFlag(5, 42);
        assertEquals(42, info.getFlag(5));
        info.setLevelScore(900);
        assertEquals(900, info.getLevelScore());
        assertNotNull(info.getTimer(3));
        assertTrue(info.getActionPoints().isEmpty());
        assertNull(info.getActionPoint(1));
        assertNull(info.getTimeLimit());
        info.setTimeLimit(2f);
        assertEquals(2f, info.getTimeLimit());
    }

    @Test
    void ticksAdvanceTheTimersAndTheTimeLimit() {
        game.getLevelInfo().getTimer(0).initialize();
        game.getLevelInfo().setTimeLimit(1f);

        game.processTick(0.25f);

        assertEquals(0.25f, game.getLevelInfo().getTimer(0).getTime());
        assertEquals(0.75f, game.getLevelInfo().getTimeLimit());
        GameTimer idle = game.getLevelInfo().getTimer(1);
        assertFalse(idle.isActive());

        game.processTick(2f);
        assertEquals(0f, game.getLevelInfo().getTimeLimit(), "The limit rests on zero");
    }

    @Test
    void timeLimitHelpersCountDownAndNoteTheMomentItRanOut() {
        assertEquals(3.5f, GameController.advanceTimeLimit(4f, 0.5f));
        assertEquals(0f, GameController.advanceTimeLimit(0.2f, 1f));
        assertTrue(GameController.isTimeLimitReached(0.5f, 0f));
        assertFalse(GameController.isTimeLimitReached(0f, 0f));
        assertFalse(GameController.isTimeLimitReached(1f, 0.5f));
    }

    @Test
    void alliancesWorkBothWays() {
        game.createAlliance(KEEPER, RIVAL);

        assertTrue(game.getLevelInfo().getPlayer(KEEPER).isAlly(RIVAL));
        assertTrue(game.getLevelInfo().getPlayer(RIVAL).isAlly(KEEPER));

        game.breakAlliance(KEEPER, RIVAL);

        assertFalse(game.getLevelInfo().getPlayer(KEEPER).isAlly(RIVAL));
        assertFalse(game.getLevelInfo().getPlayer(RIVAL).isAlly(KEEPER));

        // Not playing players are ignored
        game.createAlliance(KEEPER, (short) 90);
        game.breakAlliance((short) 91, (short) 90);
    }

    @Test
    void theFirstResultOfAPlayerStandsAndTheClientIsTold() {
        game.endGame(KEEPER, true);
        game.endGame(KEEPER, false);

        GameResult result = game.getGameResult();
        assertNotNull(result);
        assertEquals(true, result.getData(GameResult.ResultType.LEVEL_WON));
        assertEquals(1, playerCalls.stream().filter(c -> c.startsWith("endGame")).count());
        assertEquals("endGame[true, " + KEEPER + "]", playerCalls.stream().filter(c -> c.startsWith("endGame")).findFirst().orElseThrow());
    }

    @Test
    void possessionIsRecordedAndForwarded() {
        EntityId target = new EntityId(12);

        game.setPossession(target, KEEPER);
        assertTrue(game.getLevelInfo().getPlayer(KEEPER).isPossession());

        game.setPossession(null, KEEPER);
        assertFalse(game.getLevelInfo().getPlayer(KEEPER).isPossession());
        assertEquals(2, playerCalls.stream().filter(c -> c.startsWith("setPossession")).count());
    }

    @Test
    void levelVariablesComeFromTheLevel() {
        assertEquals(60f, game.getLevelVariable(MiscType.PAY_DAY_FREQUENCY_SECONDS));
    }

    @Test
    void breachesAreIgnoredWithoutTriggersAndTheGameCanStartAndStop() {
        game.onEnemyBreached(KEEPER);
        game.onDungeonBreached(KEEPER);
        game.start();
        game.processTick(0.1f);
        game.stop();

        assertThrows(IndexOutOfBoundsException.class, () -> game.getContoller(String.class));
    }
}
