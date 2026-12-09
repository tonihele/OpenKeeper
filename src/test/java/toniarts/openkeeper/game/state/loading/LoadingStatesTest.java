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
package toniarts.openkeeper.game.state.loading;

import com.jme3.app.state.AppStateManager;
import com.jme3.scene.Geometry;
import com.jme3.scene.shape.Quad;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The loading screens: the title screen, the single bar of a single player
 * game and the bars of all the players of a multiplayer game
 */
class LoadingStatesTest {

    private HeadlessApp headless;
    private AppStateManager stateManager;

    @BeforeEach
    void createApplication() {
        headless = new HeadlessApp().withPlaceholderTextures();
        stateManager = headless.app().getStateManager();
    }

    @AfterEach
    void close() {
        headless.close();
    }

    /**
     * Runs the frames until the loading has completed and the loading screen
     * is gone
     */
    private void runUntilDetached(LoadingState state, CountDownLatch loaded) throws InterruptedException {
        assertTrue(loaded.await(10, TimeUnit.SECONDS));
        for (int i = 0; i < 100 && stateManager.hasState(state); i++) {
            headless.runQueuedTasks();
            stateManager.update(0.1f);
            stateManager.postRender();
            Thread.sleep(10);
        }
        assertFalse(stateManager.hasState(state), "the loading screen detaches itself");
    }

    @Test
    @Timeout(30)
    void multiplayerLoadingShowsABarForEveryKeeper() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch loaded = new CountDownLatch(1);
        CountDownLatch completed = new CountDownLatch(1);
        MultiplayerLoadingState state = new MultiplayerLoadingState(headless.app(), "Multiplayer") {
            @Override
            public void onLoad() {
                try {
                    release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                loaded.countDown();
            }

            @Override
            public void onLoadComplete() {
                completed.countDown();
            }
        };
        assertFalse(headless.app().getInputManager().isCursorVisible(), "no cursor while loading");
        stateManager.attach(state);
        stateManager.update(0);
        int bars = 0;
        for (var child : headless.app().getGuiNode().getChildren()) {
            if ("ProgressBar".equals(child.getName())) {
                bars++;
            }
        }
        assertEquals(4, bars);

        state.setProgress(0.5f, Player.KEEPER2_ID);
        state.setProgress(0.5f, Player.KEEPER2_ID);
        headless.runQueuedTasks();
        Geometry bar = (Geometry) headless.app().getGuiNode().getChildren().stream()
                .filter(c -> "ProgressBar".equals(c.getName())).skip(1).findFirst().orElseThrow();
        assertTrue(((Quad) bar.getMesh()).getWidth() > 0, "the bar of the second keeper grows");

        release.countDown();
        runUntilDetached(state, loaded);
        assertEquals(0, completed.getCount());
        assertEquals(0, headless.app().getGuiNode().getQuantity(), "the screen and the bars are removed");
    }

    @Test
    @Timeout(30)
    void titleScreenIsShownWhileLoading() throws Exception {
        CountDownLatch loaded = new CountDownLatch(1);
        TitleScreenState state = new TitleScreenState(headless.app(), "Title") {
            @Override
            public void onLoad() {
                loaded.countDown();
            }

            @Override
            public void onLoadComplete() {
                // Nothing to do
            }
        };
        stateManager.attach(state);
        stateManager.update(0);
        assertTrue(headless.app().getGuiNode().getQuantity() > 0);
        state.update(0.1f);

        runUntilDetached(state, loaded);
    }

    @Test
    @Timeout(30)
    void singleBarLoadingFailsCleanly() throws Exception {
        CountDownLatch loaded = new CountDownLatch(1);
        SingleBarLoadingState state = new SingleBarLoadingState(headless.app(), "Single") {
            @Override
            public void onLoad() {
                loaded.countDown();
                throw new IllegalStateException("The level is broken");
            }

            @Override
            public void onLoadComplete() {
                // Nothing to do
            }
        };
        stateManager.attach(state);
        stateManager.update(0);
        state.setProgress(0.3f);
        state.setProgress(0.6f, Player.KEEPER1_ID);

        runUntilDetached(state, loaded);
    }
}
