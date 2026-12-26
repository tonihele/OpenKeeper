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
package toniarts.openkeeper.game.state;

import com.jme3.app.state.AppStateManager;
import com.simsilica.es.EntityData;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.game.controller.TreasuryLevelFixtures;
import toniarts.openkeeper.game.data.CampaignLevel;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.session.GameSessionServerService;
import toniarts.openkeeper.game.state.session.GameSessionServiceListener;
import toniarts.openkeeper.game.state.session.LocalGameSession;
import toniarts.openkeeper.game.state.session.SaveGame;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.TreasuryLevelFixtures.KEEPER_ID;
import static toniarts.openkeeper.game.controller.TreasuryLevelFixtures.LEVEL;

/**
 * The game server loads the game in the background, can save it once it
 * has loaded and survives a level that fails to load
 */
class GameServerStateTest {

    private static final long TIMEOUT = 20;

    @TempDir
    Path folder;

    private final CountDownLatch release = new CountDownLatch(1);
    private GameServerState server;

    @AfterEach
    void stopServer() {
        release.countDown();
        if (server != null) {
            server.cleanup();
        }
    }

    @Test
    void testGameCantBeSavedBeforeItHasLoaded() throws Exception {
        server = newGame(true);

        assertFalse(server.isGameLoaded());
        assertEquals(0, server.getGameTime());
        ExecutionException ex = assertThrows(ExecutionException.class, () -> server.save(folder.resolve("early.json.gz"), null).get());
        assertInstanceOf(IllegalStateException.class, ex.getCause());

        release.countDown();
        awaitLoaded();
        assertEquals(0, server.getGameTime());
    }

    @Test
    void testSaveLoadedGame() throws Exception {
        server = newGame(false);
        awaitLoaded();
        assertFalse(server.isMultiplayer());
        Path file = folder.resolve("saved.json.gz");

        // The game isn't running, the save is collected when the server is cleaned up
        CompletableFuture<Void> saved = server.save(file, null);
        server.cleanup();

        assertTrue(saved.isDone());
        assertFalse(saved.isCompletedExceptionally());
        assertEquals(TreasuryLevelFixtures.LEVEL_FILE_NAME, SaveGame.read(file).getLevel());
    }

    @Test
    void testLoadSavedGame() throws Exception {
        SaveGame saveGame = TreasuryLevelFixtures.savedGame(folder.resolve("loaded.json.gz"), new CampaignLevel(CampaignLevel.LevelType.Level, 6, "a"), 3);

        server = new GameServerState(LEVEL, saveGame, new LocalGameSession(saveGame.createEntityData()));
        server.initialize(new AppStateManager(null), null);
        awaitLoaded();

        assertFalse(server.isMultiplayer());
        assertEquals(0.75, server.getGameTime());

        // The loaded game is saved on the same campaign level
        Path file = folder.resolve("saved.json.gz");
        CompletableFuture<Void> saved = server.save(file, null);
        server.cleanup();
        saved.get(TIMEOUT, TimeUnit.SECONDS);
        CampaignLevel level = SaveGame.read(file).getCampaignLevel();
        assertEquals(CampaignLevel.LevelType.Level, level.getType());
        assertEquals(6, level.getLevel());
        assertEquals("a", level.getVariation());
    }

    /**
     * Starts loading a new game
     *
     * @param hold whether the loading waits until the test lets it go on
     */
    private GameServerState newGame(boolean hold) {
        EntityData entityData = new DefaultEntityData();
        EntityData held = (EntityData) Proxy.newProxyInstance(EntityData.class.getClassLoader(), new Class<?>[]{EntityData.class}, (proxy, method, args) -> {
            if (hold) {
                release.await();
            }
            try {
                return method.invoke(entityData, args);
            } catch (InvocationTargetException ex) {
                throw ex.getCause();
            }
        });
        GameServerState state = new GameServerState(LEVEL, List.of(new Keeper(false, KEEPER_ID)), false, new LocalGameSession(held), null);
        state.initialize(new AppStateManager(null), null);
        return state;
    }

    private void awaitLoaded() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT);
        while (!server.isGameLoaded() && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertTrue(server.isGameLoaded(), "The game didn't load");
    }

    @Test
    void testFailedLoadDoesNotLeaveTheStartWaiting() {
        GameSessionServiceListener[] listener = new GameSessionServiceListener[1];
        GameSessionServerService gameService = (GameSessionServerService) Proxy.newProxyInstance(GameSessionServerService.class.getClassLoader(),
                new Class<?>[]{GameSessionServerService.class}, (proxy, method, args) -> {
                    if (method.getName().equals("addGameSessionServiceListener")) {
                        listener[0] = (GameSessionServiceListener) args[0];
                    }
                    return null;
                });

        // A level that has nothing in it, building the game on it fails
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> {
                    throw new IllegalStateException("Broken level");
                });

        GameServerState state = new GameServerState(level, List.of(new Keeper(false, (short) 3)), false, gameService, null);

        // The loader thread catches the failure, so the start doesn't wait for a game that never comes
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> listener[0].onStartGame());
        assertFalse(state.isGameLoaded());
    }
}
