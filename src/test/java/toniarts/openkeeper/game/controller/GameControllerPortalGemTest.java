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
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.SummonedReaper;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.logic.IGameLogicUpdatable;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.SummonReaperFixtures;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Winning a campaign level sends the Horned Reaper for the Portal Gem, once,
 * on the logic loop
 */
class GameControllerPortalGemTest {

    private static final short WINNER_ID = 4;
    private static final short LOSER_ID = 3;
    private static final short REAPER_ID = 27;
    private static final short GEM_ID = 28;

    private final EntityData entityData = new DefaultEntityData();
    private final PlayerService playerService = mock(PlayerService.class);
    private final ICreaturesController creaturesController = mock(ICreaturesController.class);
    private EntityId gem;
    private GameController controller;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        gem = entityData.createEntity();
        entityData.setComponent(gem, new ObjectComponent(GEM_ID, null));
        entityData.setComponent(gem, new Position(0, WorldUtils.pointToVector3f(20, 20)));
        when(creaturesController.spawnCreature(anyShort(), anyShort(), anyInt(), any(Vector2f.class), any(ICreaturesController.SpawnType.class)))
                .thenAnswer(invocation -> entityData.createEntity());

        // The game is not loaded here, only what the end of a level uses is set
        controller = mock(GameController.class, CALLS_REAL_METHODS);
        Object levelInfo = newLevelInfo();
        set("levelInfo", levelInfo);
        set("entityData", entityData);
        set("playerService", playerService);
        set("gameTimer", mock(GameTimeController.class));
        set("navigationService", navigationService());
        set("gameWorldController", gameWorldController());
        set("controllers", new ArrayList<IGameLogicUpdatable>());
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
        set("campaign", true);
        controller.endGame(WINNER_ID, true);

        controller.processTick(0.25f);

        // The Reaper is the winner's
        EntityId reaper = spawnedReaper();
        assertEquals(gem, entityData.getComponent(reaper, SummonedReaper.class).gem);
    }

    @Test
    void reaperIsSentOnlyOnceWhenTheLogicLoopGoesOn() throws Exception {
        set("campaign", true);
        controller.endGame(WINNER_ID, true);

        controller.processTick(0.25f);
        controller.processTick(0.25f);
        controller.processTick(0.25f);

        spawnedReaper();
    }

    @Test
    void noReaperComesBeforeTheLevelIsWon() throws Exception {
        set("campaign", true);

        controller.processTick(0.25f);

        verify(creaturesController, never()).spawnCreature(anyShort(), anyShort(), anyInt(), any(Vector2f.class), any(ICreaturesController.SpawnType.class));
    }

    @Test
    void noReaperComesWhenTheLevelIsLost() throws Exception {
        set("campaign", true);
        controller.endGame(LOSER_ID, false);

        controller.processTick(0.25f);

        verify(creaturesController, never()).spawnCreature(anyShort(), anyShort(), anyInt(), any(Vector2f.class), any(ICreaturesController.SpawnType.class));
    }

    @Test
    void noReaperComesOutsideTheCampaign() throws Exception {
        set("campaign", false);
        controller.endGame(WINNER_ID, true);

        controller.processTick(0.25f);

        verify(creaturesController, never()).spawnCreature(anyShort(), anyShort(), anyInt(), any(Vector2f.class), any(ICreaturesController.SpawnType.class));
    }

    @Test
    void endGameTellsThePlayerTheResult() {
        controller.endGame(WINNER_ID, true);
        controller.endGame(LOSER_ID, false);

        verify(playerService).endGame(true, WINNER_ID);
        verify(playerService).endGame(false, LOSER_ID);
    }

    @Test
    void aPlayersGameEndsOnlyOnceAndTheFirstResultStands() throws Exception {
        set("campaign", true);
        controller.endGame(WINNER_ID, true);
        controller.endGame(WINNER_ID, false);

        controller.processTick(0.25f);

        verify(playerService, times(1)).endGame(true, WINNER_ID);
        verify(playerService, never()).endGame(false, WINNER_ID);
        spawnedReaper();
    }

    /**
     * @return the Reaper that has been sent for the gem, checks that there is
     * only one and that it came for the winner
     */
    private EntityId spawnedReaper() {
        verify(creaturesController, times(1)).spawnCreature(anyShort(), anyShort(), anyInt(), any(Vector2f.class), any(ICreaturesController.SpawnType.class));
        List<EntityId> reapers = new ArrayList<>(entityData.findEntities(null, SummonedReaper.class));
        assertEquals(1, reapers.size());
        verify(creaturesController).spawnCreature(eq(REAPER_ID), eq(WINNER_ID), anyInt(), any(Vector2f.class), any(ICreaturesController.SpawnType.class));
        return reapers.get(0);
    }

    private Object newLevelInfo() throws Exception {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getCreatureList" -> List.of(SummonReaperFixtures.creature(REAPER_ID, Creature.CreatureFlag.IS_HORNY));
                    case "getObjectList" -> List.of(GameObjectFixtures.gameObject("Portal Gem", GEM_ID, 0, GameObject.ObjectFlag.OBJECT_TYPE_LEVEL_GEM));
                    case "getGameLevel" -> SummonReaperFixtures.gameLevel((short) 6);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        for (Class<?> type : GameController.class.getDeclaredClasses()) {
            if (type.getSimpleName().equals("LevelInfo")) {
                var constructor = type.getDeclaredConstructor(IKwdFile.class);
                constructor.setAccessible(true);
                return constructor.newInstance(kwdFile);
            }
        }
        throw new IllegalStateException("No level info");
    }

    private GameWorldController gameWorldController() {
        GameWorldController gameWorldController = mock(GameWorldController.class);
        IMapController mapController = mock(IMapController.class);
        when(gameWorldController.getCreaturesController()).thenReturn(creaturesController);
        when(gameWorldController.getObjectsController()).thenReturn(mock(IObjectsController.class));
        when(gameWorldController.getMapController()).thenReturn(mapController);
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

    private void set(String fieldName, Object value) throws Exception {
        Field field = GameController.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(controller, value);
    }

}
