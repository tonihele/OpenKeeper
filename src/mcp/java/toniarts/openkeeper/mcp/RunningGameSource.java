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
package toniarts.openkeeper.mcp;

import com.simsilica.es.EntityData;
import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import toniarts.openkeeper.game.controller.EventLog;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.KeeperActions;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.RoomPlacementValidator;
import toniarts.openkeeper.game.state.loop.GameLoopManager;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;

/**
 * The game that runs in the GUI as a {@link WorldSource}. It reads the server side of the game, without the fog of
 * war. Reading is done through {@link GameLoopManager#readConsistent}, which holds the game loops between two
 * frames, so it must not be called from the render thread.
 * <p>
 * The flags of the level are compared on every read, the log gets a "flag" event for a change it sees, with the
 * time of the read. The attacks on the keeper's things are looked at on every read too ({@link AttackWatcher}: the
 * {@code attack} events), so a level_wait sees them tick by tick. The other events come from the {@link EventLog},
 * which the bridge feeds.
 */
public final class RunningGameSource implements WorldSource, Vigil.Watched {

    /** How long an action may take to be processed by the game logic, in milliseconds */
    static final long ACTION_TIMEOUT_MILLIS = 10_000;

    /**
     * How long a wait for the game lasts at a time, in milliseconds. Between two waits the source looks whether the
     * game was paused or has ended, so that a call does not wait for its timeout for something that can't happen
     */
    static final long WAIT_SLICE_MILLIS = 250;

    /** How a wait for the game ended */
    private enum Waited {
        /** The game did what was waited for */
        DONE,
        /** The game is paused, it runs nothing */
        PAUSED,
        /** The game has ended */
        STOPPED,
        /** The game did not do it in time */
        TIMEOUT
    }

    /** Waits for the game to count a latch down, the clock of the game loops. Tests put their tick harness here */
    @FunctionalInterface
    interface Waiter {

        /**
         * @param latch the latch the game counts down at the start of its next tick
         * @param millis the most to wait
         * @return whether the latch is down. A waiter that returns {@code false} long before the time is up has
         * given up, it is not asked again (a thread that was interrupted, a game that can't tick any more)
         */
        boolean await(CountDownLatch latch, long millis);
    }

    private final GameLoopManager loop;
    private final EventLog log;
    private final IGameController game;
    private final GameSessionClientService session;
    private final Waiter waiter;
    private final KeeperActions actions;
    private final CameraControl camera;
    private final PauseControl pause;
    private final int[] flags = new int[LevelWorld.FLAGS];
    private boolean flagsRead;
    private final AttackWatcher attacks;
    private volatile Runnable resultListener;
    private final Vigil vigil;
    private final Steering steering = new Steering();
    private final StandingOrders standingOrders = new StandingOrders();
    /** Cancels what the click in progress has queued, see {@link #settle} */
    private AtomicBoolean cancellation;

    /**
     * A source that can only read
     *
     * @param loop the loops of the running game
     * @param log the event log of the game, see {@link #newLog}
     */
    public RunningGameSource(GameLoopManager loop, EventLog log) {
        this(loop, log, null);
    }

    /**
     * @param loop the loops of the running game
     * @param log the event log of the game, see {@link #newLog}
     * @param session the client's session of the game: the keeper acts through it, as a click of the player does
     */
    public RunningGameSource(GameLoopManager loop, EventLog log, GameSessionClientService session) {
        this(loop, log, session, RunningGameSource::awaitLatch);
    }

    /**
     * @param loop the loops of the running game
     * @param log the event log of the game, see {@link #newLog}
     * @param session the client's session of the game: the keeper acts through it, as a click of the player does
     * @param camera the camera of the player, {@code null} if the game has none
     */
    public RunningGameSource(GameLoopManager loop, EventLog log, GameSessionClientService session, CameraControl camera) {
        this(loop, log, session, RunningGameSource::awaitLatch, camera);
    }

    RunningGameSource(GameLoopManager loop, EventLog log, GameSessionClientService session, Waiter waiter) {
        this(loop, log, session, waiter, null);
    }

    RunningGameSource(GameLoopManager loop, EventLog log, GameSessionClientService session, Waiter waiter, CameraControl camera) {
        this(loop, log, session, waiter, camera, (PauseControl) null);
    }

    RunningGameSource(GameLoopManager loop, EventLog log, GameSessionClientService session, Waiter waiter, CameraControl camera,
            PauseControl pause) {
        this.pause = pause;
        this.camera = camera;
        this.loop = loop;
        this.log = log;
        this.session = session;
        this.waiter = waiter;
        this.game = loop.getGameController();
        this.actions = new KeeperActions(this, clicks(), this::settle);
        this.attacks = new AttackWatcher(this, log, LevelWorld.KEEPER);
        this.vigil = new Vigil(this);
    }

    /**
     * Waits for the game to count the latch down, in slices. A paused or ended game never does, so it is looked
     * for between the slices and the wait ends at once, not with its timeout
     */
    private Waited await(CountDownLatch latch, long timeoutMillis) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (true) {
            if (latch.getCount() == 0) {
                return Waited.DONE;
            }
            if (loop.isStopped()) {
                return Waited.STOPPED;
            }
            long left = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (left <= 0) {
                return Waited.TIMEOUT;
            }
            long slice = Math.min(left, WAIT_SLICE_MILLIS);
            long begin = System.nanoTime();
            if (waiter.await(latch, slice)) {
                return Waited.DONE;
            }
            if (loop.isStopped()) {
                return Waited.STOPPED;
            }
            if (loop.isPaused()) {
                return Waited.PAUSED;
            }
            if (System.nanoTime() - begin < TimeUnit.MILLISECONDS.toNanos(slice) / 2) {
                return Waited.TIMEOUT;
            }
        }
    }

    static boolean awaitLatch(CountDownLatch latch, long millis) {
        try {
            return latch.await(millis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * An event log that stamps the events with the time of a running game
     *
     * @param loop the loops of the running game
     * @param texts the texts of the game
     * @return the log
     */
    public static EventLog newLog(GameLoopManager loop, EventLog.Texts texts) {
        IGameController game = loop.getGameController();
        IKwdFile level = game.getLevelInfo().getLevelData();
        float ticksPerSecond = level.getGameLevel().getTicksPerSec();
        return new EventLog(level, texts, () -> game.getGameTimer().getGameTime(),
                () -> Math.round(game.getGameTimer().getGameTime() * ticksPerSecond));
    }

    @Override
    public Steering steering() {
        return steering;
    }

    @Override
    public StandingOrders standingOrders() {
        return standingOrders;
    }

    @Override
    public Vigil vigil() {
        return vigil;
    }

    @Override
    public CameraControl camera() {
        return camera;
    }

    /**
     * @param loop the loops of the running game
     * @param log the event log of the game, see {@link #newLog}
     * @param session the client's session of the game: the keeper acts through it, as a click of the player does
     * @param camera the camera of the player, {@code null} if the game has none
     * @param pause the pause of the player, {@code null} if the game has none
     */
    public RunningGameSource(GameLoopManager loop, EventLog log, GameSessionClientService session, CameraControl camera,
            PauseControl pause) {
        this(loop, log, session, RunningGameSource::awaitLatch, camera, pause);
    }

    @Override
    public PauseControl pauseControl() {
        return pause;
    }

    @Override
    public boolean paused() {
        return loop.isPaused();
    }

    @Override
    public <T> T read(Supplier<T> reader) {
        return loop.readConsistent(() -> {
            logFlagChanges();
            attacks.poll();
            vigil.poll();
            return reader.get();
        });
    }

    private void logFlagChanges() {
        for (int i = 0; i < flags.length; i++) {
            int value = game.getLevelInfo().getFlag(i);
            if (flagsRead && value != flags[i]) {
                log.log("flag", i + " = " + value + " (was " + flags[i] + ")");
            }
            flags[i] = value;
        }
        flagsRead = true;
    }

    @Override
    public String name() {
        return level().getGameLevel().getName();
    }

    @Override
    public double time() {
        return game.getGameTimer().getGameTime();
    }

    @Override
    public long ticks() {
        return Math.round(time() * level().getGameLevel().getTicksPerSec());
    }

    @Override
    public int width() {
        return level().getMap().getWidth();
    }

    @Override
    public int height() {
        return level().getMap().getHeight();
    }

    @Override
    public IKwdFile level() {
        return game.getLevelInfo().getLevelData();
    }

    @Override
    public IGameController game() {
        return game;
    }

    @Override
    public IMapController map() {
        return game.getGameWorldController().getMapController();
    }

    @Override
    public EntityData entityData() {
        return loop.getServerEntityData();
    }

    @Override
    public Map<String, String> errors() {
        return Map.of();
    }

    @Override
    public Map<Integer, Integer> flags() {
        Map<Integer, Integer> result = new LinkedHashMap<>();
        for (int i = 0; i < LevelWorld.FLAGS; i++) {
            int value = game.getLevelInfo().getFlag(i);
            if (value != 0) {
                result.put(i, value);
            }
        }
        return result;
    }

    @Override
    public List<LevelWorld.Event> events(long after, Set<String> kinds) {
        List<LevelWorld.Event> events = log.events(after, kinds);
        if (events.stream().anyMatch(event -> "end".equals(event.type()))) {
            resultDelivered();
        }
        return events;
    }

    /**
     * Sets what happens when a client has been given the ended result of the level
     *
     * @param listener called on the thread of the tool, {@code null} for nothing
     */
    public void onResultDelivered(Runnable listener) {
        this.resultListener = listener;
    }

    @Override
    public void resultDelivered() {
        Runnable listener = resultListener;
        if (listener != null) {
            listener.run();
        }
    }

    @Override
    public long lastEvent() {
        return log.lastEvent();
    }

    // ---------------------------------------------------------------- the keeper's actions
    /** The clicks of the keeper go to the server through the session, as a click of the player does */
    private KeeperActions.Clicks clicks() {
        return new KeeperActions.Clicks() {
            @Override
            public void selectTiles(Vector2f start, Vector2f end, boolean select) {
                send(() -> session.selectTiles(start, end, select));
            }

            @Override
            public void build(Vector2f start, Vector2f end, short roomId) {
                send(() -> session.build(start, end, roomId));
            }

            @Override
            public void pickUp(EntityId entity) {
                send(() -> session.pickUp(entity));
            }

            @Override
            public void drop(EntityId entity, Point tile, Vector2f coordinates) {
                send(() -> session.drop(entity, tile, coordinates, null));
            }

            @Override
            public void dropOn(EntityId entity, Point tile, Vector2f coordinates, EntityId target) {
                send(() -> session.drop(entity, tile, coordinates, target));
            }

            @Override
            public void getGold(int amount) {
                send(() -> session.getGold(amount));
            }

            @Override
            public void castSpell(short keeperSpellId, EntityId target, Point tile, Vector2f position) {
                send(() -> session.castKeeperSpell(keeperSpellId, target, tile, position));
            }

            @Override
            public void cancelCallToArms() {
                send(session::cancelCallToArms);
            }

            @Override
            public void slap(EntityId entity) {
                send(() -> session.interact(entity));
            }

            @Override
            public void interact(EntityId entity) {
                send(() -> session.interact(entity));
            }

            @Override
            public void placeDoor(short doorId, Point tile) {
                send(() -> session.placeDoor(doorId, tile));
            }

            @Override
            public void placeTrap(short trapId, Point tile) {
                send(() -> session.placeTrap(trapId, tile));
            }

            @Override
            public void sell(Vector2f start, Vector2f end) {
                send(() -> session.sell(start, end));
            }
        };
    }

    /** Sends a click so that what it queues in the game can be cancelled, see {@link #settle} */
    private void send(Runnable click) {
        AtomicBoolean cancelled = new AtomicBoolean();
        cancellation = cancelled;
        loop.sendCancellable(cancelled, click);
    }

    @Override
    public String refusal() {
        if (session == null) {
            return "this source can only read the game";
        }
        if (loop.isStopped()) {
            return "the game has ended (or the level was left), there is nothing to act on";
        }
        return loop.isPaused() ? "the game is paused: call level_resume first, actions (and waiting) are refused while it is paused" : null;
    }

    /**
     * Returns when the game logic has run what the keeper's click queued: a marker queued behind it runs in the
     * same drain at the start of the next tick, a paused game never runs it. When it does not come (the game was
     * paused after the click, or is too slow), the click is cancelled: it is still in the queue, but does nothing
     * when the game runs it, so a tool that failed is not done later behind the back of its caller
     */
    private void settle() {
        AtomicBoolean cancelled = cancellation;
        cancellation = null;
        CountDownLatch done = new CountDownLatch(1);
        loop.runPlayerAction(done::countDown);
        Waited waited = await(done, ACTION_TIMEOUT_MILLIS);
        if (waited == Waited.DONE) {
            return;
        }
        if (cancelled != null) {
            cancelled.set(true);
        }
        throw new LevelWorld.LevelException(switch (waited) {
            case PAUSED ->
                "the game did not process the action, it was paused: the action was cancelled, it will not run when the game goes on";
            case STOPPED ->
                "the game did not process the action, it has ended (or the level was left)";
            default ->
                "the game did not process the action in " + ACTION_TIMEOUT_MILLIS / 1000
                + " s, is it paused? The action was cancelled, it will not run later";
        });
    }

    @Override
    public int tagTiles(int x1, int y1, int x2, int y2, boolean tag) {
        return actions.tagTiles(x1, y1, x2, y2, tag);
    }

    @Override
    public RoomPlacementValidator.Result buildRoom(short roomId, int x1, int y1, int x2, int y2) {
        return actions.buildRoom(roomId, x1, y1, x2, y2);
    }

    @Override
    public String pickUp(EntityId creature) {
        return actions.pickUp(creature);
    }

    @Override
    public String drop(EntityId creature, int x, int y) {
        return actions.drop(creature, x, y);
    }

    @Override
    public String pickUpRefusal(EntityId creature) {
        return actions.pickUpRefusal(creature);
    }

    @Override
    public String dropTileRefusal(EntityId creature, int x, int y) {
        return actions.dropTileRefusal(creature, x, y);
    }

    @Override
    public KeeperActions.Dismissal dismiss(EntityId creature, KeeperActions.Loss where) {
        return actions.dismiss(creature, where);
    }

    @Override
    public String dropGold(EntityId target, Point at, int amount) {
        return actions.dropGold(target, at, amount);
    }

    @Override
    public String dropChicken(EntityId target, Point at) {
        return actions.dropChicken(target, at);
    }

    @Override
    public String openBox(EntityId box) {
        return actions.openBox(box);
    }

    @Override
    public String useBox(EntityId box, EntityId target) {
        return actions.useBox(box, target);
    }

    @Override
    public String callToArms(int x, int y) {
        return actions.callToArms(x, y);
    }

    @Override
    public String cancelCallToArms() {
        return actions.cancelCallToArms();
    }

    @Override
    public String slap(EntityId creature) {
        return actions.slap(creature);
    }

    @Override
    public String castSpell(short spellId, EntityId target, int x, int y) {
        return actions.castSpell(spellId, target, x, y);
    }

    @Override
    public String placeDoor(short doorId, int x, int y) {
        return actions.placeDoor(doorId, x, y);
    }

    @Override
    public String placeTrap(short trapId, int x, int y) {
        return actions.placeTrap(trapId, x, y);
    }

    @Override
    public KeeperActions.Lock lockDoor(int x, int y, boolean locked) {
        return actions.lockDoor(x, y, locked);
    }

    @Override
    public KeeperActions.Intake prisonIntake(int x, int y, boolean open) {
        return actions.prisonIntake(x, y, open);
    }

    @Override
    public KeeperActions.Sale sell(int x1, int y1, int x2, int y2) {
        return actions.sell(x1, y1, x2, y2);
    }

    @Override
    public void logEvent(String type, String text, Map<String, Object> fields) {
        log.log(type, text, fields);
    }

    /** A player action that queues itself again: the game drains its queue once a tick */
    @Override
    public void eachTick(BooleanSupplier ticker) {
        loop.runPlayerAction(new Runnable() {
            @Override
            public void run() {
                if (!loop.isStopped() && ticker.getAsBoolean()) {
                    loop.runPlayerAction(this);
                }
            }
        });
    }

    /**
     * One tick at a time: a marker is queued for the start of the next logic tick and awaited. The ticks are
     * counted in game time, not in markers, so a tick that the game ran on its own is counted too
     */
    @Override
    public Advanced advance(long ticks, BooleanSupplier until, long timeoutMillis) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        long start = read(this::ticks);
        long done = 0;
        String reason = Advanced.TICKS;
        while (done < ticks) {
            if (loop.isStopped()) {
                reason = Advanced.STOPPED;
                break;
            }
            if (read(until::getAsBoolean)) {
                reason = Advanced.CONDITION;
                break;
            }
            if (loop.isPaused()) {
                reason = Advanced.PAUSED;
                break;
            }
            long left = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (left <= 0) {
                reason = Advanced.TIMEOUT;
                break;
            }
            CountDownLatch tick = new CountDownLatch(1);
            loop.runPlayerAction(tick::countDown);
            Waited waited = await(tick, left);
            if (waited != Waited.DONE) {
                reason = switch (waited) {
                    case PAUSED ->
                        Advanced.PAUSED;
                    case STOPPED ->
                        Advanced.STOPPED;
                    default ->
                        Advanced.TIMEOUT;
                };
                break;
            }
            done = read(this::ticks) - start;
        }
        if (!reason.equals(Advanced.CONDITION) && read(until::getAsBoolean)) {
            reason = Advanced.CONDITION;
        }
        return new Advanced(done, reason);
    }
}
