/*
 * Copyright (C) 2014-2016 OpenKeeper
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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import de.lessvoid.nifty.screen.ScreenController;

/**
 * Offers services to the player screen, that is the in-game UI
 *
 * @author ArchDemon
 */
public interface IPlayerScreenController extends ScreenController {

    public static final String SCREEN_HUD_ID = "hud";
    public static final String SCREEN_POSSESSION_ID = "possession";
    public static final String SCREEN_CINEMATIC_ID = "cinematic";
    public static final String SCREEN_EMPTY_ID = "empty";

    /**
     * Select active item on HUD
     *
     * @param iState name of InteractionState#Type
     * @see
     * toniarts.openkeeper.view.PlayerInteractionState.InteractionState.Type
     * @param id id of selected item
     */
    public void select(String iState, String id);

    public void playSound(String category, String id);

    public void playButtonSound(String category);

    public void togglePanel();

    public void toggleObjective();

    public void pauseMenu();

    public void onPaused(boolean paused);

    public void pauseMenuNavigate(String menu, String backMenu,
            String confirmationTitle, String confirmMethod);

    public void applyGraphicsSettings();

    public void applySoundSettings();

    public void zoomToDungeon();

    public void workersAmount(String uiState);

    public void grabGold();

    public String getTooltipText(String bundleId);

    public void quitToMainMenu();

    public void quitToDebriefing();

    public void quitToOS();

    /**
     * Loads the save selected in the list of saves
     */
    public void loadSavedGame();

    /**
     * Asks whether to delete the save selected in the list of saves
     *
     * @param listPage the menu page of the list, to go back to
     */
    public void deleteSavedGame(String listPage);

    /**
     * Deletes the save that was asked about and goes back to the list
     *
     * @param listPage the menu page of the list
     */
    public void confirmDeleteSavedGame(String listPage);

    /**
     * Saves the game with the name typed in, asks first if a save with the
     * name exists
     */
    public void saveGame();

    /**
     * Saves the game over the save that was asked about
     */
    public void overwriteSaveGame();

    /**
     * Loads the quick save, after asking
     */
    public void confirmQuickLoad();

    /**
     *
     * @param tpf
     */
    public void update(float tpf);

    public void cleanup();

    /**
     * Zoom to entity
     *
     * @param entityId the entity ID to zoom to
     */
    public void zoomToEntity(EntityId entityId);

    /**
     * Zoom to position
     *
     * @param position the position to zoom to
     */
    public void zoomToPosition(Vector3f position);

    /**
     * Get the current position of an entity
     *
     * @param entityId the entity ID
     * @return the position, or {@code null} if the entity no longer exists
     */
    public Vector3f getEntityPosition(EntityId entityId);

    /**
     * Pick up an entity
     *
     * @param entityId the entity ID to pick up
     */
    public void pickUpEntity(EntityId entityId);
}
