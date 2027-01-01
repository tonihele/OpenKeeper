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
import com.jme3.network.Client;
import com.jme3.network.Message;
import com.jme3.network.MessageListener;
import com.jme3.network.service.AbstractClientService;
import com.jme3.network.service.ClientServiceManager;
import com.jme3.network.service.rmi.RmiClientService;
import com.jme3.util.SafeArrayList;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.client.EntityDataClientService;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.network.NetworkConstants;
import toniarts.openkeeper.game.network.message.GameLoadProgressData;
import toniarts.openkeeper.game.network.message.HeartbeatMessage;
import toniarts.openkeeper.game.state.CheatState;
import toniarts.openkeeper.game.state.session.GameSession;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.game.state.session.GameSessionListener;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.ClientEntityData;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Client side service for the game lobby services
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class GameClientService extends AbstractClientService
        implements GameSessionClientService {

    private static final Logger logger = System.getLogger(GameClientService.class.getName());

    private RmiClientService rmiService;
    private GameSession delegate;
    private EntityData entityData;
    private final PeerTimeoutSystem peerTimeouts = new PeerTimeoutSystem();
    private EntityId host;
    private ScheduledExecutorService peerWatcher;

    private final GameSessionCallback sessionCallback = new GameSessionCallback();
    private final SafeArrayList<GameSessionListener> listeners = new SafeArrayList<>(GameSessionListener.class);

    @Override
    public void loadComplete() {
        getDelegate().loadComplete();
    }

    @Override
    public void loadStatus(float progress) {

        // By UDP messages
        //getDelegate().loadStatus(progress);
        getClient().send(new GameLoadProgressData((short) 0, progress));
    }

    @Override
    public void addGameSessionListener(GameSessionListener l) {
        listeners.add(l);
    }

    @Override
    public void removeGameSessionListener(GameSessionListener l) {
        listeners.remove(l);
    }

    @Override
    protected void onInitialize(ClientServiceManager s) {
        logger.log(Level.DEBUG, "onInitialize({0})", s);
        this.rmiService = getService(RmiClientService.class);
        if (rmiService == null) {
            throw new RuntimeException("GameClientService requires RMI service");
        }
        logger.log(Level.DEBUG, "Sharing session callback.");
        rmiService.share(NetworkConstants.GAME_CHANNEL, sessionCallback, GameSessionListener.class);

        // Listen for the streaming messages
//        s.getService(StreamingClientService.class).addListener(GameHostedService.MessageType.GAME_DATA.ordinal(), (StreamedMessageListener<GameData>) (GameData data) -> {
//
//            logger.log(Level.FINEST, "onGameDataLoaded({0})", new Object[]{data});
//            for (GameSessionListener l : listeners.getArray()) {
//                l.onGameDataLoaded(data.getPlayers(), data.getMapData());
//            }
//
//        });

        // Listen for other client progresses
        getClient().addMessageListener(new ClientMessageListener());
    }

    /**
     * Called during connection setup once the server-side services have been
     * initialized for this connection and any shared objects, etc. should be
     * available.
     */
    @Override
    public void start() {
        logger.log(Level.DEBUG, "start()");
        super.start();

        // Own thread, level loading blocks the main thread for a long time
        host = peerTimeouts.register(nowMs());
        peerWatcher = Executors.newSingleThreadScheduledExecutor((Runnable r) -> new Thread(r, "HostWatcher"));
        peerWatcher.scheduleWithFixedDelay(this::checkHost, NetworkConstants.HEARTBEAT_INTERVAL_MS,
                NetworkConstants.HEARTBEAT_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    @Override
    public void terminate(ClientServiceManager serviceManager) {
        if (peerWatcher != null) {
            peerWatcher.shutdownNow();
        }
        super.terminate(serviceManager);
    }

    /**
     * Sends the keep-alive and leaves the game if the host has been silent too
     * long (DKII.EXE 0x522FA0). Closing the client ends the game through the
     * normal disconnect handling.
     */
    private void checkHost() {
        try {
            getClient().send(new HeartbeatMessage());
            if (!peerTimeouts.expired(nowMs(), NetworkConstants.PEER_TIMEOUT_MS).isEmpty()) {
                logger.log(Level.INFO, "No word from the host for over {0} ms, leaving", NetworkConstants.PEER_TIMEOUT_MS);
                peerWatcher.shutdown();
                getClient().close();
            }
        } catch (RuntimeException ex) {
            logger.log(Level.ERROR, "Failed to check the host", ex);
        }
    }

    private static long nowMs() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
    }

    private GameSession getDelegate() {
        // We look up the delegate lazily to make the service more
        // flexible.  This way we don't have to know anything about the
        // connection lifecycle and can simply report an error if the
        // game is doing something screwy.
        if (delegate == null) {
            // Look it up
            GameSession session = rmiService.getRemoteObject(GameSession.class);
            logger.log(Level.DEBUG, "delegate:{0}", session);
            if (session == null) {
                throw new RuntimeException("No game session found");
            }

            // The connection may be lost while we are still in the level, the commands go nowhere then
            delegate = (GameSession) Proxy.newProxyInstance(GameSession.class.getClassLoader(), new Class<?>[]{GameSession.class},
                    (proxy, method, args) -> getClient().isConnected() ? method.invoke(session, args) : null);
        }
        return delegate;
    }

    @Override
    public void selectTiles(Vector2f start, Vector2f end, boolean select) {
        getDelegate().selectTiles(start, end, select);
    }

    @Override
    public void build(Vector2f start, Vector2f end, short roomId) {
        getDelegate().build(start, end, roomId);
    }

    @Override
    public void sell(Vector2f start, Vector2f end) {
        getDelegate().sell(start, end);
    }

    @Override
    public void markReady() {
        getDelegate().markReady();
    }

    @Override
    public EntityData getEntityData() {

        // Only what the client already has, it never waits for the server
        if (entityData == null) {
            entityData = new ClientEntityData(getService(EntityDataClientService.class).getEntityData());
        }
        return entityData;
    }

    @Override
    public void interact(EntityId entity) {
        getDelegate().interact(entity);
    }

    @Override
    public void pickUp(EntityId entity) {
        getDelegate().pickUp(entity);
    }

    @Override
    public void drop(EntityId entity, Point tile, Vector2f coordinates, EntityId dropOnEntity) {
        getDelegate().drop(entity, tile, coordinates, dropOnEntity);
    }

    @Override
    public void getGold(int amount) {
        getDelegate().getGold(amount);
    }

    @Override
    public void giveGold(short receiverId, int amount) {
        getDelegate().giveGold(receiverId, amount);
    }

    @Override
    public void cancelCallToArms() {
        getDelegate().cancelCallToArms();
    }

    @Override
    public void transitionEnd() {
        getDelegate().transitionEnd();
    }

    @Override
    public void pauseGame() {
        getDelegate().pauseGame();
    }

    @Override
    public void resumeGame() {
        getDelegate().resumeGame();
    }

    @Override
    public void exitGame() {
        getDelegate().exitGame();
    }

    @Override
    public void triggerCheat(CheatState.CheatType cheat) {
        getDelegate().triggerCheat(cheat);
    }

    @Override
    public void triggerSpawnCreatureCheat(short creatureId, int level, int amount) {
        getDelegate().triggerSpawnCreatureCheat(creatureId, level, amount);
    }

    @Override
    public void triggerAddGoldCheat(int amount) {
        getDelegate().triggerAddGoldCheat(amount);
    }

    @Override
    public void triggerAddManaCheat(int amount) {
        getDelegate().triggerAddManaCheat(amount);
    }

    @Override
    public void giveMana(short receiverId, int amount) {
        getDelegate().giveMana(receiverId, amount);
    }

    @Override
    public void setPossessedMovement(Vector2f direction, float rotation, float pitch, byte speedMode) {
        getDelegate().setPossessedMovement(direction, rotation, pitch, speedMode);
    }

    @Override
    public void setPossessedAttack(boolean attacking, int spell) {
        getDelegate().setPossessedAttack(attacking, spell);
    }

    @Override
    public void endPossession() {
        getDelegate().endPossession();
    }

    @Override
    public void castKeeperSpell(short keeperSpellId, EntityId target, Point tile, Vector2f position) {
        getDelegate().castKeeperSpell(keeperSpellId, target, tile, position);
    }

    @Override
    public void placeDoor(short doorId, Point tile) {
        getDelegate().placeDoor(doorId, tile);
    }

    @Override
    public void placeTrap(short trapId, Point tile) {
        getDelegate().placeTrap(trapId, tile);
    }

    private final class ClientMessageListener implements MessageListener<Client> {

        public ClientMessageListener() {
        }

        @Override
        public void messageReceived(Client source, Message message) {

            // Any message counts as hearing from the host
            if (host != null) {
                peerTimeouts.heard(host, nowMs());
            }
            if (message instanceof GameLoadProgressData data) {
                logger.log(Level.TRACE, "onLoadStatusUpdate({0},{1})", new Object[]{data.getProgress(), data.getKeeperId()});
                for (GameSessionListener l : listeners.getArray()) {
                    l.onLoadStatusUpdate(data.getProgress(), data.getKeeperId());
                }
            }
        }
    }

    /**
     * Shared with the server over RMI so that it can notify us about account
     * related stuff.
     */
    private final class GameSessionCallback implements GameSessionListener {

        @Override
        public void onGameDataLoaded(Collection<Keeper> players) {

            // This is dealt with streaming
            logger.log(Level.TRACE, "onGameDataLoaded({0})", new Object[]{players});
            for (GameSessionListener l : listeners) {
                l.onGameDataLoaded(players);
            }
        }

        @Override
        public void onGameStarted() {
            logger.log(Level.TRACE, "onGameStarted()");
            for (GameSessionListener l : listeners.getArray()) {
                l.onGameStarted();
            }
        }

        @Override
        public void onLoadComplete(short keeperId) {
            logger.log(Level.TRACE, "onLoadComplete({0})", new Object[]{keeperId});
            for (GameSessionListener l : listeners.getArray()) {
                l.onLoadComplete(keeperId);
            }
        }

        @Override
        public void onLoadStatusUpdate(float progress, short keeperId) {
//            logger.log(Level.FINEST, "onLoadStatusUpdate({0},{1})", new Object[]{progress, keeperId});
//            for (GameSessionListener l : listeners.getArray()) {
//                l.onLoadStatusUpdate(progress, keeperId);
//            }
        }

        @Override
        public void onTilesChange(List<Point> updatedTiles) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onTilesChange(updatedTiles);
            }
        }

        @Override
        public void onGoldChange(short keeperId, int gold) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onGoldChange(keeperId, gold);
            }
        }

        @Override
        public void onManaChange(short keeperId, int mana, int manaLoose, int manaGain) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onManaChange(keeperId, mana, manaLoose, manaGain);
            }
        }

        @Override
        public void onBuild(short keeperId, List<Point> tiles) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onBuild(keeperId, tiles);
            }
        }

        @Override
        public void onSold(short keeperId, List<Point> tiles) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onSold(keeperId, tiles);
            }
        }

        @Override
        public void onGamePaused() {
            for (GameSessionListener l : listeners.getArray()) {
                l.onGamePaused();
            }
        }

        @Override
        public void onGameResumed() {
            for (GameSessionListener l : listeners.getArray()) {
                l.onGameResumed();
            }
        }

        @Override
        public void onSetWidescreen(boolean enable) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onSetWidescreen(enable);
            }
        }

        @Override
        public void onSetSystemMessages(boolean enabled) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onSetSystemMessages(enabled);
            }
        }

        @Override
        public void onGameEnded(boolean win) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onGameEnded(win);
            }
        }

        @Override
        public void onEffect(int effectId, EntityId entity, int controlPointId, Vector3f position, float yaw) {
            for (GameSessionListener listener : listeners.getArray()) {
                listener.onEffect(effectId, entity, controlPointId, position, yaw);
            }
        }

        @Override
        public void onEvent(GameEventType type, GameEvent.ThingFlag subjectKind, int subjectId, GameEvent.ThingFlag targetKind, int targetId, EntityId entity, Point position) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onEvent(type, subjectKind, subjectId, targetKind, targetId, entity, position);
            }
        }

        @Override
        public void onPlaySpeech(int speechId, boolean showText, boolean introduction, int pathId) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onPlaySpeech(speechId, showText, introduction, pathId);
            }
        }

        @Override
        public void onDoTransition(short pathId, Vector3f start) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onDoTransition(pathId, start);
            }
        }

        @Override
        public void onFlashButton(TriggerAction.MakeType buttonType, short targetId, TriggerAction.ButtonType targetButtonType, boolean enabled, int time) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onFlashButton(buttonType, targetId, targetButtonType, enabled, time);
            }
        }

        @Override
        public void onRotateViewAroundPoint(Vector3f point, boolean relative, int angle, int time) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onRotateViewAroundPoint(point, relative, angle, time);
            }
        }

        @Override
        public void onShowMessage(int textId) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onShowMessage(textId);
            }
        }

        @Override
        public void onShowMentorMessage(int speechId, Vector3f position) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onShowMentorMessage(speechId, position);
            }
        }

        @Override
        public void onGoldGiven(short giverId, short receiverId, int amount) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onGoldGiven(giverId, receiverId, amount);
            }
        }

        @Override
        public void onZoomViewToPoint(Vector3f point) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onZoomViewToPoint(point);
            }
        }

        @Override
        public void onManaGiven(short giverId, short receiverId, int amount) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onManaGiven(giverId, receiverId, amount);
            }
        }

        @Override
        public void onTileFlash(List<Point> points, boolean enabled, short keeperId) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onTileFlash(points, enabled, keeperId);
            }
        }

        @Override
        public void onTilesReveal(List<Point> points, boolean explore, short keeperId) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onTilesReveal(points, explore, keeperId);
            }
        }

        @Override
        public void onSightOfEvil(Point centre, int radius, int durationTicks, short keeperId) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onSightOfEvil(centre, radius, durationTicks, keeperId);
            }
        }

        @Override
        public void onFogOfWarDisabled(short keeperId) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onFogOfWarDisabled(keeperId);
            }
        }

        @Override
        public void onFogOfWarReset(short keeperId) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onFogOfWarReset(keeperId);
            }
        }

        @Override
        public void onZoomViewToEntity(EntityId entityId) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onZoomViewToEntity(entityId);
            }
        }

        @Override
        public void onShowUnitFlower(EntityId entityId, int interval) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onShowUnitFlower(entityId, interval);
            }
        }

        @Override
        public void onEntityAdded(short keeperId, ResearchableEntity researchableEntity) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onEntityAdded(keeperId, researchableEntity);
            }
        }

        @Override
        public void onEntityRemoved(short keeperId, ResearchableEntity researchableEntity) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onEntityRemoved(keeperId, researchableEntity);
            }
        }

        @Override
        public void onResearchStatusChanged(short keeperId, ResearchableEntity researchableEntity) {
            for (GameSessionListener l : listeners.getArray()) {
                l.onResearchStatusChanged(keeperId, researchableEntity);
            }
        }

        @Override
        public void setPossession(EntityId target) {
            for (GameSessionListener l : listeners.getArray()) {
                l.setPossession(target);
            }
        }
    }
}
