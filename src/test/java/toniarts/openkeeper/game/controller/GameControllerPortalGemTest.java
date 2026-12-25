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

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.jme3.math.Vector2f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.reflect.ReflectionFactory;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.PortalGem;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.SummonedReaper;
import toniarts.openkeeper.game.controller.player.PlayerCreatureControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.player.PlayerStatsControl;
import toniarts.openkeeper.game.data.GameResult;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.logic.IGameLogicUpdatable;
import toniarts.openkeeper.game.logic.PositionSystem;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.SummonReaperFixtures;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Winning a campaign level sends the Horned Reaper for the Portal Gem, once,
 * when the game ends. The game is not loaded here, the controller is made
 * without its constructor and gets only what the end of a level uses.
 */
class GameControllerPortalGemTest {

    private static final short WINNER_ID = 4;
    private static final short LOSER_ID = 3;
    private static final short REAPER_ID = 27;
    private static final short GEM_ID = 28;

    private final EntityData entityData = new DefaultEntityData();
    private final List<Object[]> spawns = new ArrayList<>();
    private final List<Object[]> endedGames = new ArrayList<>();
    private EntityId gem;
    private GameController controller;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        gem = entityData.createEntity();
        entityData.setComponent(gem, new ObjectComponent(GEM_ID, null));
        entityData.setComponent(gem, new PortalGem());
        entityData.setComponent(gem, new Position(0, WorldUtils.pointToVector3f(20, 20)));

        controller = allocate(GameController.class);
        Object levelInfo = newLevelInfo();
        set(controller, "levelInfo", levelInfo);
        set(controller, "entityData", entityData);
        set(controller, "playerService", playerService());
        set(controller, "gameTimer", new GameTimeController());
        set(controller, "navigationService", navigationService());
        GameWorldController gameWorldController = gameWorldController();
        set(controller, "gameWorldController", gameWorldController);
        set(controller, "positionSystem", new PositionSystem(gameWorldController.getMapController(), entityData, null, null, null));
        set(controller, "controllers", new ArrayList<IGameLogicUpdatable>());
        set(controller, "playerControllers", new HashMap<Short, IPlayerController>());
        Field playersField = levelInfo.getClass().getDeclaredField("players");
        playersField.setAccessible(true);
        SortedMap<Short, Keeper> players = (SortedMap<Short, Keeper>) playersField.get(levelInfo);
        players.put(WINNER_ID, new Keeper(false, WINNER_ID));
        players.put(LOSER_ID, new Keeper(false, LOSER_ID));
    }

    @AfterEach
    void tearDown() {
        entityData.close();
    }

    @Test
    void reaperIsSentForTheGemWhenACampaignLevelIsWon() throws Exception {
        set(controller, "campaign", true);
        controller.endGame(WINNER_ID, true);

        // The Reaper is the winner's
        assertReaperSent();
    }

    @Test
    void reaperIsSentBeforeThePlayerIsTold() throws Exception {
        set(controller, "campaign", true);
        controller.endGame(WINNER_ID, true);

        // So the end of the level can tell whether a Reaper is coming
        assertEquals(1, endedGames.size());
        assertEquals(1, endedGames.get(0)[2]);
    }

    @Test
    void reaperIsSentOnlyOnceWhenTheLogicLoopGoesOn() throws Exception {
        set(controller, "campaign", true);
        controller.endGame(WINNER_ID, true);

        controller.processTick(0.25f);
        controller.processTick(0.25f);
        controller.processTick(0.25f);

        assertReaperSent();
    }

    @Test
    void noReaperComesBeforeTheLevelIsWon() throws Exception {
        set(controller, "campaign", true);

        controller.processTick(0.25f);

        assertTrue(spawns.isEmpty());
    }

    @Test
    void noReaperComesWhenTheLevelIsLost() throws Exception {
        set(controller, "campaign", true);
        controller.endGame(LOSER_ID, false);

        assertTrue(spawns.isEmpty());
    }

    @Test
    void noReaperComesOutsideTheCampaign() throws Exception {
        set(controller, "campaign", false);
        controller.endGame(WINNER_ID, true);

        assertTrue(spawns.isEmpty());
    }

    @Test
    void endGameTellsThePlayerTheResult() {
        controller.endGame(WINNER_ID, true);
        controller.endGame(LOSER_ID, false);

        assertEquals(2, endedGames.size());
        assertEquals(true, endedGames.get(0)[0]);
        assertEquals(WINNER_ID, endedGames.get(0)[1]);
        assertEquals(false, endedGames.get(1)[0]);
        assertEquals(LOSER_ID, endedGames.get(1)[1]);
    }

    @Test
    void levelWithoutTheRatingVariablesCanBeWon() throws Exception {
        Keeper keeper = new Keeper(false, WINNER_ID);
        IPlayerController player = (IPlayerController) Proxy.newProxyInstance(IPlayerController.class.getClassLoader(),
                new Class<?>[]{IPlayerController.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getKeeper" -> keeper;
                    case "getStatsControl" -> new PlayerStatsControl(keeper);
                    case "getRoomControl" -> new PlayerRoomControl(keeper, List.of());
                    case "getCreatureControl" -> new PlayerCreatureControl(keeper, null, List.of());
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        set(controller, "playerControllers", Map.of(WINNER_ID, player));
        set(controller, "gameSettings", Map.of());
        entityData.removeEntity(gem);
        FakeMapData noLand = new FakeMapData(0, 0);
        set(controller.getGameWorldController(), "mapController", Proxy.newProxyInstance(IMapController.class.getClassLoader(),
                new Class<?>[]{IMapController.class}, (proxy, method, args) -> noLand));

        controller.endGame(WINNER_ID, true);

        assertEquals(1, endedGames.size());
        assertEquals(0, controller.getGameResult().<Integer>getData(GameResult.ResultType.LEVEL_RATING));
    }

    @Test
    void resultsOfTheKeepersWhoFinishedEarlierAreInTheEntities() throws Exception {
        controller.endGame(LOSER_ID, false);

        // A new controller on the same entities, as when the game is saved and loaded in between
        setUp();
        controller.endGame(WINNER_ID, true);

        @SuppressWarnings("unchecked")
        Map<Short, GameResult> players = (Map<Short, GameResult>) endedGames.get(1)[3];
        assertEquals(Set.of(LOSER_ID, WINNER_ID), players.keySet());
        assertFalse(players.get(LOSER_ID).isLevelWon());
        assertTrue(players.get(WINNER_ID).isLevelWon());
    }

    @Test
    void aPlayersGameEndsOnlyOnceAndTheFirstResultStands() throws Exception {
        set(controller, "campaign", true);
        controller.endGame(WINNER_ID, true);
        controller.endGame(WINNER_ID, false);

        assertEquals(1, endedGames.size());
        assertEquals(true, endedGames.get(0)[0]);
        assertReaperSent();
    }

    @Test
    void anotherKeepersDefeatAfterTheWinDoesNotTakeTheWinAway() throws Exception {
        set(controller, "campaign", true);
        controller.endGame(WINNER_ID, true);
        controller.endGame(LOSER_ID, false);

        assertTrue(controller.getGameResult().isLevelWon());
        assertReaperSent();
    }

    /**
     * Checks that one Reaper has been sent for the gem, and that it came for the winner
     */
    private void assertReaperSent() {
        assertEquals(1, spawns.size());
        assertEquals(REAPER_ID, spawns.get(0)[0]);
        assertEquals(WINNER_ID, spawns.get(0)[1]);
        List<EntityId> reapers = new ArrayList<>(entityData.findEntities(null, SummonedReaper.class));
        assertEquals(1, reapers.size());
        assertEquals(gem, entityData.getComponent(reapers.get(0), SummonedReaper.class).gem);
    }

    private Object newLevelInfo() throws Exception {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getCreatureList" -> List.of(SummonReaperFixtures.creature(REAPER_ID, Creature.CreatureFlag.IS_HORNY));
                    case "getGameLevel" -> SummonReaperFixtures.gameLevel((short) 6);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        for (Class<?> type : GameController.class.getDeclaredClasses()) {
            if (type.getSimpleName().equals("LevelInfo")) {
                Constructor<?> constructor = type.getDeclaredConstructor(IKwdFile.class);
                constructor.setAccessible(true);
                return constructor.newInstance(kwdFile);
            }
        }
        throw new IllegalStateException("No level info");
    }

    private PlayerService playerService() {
        return (PlayerService) Proxy.newProxyInstance(PlayerService.class.getClassLoader(),
                new Class<?>[]{PlayerService.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("endGame")) {
                        throw new UnsupportedOperationException(method.getName());
                    }

                    // With the number of Reapers sent for the gem by then
                    endedGames.add(new Object[]{((GameResult) args[0]).isLevelWon(), args[1],
                        entityData.findEntities(null, SummonedReaper.class).size(), ((GameResult) args[0]).getPlayers()});
                    return null;
                });
    }

    private GameWorldController gameWorldController() throws Exception {
        ICreaturesController creaturesController = (ICreaturesController) Proxy.newProxyInstance(ICreaturesController.class.getClassLoader(),
                new Class<?>[]{ICreaturesController.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("spawnCreature") || args.length != 5) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    assertTrue(args[3] instanceof Vector2f);
                    spawns.add(args);
                    return entityData.createEntity();
                });
        IObjectsController objectsController = (IObjectsController) Proxy.newProxyInstance(IObjectsController.class.getClassLoader(),
                new Class<?>[]{IObjectsController.class}, (proxy, method, args) -> {
                    throw new UnsupportedOperationException(method.getName());
                });
        FakeMapData mapData = new FakeMapData(40, 40);
        IMapController mapController = (IMapController) Proxy.newProxyInstance(IMapController.class.getClassLoader(),
                new Class<?>[]{IMapController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "isSolid" -> false;
            case "getMapData" -> mapData;
            default -> throw new UnsupportedOperationException(method.getName());
        });
        GameWorldController gameWorldController = allocate(GameWorldController.class);
        set(gameWorldController, "creaturesController", creaturesController);
        set(gameWorldController, "objectsController", objectsController);
        set(gameWorldController, "mapController", mapController);
        set(gameWorldController, "roomActions", new RoomActionQueue());
        return gameWorldController;
    }

    private INavigationService navigationService() {
        return (INavigationService) Proxy.newProxyInstance(INavigationService.class.getClassLoader(),
                new Class<?>[]{INavigationService.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("findPath")) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    return new DefaultGraphPath<IMapTileInformation>();
                });
    }

    /**
     * Makes an instance without running a constructor, as the constructors of
     * the controllers load a whole game
     */
    private static <T> T allocate(Class<T> type) throws Exception {
        Constructor<?> constructor = ReflectionFactory.getReflectionFactory()
                .newConstructorForSerialization(type, Object.class.getDeclaredConstructor());
        return type.cast(constructor.newInstance());
    }

    private static void set(Object target, String fieldName, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }

}
