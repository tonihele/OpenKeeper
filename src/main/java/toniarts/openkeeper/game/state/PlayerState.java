/*
 * Copyright (C) 2014-2015 OpenKeeper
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

import com.jme3.app.Application;
import com.jme3.app.state.AbstractAppState;
import com.jme3.app.state.AppState;
import com.jme3.app.state.AppStateManager;
import com.jme3.asset.AssetManager;
import com.jme3.cinematic.events.CinematicEvent;
import com.jme3.cinematic.events.CinematicEventListener;
import com.jme3.input.KeyInput;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.controls.KeyTrigger;
import com.jme3.math.Vector3f;
import com.jme3.scene.Spatial;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.filter.FieldFilter;
import de.lessvoid.nifty.Nifty;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.console.ConsoleState;
import toniarts.openkeeper.game.controller.TrapPlacementValidator;
import toniarts.openkeeper.game.controller.player.PlayerCreatureControl;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.player.PlayerSpellControl;
import toniarts.openkeeper.game.controller.player.PlayerStatsControl;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.game.data.CampaignLevel;
import toniarts.openkeeper.game.data.GameResult;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.game.listener.PlayerListener;
import toniarts.openkeeper.game.state.session.LocalGameSession;
import toniarts.openkeeper.gui.CursorFactory;
import toniarts.openkeeper.game.sound.LateNightNarration;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.CameraTargetCycler;
import toniarts.openkeeper.view.PlayerCameraState;
import toniarts.openkeeper.view.PlayerEntityViewState;
import toniarts.openkeeper.view.PlayerInteractionState;
import toniarts.openkeeper.view.PlayerInteractionState.InteractionState;
import toniarts.openkeeper.view.PossessionCameraState;
import toniarts.openkeeper.view.PossessionInteractionState;
import toniarts.openkeeper.view.SystemMessageState;
import toniarts.openkeeper.view.control.EntityViewControl;
import toniarts.openkeeper.view.control.IEntityViewControl;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

/**
 * The player state! GUI, camera, etc. Player interactions
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class PlayerState extends AbstractAppState implements PlayerListener {

    private static final System.Logger logger = System.getLogger(PlayerState.class.getName());

    protected final Main app;

    protected AssetManager assetManager;
    protected AppStateManager stateManager;

    private final short playerId;
    private final IKwdFile kwdFile;
    private final EntityData entityData;
    @Nullable
    private final CampaignLevel campaignLevel;

    private final LateNightNarration lateNightNarration = new LateNightNarration(Clock.systemDefaultZone());
    private EntitySet heartEntities;
    private CameraTargetCycler cameraTargetCycler;
    private boolean paused = false;
    private boolean levelWon = false;

    private final List<AbstractPauseAwareState> appStates = new ArrayList<>();
    protected PlayerInteractionState interactionState;
    private PossessionInteractionState possessionState;
    protected PlayerCameraState cameraState;
    private PossessionCameraState possessionCameraState;

    private boolean transitionEnd = true;
    /**
     * How many want the wide screen right now: camera paths, the level's script and the end of the level.
     */
    private int wideScreenRequests = 0;
    private PlayerScreenController screen;
    private boolean pauseKeyRegistered = false;

    private static final String PAUSE_KEY_MAPPING = Settings.Setting.PAUSE_OR_OPTIONS.name();
    private final ActionListener pauseKeyListener = this::onPauseKey;
    private static final String ZOOM_TO_NEXT_FIGHT_KEY_MAPPING = Settings.Setting.ZOOM_TO_NEXT_FIGHT.name();
    private final ActionListener zoomToNextFightKeyListener = this::onZoomToNextFightKey;
    private static final String RESTART_LEVEL_KEY_MAPPING = Settings.Setting.RESTART_LEVEL.name();
    private static final String RESTART_LEVEL_CONTROL_KEY_MAPPING = "RESTART_LEVEL_CONTROL";
    private final ActionListener restartLevelKeyListener = this::onRestartLevelKey;
    private boolean restartLevelControlPressed = false;
    private static final String ZOOM_TO_DUNGEON_HEART_KEY_MAPPING = Settings.Setting.ZOOM_TO_DUNGEON_HEART.name();
    private static final String ZOOM_TO_PORTAL_KEY_MAPPING = Settings.Setting.ZOOM_TO_PORTAL.name();
    private final ActionListener zoomKeyListener = this::onZoomKey;

    public PlayerState(int playerId, IKwdFile kwdFile, EntityData entityData, boolean enabled, Main app, @Nullable CampaignLevel campaignLevel) {
        this.playerId = (short) playerId;
        this.kwdFile = kwdFile;
        this.entityData = entityData;
        this.app = app;
        this.campaignLevel = campaignLevel;

        screen = new PlayerScreenController(this, app.getNifty());
        app.getNifty().registerScreenController(screen);
        app.getNifty().addXml(new ByteArrayInputStream(app.getGameUiXml()));

        super.setEnabled(enabled);
    }

    @Override
    public void initialize(final AppStateManager stateManager, final Application app) {
        super.initialize(stateManager, app);

        assetManager = this.app.getAssetManager();
        this.stateManager = stateManager;
        initializeStates();
        heartEntities = entityData.getEntities(
                new FieldFilter(ObjectComponent.class, "objectId", FiveByFiveRotatedController.OBJECT_HEART_ID),
                ObjectComponent.class, Owner.class, Health.class);
    }

    @Override
    public boolean isInitialized() {
        return super.isInitialized() && appStates.stream().allMatch(AppState::isInitialized);
    }

    private void initializeStates() {
        cameraTargetCycler = new CameraTargetCycler(entityData, playerId);

        // Get the game state
        final GameClientState gameState = stateManager.getState(GameClientState.class);

        screen.setLevelResource(gameState.getLevelData().getGameLevel().getTextTableId().getLevelDictFile());
        screen.setState(this);

        appStates.add(new ConsoleState());

        // Create app states
        Player player = gameState.getLevelData().getPlayer(playerId);

        possessionCameraState = new PossessionCameraState(false);
        possessionState = new PossessionInteractionState(false) {
            @Override
            protected void onEnter() {
                screen.showPossessionFilter();
                gameState.setPossessedCreature(getTarget());
                gameState.setCeilingVisible(true);
            }

            @Override
            protected void onExitStart() {
                // Cancel any spell (e.g. the Possession spell itself) that
                // was still selected from before entering possession
                interactionState.setInteractionState(InteractionState.Type.NONE, 0);

                screen.resetPossessionFilter();
                screen.goToScreen(IPlayerScreenController.SCREEN_HUD_ID);
                gameState.setPossessedCreature(null);
            }

            @Override
            protected void onExit() {
                // Exit transition is done, the ceiling can go away
                gameState.setCeilingVisible(false);

                // Enable states
                for (AbstractAppState state : appStates) {
                    if (state instanceof PossessionInteractionState
                            || state instanceof PossessionCameraState
                            || state instanceof ConsoleState) {
                        // Console's "enabled" toggles the console window
                        // open/closed rather than activating the state
                        continue;
                    }
                    state.setEnabled(true);
                }
            }

            @Override
            protected void onActionChange(PossessionInteractionState.Action action) {
                PlayerState.this.screen.updatePossessionSelectedItem(action);
            }
        };
        appStates.add(possessionCameraState);
        appStates.add(possessionState);

        cameraState = new PlayerCameraState(player);
        cameraState.setEnabled(false);
        interactionState = new PlayerInteractionState(player, kwdFile, entityData, gameState.getMapClientService(), gameState.getTextParser()) {
            @Override
            protected void onInteractionStateChange(InteractionState interactionState) {
                PlayerState.this.screen.updateSelectedItem(interactionState);
            }
        };
        interactionState.setEnabled(false);
        appStates.add(cameraState);
        appStates.add(interactionState);
        appStates.add(new SystemMessageState(screen.getMessages()));

        stateManager.attachAll(appStates.stream().map(abstractPauseAwareState -> (AppState) abstractPauseAwareState).toList());
    }

    @Override
    public void cleanup() {
        unregisterPauseKey();
        releaseCameraTargetCycler();
        heartEntities.release();
        heartEntities = null;

        // Detach states
        for (AbstractAppState state : appStates) {
            stateManager.detach(state);
        }
        appStates.clear();
        interactionState = null;
        possessionState = null;
        cameraState = null;
        possessionCameraState = null;

        // If the player went on after the level ended, the end game state is still here for the pause menu
        EndGameState endGameState = stateManager.getState(EndGameState.class);
        if (endGameState != null) {
            stateManager.detach(endGameState);
        }

        // Disassemble Nifty
        screen.cleanup();
        Nifty nifty = app.getNifty();
        nifty.unregisterScreenController(screen);
        for (String screenId : nifty.getAllScreensName()) {
            if (screen.equals(nifty.getScreen(screenId).getScreenController())) {
                nifty.removeScreen(screenId);
            }
        }
        screen = null;

        // Remove the level texts only when we leave the level, so that the next
        // level can put its own here. After the level has ended it still runs
        // and its speeches show their texts
        nifty.getResourceBundles().remove("level");

        super.cleanup();
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);

        if (enabled) {

            // Get the game state
            screen.initHud(entityData);

            // Cursor
            app.getInputManager().setCursorVisible(true);

            // Set the pause state
            paused = false;
            screen.setPause(paused);

            cameraState.setEnabled(true);
            interactionState.setEnabled(true);
            registerPauseKey();
        }
    }

    @Override
    public void update(float tpf) {
        heartEntities.applyChanges();
        cameraTargetCycler.update();
        screen.update(tpf);
        var reminder = lateNightNarration.poll(canPlayLateNightNarration());
        if (reminder != null) {
            stateManager.getState(SoundState.class).attachTimedMentorSpeech(reminder.speech(),
                    () -> canPlayLateNightNarration() && lateNightNarration.isCurrent(reminder));
        }
    }

    private boolean canPlayLateNightNarration() {
        SoundState sound = stateManager.getState(SoundState.class);
        SystemMessageState messages = stateManager.getState(SystemMessageState.class);
        return isInitialized() && isEnabled() && !paused && sound != null && sound.isEnabled()
                && messages != null && messages.isEnabled()
                && Main.getUserSettings().getBoolean(Settings.Setting.VOICE_ENABLED)
                && app.getNifty().getCurrentScreen() != null
                && IPlayerScreenController.SCREEN_HUD_ID.equals(app.getNifty().getCurrentScreen().getScreenId());
    }

    private void releaseCameraTargetCycler() {
        if (cameraTargetCycler != null) {
            cameraTargetCycler.close();
            cameraTargetCycler = null;
        }
    }

    /**
     * The pause key opens and closes the game menu. This state stays enabled
     * during the pause, so the same key also resumes. The zoom keys and
     * the restart level key are registered with it.
     */
    private void registerPauseKey() {
        if (!pauseKeyRegistered) {
            app.getInputManager().addMapping(PAUSE_KEY_MAPPING,
                    new KeyTrigger(Main.getUserSettings().getInteger(Settings.Setting.PAUSE_OR_OPTIONS)));
            app.getInputManager().addListener(pauseKeyListener, PAUSE_KEY_MAPPING);
            app.getInputManager().addMapping(ZOOM_TO_NEXT_FIGHT_KEY_MAPPING,
                    new KeyTrigger(Main.getUserSettings().getInteger(Settings.Setting.ZOOM_TO_NEXT_FIGHT)));
            app.getInputManager().addListener(zoomToNextFightKeyListener, ZOOM_TO_NEXT_FIGHT_KEY_MAPPING);
            app.getInputManager().addMapping(RESTART_LEVEL_KEY_MAPPING,
                    new KeyTrigger(Main.getUserSettings().getInteger(Settings.Setting.RESTART_LEVEL)));
            app.getInputManager().addMapping(RESTART_LEVEL_CONTROL_KEY_MAPPING,
                    new KeyTrigger(KeyInput.KEY_LCONTROL), new KeyTrigger(KeyInput.KEY_RCONTROL));
            app.getInputManager().addListener(restartLevelKeyListener, RESTART_LEVEL_KEY_MAPPING, RESTART_LEVEL_CONTROL_KEY_MAPPING);
            app.getInputManager().addMapping(ZOOM_TO_DUNGEON_HEART_KEY_MAPPING,
                    new KeyTrigger(Main.getUserSettings().getInteger(Settings.Setting.ZOOM_TO_DUNGEON_HEART)));
            app.getInputManager().addMapping(ZOOM_TO_PORTAL_KEY_MAPPING,
                    new KeyTrigger(Main.getUserSettings().getInteger(Settings.Setting.ZOOM_TO_PORTAL)));
            app.getInputManager().addListener(zoomKeyListener, ZOOM_TO_DUNGEON_HEART_KEY_MAPPING, ZOOM_TO_PORTAL_KEY_MAPPING);
            pauseKeyRegistered = true;
        }
    }

    private void onPauseKey(String name, boolean isPressed, float tpf) {
        // Like DK II (0x405010) Esc first skips a scripted camera move, only then it opens the menu
        if (isPressed && cameraState != null && cameraState.skipScriptedCamera()) {
            return;
        }

        // From the regular game view or, once the camera is in the creature, while possessing, not e.g. in the end screens
        String screenId = app.getNifty().getCurrentScreen().getScreenId();
        if (isPressed && screen != null && (PlayerScreenController.SCREEN_HUD_ID.equals(screenId)
                || (PlayerScreenController.SCREEN_POSSESSION_ID.equals(screenId) && possessionCameraState.isEnabled()))) {
            screen.pauseMenu();
        }
    }

    private void onZoomToNextFightKey(String name, boolean isPressed, float tpf) {
        // Same as the Battle tab's right click, from the regular game view only
        if (isPressed && screen != null
                && PlayerScreenController.SCREEN_HUD_ID.equals(app.getNifty().getCurrentScreen().getScreenId())) {
            screen.zoomToBattle();
        }
    }

    private void onRestartLevelKey(String name, boolean isPressed, float tpf) {
        if (RESTART_LEVEL_CONTROL_KEY_MAPPING.equals(name)) {
            restartLevelControlPressed = isPressed;
        } else if (isPressed && restartLevelControlPressed && !paused) {

            // Like DK II (0x405010) at once, from any view, but not while the menu is open
            restartLevel();
        }
    }

    private void onZoomKey(String name, boolean isPressed, float tpf) {
        // Like DK II (0x405010) from the regular game view only, not in the menu or while typing in the console
        ConsoleState console = stateManager.getState(ConsoleState.class);
        if (!isPressed || screen == null || paused || (console != null && console.isEnabled())
                || !PlayerScreenController.SCREEN_HUD_ID.equals(app.getNifty().getCurrentScreen().getScreenId())) {
            return;
        }

        if (ZOOM_TO_DUNGEON_HEART_KEY_MAPPING.equals(name)) {
            // Same as the right click on the Dungeon Heart's health (0x416680)
            zoomToDungeon();
        } else if (kwdFile.getPortal() != null) {
            // Same as the right click on the Portal's icon, each press goes to the next Portal (0x415F00)
            cycleRoom(kwdFile.getPortal().getRoomId());
        }
    }

    private void unregisterPauseKey() {
        if (pauseKeyRegistered) {
            app.getInputManager().deleteMapping(PAUSE_KEY_MAPPING);
            app.getInputManager().removeListener(pauseKeyListener);
            app.getInputManager().deleteMapping(ZOOM_TO_NEXT_FIGHT_KEY_MAPPING);
            app.getInputManager().removeListener(zoomToNextFightKeyListener);
            app.getInputManager().deleteMapping(RESTART_LEVEL_KEY_MAPPING);
            app.getInputManager().deleteMapping(RESTART_LEVEL_CONTROL_KEY_MAPPING);
            app.getInputManager().removeListener(restartLevelKeyListener);
            restartLevelControlPressed = false;
            app.getInputManager().deleteMapping(ZOOM_TO_DUNGEON_HEART_KEY_MAPPING);
            app.getInputManager().deleteMapping(ZOOM_TO_PORTAL_KEY_MAPPING);
            app.getInputManager().removeListener(zoomKeyListener);
            pauseKeyRegistered = false;
        }
    }

    public IKwdFile getKwdFile() {
        return kwdFile;
    }

    public EntityData getEntityData() {
        return entityData;
    }

    public PlayerScreenController getScreen() {
        return screen;
    }

    /**
     * Get this player
     *
     * @return this player
     */
    public Keeper getPlayer() {
        GameClientState gs = stateManager.getState(GameClientState.class);
        if (gs != null) {
            return gs.getPlayer(playerId);
        }
        return null;
    }

    /**
     * Does this player have a Workshop, needed for placing traps and doors
     *
     * @return true if the player has at least one Workshop
     */
    public boolean hasWorkshop() {
        GameClientState gs = stateManager.getState(GameClientState.class);
        return gs == null || gs.getRoomsInformation().getRoomCount(playerId, TrapPlacementValidator.WORKSHOP_ROOM_ID) > 0;
    }

    public PlayerStatsControl getStatsControl() {
        Keeper keeper = getPlayer();
//        if (keeper != null) {
//            return keeper.getStatsControl();
//        }
        return null;
    }

    public PlayerGoldControl getGoldControl() {
        Keeper keeper = getPlayer();
//        if (keeper != null) {
//            return keeper.getGoldControl();
//        }
        return null;
    }

    public PlayerCreatureControl getCreatureControl() {
        Keeper keeper = getPlayer();
//        if (keeper != null) {
//            return keeper.getCreatureControl();
//        }
        return null;
    }

    public PlayerRoomControl getRoomControl() {
        Keeper keeper = getPlayer();
//        if (keeper != null) {
//            return keeper.getRoomControl();
//        }
        return null;
    }

    public PlayerSpellControl getSpellControl() {
        Keeper keeper = getPlayer();
//        if (keeper != null) {
//            return keeper.getSpellControl();
//        }
        return null;
    }

    public void setTransitionEnd(boolean value) {
        transitionEnd = value;
    }

    public boolean isTransitionEnd() {
        return transitionEnd;
    }

    /**
     * Asks for the wide screen, or gives it back. Like in DK II (0x44D320) the requests are counted, so a camera
     * path that ends doesn't bring the HUD back while the level's script still wants the wide screen.
     *
     * @param enable {@code true} to ask for the wide screen, {@code false} when done with it
     */
    public void setWideScreen(boolean enable) {
        int requests = Math.max(0, wideScreenRequests + (enable ? 1 : -1));
        boolean changed = (requests == 0) != (wideScreenRequests == 0);
        wideScreenRequests = requests;
        if (!changed) {
            return;
        }

        interactionState.setEnabled(!enable);

        if (enable) {
            screen.goToScreen(IPlayerScreenController.SCREEN_CINEMATIC_ID);
        } else {
            screen.goToScreen(IPlayerScreenController.SCREEN_HUD_ID);
        }
    }

    public void setText(int textId, boolean introduction, int pathId) {
        screen.setCinematicText(textId, introduction, pathId);
    }

    public void setGeneralText(int textId) {
        screen.setCinematicText(textId);
    }

    public void flashButton(TriggerAction.MakeType buttonType, short targetId, TriggerAction.ButtonType targetButtonType, boolean enabled, int time) {
        screen.flashButton(buttonType, targetId, targetButtonType, enabled, time);
    }

    protected List<ResearchableEntity> getAvailableRoomsToBuild() {

        // TODO: cache, or something, maybe add the listeners here
        Keeper keeper = getPlayer();
        return keeper.getAvailableRooms();
    }

    protected List<ResearchableEntity> getAvailableKeeperSpells() {

        // TODO: cache, or something, maybe add the listeners here
        Keeper keeper = getPlayer();
        return keeper.getAvailableSpells();
    }

    protected List<ResearchableEntity> getAvailableDoors() {
        // TODO: cache, or something, maybe add the listeners here
        Keeper keeper = getPlayer();
        return keeper.getAvailableDoors();
    }

    protected List<ResearchableEntity> getAvailableTraps() {
        // TODO: cache, or something, maybe add the listeners here
        Keeper keeper = getPlayer();
        return keeper.getAvailableTraps();
    }

    public void setPaused(boolean paused) {

        // Pause / unpause
        // TODO: We should give the client to these states to self register to the client service listener...
        // But PlayerState is persistent.. I don't want to have the reference here
        if (paused) {
            stateManager.getState(GameClientState.class).getGameClientService().pauseGame();
        } else {
            stateManager.getState(GameClientState.class).getGameClientService().resumeGame();
        }
    }

    public boolean isPaused() {
        return paused;
    }

    public void onPaused(boolean paused) {

        // Pause state
        this.paused = paused;

        // Delegate to the screen
        screen.onPaused(paused);

        if (possessionState != null && possessionState.isEnabled()) {

            // The keeper's own states stay disabled until the possession ends
            possessionState.setPaused(paused);
        } else {
            for (AbstractPauseAwareState state : appStates) {
                if (state.isPauseable()) {
                    state.setEnabled(!paused);
                }
            }
        }

        // Disabling gameplay interaction resets its cursor. The menu owns it after that.
        if (paused) {
            app.getInputManager().setMouseCursor(Main.getUserSettings().getBoolean(Settings.Setting.USE_CURSORS)
                    ? CursorFactory.getCursor(CursorFactory.CursorType.POINTER, app.getAssetManager()) : null);
        }
    }

    /**
     * Leaves this game and starts its level again from the beginning, with the
     * same players. Like in DK II (0x513870) nothing of this game is kept, it
     * doesn't count as an attempt either, and a multiplayer game goes on.
     */
    public void restartLevel() {
        GameClientState gameState = stateManager.getState(GameClientState.class);
        if (gameState.isMultiplayer()) {
            return;
        }

        // Stop the game first, so that nothing comes in from it any more
        stateManager.getState(GameServerState.class).detach();
        cameraState.skipScriptedCamera();
        SoundState soundState = stateManager.getState(SoundState.class);
        soundState.clearSpeechQueue();
        soundState.stopSpeech();
        soundState.changeBackground(SoundState.Background.AMBIENCE);

        List<Keeper> players = List.copyOf(gameState.getPlayers());
        setEnabled(false);
        gameState.detach();

        // States are cleaned up before new ones are initialized, so nothing of this game is left when the new one starts
        stateManager.attach(new AbstractAppState() {
            @Override
            public void initialize(AppStateManager stateManager, Application application) {
                stateManager.detach(this);
                LocalGameSession.restartLocalGame(kwdFile, players, stateManager, app, campaignLevel);
            }
        });
    }

    public void quitToMainMenu() {

        // Detach game and enable main menu
        stateManager.getState(GameClientState.class).detach();
        stateManager.detach(this);
        stateManager.getState(MainMenuState.class).setEnabled(true);
    }

    public void quitToDebriefing() {
        // TODO copy results of game from GameState
        GameResult result = new GameResult();
        result.setData(GameResult.ResultType.LEVEL_WON, levelWon);
        stateManager.getState(GameClientState.class).detach();
        stateManager.detach(this);
        stateManager.getState(MainMenuState.class).doDebriefing(result, kwdFile, campaignLevel);
    }

    public void quitToOS() {
        app.stop();
    }

    public void cycleDoor(short doorId) {
        if (cameraTargetCycler != null && cameraState != null) {
            Vector3f position = cameraTargetCycler.nextDoor(doorId);
            if (position != null) {
                zoomToPosition(position, true);
            }
        }
    }

    public void cycleTrap(short trapId) {
        if (cameraTargetCycler != null && cameraState != null) {
            Vector3f position = cameraTargetCycler.nextTrap(trapId);
            if (position != null) {
                zoomToPosition(position, true);
            }
        }
    }

    public void cycleRoom(short roomId) {
        if (cameraTargetCycler != null && cameraState != null) {
            Vector3f position = cameraTargetCycler.nextRoom(roomId);
            if (position != null) {
                zoomToPosition(position, true);
            }
        }
    }

    public void zoomToDungeon() {
        cameraState.setCameraLookAt(stateManager.getState(GameClientState.class).getPlayer(playerId).getDungeonHeartLocation());
    }

    /**
     * Zoom to entity
     *
     * @param entityId the entity to zoom to
     * @param animate whether to animate the transition
     */
    public void zoomToEntity(EntityId entityId, boolean animate) {
        PlayerEntityViewState entityViewState = stateManager.getState(GameClientState.class).getEntityViewState();
        Spatial spatial = entityViewState != null ? entityViewState.getEntitySpatial(entityId) : null;
        if (spatial != null) {
            zoomToPosition(spatial.getLocalTranslation(), animate);
        }
    }

    /**
     * Zoom to position
     *
     * @param position the position to zoom to
     * @param animate whether to animate the transition
     */
    public void zoomToPosition(Vector3f position, boolean animate) {
        if (animate) {
            cameraState.zoomToPoint(position);
        } else {
            cameraState.setCameraLookAt(position);
        }
    }

    /**
     * Get the current position of an entity
     *
     * @param entityId the entity
     * @return the position, or {@code null} if the entity has no model to
     * show
     */
    public Vector3f getEntityPosition(EntityId entityId) {
        PlayerEntityViewState entityViewState = stateManager.getState(GameClientState.class).getEntityViewState();
        Spatial spatial = entityViewState != null ? entityViewState.getEntitySpatial(entityId) : null;
        return spatial != null ? spatial.getLocalTranslation().clone() : null;
    }

    /**
     * Pick up an entity
     *
     * @param entityId entity
     */
    public void pickUpEntity(EntityId entityId) {

        // TODO: We should really have some sort of static etc. service that we can just ask these for entityId, not to pass a view controller
        // They can be used with convenience methods from the view controller yes, but so that all will have access, shared with game logic, so the rules are the same (canPickup etc.)
        interactionState.pickupObject(new EntityViewControl(entityId, entityData, app, null, assetManager, null) {
            @Override
            protected ArtResource getAnimationData(Object state) {
                throw new UnsupportedOperationException("Not supported yet."); //To change body of generated methods, choose Tools | Templates.
            }
        });
    }

    public short getPlayerId() {
        return playerId;
    }

    protected Creature getPossessionCreature() {
        EntityId target = possessionState.getTarget();
        PlayerEntityViewState entityViewState = target != null ? stateManager.getState(GameClientState.class).getEntityViewState() : null;
        IEntityViewControl<?, ?> control = entityViewState != null ? entityViewState.getEntityViewControl(target) : null;

        if (control != null && control.getDataObject() instanceof Creature creature) {
            return creature;
        }
        logger.log(System.Logger.Level.WARNING,
                "No possession creature: target={0}, entityViewState={1}, control={2}", target, entityViewState, control);
        return null;
    }

    protected InteractionState getInteractionState() {

        // The HUD builds its tabs before the player can interact
        return interactionState != null ? interactionState.getInteractionState() : new InteractionState();
    }

    public void startTransition(short pathId, Vector3f start, Runnable onTransitionEnd) {
        cameraState.doTransition(pathId, start, new CinematicEventListener() {
            @Override
            public void onPlay(CinematicEvent cinematic) {

            }

            @Override
            public void onPause(CinematicEvent cinematic) {

            }

            @Override
            public void onStop(CinematicEvent cinematic) {
                onTransitionEnd.run();
            }
        });
    }

    public void rotateViewAroundPoint(Vector3f point, boolean relative, int angle, int time) {
        cameraState.rotateAroundPoint(point, relative, angle, time);
    }

    public void showMessage(int textId) {
        SystemMessageState.addMessageIfAttached(stateManager, SystemMessageState.MessageType.INFO, String.format("${level.%d}", textId));
    }

    public void zoomToPoint(Vector3f point) {
        cameraState.zoomToPoint(point);
    }

    protected void grabGold(int amount) {
        if (!interactionState.isKeeperHandFull()) {
            stateManager.getState(GameClientState.class).getGameClientService().getGold(amount);
        }
    }

    /**
     * Leaves the possessed creature at once, without flying out of it. Winning
     * or losing the level ends the possession (DKII.EXE 0x4BE630, 0x514590).
     */
    void endPossession() {
        if (possessionState == null) {
            return;
        }
        GameClientState gameState = stateManager.getState(GameClientState.class);
        if (possessionState.isEnabled()) {
            gameState.getGameClientService().endPossession();
            possessionState.setEnabled(false);
        }
        gameState.setCeilingVisible(false);
    }

    /**
     * End the game for the player
     *
     * @param win did we win or not
     */
    protected void endGame(boolean win) {
        levelWon = win;

        // Save campaign progress on win
        if (win && campaignLevel != null) {
            Settings settings = Main.getUserSettings();
            settings.increaseLevelAttempts(campaignLevel);
            settings.setLevelStatus(campaignLevel, Settings.LevelStatus.COMPLETED);
            settings.setSetting(Settings.Setting.LEVEL_NUMBER, campaignLevel.getLevel() + 1);
            try {
                settings.save();
            } catch (IOException ex) {
                logger.log(System.Logger.Level.ERROR, "Failed to save level progress!", ex);
            }
        }

        // Started straight into a level for testing, no need for the outro and debriefing
        if (win && Main.isLevelArgumentGiven()) {
            quitToOS();
            return;
        }

        // Disable us to get rid of all interaction
        setEnabled(false);
        stateManager.attach(new EndGameState(this));
    }

    String getTooltipText(String text) {
        int dungeonHealth = getDungeonHeartHealth();
        int paydayCost = screen.getPayDayCost();

        return text.replaceAll("%19%", String.valueOf(dungeonHealth))
                .replaceAll("%20", String.valueOf(paydayCost));
    }

    /**
     * The health of our Dungeon Heart in percent. Like the heart icon in DK II
     * this is the health of the heart object, the one creatures attack
     *
     * @return health percentage, 0 if we have no heart
     */
    private int getDungeonHeartHealth() {
        for (Entity heart : heartEntities) {
            if (heart.get(Owner.class).ownerId == playerId) {
                Health health = heart.get(Health.class);
                return health.health * 100 / health.maxHealth;
            }
        }

        return 0;
    }

    @Override
    public void onGoldChange(short keeperId, int gold) {
        screen.setGold(gold);
    }

    @Override
    public void onManaChange(short keeperId, int mana, int manaLoose, int manaGain) {
        screen.setMana(mana, manaLoose, manaGain);
    }

    @Override
    public void onBuild(short keeperId, List<Point> tiles) {
        throw new UnsupportedOperationException("Not supported yet."); //To change body of generated methods, choose Tools | Templates.
    }

    @Override
    public void onSold(short keeperId, List<Point> tiles) {
        throw new UnsupportedOperationException("Not supported yet."); //To change body of generated methods, choose Tools | Templates.
    }

    @Override
    public void onEntityAdded(short keeperId, ResearchableEntity researchableEntity) {
        populateTab(researchableEntity);
    }

    private void populateTab(ResearchableEntity researchableEntity) {
        if (!isEnabled()) {
            // The HUD has been taken down, the level has ended
            return;
        }
        switch (researchableEntity.getResearchableType()) {
            case SPELL: {
                screen.populateSpellTab();
                break;
            }
            case TRAP:
            case DOOR: {
                screen.populateManufactureTab();
                break;
            }
            case ROOM: {
                screen.populateRoomTab();
                break;
            }
        }
    }

    @Override
    public void onEntityRemoved(short keeperId, ResearchableEntity researchableEntity) {
        populateTab(researchableEntity);
    }

    @Override
    public void onResearchStatusChanged(short keeperId, ResearchableEntity researchableEntity) {
        screen.updateEntityResearch(researchableEntity);
    }

    /**
     * Server tells us that we started or stopped possessing a creature
     *
     * @param target the possessed creature, {@code null} if possession ended
     */
    void setPossession(EntityId target) {
        app.enqueue(() -> {
            if (possessionState == null) {
                return;
            }
            if (target != null) {
                startPossession(target);
            } else if (possessionState.isEnabled()) {
                possessionState.setEnabled(false);
            }
        });
    }

    private void startPossession(EntityId target) {

        // Disable states
        for (AbstractAppState state : appStates) {
            if (state instanceof PossessionInteractionState
                    || state instanceof PossessionCameraState) {
                continue;
            }
            state.setEnabled(false);
        }

        // Enable state
        possessionState.setTarget(target);
        possessionState.setEnabled(true);

        screen.goToScreen(IPlayerScreenController.SCREEN_POSSESSION_ID);
    }
}
