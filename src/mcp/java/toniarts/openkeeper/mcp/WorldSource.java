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
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.KeeperActions;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.RoomPlacementValidator;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.task.ITaskManager;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * What the read tools of a real level ({@link LevelReadTools}) need to know about a game. The variants are the
 * headless {@link LevelWorld} and the game that runs in the GUI ({@link RunningGameSource}).
 * <p>
 * Everything is read inside {@link #read}, which makes the state consistent: the headless world is only changed
 * by its caller, the running game is held between two frames of its loops.
 */
public interface WorldSource {

    /**
     * Runs a reader on a consistent state of the game. The reader copies what it needs, the state may change when
     * it returns. A running game is held while it runs, so keep it short
     *
     * @param <T> the type of the result
     * @param reader reads the game
     * @return what the reader returns
     */
    <T> T read(Supplier<T> reader);

    /** The name of the level */
    String name();

    /** The game time in seconds */
    double time();

    /** The logic ticks that have run */
    long ticks();

    /** The logic ticks of a game second at the normal speed */
    default float ticksPerSecond() {
        return level().getGameLevel().getTicksPerSec();
    }

    int width();

    int height();

    IKwdFile level();

    IGameController game();

    IMapController map();

    /** The server side entities, read only inside {@link #read} */
    EntityData entityData();

    /** The errors the game logic threw, by source */
    Map<String, String> errors();

    /** The flags of the level that are not 0 */
    Map<Integer, Integer> flags();

    /** The creatures the MCP has possessed in this game */
    Steering steering();

    /** Puts an entry into the event log of the game, for level_events and level_wait */
    void logEvent(String type, String text, Map<String, Object> fields);

    /** The standing orders of this game */
    StandingOrders standingOrders();

    /**
     * The camera of the player
     *
     * @return the camera, {@code null} if the game has none: the headless world
     */
    default CameraControl camera() {
        return null;
    }

    /**
     * The pause of the game
     *
     * @return the control of the pause, {@code null} if the game has none: the headless world only runs when it is stepped
     */
    default PauseControl pauseControl() {
        return null;
    }

    /** Whether the game is paused, it runs no tick then. The headless world is never paused */
    default boolean paused() {
        return false;
    }

    /** The creature entities, by id */
    default List<EntityId> creatures() {
        List<EntityId> result = new ArrayList<>(entityData().findEntities(null, CreatureComponent.class));
        result.sort(Comparator.comparingLong(EntityId::getId));
        return result;
    }

    /** The owner of an entity, -1 if it has none */
    default short ownerOf(EntityId entity) {
        Owner owner = entityData().getComponent(entity, Owner.class);
        return owner == null ? -1 : owner.ownerId;
    }

    /** The tile an entity stands on, {@code null} if it has no place (in the hand) */
    default Point tileOf(EntityId entity) {
        Position position = entityData().getComponent(entity, Position.class);
        return position == null ? null : WorldUtils.vectorToPoint(position.position);
    }

    /** Whether a creature is in the keeper's hand */
    default boolean inHand(EntityId creature) {
        return entityData().getComponent(creature, InHand.class) != null;
    }

    /** The task manager of the game: the queues of open tasks, read only inside {@link #read} */
    default ITaskManager taskManager() {
        return game().getTaskManager();
    }

    /** The controller of a creature, the game's own: its position, its task and what it can reach */
    default ICreatureController creatureController(EntityId creature) {
        return game().getGameWorldController().getCreaturesController().createController(creature);
    }

    /**
     * The events and sound entries with a number above {@code after}, oldest first
     *
     * @param after the number of the last event the caller knows
     * @param kinds the event types to keep, {@code null} for all but the sound entries
     * @return the events
     */
    List<LevelWorld.Event> events(long after, Set<String> kinds);

    /** The number of the last event, 0 if there was none */
    long lastEvent();

    /**
     * Tells that a client was given the ended result of the level (level_status with result.ended, or the end
     * event). The game then no longer has to stay up for it, see docs/mcp-world.md. Nothing for sources that are
     * not a running game.
     */
    default void resultDelivered() {
    }

    // ---------------------------------------------------------------- the keeper's actions
    /**
     * Why the keeper can't act now
     *
     * @return the reason, {@code null} if actions are possible. A running game that is paused runs no player
     * action, so it refuses them instead of queueing them
     */
    default String refusal() {
        return null;
    }

    /** The rooms that can be built, by id */
    default List<Room> buildableRooms() {
        return level().getRooms().stream().filter(r -> r.getFlags().contains(Room.RoomFlag.BUILDABLE))
                .sorted(Comparator.comparingInt(Room::getRoomId)).toList();
    }

    /**
     * Tags or untags a rectangle of tiles for digging, see {@link KeeperActions#tagTiles}
     *
     * @return the number of tiles of the rectangle that are tagged afterwards
     */
    int tagTiles(int x1, int y1, int x2, int y2, boolean tag);

    /**
     * Builds a room, see {@link KeeperActions#buildRoom}
     *
     * @return what the game's validator says: why the room can't be built there, or the tiles that were ordered
     */
    RoomPlacementValidator.Result buildRoom(short roomId, int x1, int y1, int x2, int y2);

    /**
     * Picks a creature up with the keeper's hand, see {@link KeeperActions#pickUp}
     *
     * @return why it can't be picked up, {@code null} if it is in the hand now
     */
    String pickUp(EntityId creature);

    /**
     * Drops a creature from the hand, see {@link KeeperActions#drop}
     *
     * @return why it can't be dropped, {@code null} if it was
     */
    String drop(EntityId creature, int x, int y);

    /** What {@link #pickUp} refuses before it asks the game, see {@link KeeperActions#pickUpRefusal} */
    String pickUpRefusal(EntityId creature);

    /** Why {@link #drop} would refuse the tile, asked before the pick-up, see {@link KeeperActions#dropTileRefusal} */
    String dropTileRefusal(EntityId creature, int x, int y);

    /**
     * Drops a creature where it is gone for good, see {@link KeeperActions#dismiss}
     */
    KeeperActions.Dismissal dismiss(EntityId creature, KeeperActions.Loss where);

    /**
     * Gold from the hand on a creature (its pay) or a tile, see {@link KeeperActions#dropGold}
     *
     * @return why it can't be done, {@code null} if it was
     */
    String dropGold(EntityId target, Point at, int amount);

    /**
     * A chicken from the hand on a creature or a tile, see {@link KeeperActions#dropChicken}
     *
     * @return why it can't be done, {@code null} if it was
     */
    String dropChicken(EntityId target, Point at);

    /**
     * Opens a mystery box that works at once, see {@link KeeperActions#openBox}
     *
     * @return why it can't be opened, {@code null} if it was
     */
    String openBox(EntityId box);

    /**
     * Uses a box of the hand on a creature, see {@link KeeperActions#useBox}
     *
     * @return why it can't be used, {@code null} if it was
     */
    String useBox(EntityId box, EntityId target);

    /**
     * Sets the Call to Arms on a tile, or moves it there, see {@link KeeperActions#callToArms(int, int)}
     *
     * @return why it can't be cast, {@code null} if it was
     */
    String callToArms(int x, int y);

    /**
     * Takes the Call to Arms down, see {@link KeeperActions#cancelCallToArms()}
     *
     * @return why it can't be taken down, {@code null} if it goes down
     */
    String cancelCallToArms();

    /**
     * Slaps a creature of the keeper, see {@link KeeperActions#slap}
     *
     * @return why it can't be slapped, {@code null} if it was
     */
    String slap(EntityId creature);

    /**
     * Casts a spell of the keeper (not Call to Arms) on a tile or a creature, see {@link KeeperActions#castSpell}
     *
     * @param target the creature to cast it on, {@code null} for a cast on the tile
     * @return why it can't be cast, {@code null} if it was
     */
    String castSpell(short spellId, EntityId target, int x, int y);

    /**
     * Places a door blueprint of the keeper, see {@link KeeperActions#placeDoor}
     *
     * @return why it can't be placed, {@code null} if it was
     */
    String placeDoor(short doorId, int x, int y);

    /**
     * Places a trap blueprint of the keeper, see {@link KeeperActions#placeTrap}
     *
     * @return why it can't be placed, {@code null} if it was
     */
    String placeTrap(short trapId, int x, int y);

    /**
     * Sells what the keeper has on a rectangle, see {@link KeeperActions#sell}
     */
    KeeperActions.Sale sell(int x1, int y1, int x2, int y2);

    /**
     * Locks or unlocks a door of the keeper, see {@link KeeperActions#lockDoor}
     */
    KeeperActions.Lock lockDoor(int x, int y, boolean locked);

    /**
     * Opens or closes a Prison of the keeper, see {@link KeeperActions#prisonIntake}
     */
    KeeperActions.Intake prisonIntake(int x, int y, boolean open);

    /**
     * Runs a ticker once every logic tick on the thread of the game logic, from the next tick on, until it returns
     * {@code false}. A paused game does not run it, a game that ends takes it along. See {@link KeeperOrder}
     */
    void eachTick(BooleanSupplier ticker);

    /**
     * Lets the game run. The headless world steps its ticks, the running game goes on by itself and this waits
     * for its ticks, one by one. Without waiting for time to pass: a tick is awaited by what it does, not by a
     * clock, only the timeout is time.
     *
     * @param ticks the most logic ticks to let run
     * @param until a condition, read inside {@link #read} before each tick, ends the wait when it holds
     * @param timeoutMillis how long a running game may take at the most, the headless world takes as long as it takes
     * @return the logic ticks that ran (counted in game time) and why the wait ended
     */
    Advanced advance(long ticks, BooleanSupplier until, long timeoutMillis);

    /**
     * How a call of {@link #advance} ended
     *
     * @param ticks the logic ticks that ran
     * @param reason {@link #TICKS}, {@link #CONDITION}, {@link #TIMEOUT}, {@link #PAUSED} or {@link #STOPPED}
     */
    record Advanced(long ticks, String reason) {

        /** All the ticks that were asked for ran */
        public static final String TICKS = "ticks";
        /** The condition holds (it wins over the ticks, if both are met) */
        public static final String CONDITION = "condition";
        /** A running game did not tick in time */
        public static final String TIMEOUT = "timeout";
        /** The game was paused while waiting, it runs no tick */
        public static final String PAUSED = "paused";
        /** The game has ended (or the level changed) while waiting */
        public static final String STOPPED = "stopped";
    }
}
