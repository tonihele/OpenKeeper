/*
 * Copyright (C) 2014-2017 OpenKeeper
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
import com.jme3.app.state.AppState;
import com.jme3.app.state.AppStateManager;
import com.jme3.math.Vector3f;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.event.EventBus;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.cinematics.Cinematic;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.PortalCreatureLimit;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.PlayerController;
import toniarts.openkeeper.game.data.CampaignLevel;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.data.ResearchableType;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.game.event.ClientEvents;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.GeneratedEffect;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.map.IRoomsInformation;
import toniarts.openkeeper.game.sound.MentorType;
import toniarts.openkeeper.game.state.loading.IPlayerLoadingProgress;
import toniarts.openkeeper.game.state.loading.MultiplayerLoadingState;
import toniarts.openkeeper.game.state.loading.SingleBarLoadingState;
import toniarts.openkeeper.game.state.lobby.ClientInfo;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.game.state.session.GameSessionListener;
import toniarts.openkeeper.gui.nifty.message.SystemMessageTarget;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.AssetUtils;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.PlayerEntityViewState;
import toniarts.openkeeper.view.PlayerMapViewState;
import toniarts.openkeeper.view.SystemMessageState;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;
import toniarts.openkeeper.view.minimap.FullscreenMapState;
import toniarts.openkeeper.view.minimap.MinimapPanelState;
import toniarts.openkeeper.view.text.GuardPostCounter;
import toniarts.openkeeper.view.text.TextParser;
import toniarts.openkeeper.view.text.TextParserService;

import javax.annotation.Nullable;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The game client state
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class GameClientState extends AbstractPauseAwareState {

    private static final Logger logger = System.getLogger(GameClientState.class.getName());

    private final Main app;

    private AppStateManager stateManager;

    private final IKwdFile kwdFile;

    private final Map<Short, Keeper> players = new TreeMap<>();
    private final Map<Short, IPlayerController> playerControllers = new TreeMap<>();
    private final Object loadingObject = new Object();
    private volatile boolean gameStarted = false;

    private final Short playerId;
    private final boolean multiplayer;
    private final List<ClientInfo> clientInfos;
    private final Map<Short, String> networkPlayerNames;
    private IPlayerLoadingProgress loadingState;
    private final GameSessionClientService gameClientService;
    private final GameSessionListenerImpl gameSessionListener = new GameSessionListenerImpl();
    private IMapInformation mapInformation;
    private IFogOfWarInformation fogOfWarInformation;
    private PlayerState playerState;
    @Nullable
    private final CampaignLevel campaignLevel;

    private PlayerMapViewState playerMapViewState;
    private AmbienceState ambienceState;
    private RoomSoundState roomSoundState;
    private volatile EntityId possessedCreature;
    private PlayerEntityViewState playerModelViewState;
    private MinimapPanelState minimapPanelState;
    private FullscreenMapState fullscreenMapState;
    private MusicLevelState musicLevelState;
    private EffectManagerState effectManagerState;
    private VictoryFireworksState victoryFireworksState;
    private TextParser textParser;
    private volatile boolean systemMessagesEnabled = true;
    private GuardPostCounter guardPostCounter;
    private volatile EntitySet portalLimits;

    /**
     * Single use game states
     *
     * @param level the level to load
     * @param playerId our player ID
     * @param players players participating in this game
     * @param gameClientService client services
     * @param app the main application
     * @param campaignLevel the campaign level, or {@code null} for non-campaign
     */
    public GameClientState(IKwdFile level, Short playerId, List<ClientInfo> players, GameSessionClientService gameClientService, Main app, @Nullable CampaignLevel campaignLevel) {
        this.kwdFile = level;
        this.gameClientService = gameClientService;
        this.playerId = playerId;
        this.app = (Main) app;
        this.campaignLevel = campaignLevel;
        this.clientInfos = List.copyOf(players);

        // Set multiplayer
        int humanPlayers = 0;
        for (ClientInfo clientInfo : players) {
            if (!clientInfo.getKeeper().isAi()) {
                humanPlayers++;
                if (humanPlayers > 1) {
                    break;
                }
            }
        }
        multiplayer = (humanPlayers > 1);

        // Cache the network names, only used in multiplayer
        Map<Short, String> names = new HashMap<>();
        if (multiplayer) {
            for (ClientInfo clientInfo : players) {
                if (clientInfo.getKeeper() != null && clientInfo.getName() != null && !clientInfo.getName().isBlank()) {
                    names.putIfAbsent(clientInfo.getKeeper().getId(), clientInfo.getName());
                }
            }
        }
        this.networkPlayerNames = Map.copyOf(names);

        // Create the loading state
        loadingState = createLoadingState(app);

        // Add the listener
        gameClientService.addGameSessionListener(gameSessionListener);

        // Tell that we are ready to start receiving game data
        gameClientService.markReady();
    }

    @Override
    public void initialize(final AppStateManager stateManager, final Application app) {
        this.stateManager = stateManager;

        // Attach the loading state finally
        if (!gameStarted) {
            synchronized (loadingObject) {
                if (!gameStarted) {
                    stateManager.attach(loadingState);
                }
            }
        }
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
    }

    private void detachRelatedAppStates() {
        if (ambienceState != null) {
            stateManager.detach(ambienceState);
            ambienceState = null;
        }
        if (roomSoundState != null) {
            stateManager.detach(roomSoundState);
            roomSoundState = null;
        }
        stateManager.detach(minimapPanelState);
        stateManager.detach(fullscreenMapState);
        if (victoryFireworksState != null) {
            stateManager.detach(victoryFireworksState);
            victoryFireworksState = null;
        }
        stateManager.detach(effectManagerState);
        stateManager.detach(guardPostCounter);
        stateManager.detach(playerModelViewState);
        stateManager.detach(playerMapViewState);
        stateManager.detach(playerState);
        if (musicLevelState != null) {
            stateManager.detach(musicLevelState);
        }
    }

    /**
     * If you are getting rid of the game state, use this so that all the
     * related states are detached on the same render loop. Otherwise the app
     * might crash.
     */
    public void detach() {

        // A camera path would play on over the main menu. cleanup() comes here again, by then the menu may play its own
        Cinematic cameraPath = stateManager.getState(Cinematic.class);
        if (cameraPath != null && playerState != null) {
            cameraPath.stop();
        }

        // If we are stuck loading
        synchronized (loadingObject) {
            loadingObject.notifyAll();
        }

        // The lines still waiting belong to this level
        SoundState soundState = stateManager.getState(SoundState.class);
        if (soundState != null) {
            soundState.clearSpeechQueue();
        }

        stateManager.detach(this);
        detachRelatedAppStates();

        playerState = null;
        playerMapViewState = null;
        playerModelViewState = null;
        minimapPanelState = null;
        fullscreenMapState = null;
        musicLevelState = null;
        effectManagerState = null;
    }

    @Override
    public void update(float tpf) {
        if (portalLimits != null && portalLimits.applyChanges()) {
            copyPortalLimits(portalLimits.getAddedEntities());
            copyPortalLimits(portalLimits.getChangedEntities());
        }
    }

    /**
     * Gather the keeper stats the server keeps in the entities to our keepers
     */
    private void copyPortalLimits(Collection<Entity> entities) {
        for (Entity entity : entities) {
            Keeper keeper = getPlayer(entity.get(Owner.class).ownerId);
            if (keeper != null) {
                PortalCreatureLimit limit = entity.get(PortalCreatureLimit.class);
                keeper.setPortalCreatures(limit.attracted, limit.capacity);
            }
        }
    }

    @Override
    public void cleanup() {
        if (portalLimits != null) {
            portalLimits.release();
        }

        // Signal our exit & close all the connections
        gameClientService.exitGame();

        // If we host the game, it ends with us
        GameServerState gameServerState = stateManager.getState(GameServerState.class);
        if (gameServerState != null) {
            stateManager.detach(gameServerState);
        }
        ConnectionState cs = stateManager.getState(ConnectionState.class);
        if (cs != null) {
            cs.disconnect();
        }

        // Detach
        detach();

        super.cleanup();
    }

    @Override
    public boolean isPauseable() {
        return true;
    }

    /**
     * The name to show for a player: the network name in multiplayer,
     * otherwise "Keeper n"
     */
    public String getPlayerName(Keeper keeper) {
        return networkPlayerNames.getOrDefault(keeper.getId(), "Keeper " + (keeper.getId() - Player.KEEPER1_ID + 1));
    }

    public boolean isMultiplayer() {
        return multiplayer;
    }

    private IPlayerLoadingProgress createLoadingState(Main app) {

        // Create the appropriate loading screen
        IPlayerLoadingProgress loader;
        if (isMultiplayer()) {
            loader = new MultiplayerLoadingState(app, "Multiplayer") {

                @Override
                public void onLoad() {
                    onGameLoad();
                }

                @Override
                public void onLoadComplete() {
                    onGameLoadComplete();
                }
            };
        } else {
            loader = new SingleBarLoadingState(app, "Singleplayer") {

                @Override
                public void onLoad() {
                    onGameLoad();
                }

                @Override
                public void onLoadComplete() {
                    onGameLoadComplete();
                }
            };
        }
        return loader;
    }

    private void onGameLoadComplete() {

        // Set initialized
        GameClientState.this.initialized = true;

        // Set the processors
        GameClientState.this.app.setViewProcessors();
    }

    /**
     * The map could not be built. We are on the render thread. Give up the
     * game, the loading would never finish, and return to the main menu.
     */
    private void onMapLoadFailed() {
        logger.log(Level.ERROR, "Leaving the game, the map failed to load");

        // Drop the loading screen, detaching this also releases the partially
        // built states and closes the connections
        if (loadingState != null) {
            stateManager.detach(loadingState);
            loadingState = null;
        }
        detach();

        MainMenuState mainMenuState = stateManager.getState(MainMenuState.class);
        if (mainMenuState != null) {
            mainMenuState.setEnabled(true);
        }
    }

    private void onGameLoad() {
        try {

            // The game is actually loaded elsewhere but for the visuals we need this
            if (!gameStarted) {
                synchronized (loadingObject) {
                    if (!gameStarted) {
                        loadingObject.wait();
                    }
                }
            }

        } catch (Exception e) {
            logger.log(Level.ERROR, "Failed to load the game!", e);
        }
    }

    /**
     * Get the level raw data file
     *
     * @return the KWD
     */
    public IKwdFile getLevelData() {
        return kwdFile;
    }

    public Keeper getPlayer(short playerId) {
        return players.get(playerId);
    }

    public Keeper getPlayer() {
        return players.get(playerId);
    }

    public Collection<Keeper> getPlayers() {
        return players.values();
    }

    public IPlayerController getPlayerController(short playerId) {
        return playerControllers.get(playerId);
    }

    /**
     * Get level variable value
     *
     * @param variable the variable type
     * @return variable value
     */
    public float getLevelVariable(Variable.MiscVariable.MiscType variable) {
        // TODO: player is able to change these, so need a wrapper and store these to GameState
        return kwdFile.getVariables().get(variable).getValue();
    }

    private Set<Short> getGuardPostTrapIds() {
        return kwdFile.getTraps().stream()
                .filter(trap -> trap.getFlags().contains(Trap.TrapFlag.GUARD_POST))
                .map(Trap::getTrapId)
                .collect(Collectors.toSet());
    }

    /**
     * Gets a text parser that can fill up the parameters in translations
     *
     * @return a text parser
     */
    public TextParser getTextParser() {
        return textParser;
    }

    /**
     * Are the automatic system messages (enemy sighted and such) shown. The
     * level script can turn them off, the scripted speeches and texts are
     * shown regardless. Every level starts with them on.
     *
     * @return true if the system messages are shown
     */
    public boolean isSystemMessagesEnabled() {
        return systemMessagesEnabled;
    }

    private final class GameSessionListenerImpl implements GameSessionListener {

        private final Object mapDataLoadingObject = new Object();
        private volatile boolean mapDataLoaded = false;
        private volatile boolean mapDataLoadFailed = false;

        @Override
        public void onGameDataLoaded(Collection<Keeper> players) {

            // This might take awhile, don't block
            Thread loadingThread = new Thread(() -> {
                AssetUtils.prewarmAssets(kwdFile, app.getAssetManager(), app);
                for (Keeper keeper : players) {
                    keeper.setPlayer(kwdFile.getPlayer(keeper.getId()));
                    GameClientState.this.players.put(keeper.getId(), keeper);
                    GameClientState.this.playerControllers.put(keeper.getId(), new PlayerController(kwdFile, keeper, kwdFile.getImp(), gameClientService.getEntityData(), kwdFile.getVariables()));
                }
                EntitySet limits = gameClientService.getEntityData().getEntities(Owner.class, PortalCreatureLimit.class);
                copyPortalLimits(limits);
                portalLimits = limits;

                // Create player state
                playerState = new PlayerState(playerId, kwdFile, gameClientService.getEntityData(), false, app, campaignLevel);

                playerMapViewState = new PlayerMapViewState(app, kwdFile, app.getAssetManager(), players, gameClientService.getEntityData(), playerId,
                        true, // Built, but hidden until the viewer possesses a creature
                        new PlayerMapViewState.ILoadCompleteNotifier() {

                            @Override
                            public void onLoadComplete() {
                                synchronized (mapDataLoadingObject) {
                                    mapDataLoaded = true;
                                    mapDataLoadingObject.notifyAll();
                                }
                            }

                            @Override
                            public void onLoadFailed(Throwable cause) {
                                synchronized (mapDataLoadingObject) {
                                    mapDataLoadFailed = true;
                                    mapDataLoadingObject.notifyAll();
                                }
                                onMapLoadFailed();
                            }
                        }, (entityId) -> {
                            app.enqueue(() -> {
                                SystemMessageState systemMessageState = stateManager.getState(SystemMessageState.class);
                                if (systemMessageState != null && isSystemMessagesEnabled()) {
                                    systemMessageState.addMessage(SystemMessageState.MessageType.FIGHT, "Enemy creature sighted!",
                                            SystemMessageTarget.ofEntity(entityId));
                                }
                            });
                        }) {

                    private float lastProgress = 0;

                    @Override
                    protected void updateProgress(float progress) {

                        // Update ourselves
                        onLoadStatusUpdate(progress, playerId);

                        if (progress - lastProgress >= 0.01f) {
                            gameClientService.loadStatus(progress);
                            lastProgress = progress;
                        }
                    }
                };
                mapInformation = playerMapViewState.getMapInformation();
                fogOfWarInformation = playerMapViewState.getFogOfWarInformation();
                textParser = new TextParserService(mapInformation, playerMapViewState.getRoomsInformation());
                playerModelViewState = new PlayerEntityViewState(kwdFile, app.getAssetManager(), gameClientService.getEntityData(), playerId, textParser, app.getRootNode(), mapInformation.getMapData(), fogOfWarInformation);
                playerModelViewState.setUnfinishedExtras(Main.getUserSettings().getBoolean(Settings.Setting.UNFINISHED_EXTRAS));
                guardPostCounter = new GuardPostCounter(gameClientService.getEntityData(), playerId,
                        trapId -> kwdFile.getTrapById(trapId).getFlags().contains(Trap.TrapFlag.GUARD_POST));
                textParser.getRoomTextParser().setPatrolRouteCounter(owner -> guardPostCounter.getAsInt());
                textParser.getCreatureTextParser().setLevel(kwdFile.getGameLevel().getTextTableId());
                playerMapViewState.addFogOfWarTilesDirtyListener(playerModelViewState::onTilesDirty);
                minimapPanelState = new MinimapPanelState(app, mapInformation, fogOfWarInformation, playerMapViewState.getRoomsInformation(),
                        gameClientService.getEntityData(), GameClientState.this.players.get(playerId),
                        getLevelVariable(Variable.MiscVariable.MiscType.DUNGEON_HEART_REPORTING_DISTANCE_TILES),
                        getGuardPostTrapIds(),
                        getLevelVariable(Variable.MiscVariable.MiscType.GUARD_POST_REPORTING_DISTANCE_TILES),
                        getLevelVariable(Variable.MiscVariable.MiscType.GUARD_ROOM_REPORTING_DISTANCE_TILES));
                effectManagerState = new EffectManagerState(kwdFile, app.getAssetManager());
                fullscreenMapState = new FullscreenMapState(app, mapInformation, fogOfWarInformation, playerMapViewState.getRoomsInformation(),
                        gameClientService.getEntityData(), kwdFile, GameClientState.this.players.values(), GameClientState.this::getPlayerName);

                // Attach the states
                List<AppState> states = List.of(
                        playerState,
                        playerMapViewState,
                        playerModelViewState,
                        minimapPanelState,
                        fullscreenMapState,
                        effectManagerState,
                        guardPostCounter
                );
                stateManager.attachAll(states);

                // Wait until loaded
                if (!mapDataLoaded) {
                    synchronized (mapDataLoadingObject) {
                        while (!mapDataLoaded && !mapDataLoadFailed) {
                            try {
                                mapDataLoadingObject.wait();
                            } catch (InterruptedException ex) {
                                logger.log(Level.ERROR, "Map data loading interrupted!", ex);
                                break;
                            }
                        }
                        if (mapDataLoadFailed) {
                            return;
                        }
                    }
                }

                // Wait until all states are attached
                while(!states.stream().allMatch(AppState::isInitialized)) {
                    try {
                        Thread.sleep(50);
                    } catch (InterruptedException ex) {
                        logger.log(Level.ERROR, "Waiting for states init interrupted!", ex);
                        break;
                    }
                }

                // Loaded up, send our ready signal on the next frame to ensure all the states are attached
                app.enqueue(() -> {

                    // Prewarm the whole scene
                    app.getRenderManager().preloadScene(app.getRootNode());

                    // Signal our readiness
                    gameClientService.loadComplete();
                });

            }, "GameDataClientLoader");
            loadingThread.start();
        }

        @Override
        public void onLoadComplete(short keeperId) {
            loadingState.setProgress(1f, keeperId);
        }

        @Override
        public void onLoadStatusUpdate(float progress, short keeperId) {
            loadingState.setProgress(progress, keeperId);
        }

        @Override
        public void onGameStarted() {

            // Release loading state from memory
            loadingState = null;

            SoundState soundState = stateManager.getState(SoundState.class);
            soundState.setKwdFile(kwdFile);
            soundState.setEnabled(true);
            soundState.startLevelBackground();

            app.enqueue(() -> {
                musicLevelState = new MusicLevelState(gameClientService.getEntityData(), players.get(playerId), kwdFile);
                stateManager.attach(musicLevelState);
                playerState.setEnabled(true);

                // The background sounds of the level
                if (playerMapViewState != null) {
                    ambienceState = new AmbienceState(kwdFile, playerMapViewState,
                            stateManager.getState(SoundState.class).getMusicLevel()::getIntensity);
                    stateManager.attach(ambienceState);
                }

                roomSoundState = new RoomSoundState(gameClientService.getEntityData(), kwdFile);
                stateManager.attach(roomSoundState);

                // Release the lock and enter to the game phase
                synchronized (loadingObject) {
                    gameStarted = true;
                    loadingObject.notifyAll();
                }
            });
        }

        @Override
        public void onTilesChange(List<Point> updatedTiles) {
            PlayerMapViewState mapViewState = playerMapViewState;
            if (mapViewState != null) {
                mapViewState.onTilesChange(updatedTiles);
            }
        }

        @Override
        public void onTilesReveal(List<Point> points, boolean explore, short keeperId) {
            PlayerMapViewState mapViewState = playerMapViewState;
            if (mapViewState != null) {
                mapViewState.onTilesReveal(points, explore, keeperId);
            }
        }

        @Override
        public void onSightOfEvil(Point centre, int radius, int durationTicks, short keeperId) {
            playerMapViewState.onSightOfEvil(centre, radius, durationTicks, keeperId);
        }

        @Override
        public void onFogOfWarDisabled(short keeperId) {
            PlayerMapViewState mapViewState = playerMapViewState;
            if (mapViewState != null) {
                mapViewState.onFogOfWarDisabled(keeperId);
            }
        }

        @Override
        public void onFogOfWarReset(short keeperId) {
            PlayerMapViewState mapViewState = playerMapViewState;
            if (mapViewState != null) {
                mapViewState.onFogOfWarReset(keeperId);
            }
        }

        @Override
        public void onGoldChange(short keeperId, int gold) {
            getPlayer(keeperId).setGold(gold);

            // FIXME: See in what thread we are
            if (playerState != null && playerState.getPlayerId() == keeperId) {
                app.enqueue(() -> {
                    playerState.onGoldChange(keeperId, gold);
                });
            }
        }

        @Override
        public void onManaChange(short keeperId, int mana, int manaLoose, int manaGain) {
            Keeper keeper = getPlayer(keeperId);
            keeper.setMana(mana);
            keeper.setManaGain(manaGain);
            keeper.setManaLoose(manaLoose);

            // FIXME: See in what thread we are
            if (playerState != null && playerState.getPlayerId() == keeperId) {
                app.enqueue(() -> {
                    playerState.onManaChange(keeperId, mana, manaLoose, manaGain);
                });
            }
        }

        @Override
        public void onBuild(short keeperId, List<Point> tiles) {
            PlayerMapViewState mapViewState = playerMapViewState;
            if (mapViewState != null) {
                mapViewState.onBuild(keeperId, tiles);
            }
        }

        @Override
        public void onSold(short keeperId, List<Point> tiles) {
            PlayerMapViewState mapViewState = playerMapViewState;
            if (mapViewState != null) {
                mapViewState.onSold(keeperId, tiles);
            }
        }

        @Override
        public void onGamePaused() {
            app.enqueue(() -> {
                playerState.onPaused(true);
            });
        }

        @Override
        public void onGameResumed() {
            app.enqueue(() -> {
                playerState.onPaused(false);
            });
        }

        @Override
        public void onSetWidescreen(boolean enable) {
            app.enqueue(() -> playerState.setWideScreen(enable));
        }

        @Override
        public void onSetSystemMessages(boolean enabled) {
            systemMessagesEnabled = enabled;
        }

        @Override
        public void onGameEnded(boolean win) {
            app.enqueue(() -> {
                if (playerState != null) {
                    boolean possessing = possessedCreature != null;
                    playerState.endPossession();
                    if (win && victoryFireworksState == null) {
                        victoryFireworksState = VictoryFireworksState.start(stateManager, GameClientState.this,
                                gameClientService, playerMapViewState, effectManagerState, campaignLevel,
                                possessing);
                    }
                    playerState.endGame(win);
                }
            });
        }

        @Override
        public void onEffect(int effectId, EntityId entity, int controlPointId, Vector3f position, float yaw) {
            EventBus.publish(ClientEvents.GENERATED_EFFECT, new GeneratedEffect(effectId, position, yaw, entity, controlPointId));
        }

        @Override
        public void onEvent(GameEventType type, GameEvent.ThingFlag subjectKind, int subjectId, GameEvent.ThingFlag targetKind, int targetId, EntityId entity, Point position) {
            GameEvent event = new GameEvent(type, subjectKind, subjectId, targetKind, targetId, entity, position);
            logger.log(Level.DEBUG, "Event {0} at {1}", event.type, event.position);
            // We are called from the game loops' threads (or the network), the listeners are view code
            app.enqueue(() -> EventBus.publish(ClientEvents.GAME_EVENT, event));
        }

        @Override
        public void onPlaySpeech(int speechId, boolean showText, boolean introduction, int pathId) {

            // TODO: Refactor these, we don't maybe want this logic here, borderline visuals
            stateManager.getState(SoundState.class).attachLevelSpeech(speechId, () -> {
                SystemMessageState.addMessageIfAttached(stateManager, SystemMessageState.MessageType.INFO, String.format("${level.%d}", speechId - 1));
                if (showText && playerState != null) {
                    playerState.setText(speechId, introduction, pathId);
                }
            });
        }

        @Override
        public void onDoTransition(short pathId, Vector3f start) {

            // Called from the game logic thread, the camera and the scene belong to the render thread
            Vector3f startPoint = start.clone();
            app.enqueue(() -> playerState.startTransition(pathId, startPoint, gameClientService::transitionEnd));
        }

        @Override
        public void onFlashButton(TriggerAction.MakeType buttonType, short targetId, TriggerAction.ButtonType targetButtonType, boolean enabled, int time) {
            app.enqueue(() -> playerState.flashButton(buttonType, targetId, targetButtonType, enabled, time));
        }

        @Override
        public void onRotateViewAroundPoint(Vector3f point, boolean relative, int angle, int time) {

            // Called from the game logic thread, the camera belongs to the render thread
            Vector3f center = point.clone();
            app.enqueue(() -> playerState.rotateViewAroundPoint(center, relative, angle, time));
        }

        @Override
        public void onShowMessage(int textId) {
            app.enqueue(() -> playerState.showMessage(textId));
        }

        @Override
        public void onGoldGiven(short giverId, short receiverId, int amount) {
            // The "you gave" and "you received" messages come with the UI
        }

        @Override
        public void onShowMentorMessage(int speechId, Vector3f position) {
            app.enqueue(() -> {
                SystemMessageState systemMessageState = stateManager.getState(SystemMessageState.class);
                if (systemMessageState == null || !systemMessageState.isEnabled()) {
                    return;
                }
                systemMessageState.addMessage(SystemMessageState.MessageType.FIGHT, String.format("${speech.%d}", speechId - 1),
                        SystemMessageTarget.ofPosition(position));
                for (MentorType speech : MentorType.values()) {
                    if (speech.getId() == speechId) {
                        stateManager.getState(SoundState.class).attachMentorSpeech(speech, null);
                        break;
                    }
                }
            });
        }

        @Override
        public void onZoomViewToPoint(Vector3f point) {

            // Called from the game logic thread, the camera belongs to the render thread
            Vector3f target = point.clone();
            app.enqueue(() -> playerState.zoomToPoint(target));
        }

        @Override
        public void onManaGiven(short giverId, short receiverId, int amount) {
            // The "you gave" and "you received" messages come with the UI
        }

        @Override
        public void onTileFlash(List<Point> points, boolean enabled, short keeperId) {

            // The list may be the server's own, it is read later on the render thread
            List<Point> flashed = List.copyOf(points);
            app.enqueue(() -> {
                PlayerMapViewState mapViewState = playerMapViewState;
                if (mapViewState != null) {
                    mapViewState.onTileFlash(flashed, enabled, keeperId);
                }
            });
        }

        @Override
        public void onZoomViewToEntity(EntityId entityId) {
            app.enqueue(() -> playerState.zoomToEntity(entityId, true));
        }

        @Override
        public void onShowUnitFlower(EntityId entityId, int interval) {
            app.enqueue(() -> playerModelViewState.showUnitFlower(entityId, interval));
        }

        @Override
        public void onEntityAdded(short keeperId, ResearchableEntity researchableEntity) {
            setResearchableEntity(keeperId, researchableEntity, () -> {
                playerState.onEntityAdded(keeperId, researchableEntity);
                });
        }

        private void setResearchableEntity(short keeperId, ResearchableEntity researchableEntity, Runnable notifier) {

            // The HUD reads the lists on the render thread, so they are changed there as well
            app.enqueue(() -> {
                Keeper keeper = getPlayer(keeperId);
                setResearchableEntity(researchableEntity, getResearchableEntitiesList(keeper, researchableEntity));

                if (notifier != null && playerState != null && playerState.getPlayerId() == keeperId) {
                    notifier.run();
                }
            });
        }

        @Override
        public void onEntityRemoved(short keeperId, ResearchableEntity researchableEntity) {
            setResearchableEntity(keeperId, researchableEntity, () -> {
                playerState.onEntityRemoved(keeperId, researchableEntity);
                });
        }

        @Override
        public void onResearchStatusChanged(short keeperId, ResearchableEntity researchableEntity) {
            setResearchableEntity(keeperId, researchableEntity, () -> {
                playerState.onResearchStatusChanged(keeperId, researchableEntity);
                });
        }

        private List<ResearchableEntity> getResearchableEntitiesList(Keeper keeper, ResearchableEntity researchableEntity) {
            List<ResearchableEntity> researchableEntities = null;
            switch (researchableEntity.getResearchableType()) {
                case SPELL: {
                    researchableEntities = keeper.getAvailableSpells();
                    break;
                }
                case DOOR: {
                    researchableEntities = keeper.getAvailableDoors();
                    break;
                }
                case ROOM: {
                    researchableEntities = keeper.getAvailableRooms();
                    break;
                }
                case TRAP: {
                    researchableEntities = keeper.getAvailableTraps();
                    break;
                }
            }

            return researchableEntities;
        }

        private <T extends ResearchableEntity> void setResearchableEntity(T researchableEntity, List<T> researchableEntities) {
            int index = Collections.binarySearch(researchableEntities, researchableEntity, (ResearchableEntity o1, ResearchableEntity o2) -> {
                return getResearchableEntityType(kwdFile, o1.getResearchableType(), o1.getId()).compareTo(getResearchableEntityType(kwdFile, o2.getResearchableType(), o2.getId()));
            });
            if (index < 0) {
                researchableEntities.add(~index, researchableEntity);
            } else if (index >= 0) {
                researchableEntities.set(index, researchableEntity);
            }
        }

        private Comparable getResearchableEntityType(IKwdFile kwdFile, ResearchableType researchableType, short typeId) {
            switch (researchableType) {
                case DOOR: {
                    return kwdFile.getDoorById(typeId);
                }
                case ROOM: {
                    return kwdFile.getRoomById(typeId);
                }
                case SPELL: {
                    return kwdFile.getKeeperSpellById(typeId);
                }
                case TRAP: {
                    return kwdFile.getTrapById(typeId);
                }
            }

            return null;
        }

        @Override
        public void setPossession(EntityId target) {
            // Runs on the network thread; PlayerState applies the possession
            // (including the fog-of-war bypass) on the render thread
            playerState.setPossession(target);
            if (ambienceState != null) {
                ambienceState.setPossessing(target != null);
            }
        }
    }

    /**
     * Gets the entity view state of this game. Look this up instead of asking
     * the state manager by class, the main menu's entity view state is a
     * {@link PlayerEntityViewState} too and may be found first.
     *
     * @return the game's entity view state, {@code null} if not loaded
     */
    public PlayerEntityViewState getEntityViewState() {
        return playerModelViewState;
    }

    public IMapInformation getMapClientService() {
        return mapInformation;
    }

    public IFogOfWarInformation getFogOfWarInformation() {
        return fogOfWarInformation;
    }

    /**
     * Get the rooms information, e.g. the number of rooms a player has
     *
     * @return the rooms information
     */
    public IRoomsInformation<?> getRoomsInformation() {
        return playerMapViewState.getRoomsInformation();
    }

    public MinimapPanelState getMinimapPanelState() {
        return minimapPanelState;
    }

    /**
     * Marks (or unmarks) still-unexplored tiles as locally "looking tagged"
     * while the viewer drags a tag/dig selection over them - see
     * {@link IFogOfWarInformation#isPendingTagged(Point)}.
     */
    public void markPendingTaggedTiles(List<Point> points, boolean tagged) {
        if (playerMapViewState != null) {
            playerMapViewState.markPendingTaggedTiles(points, tagged);
        }
    }

    /**
     * Tells the local fog-of-war module which creature (if any) the viewer is
     * currently possessing, so it can bypass fog for the first-person view
     * and keep exploring the possessed creature's tile
     *
     * @param entityId the possessed creature, or {@code null} if possession has ended
     */
    public void setPossessedCreature(EntityId entityId) {
        possessedCreature = entityId;
        if (playerMapViewState != null) {
            playerMapViewState.setPossessedCreature(entityId);
        }
    }

    /**
     * @return the creature the viewer is currently possessing, or
     * {@code null} if not possessing
     */
    public EntityId getPossessedCreature() {
        return possessedCreature;
    }

    /**
     * Shows or hides the map ceiling, which is only wanted while possessing a
     * creature
     *
     * @param visible show the ceiling
     */
    public void setCeilingVisible(boolean visible) {
        if (playerMapViewState != null) {
            playerMapViewState.setCeilingVisible(visible);
        }
    }

    public GameSessionClientService getGameClientService() {
        return gameClientService;
    }

}
