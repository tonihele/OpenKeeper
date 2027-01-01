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
package toniarts.openkeeper.game.network.game;

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.network.Filters;
import com.jme3.network.HostedConnection;
import com.jme3.network.Message;
import com.jme3.network.MessageListener;
import com.jme3.network.service.AbstractHostedConnectionService;
import com.jme3.network.service.HostedServiceManager;
import com.jme3.network.service.rmi.RmiHostedService;
import com.jme3.network.service.rmi.RmiRegistry;
import com.jme3.util.SafeArrayList;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.server.EntityDataHostedService;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.network.NetworkConstants;
import toniarts.openkeeper.game.network.chat.ChatHostedService;
import toniarts.openkeeper.game.network.message.GameLoadProgressData;
import toniarts.openkeeper.game.network.message.HeartbeatMessage;
import toniarts.openkeeper.game.state.CheatState;
import toniarts.openkeeper.game.state.lobby.ClientInfo;
import toniarts.openkeeper.game.state.session.GameSession;
import toniarts.openkeeper.game.state.session.GameSessionListener;
import toniarts.openkeeper.game.state.session.GameSessionServerService;
import toniarts.openkeeper.game.state.session.GameSessionServiceListener;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.utils.GameLoop;
import toniarts.openkeeper.utils.Point;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Game server hosts lobby service for the game clients.
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class GameHostedService extends AbstractHostedConnectionService implements GameSessionServerService {

    /**
     * Someone is listening on the other end, for that we need a message type
     */
    public enum MessageType {
        GAME_DATA,
        GAME_LOAD_PROGRESS
    }

    private static final Logger logger = System.getLogger(GameHostedService.class.getName());

    private boolean readyToLoad = false;
    private final Object loadLock = new Object();
    private static final String ATTRIBUTE_SESSION = "game.session";
    private final Map<ClientInfo, GameSessionImpl> players = new ConcurrentHashMap<>(4, 0.75f, 5);
    private final Map<HostedConnection, ClientInfo> playersByConnection = new ConcurrentHashMap<>(4, 0.75f, 5);
    private final Map<ClientInfo, Boolean> playersInTransition = new ConcurrentHashMap<>(4, 0.75f, 5);
    private final SafeArrayList<GameSessionServiceListener> serverListeners = new SafeArrayList<>(GameSessionServiceListener.class);
    private RmiHostedService rmiService;
    private ScheduledExecutorService entityUpdater;
    private ScheduledExecutorService peerWatcher;
    private static final String ATTRIBUTE_PEER = "game.peer";
    private final PeerTimeoutSystem peerTimeouts = new PeerTimeoutSystem();

    /**
     * Creates a new lobby service that will use the default reliable channel
     * for reliable communication.
     */
    public GameHostedService() {
        super(false);
    }

    private GameSessionImpl getGameSession(HostedConnection conn) {
        return conn.getAttribute(ATTRIBUTE_SESSION);
    }

    @Override
    protected void onInitialize(HostedServiceManager s) {

        // Grab the RMI service so we can easily use it later
        this.rmiService = getService(RmiHostedService.class);
        if (rmiService == null) {
            throw new RuntimeException(getClass().getName() + " requires an RMI service.");
        }

        // Listen for other client progresses
        getServer().addMessageListener(new ServerMessageListener());

        // Own thread, so a busy logic or render thread cannot starve the keep-alive
        peerWatcher = Executors.newSingleThreadScheduledExecutor((Runnable r) -> new Thread(r, "PeerWatcher"));
        peerWatcher.scheduleWithFixedDelay(this::checkPeers, NetworkConstants.HEARTBEAT_INTERVAL_MS,
                NetworkConstants.HEARTBEAT_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    /**
     * Sends the keep-alive and drops the players that have been silent too
     * long (DKII.EXE 0x522FA0, which dumps the player). Closing the connection
     * makes jME call {@link #stopHostingOnConnection}.
     */
    private void checkPeers() {
        try {
            getServer().broadcast(new HeartbeatMessage());
            List<EntityId> silent = peerTimeouts.expired(nowMs(), NetworkConstants.PEER_TIMEOUT_MS);
            for (HostedConnection conn : getServer().getConnections()) {
                EntityId peer = conn.getAttribute(ATTRIBUTE_PEER);
                if (peer != null && silent.contains(peer)) {
                    logger.log(Level.INFO, "No word from {0} for over {1} ms, dropping", conn, NetworkConstants.PEER_TIMEOUT_MS);
                    conn.close("timeout");
                }
            }
        } catch (RuntimeException ex) {
            logger.log(Level.ERROR, "Failed to check the peers", ex);
        }
    }

    private static long nowMs() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
    }

    @Override
    public void terminate(HostedServiceManager serviceManager) {
        super.terminate(serviceManager);
        if (peerWatcher != null) {
            peerWatcher.shutdownNow();
        }
        if (entityUpdater != null) {
            entityUpdater.shutdownNow();
            try {
                entityUpdater.awaitTermination(1, TimeUnit.MINUTES);
            } catch (InterruptedException ex) {
                logger.log(Level.ERROR, "Failed to wait for the entity updater to shutdown!", ex);
            }
        }
    }

    /**
     * Starts hosting the chat services on the specified connection using a
     * generated player name.
     */
    public void startHostingOnConnection(HostedConnection conn, ClientInfo clientInfo) {
        logger.log(Level.DEBUG, "startHostingOnConnection({0})", conn);

        GameSessionImpl session = new GameSessionImpl(conn, clientInfo);
        conn.setAttribute(ATTRIBUTE_SESSION, session);
        players.put(clientInfo, session);
        playersByConnection.put(conn, clientInfo);
        playersInTransition.put(clientInfo, false);
        conn.setAttribute(ATTRIBUTE_PEER, peerTimeouts.register(nowMs()));

        // Expose the session as an RMI resource to the client
        RmiRegistry rmi = rmiService.getRmiRegistry(conn);
        rmi.share(NetworkConstants.GAME_CHANNEL, session, GameSession.class);
    }

    @Override
    public void startHostingOnConnection(HostedConnection conn) {
        throw new UnsupportedOperationException("You need to supply the clientInfo!");
    }

    @Override
    public void stopHostingOnConnection(HostedConnection conn) {
        logger.log(Level.DEBUG, "stopHostingOnConnection({0})", conn);
        GameSessionImpl player = getGameSession(conn);
        if (player != null) {

            // Then we are still hosting on the connection... it's
            // possible that stopHostingOnConnection() is called more than
            // once for a particular connection since some other game code
            // may call it and it will also be called during connection shutdown.
            conn.setAttribute(ATTRIBUTE_SESSION, null);

            // Remove player session from the active sessions list
            players.remove(player.clientInfo);
            playersByConnection.remove(conn);
            playersInTransition.remove(player.clientInfo);
            EntityId peer = conn.getAttribute(ATTRIBUTE_PEER);
            if (peer != null) {
                conn.setAttribute(ATTRIBUTE_PEER, null);
                peerTimeouts.remove(peer);
            }

            // The others may have been waiting for this player only
            synchronized (loadLock) {
                if (!player.clientInfo.isLoaded() && !players.isEmpty() && isEveryoneLoaded()) {
                    startGame();
                }
            }
        }
    }

    private boolean isEveryoneLoaded() {
        return players.keySet().stream().allMatch(ClientInfo::isLoaded);
    }

    @Override
    public void addGameSessionServiceListener(GameSessionServiceListener l) {
        serverListeners.add(l);
    }

    @Override
    public void removeGameSessionServiceListener(GameSessionServiceListener l) {
        serverListeners.remove(l);
    }

    @Override
    public EntityData getServerEntityData() {
        return getServiceManager().getService(EntityDataHostedService.class).getEntityData();
    }

    @Override
    public void sendGameData(Collection<Keeper> players) {

        // Hmm, for now this, update the entities
        entityUpdater = Executors.newSingleThreadScheduledExecutor((Runnable r) -> new Thread(r, "EntityDataUpdater"));
        entityUpdater.scheduleAtFixedRate(() -> {
            getServiceManager().getService(EntityDataHostedService.class).sendUpdates();
        }, 0, GameLoop.INTERVAL_FPS_60, TimeUnit.NANOSECONDS);

        // The chat needs to know who is allied with whom
        getServiceManager().getService(ChatHostedService.class).setKeepers(players);

        for (GameSessionImpl gameSession : this.players.values()) {
            gameSession.onGameDataLoaded(players);
        }
    }

    @Override
    public void startGame() {
        peerTimeouts.resetAll(nowMs());
        for (GameSessionImpl gameSession : players.values()) {
            gameSession.onGameStarted();
        }

        // Start the simulation
        for (GameSessionServiceListener listener : serverListeners.getArray()) {
            listener.onStartGame();
        }
    }

    @Override
    public void updateTiles(List<Point> updatedTiles) {
        for (GameSessionImpl gameSession : players.values()) {
            gameSession.onTilesChange(updatedTiles);
        }
    }

    @Override
    public void setWidescreen(boolean enable, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onSetWidescreen(enable);
                break;
            }
        }
    }

    @Override
    public void playSpeech(int speechId, boolean showText, boolean introduction, int pathId, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onPlaySpeech(speechId, showText, introduction, pathId);
                break;
            }
        }
    }

    @Override
    public void doTransition(short pathId, Vector3f start, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onDoTransition(pathId, start);
                break;
            }
        }
    }

    @Override
    public void flashButton(TriggerAction.MakeType buttonType, short targetId, TriggerAction.ButtonType targetButtonType, boolean enabled, int time, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onFlashButton(buttonType, targetId, targetButtonType, enabled, time);
                break;
            }
        }
    }

    @Override
    public void rotateViewAroundPoint(Vector3f point, boolean relative, int angle, int time, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onRotateViewAroundPoint(point, relative, angle, time);
                break;
            }
        }
    }

    @Override
    public void showMessage(int textId, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onShowMessage(textId);
                break;
            }
        }
    }

    @Override
    public void showMentorMessage(int speechId, Vector3f position, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onShowMentorMessage(speechId, position);
                break;
            }
        }
    }

    @Override
    public void goldGiven(short giverId, short receiverId, int amount) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            short keeperId = gameSession.getKey().getKeeper().getId();
            if (keeperId == giverId || keeperId == receiverId) {
                gameSession.getValue().onGoldGiven(giverId, receiverId, amount);
            }
        }
    }

    @Override
    public void zoomViewToPoint(Vector3f point, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onZoomViewToPoint(point);
                break;
            }
        }
    }

    @Override
    public void manaGiven(short giverId, short receiverId, int amount) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            short keeperId = gameSession.getKey().getKeeper().getId();
            if (keeperId == giverId || keeperId == receiverId) {
                gameSession.getValue().onManaGiven(giverId, receiverId, amount);
            }
        }
    }

    @Override
    public void zoomViewToEntity(EntityId entityId, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onZoomViewToEntity(entityId);
                break;
            }
        }
    }

    @Override
    public void showUnitFlower(EntityId entityId, int interval, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onShowUnitFlower(entityId, interval);
                break;
            }
        }
    }


    @Override
    public void setGamePaused(boolean paused) {
        for (GameSessionImpl gameSession : players.values()) {
            if (paused) {
                gameSession.onGamePaused();
            } else {
                gameSession.onGameResumed();
            }
        }
    }

    @Override
    public void setSystemMessagesEnabled(boolean enabled) {
        for (GameSessionImpl gameSession : players.values()) {
            gameSession.onSetSystemMessages(enabled);
        }
    }

    @Override
    public void flashTiles(List<Point> points, boolean enabled, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onTileFlash(points, enabled, playerId);
                break;
            }
        }
    }

    @Override
    public void revealTiles(List<Point> points, boolean explore, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onTilesReveal(points, explore, playerId);
                break;
            }
        }
    }

    @Override
    public void revealSightOfEvil(Point centre, int radius, int durationTicks, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onSightOfEvil(centre, radius, durationTicks, playerId);
                break;
            }
        }
    }

    @Override
    public void disableFogOfWar(short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onFogOfWarDisabled(playerId);
                break;
            }
        }
    }

    @Override
    public void resetFogOfWar(short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onFogOfWarReset(playerId);
                break;
            }
        }
    }

    @Override
    public boolean isInTransition() {
        for (boolean inTransition : playersInTransition.values()) {
            if (inTransition) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onGoldChange(short keeperId, int gold) {
        for (GameSessionImpl gameSession : players.values()) {
            gameSession.onGoldChange(keeperId, gold);
        }
    }

    @Override
    public void onManaChange(short keeperId, int mana, int manaLoose, int manaGain) {
        for (GameSessionImpl gameSession : players.values()) {
            gameSession.onManaChange(keeperId, mana, manaLoose, manaGain);
        }
    }

    @Override
    public void onBuild(short keeperId, List<Point> tiles) {
        for (GameSessionImpl gameSession : players.values()) {
            gameSession.onBuild(keeperId, tiles);
        }
    }

    @Override
    public void onSold(short keeperId, List<Point> tiles) {
        for (GameSessionImpl gameSession : players.values()) {
            gameSession.onSold(keeperId, tiles);
        }
    }

    @Override
    public void onEntityAdded(short keeperId, ResearchableEntity researchableEntity) {
        for (GameSessionImpl gameSession : players.values()) {
            gameSession.onEntityAdded(keeperId, researchableEntity);
        }
    }

    @Override
    public void onEntityRemoved(short keeperId, ResearchableEntity researchableEntity) {
        for (GameSessionImpl gameSession : players.values()) {
            gameSession.onEntityRemoved(keeperId, researchableEntity);
        }
    }

    @Override
    public void onResearchStatusChanged(short keeperId, ResearchableEntity researchableEntity) {
        for (GameSessionImpl gameSession : players.values()) {
            gameSession.onResearchStatusChanged(keeperId, researchableEntity);
        }
    }

    @Override
    public void setPossession(EntityId target, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().setPossession(target);
                break;
            }
        }
    }

    @Override
    public void endGame(boolean win, short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onGameEnded(win);
                break;
            }
        }
    }

    @Override
    public void sendEffect(int effectId, EntityId entity, int controlPointId, Vector3f position, float yaw) {
        for (GameSessionImpl gameSession : players.values()) {
            gameSession.onEffect(effectId, entity, controlPointId, position, yaw);
        }
    }

    @Override
    public void sendEvent(GameEventType type, GameEvent.ThingFlag subjectKind, int subjectId, GameEvent.ThingFlag targetKind, int targetId, EntityId entity, Point position, Short playerId) {
        for (Map.Entry<ClientInfo, GameSessionImpl> gameSession : players.entrySet()) {
            if (playerId == null || gameSession.getKey().getKeeper().getId() == playerId) {
                gameSession.getValue().onEvent(type, subjectKind, subjectId, targetKind, targetId, entity, position);
                if (playerId != null) {
                    break;
                }
            }
        }
    }

    private final class ServerMessageListener implements MessageListener<HostedConnection> {

        public ServerMessageListener() {
        }

        @Override
        public void messageReceived(HostedConnection source, Message message) {
            ClientInfo clientInfo = playersByConnection.get(source);

            // Any message counts as hearing from the player
            EntityId peer = source.getAttribute(ATTRIBUTE_PEER);
            if (peer != null) {
                peerTimeouts.heard(peer, nowMs());
            }

            if (message instanceof GameLoadProgressData data) {
                logger.log(Level.TRACE, "onLoadStatus({0},{1})", new Object[]{data.getProgress(), clientInfo.getKeeper().getId()});

                clientInfo.setLoadingProgress(data.getProgress());

                // Send this with UDP messages, otherwise this gets totally blocked and all connections fail
                getServer().broadcast(Filters.notEqualTo(source), new GameLoadProgressData(clientInfo.getKeeper().getId(), data.getProgress()));
            }
        }
    }

    /**
     * The connection-specific 'host' for the GameSession. For convenience this
     * also implements the GameSessionListener. Since the methods don't collide
     * at all it's convenient for our other code not to have to worry about the
     * internal delegate.
     */
    private final class GameSessionImpl implements GameSession, GameSessionListener {

        private final HostedConnection conn;
        private final ClientInfo clientInfo;
        private GameSessionListener callback;

        public GameSessionImpl(HostedConnection conn, ClientInfo clientInfo) {
            this.conn = conn;
            this.clientInfo = clientInfo;

            // Note: at this point we won't be able to look up the callback
            // because we haven't received the client's RMI shared objects yet.
        }

        protected GameSessionListener getCallback() {
            if (callback == null) {
                RmiRegistry rmi = rmiService.getRmiRegistry(conn);
                callback = rmi.getRemoteObject(GameSessionListener.class);
                if (callback == null) {
                    throw new RuntimeException("Unable to locate client callback for GameSessionListener");
                }
            }
            return callback;
        }

        @Override
        public void loadComplete() {
            for (GameSessionImpl gameSession : players.values()) {
                gameSession.onLoadComplete(clientInfo.getKeeper().getId());
            }

            // Start the game if everyone has loaded
            synchronized (loadLock) {
                clientInfo.setLoaded(true);
                if (isEveryoneLoaded()) {
                    startGame();
                }
            }
        }

        @Override
        public void loadStatus(float progress) {
            // This is dealt with messaging
        }

        @Override
        public void onGameDataLoaded(Collection<Keeper> players) {
            getCallback().onGameDataLoaded(new ArrayList<>(players));
        }

        @Override
        public void onGameStarted() {
            getCallback().onGameStarted();
        }

        @Override
        public void onLoadComplete(short keeperId) {
            getCallback().onLoadComplete(keeperId);
        }

        @Override
        public void onLoadStatusUpdate(float progress, short keeperId) {
            getCallback().onLoadStatusUpdate(progress, keeperId);
        }

        @Override
        public void onTilesChange(List<Point> updatedTiles) {
            getCallback().onTilesChange(updatedTiles);
        }

        @Override
        public void markReady() {
            clientInfo.setReadyToLoad(true);

            for (GameSessionImpl gameSession : players.values()) {
                if (!gameSession.clientInfo.isReadyToLoad()) {
                    return;
                }
            }

            // Let the game loader continue
            readyToLoad = true;
            synchronized (loadLock) {
                loadLock.notifyAll();
            }
        }

        @Override
        public void selectTiles(Vector2f start, Vector2f end, boolean select) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onSelectTiles(start, end, select, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void build(Vector2f start, Vector2f end, short roomId) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onBuild(start, end, roomId, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void sell(Vector2f start, Vector2f end) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onSell(start, end, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void interact(EntityId entity) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onInteract(entity, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void pickUp(EntityId entity) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onPickUp(entity, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void drop(EntityId entity, Point tile, Vector2f coordinates, EntityId dropOnEntity) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onDrop(entity, tile, coordinates, dropOnEntity, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void getGold(int amount) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onGetGold(amount, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void giveGold(short receiverId, int amount) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onGiveGold(receiverId, amount, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void cancelCallToArms() {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onCancelCallToArms(clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void transitionEnd() {
            playersInTransition.put(clientInfo, false);
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onTransitionEnd(clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void pauseGame() {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onPauseRequest(clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void resumeGame() {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onResumeRequest(clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void exitGame() {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onExitGame(clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void triggerCheat(CheatState.CheatType cheat) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onCheatTriggered(cheat, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void triggerSpawnCreatureCheat(short creatureId, int level, int amount) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onSpawnCreatureCheatTriggered(creatureId, level, amount, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void triggerAddGoldCheat(int amount) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onAddGoldCheatTriggered(amount, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void triggerAddManaCheat(int amount) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onAddManaCheatTriggered(amount, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void giveMana(short receiverId, int amount) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onGiveMana(receiverId, amount, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void setPossessedMovement(Vector2f direction, float rotation, float pitch, byte speedMode) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onSetPossessedMovement(direction, rotation, pitch, speedMode, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void setPossessedAttack(boolean attacking, int spell) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onSetPossessedAttack(attacking, spell, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void endPossession() {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onEndPossession(clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void castKeeperSpell(short keeperSpellId, EntityId target, Point tile, Vector2f position) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onCastKeeperSpell(keeperSpellId, target, tile, position, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void placeDoor(short doorId, Point tile) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onPlaceDoor(doorId, tile, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public void placeTrap(short trapId, Point tile) {
            for (GameSessionServiceListener listener : serverListeners.getArray()) {
                listener.onPlaceTrap(trapId, tile, clientInfo.getKeeper().getId());
            }
        }

        @Override
        public EntityData getEntityData() {
            return null; // Cached on client...
        }

        @Override
        public void onGoldChange(short keeperId, int gold) {
            getCallback().onGoldChange(keeperId, gold);
        }

        @Override
        public void onManaChange(short keeperId, int mana, int manaLoose, int manaGain) {
            getCallback().onManaChange(keeperId, mana, manaLoose, manaGain);
        }

        @Override
        public void onBuild(short keeperId, List<Point> tiles) {
            getCallback().onBuild(keeperId, tiles);
        }

        @Override
        public void onSold(short keeperId, List<Point> tiles) {
            getCallback().onSold(keeperId, tiles);
        }

        @Override
        public void onGamePaused() {
            getCallback().onGamePaused();
        }

        @Override
        public void onGameResumed() {
            getCallback().onGameResumed();
        }

        @Override
        public void onSetWidescreen(boolean enable) {
            getCallback().onSetWidescreen(enable);
        }

        @Override
        public void onSetSystemMessages(boolean enabled) {
            getCallback().onSetSystemMessages(enabled);
        }

        @Override
        public void onPlaySpeech(int speechId, boolean showText, boolean introduction, int pathId) {
            getCallback().onPlaySpeech(speechId, showText, introduction, pathId);
        }

        @Override
        public void onDoTransition(short pathId, Vector3f start) {
            playersInTransition.put(clientInfo, true);
            getCallback().onDoTransition(pathId, start);
        }

        @Override
        public void onFlashButton(TriggerAction.MakeType buttonType, short targetId, TriggerAction.ButtonType targetButtonType, boolean enabled, int time) {
            getCallback().onFlashButton(buttonType, targetId, targetButtonType, enabled, time);
        }

        @Override
        public void onRotateViewAroundPoint(Vector3f point, boolean relative, int angle, int time) {
            getCallback().onRotateViewAroundPoint(point, relative, angle, time);
        }

        @Override
        public void onShowMessage(int textId) {
            getCallback().onShowMessage(textId);
        }

        @Override
        public void onShowMentorMessage(int speechId, Vector3f position) {
            getCallback().onShowMentorMessage(speechId, position);
        }

        @Override
        public void onGoldGiven(short giverId, short receiverId, int amount) {
            getCallback().onGoldGiven(giverId, receiverId, amount);
        }

        @Override
        public void onZoomViewToPoint(Vector3f point) {
            getCallback().onZoomViewToPoint(point);
        }

        @Override
        public void onManaGiven(short giverId, short receiverId, int amount) {
            getCallback().onManaGiven(giverId, receiverId, amount);
        }

        @Override
        public void onTileFlash(List<Point> points, boolean enabled, short keeperId) {
            getCallback().onTileFlash(points, enabled, keeperId);
        }

        @Override
        public void onTilesReveal(List<Point> points, boolean explore, short keeperId) {
            getCallback().onTilesReveal(points, explore, keeperId);
        }

        @Override
        public void onSightOfEvil(Point centre, int radius, int durationTicks, short keeperId) {
            getCallback().onSightOfEvil(centre, radius, durationTicks, keeperId);
        }

        @Override
        public void onFogOfWarDisabled(short keeperId) {
            getCallback().onFogOfWarDisabled(keeperId);
        }

        @Override
        public void onFogOfWarReset(short keeperId) {
            getCallback().onFogOfWarReset(keeperId);
        }

        @Override
        public void onZoomViewToEntity(EntityId entityId) {
            getCallback().onZoomViewToEntity(entityId);
        }

        @Override
        public void onShowUnitFlower(EntityId entityId, int interval) {
            getCallback().onShowUnitFlower(entityId, interval);
        }

        @Override
        public void onEntityAdded(short keeperId, ResearchableEntity researchableEntity) {
            getCallback().onEntityAdded(keeperId, researchableEntity);
        }

        @Override
        public void onEntityRemoved(short keeperId, ResearchableEntity researchableEntity) {
            getCallback().onEntityRemoved(keeperId, researchableEntity);
        }

        @Override
        public void onResearchStatusChanged(short keeperId, ResearchableEntity researchableEntity) {
            getCallback().onResearchStatusChanged(keeperId, researchableEntity);
        }

        @Override
        public void setPossession(EntityId target) {
            getCallback().setPossession(target);
        }

        @Override
        public void onGameEnded(boolean win) {
            getCallback().onGameEnded(win);
        }

        @Override
        public void onEffect(int effectId, EntityId entity, int controlPointId, Vector3f position, float yaw) {
            getCallback().onEffect(effectId, entity, controlPointId, position, yaw);
        }

        @Override
        public void onEvent(GameEventType type, GameEvent.ThingFlag subjectKind, int subjectId, GameEvent.ThingFlag targetKind, int targetId, EntityId entity, Point position) {
            getCallback().onEvent(type, subjectKind, subjectId, targetKind, targetId, entity, position);
        }

    }
}
