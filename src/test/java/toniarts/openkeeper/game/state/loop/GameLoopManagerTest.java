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
package toniarts.openkeeper.game.state.loop;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.controller.TreasuryLevelFixtures;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.game.data.CampaignLevel;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.PlayerState;
import toniarts.openkeeper.game.state.session.GameSessionListener;
import toniarts.openkeeper.game.state.session.LocalGameSession;
import toniarts.openkeeper.game.state.session.SaveGame;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.TreasuryLevelFixtures.ENEMY_ID;
import static toniarts.openkeeper.game.controller.TreasuryLevelFixtures.KEEPER_ID;
import static toniarts.openkeeper.game.controller.TreasuryLevelFixtures.LEVEL_FILE_NAME;
import static toniarts.openkeeper.game.controller.TreasuryLevelFixtures.LEVEL;

/**
 * Saving a running game, and loading it again
 */
class GameLoopManagerTest {

    private static final long TIMEOUT = 20;

    @TempDir
    Path folder;

    private GameLoopManager game;
    private final AtomicBoolean failToCollect = new AtomicBoolean();

    @AfterEach
    void stopGame() {
        if (game != null) {
            game.stop();
        }
    }

    @Test
    void testSavePausedGame() throws Exception {
        game = newGame();
        game.pause();
        Path file = folder.resolve("saves").resolve("paused.json.gz");

        // A paused game doesn't run the logic loop's queue, so the game is collected right away
        CompletableFuture<Void> saved = game.save(file, null, null);
        saved.get(TIMEOUT, TimeUnit.SECONDS);

        SaveGame saveGame = SaveGame.read(file);
        assertEquals(LEVEL_FILE_NAME, saveGame.getLevel());
        assertEquals(0, saveGame.getGameTime());
        assertNull(saveGame.getCampaignLevel());
        assertNull(saveGame.removeClient(PlayerState.ClientSave.class));
    }

    @Test
    void testSaveRunningGameAtTheNextLogicTick() throws Exception {
        game = newGame();
        game.start();
        Path file = folder.resolve("running.json.gz");

        game.save(file, null, null).get(TIMEOUT, TimeUnit.SECONDS);

        assertEquals(LEVEL_FILE_NAME, SaveGame.read(file).getLevel());
    }

    @Test
    void testSaveKeepsTheClientsPart() throws Exception {
        game = newGame();
        game.pause();
        PlayerState.ClientSave client = new PlayerState.ClientSave();
        client.cameraLocation = new Vector3f(2.5f, 9f, 1f);
        Path file = folder.resolve("client.json.gz");

        game.save(file, null, client).get(TIMEOUT, TimeUnit.SECONDS);

        assertEquals(client.cameraLocation, SaveGame.read(file).removeClient(PlayerState.ClientSave.class).cameraLocation);
    }

    @Test
    void testStopCollectsTheSaveThatWasAskedFor() throws Exception {
        game = newGame();
        Path file = folder.resolve("quit.json.gz");

        // The loops don't run, so the save is still waiting for its turn when the game is stopped
        CompletableFuture<Void> saved = game.save(file, null, null);
        assertFalse(saved.isDone());
        game.stop();

        assertTrue(saved.isDone());
        assertFalse(saved.isCompletedExceptionally());
        assertEquals(LEVEL_FILE_NAME, SaveGame.read(file).getLevel());
    }

    @Test
    void testSaveAfterStopFails() {
        game = newGame();
        game.stop();

        ExecutionException ex = assertThrows(ExecutionException.class, () -> game.save(folder.resolve("late.json.gz"), null, null).get());

        assertInstanceOf(IllegalStateException.class, ex.getCause());
        assertFalse(Files.exists(folder.resolve("late.json.gz")));
    }

    @Test
    void testSaveThatCantBeCollectedFails() {
        game = newGame();
        game.pause();
        failToCollect.set(true);

        ExecutionException ex = assertThrows(ExecutionException.class,
                () -> game.save(folder.resolve("failed.json.gz"), null, null).get(TIMEOUT, TimeUnit.SECONDS));

        assertEquals("Not now", ex.getCause().getMessage());
    }

    @Test
    void testSaveThatCantBeWrittenFailsAndStopDoesNotThrow() throws Exception {
        game = newGame();
        Path notAFolder = Files.writeString(folder.resolve("file"), "not a folder");

        // The write is still being waited for when the game stops
        CompletableFuture<Void> saved = game.save(notAFolder.resolve("failed.json.gz"), null, null);
        assertDoesNotThrow(game::stop);

        assertThrows(ExecutionException.class, () -> saved.get(TIMEOUT, TimeUnit.SECONDS));
    }

    @Test
    void testInterruptedStopDoesNotLoseTheSave() throws Exception {
        game = newGame();
        Path file = folder.resolve("interrupted.json.gz");

        CompletableFuture<Void> saved = game.save(file, null, null);
        Thread.currentThread().interrupt();
        try {
            game.stop();
            assertTrue(Thread.currentThread().isInterrupted(), "The interrupt is kept for the caller");
        } finally {
            Thread.interrupted();
        }

        saved.get(TIMEOUT, TimeUnit.SECONDS);
        assertEquals(LEVEL_FILE_NAME, SaveGame.read(file).getLevel());
    }

    @Test
    void testLoadedGameContinuesFromTheSavedTime() throws Exception {
        SaveGame saveGame = TreasuryLevelFixtures.savedGame(folder.resolve("loaded.json.gz"), null, 3);
        EntityData entityData = saveGame.createEntityData();

        game = new GameLoopManager(LEVEL, new LocalGameSession(entityData), saveGame);

        assertEquals(0.75, saveGame.getGameTime());
        assertEquals(0.75, game.getGameController().getGameTimer().getGameTime());
    }

    @Test
    void testLastKeeperStandingWinsALoadedSkirmish() throws Exception {
        assertEquals(List.of(true), destroyTheEnemyHeartInALoadedGame(null));
    }

    @Test
    void testDestroyingAnEnemyHeartDoesNotWinALoadedCampaignLevel() throws Exception {
        assertEquals(List.of(), destroyTheEnemyHeartInALoadedGame(new CampaignLevel(CampaignLevel.LevelType.Level, 1, null)));
    }

    /**
     * @return the results the player is told
     */
    private List<Boolean> destroyTheEnemyHeartInALoadedGame(CampaignLevel campaignLevel) throws Exception {
        EntityData entityData = new DefaultEntityData();
        ObjectComponent heartObject = new ObjectComponent();
        heartObject.objectId = FiveByFiveRotatedController.OBJECT_HEART_ID;
        EntityId heart = entityData.createEntity();
        entityData.setComponents(heart, heartObject, new Owner(ENEMY_ID, ENEMY_ID), new Health(100, 100));
        game = new GameLoopManager(LEVEL, new LocalGameSession(entityData),
                List.of(new Keeper(false, KEEPER_ID), new Keeper(true, ENEMY_ID)), campaignLevel != null);
        game.pause();
        Path file = folder.resolve("hearts.json.gz");
        game.save(file, campaignLevel, null).get(TIMEOUT, TimeUnit.SECONDS);
        game.stop();

        SaveGame saveGame = SaveGame.read(file);
        EntityData loadedEntityData = saveGame.createEntityData();
        loadedEntityData.setComponent(heart, new Health(0, 100));
        List<Boolean> results = new ArrayList<>();
        LocalGameSession session = new LocalGameSession(loadedEntityData);
        session.addGameSessionListener((GameSessionListener) Proxy.newProxyInstance(GameSessionListener.class.getClassLoader(),
                new Class<?>[]{GameSessionListener.class}, (proxy, method, args) -> {
                    if ("onGameEnded".equals(method.getName())) {
                        results.add((Boolean) args[0]);
                    }
                    return null;
                }));
        game = new GameLoopManager(LEVEL, session, saveGame);
        return results;
    }

    private GameLoopManager newGame() {
        return new GameLoopManager(LEVEL, new LocalGameSession(entityData(new DefaultEntityData())), List.of(new Keeper(false, KEEPER_ID)), false);
    }

    /**
     * The entities of the game, they can be made to fail when the game is saved
     */
    private EntityData entityData(EntityData entityData) {
        return (EntityData) Proxy.newProxyInstance(EntityData.class.getClassLoader(), new Class<?>[]{EntityData.class}, (proxy, method, args) -> {
            if (failToCollect.get() && "createEntity".equals(method.getName())) {
                throw new IllegalStateException("Not now");
            }
            try {
                return method.invoke(entityData, args);
            } catch (InvocationTargetException ex) {
                throw ex.getCause();
            }
        });
    }

}
