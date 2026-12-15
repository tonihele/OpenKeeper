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
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.SummonedReaper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The end of a level: the camera follows the Horned Reaper who fetches the
 * Portal Gem, and the level end is shown once he is done
 */
class EndGameStateTest {

    private static final int LEVEL_END_TEXT_ID = 2901;
    private static final float REAPER_HEIGHT = 4f;
    private static final float FULL_STEP = 0.5f;

    private final EntityData entityData = new DefaultEntityData();
    private final PlayerState playerState = mock(PlayerState.class);
    private final Main app = mock(Main.class);
    private final InputManager inputManager = mock(InputManager.class);
    private final AppStateManager stateManager = mock(AppStateManager.class);
    private final Camera camera = new Camera(1280, 720);
    private EndGameState state;

    @BeforeEach
    void setUp() {
        camera.setFrustumPerspective(45f, 16f / 9f, 1f, 1000f);
        camera.setLocation(new Vector3f(10, 30, 40));
        camera.lookAt(new Vector3f(10, 0, 10), Vector3f.UNIT_Y);
        when(app.getInputManager()).thenReturn(inputManager);
        when(app.getCamera()).thenReturn(camera);
        when(playerState.getEntityData()).thenReturn(entityData);
        state = new EndGameState(playerState);
    }

    @AfterEach
    void tearDown() {
        entityData.close();
    }

    @Test
    void initializeListensToTheInputAndGoesWideScreen() {
        state.initialize(stateManager, app);

        verify(inputManager).addRawInputListener(state);
        verify(playerState).setWideScreen(true);
    }

    @Test
    void cleanupStopsListeningToTheInput() {
        state.initialize(stateManager, app);

        state.cleanup();

        verify(inputManager).removeRawInputListener(state);

        // Nothing is watched anymore
        state.update(0.25f);
        verify(playerState, never()).setGeneralText(LEVEL_END_TEXT_ID);
    }

    @Test
    void nothingHappensBeforeTheStateIsInitialized() {
        state.update(0.25f);

        verifyNoInteractions(playerState);
    }

    @Test
    void levelEndIsShownAtOnceWhenNoReaperIsAfterTheGem() {
        state.initialize(stateManager, app);
        addReaper(null, false, new Vector3f(1, 0, 1));
        Vector3f location = camera.getLocation().clone();

        state.update(0.25f);
        state.update(0.25f);

        // Only once, and the camera stays where it is
        verify(playerState, times(1)).setGeneralText(LEVEL_END_TEXT_ID);
        assertEquals(location, camera.getLocation());
    }

    @Test
    void levelEndIsHeldBackWhileTheReaperIsStillAfterTheGem() {
        state.initialize(stateManager, app);
        addReaper(entityData.createEntity(), false, new Vector3f(1, 0, 1));

        state.update(0.25f);

        verify(playerState, never()).setGeneralText(LEVEL_END_TEXT_ID);
    }

    @Test
    void levelEndIsShownOnceTheReaperIsComplete() {
        state.initialize(stateManager, app);
        addReaper(entityData.createEntity(), true, new Vector3f(1, 0, 1));

        state.update(0.25f);
        state.update(0.25f);

        verify(playerState, times(1)).setGeneralText(LEVEL_END_TEXT_ID);
    }

    @Test
    void cameraGoesToTheReaperAndShowsAllOfHimInsideTheWideScreenBars() {
        state.initialize(stateManager, app);
        Vector3f feet = new Vector3f(12, 0, 6);
        addReaper(entityData.createEntity(), false, feet);
        Vector3f direction = camera.getDirection().clone();

        state.update(FULL_STEP);

        // The camera keeps its angle, looks at the chest and is far enough to fit him and the bars in
        Vector3f chest = feet.add(0, REAPER_HEIGHT / 2f, 0);
        float framingDistance = REAPER_HEIGHT * 2f / (2f * FastMath.tan(camera.getFov() * FastMath.DEG_TO_RAD / 2f) * 0.75f);
        Vector3f expected = chest.subtract(direction.mult(framingDistance));
        assertEquals(direction, camera.getDirection());
        assertEquals(expected.x, camera.getLocation().x, 0.001f);
        assertEquals(expected.y, camera.getLocation().y, 0.001f);
        assertEquals(expected.z, camera.getLocation().z, 0.001f);
    }

    @Test
    void cameraGlidesTowardsTheReaperAFractionOfTheWayEachFrame() {
        state.initialize(stateManager, app);
        Vector3f feet = new Vector3f(12, 0, 6);
        addReaper(entityData.createEntity(), false, feet);
        Vector3f chest = feet.add(0, REAPER_HEIGHT / 2f, 0);
        float before = camera.getLocation().distance(chest);

        state.update(0.05f);

        float after = camera.getLocation().distance(chest);
        assertTrue(after < before, "The camera comes closer");
        assertTrue(after > 0.5f * before, "but only a part of the way");
    }

    @Test
    void reaperWithoutTheGemIsNotFollowed() {
        state.initialize(stateManager, app);
        addReaper(null, false, new Vector3f(12, 0, 6));
        Vector3f location = camera.getLocation().clone();

        state.update(FULL_STEP);

        assertEquals(location, camera.getLocation());
    }

    @Test
    void spaceTakesThePlayerToTheDebriefingOnceTheLevelEndIsShown() {
        state.initialize(stateManager, app);
        state.update(0.25f);

        state.onKeyEvent(key(KeyInput.KEY_SPACE, true));

        verify(stateManager).detach(state);
        verify(playerState).quitToDebriefing();
    }

    @Test
    void spaceDoesNothingWhileTheReaperHoldsTheLevelEndBack() {
        state.initialize(stateManager, app);
        addReaper(entityData.createEntity(), false, new Vector3f(1, 0, 1));
        state.update(0.25f);

        state.onKeyEvent(key(KeyInput.KEY_SPACE, true));

        verify(stateManager, never()).detach(state);
        verify(playerState, never()).quitToDebriefing();
    }

    @ParameterizedTest
    @ValueSource(ints = {KeyInput.KEY_ESCAPE, KeyInput.KEY_LCONTROL})
    void escapeAndControlGiveTheGameBackToThePlayer(int keyCode) {
        state.initialize(stateManager, app);

        state.onKeyEvent(key(keyCode, true));

        verify(playerState).setWideScreen(false);
        verify(playerState).setGeneralText(LEVEL_END_TEXT_ID);
        verify(inputManager).removeRawInputListener(state);
        verify(playerState).setEnabled(true);
        verify(playerState, never()).quitToDebriefing();
    }

    @Test
    void releasedAndOtherKeysDoNothing() {
        state.initialize(stateManager, app);
        state.update(0.25f);

        state.onKeyEvent(key(KeyInput.KEY_SPACE, false));
        state.onKeyEvent(key(KeyInput.KEY_ESCAPE, false));
        state.onKeyEvent(key(KeyInput.KEY_A, true));

        verify(playerState, never()).quitToDebriefing();
        verify(playerState, never()).setEnabled(true);
        verify(stateManager, never()).detach(state);
    }

    @Disabled("bug: the level end is shown on the first update, before the Reaper has the gem, so the 13 second hold never applies")
    @Test
    void levelEndWaitsForTheReaperWhoIsStillOnHisWay() {
        state.initialize(stateManager, app);

        // The Reaper is sent on the next logic tick, he is not there yet on the first update
        state.update(0.25f);
        addReaper(entityData.createEntity(), false, new Vector3f(1, 0, 1));
        state.update(0.25f);
        state.onKeyEvent(key(KeyInput.KEY_SPACE, true));

        verify(playerState, never()).setGeneralText(LEVEL_END_TEXT_ID);
        verify(playerState, never()).quitToDebriefing();
    }

    private EntityId addReaper(EntityId gem, boolean complete, Vector3f feet) {
        EntityId reaper = entityData.createEntity();
        SummonedReaper summonedReaper = new SummonedReaper(0, 0, 0);
        summonedReaper.gem = gem;
        summonedReaper.complete = complete;
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.height = REAPER_HEIGHT;
        entityData.setComponents(reaper, summonedReaper, new Position(0, feet), creatureComponent);
        return reaper;
    }

    private static KeyInputEvent key(int keyCode, boolean pressed) {
        return new KeyInputEvent(keyCode, ' ', pressed, false);
    }

}
