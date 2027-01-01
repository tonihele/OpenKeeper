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
package toniarts.openkeeper.game.controller;

import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.util.SafeArrayList;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.filter.FieldFilter;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CombatPitFighter;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.CreatureFall;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureRecuperating;
import toniarts.openkeeper.game.component.CreatureSleep;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.FollowTarget;
import toniarts.openkeeper.game.component.Food;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.JobPicked;
import toniarts.openkeeper.game.component.KeeperSpellCast;
import toniarts.openkeeper.game.component.LevelIndicator;
import toniarts.openkeeper.game.component.Mana;
import toniarts.openkeeper.game.component.MeleeHit;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.PrisonEscape;
import toniarts.openkeeper.game.component.Slapped;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.component.TransferredCreature;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.component.Turncoat;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.component.WoodenBridgeDecay;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.entity.EntityController;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerHandControl;
import toniarts.openkeeper.game.controller.player.PlayerManaControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.CombatPitController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.PrisonController;
import toniarts.openkeeper.game.controller.room.TempleController;
import toniarts.openkeeper.game.controller.room.ThreeByThreeController;
import toniarts.openkeeper.game.controller.room.storage.IRoomObjectControl;
import toniarts.openkeeper.game.controller.room.storage.RoomGoldControl;
import toniarts.openkeeper.game.controller.room.storage.RoomLairControl;
import toniarts.openkeeper.game.controller.room.storage.RoomPrisonerControl;
import toniarts.openkeeper.game.controller.room.storage.RoomTortureeControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.listener.PlayerActionListener;
import toniarts.openkeeper.game.listener.SpecialListener;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.map.MapTileController;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.Utils;
import toniarts.openkeeper.utils.WorldUtils;

import java.lang.System.Logger.Level;
import java.util.AbstractMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Game world controller, controls the game world related actions
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class GameWorldController implements IGameWorldController, IPlayerActions {

    private static final System.Logger logger = System.getLogger(GameWorldController.class.getName());

    private static final short WOODEN_BRIDGE_ROOM_ID = 8;
    private static final int RECEIVE_IMPS_LEVEL = 5;
    private static final int ALTER_TERRAIN_EFFECT_ID = 326;

    private final IKwdFile kwdFile;
    private final EntityData entityData;
    private IObjectsController objectsController;
    private ICreaturesController creaturesController;
    private IDoorsController doorsController;
    private ITrapsController trapsController;
    private IShotsController shotsController;
    private SacrificeController sacrificeController;
    private IEntityPositionLookup entityPositionLookup;
    private final Map<Short, IPlayerController> playerControllers;
    private final Map<Short, Keeper> players;
    private final RoomActionQueue roomActions = new RoomActionQueue();
    private final IGameTimer gameTimer;
    private RoomAttackMessages roomAttackMessages;
    private final GameEventService gameEventService;

    private IMapController mapController;
    private final Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings;
    private final SafeArrayList<PlayerActionListener> listeners = new SafeArrayList<>(PlayerActionListener.class);
    private final SafeArrayList<SpecialListener> specialListeners = new SafeArrayList<>(SpecialListener.class);

    public GameWorldController(IGameController gameController, ILevelInfo levelInfo, EntityData entityData,
            Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings,
            Map<Short, IPlayerController> playerControllers, IGameTimer gameTimer, GameEventService gameEventService) {

        this.kwdFile = levelInfo.getLevelData();
        this.entityData = entityData;
        this.gameSettings = gameSettings;
        this.gameTimer = gameTimer;
        this.playerControllers = playerControllers;
        this.players = levelInfo.getPlayers();
        this.gameEventService = gameEventService;

        this.createNewGame(gameController, levelInfo);
    }

    private void createNewGame(IGameController gameController, ILevelInfo levelInfo) {

        // Load objects
        objectsController = new ObjectsController(kwdFile, entityData, gameSettings, gameTimer, gameController, levelInfo);

        // Load the map
        mapController = new MapController(kwdFile, objectsController, gameSettings, gameTimer, entityData, levelInfo, gameEventService, gameController::onEnemyBreached, gameController::onDungeonBreached);

        // Load creatures
        creaturesController = new CreaturesController(kwdFile, entityData, gameSettings, gameTimer, gameController, mapController, levelInfo);

        // Load the doors
        doorsController = new DoorsController(kwdFile, entityData, gameSettings, mapController, gameController, levelInfo);

        // Load the traps, they go when their tile changes keeper
        TrapsController traps = new TrapsController(kwdFile, entityData, gameSettings, gameController, levelInfo);
        mapController.addListener(traps);
        trapsController = traps;

        // Init handlers
        shotsController = new ShotsController(kwdFile, entityData, gameSettings, gameTimer, gameController, mapController, levelInfo, objectsController, creaturesController, gameEventService);
        sacrificeController = new SacrificeController(entityData, kwdFile.getSacrifices(), creaturesController, objectsController, this, playerControllers, gameEventService);

        // Setup player stuff, the rooms first since the starting gold goes to the Dungeon Heart
        initPlayerRooms();
        initPlayerMoney();
    }

    private void initPlayerMoney() {

        // The max money$$$
        for (IRoomController room : mapController.getRoomControllers()) {
            if (room.canStoreGold()) {
                IPlayerController playerController = playerControllers.get(room.getRoomInstance().getOwnerId());
                if (playerController != null) {
                    playerController.getGoldControl().setGoldMax(playerController.getGoldControl().getGoldMax() + room.getObjectControl(ObjectType.GOLD).getMaxCapacity());
                }
            }
        }

        // Set up the money$$$, only the keepers get their starting gold. Like in the original, it goes
        // to the Dungeon Heart first and then to the treasuries, a keeper without a heart doesn't get it
        for (Keeper keeper : players.values()) {
            Player player = kwdFile.getPlayer(keeper.getId());
            Point dungeonHeart = keeper.getDungeonHeartLocation();
            if (player.getStartingGold() > 0 && keeper.getId() >= Player.KEEPER1_ID && dungeonHeart != null) {
                int goldLeft = addGold(keeper.getId(), dungeonHeart, player.getStartingGold());
                addGold(keeper.getId(), goldLeft);
            }
        }
    }

    private void initPlayerRooms() {

        // Add the initial creatures and add the listeners
        Map<Short, List<IRoomController>> playerRooms = mapController.getRoomControllers().stream().collect(Collectors.groupingBy(entry -> entry.getRoomInstance().getOwnerId()));
        for (Keeper player : players.values()) {
            List<IRoomController> rooms = playerRooms.get(player.getId());
            IPlayerController playerController = playerControllers.get(player.getId());
            if (rooms != null) {
                playerController.getRoomControl().init(rooms);
            }

            // Add the listeners, the gold follows the gold rooms when they are captured
            mapController.addListener(player.getId(), playerController.getRoomControl());
            mapController.addListener(player.getId(), playerController.getGoldControl());

            // After those, the room count and the gold have to be right before the rooms are joined
            if (player.getId() != Player.NEUTRAL_PLAYER_ID) {
                mapController.addListener(player.getId(), this::joinCapturedRoom);
            }
        }
    }

    /**
     * Add a lump sum of gold to a player, distributes the gold to the available rooms
     *
     * @param playerId for the player
     * @param sum the gold sum
     * @return returns a sum of gold that could not be added to player's gold
     */
    @Override
    public int addGold(short playerId, int sum) {
        return addGold(playerId, null, sum);
    }

    /**
     * A keeper gives mana to another keeper, never more than the giver has
     * (DKII.EXE 0x5141B0)
     *
     * @param giverId the keeper giving the mana
     * @param receiverId the keeper receiving the mana
     * @param requested the wanted amount, a negative one moves nothing
     * @return the amount that was moved, 0 when there is no such other keeper
     */
    @Override
    public int giveMana(short giverId, short receiverId, int requested) {
        IPlayerController receiver = playerControllers.get(receiverId);
        if (receiverId == giverId || receiver == null || receiver.getManaControl() == null) {
            return 0;
        }
        PlayerManaControl giver = playerControllers.get(giverId).getManaControl();
        int amount = Math.max(0, Math.min(requested, giver.getMana()));
        giver.addMana(-amount);
        receiver.getManaControl().addMana(amount);
        return amount;
    }

    /**
     * Add a lump sum of gold to a player, distributes the gold to the available rooms
     *
     * @param playerId for the player
     * @param p a point where to drop the gold, can be {@code  null}
     * @param sum the gold sum
     * @return returns a sum of gold that could not be added to player's gold
     */
    @Override
    public int addGold(short playerId, Point p, int sum) {

        // Gold to specified point/room
        int moneyLeft = sum;
        if (p != null) {

            // Get a room in point
            IRoomController room = mapController.getRoomControllerByCoordinates(p);
            if (room != null && room.canStoreGold()) {
                RoomGoldControl control = room.getObjectControl(ObjectType.GOLD);
                moneyLeft = control.addItem(sum, p);
            }
        } else {

            moneyLeft = addGoldEvenly(playerId, sum);
        }

        // Add to the player
        playerControllers.get(playerId).getGoldControl().addGold(sum - moneyLeft);

        return Math.max(moneyLeft, 0);
    }

    /**
     * Spreads the gold evenly over the player's gold stores the way DKII.EXE
     * does (0x4BA420): in rounds, each store being offered an equal share per
     * round, until all is stored or a round stores nothing. As in the original,
     * a share can be larger than what is left, so slightly more than the sum
     * can get stored.
     *
     * @param playerId for the player
     * @param sum the gold sum
     * @return the gold that did not fit, can be negative when the last round
     * stored more than the sum
     */
    private int addGoldEvenly(short playerId, int sum) {
        List<RoomGoldControl> stores = new ArrayList<>();
        for (IRoomController roomController : mapController.getRoomControllers()) {
            if (roomController.getRoomInstance().getOwnerId() == playerId && roomController.canStoreGold()) {
                stores.add(roomController.getObjectControl(ObjectType.GOLD));
            }
        }

        int moneyLeft = sum;
        boolean stored = !stores.isEmpty();
        while (stored && moneyLeft >= 1) {
            stored = false;
            int share = moneyLeft / stores.size();
            if (share == 0) {
                share = moneyLeft;
            }
            for (RoomGoldControl store : stores) {
                int taken = share - store.addItem(share, null);
                moneyLeft -= taken;
                stored |= taken > 0;
                if (moneyLeft < 1) {
                    break;
                }
            }
        }
        return moneyLeft;
    }

    /**
     * Fills the player's gold rooms one after another instead of evenly, the
     * way the Increase Gold special does (DKII.EXE 0x4A4710)
     *
     * @param playerId for the player
     * @param sum the gold sum
     * @return the gold that did not fit
     */
    private int addGoldRoomByRoom(short playerId, int sum) {
        int moneyLeft = sum;
        for (IRoomController roomController : mapController.getRoomControllers()) {
            if (roomController.getRoomInstance().getOwnerId() == playerId && roomController.canStoreGold()) {
                RoomGoldControl control = roomController.getObjectControl(ObjectType.GOLD);
                moneyLeft = control.addItem(moneyLeft, null);
                if (moneyLeft == 0) {
                    break;
                }
            }
        }
        playerControllers.get(playerId).getGoldControl().addGold(sum - moneyLeft);

        return moneyLeft;
    }

    /**
     * Substract gold from player
     *
     * @param amount the amount to try to substract
     * @param playerId the player id
     * @return amount of money that could not be substracted from the player
     */
    @Override
    public int substractGold(int amount, short playerId) {

        // See if the player has any gold even
        Keeper keeper = players.get(playerId);
        if (keeper.getGold() == 0) {
            return amount;
        }

        // The gold is subtracted evenly from all treasuries
        int moneyToSubstract = amount;
        List<IRoomController> playersTreasuries = mapController.getRoomsByFunction(ObjectType.GOLD, playerId);
        while (moneyToSubstract > 0 && !playersTreasuries.isEmpty()) {
            Iterator<IRoomController> iter = playersTreasuries.iterator();
            int goldToRemove = (int) Math.ceil((float) moneyToSubstract / playersTreasuries.size());
            while (iter.hasNext()) {
                IRoomController room = iter.next();
                RoomGoldControl control = room.getObjectControl(ObjectType.GOLD);
                goldToRemove = Math.min(moneyToSubstract, goldToRemove); // Rounding...
                moneyToSubstract -= goldToRemove - control.removeGold(goldToRemove);
                if (control.getCurrentCapacity() == 0) {
                    iter.remove();
                }
                if (moneyToSubstract == 0) {
                    break;
                }
            }
        }

        // Substract from the player
        playerControllers.get(playerId).getGoldControl().subGold(amount - moneyToSubstract);

        return moneyToSubstract;
    }

    @Override
    public int substractGold(int amount, short playerId, Point p) {
        IRoomController room = mapController.getRoomControllerByCoordinates(p);
        if (room == null || room.getRoomInstance().getOwnerId() != playerId || !room.canStoreGold()) {
            return amount;
        }

        RoomGoldControl control = room.getObjectControl(ObjectType.GOLD);
        int moneyLeft = control.removeGold(amount);
        playerControllers.get(playerId).getGoldControl().subGold(amount - moneyLeft);

        return moneyLeft;
    }

    /**
     * A keeper gives gold to another keeper, never more than the giver has. It
     * goes to the receiver's treasuries, and what doesn't fit lands at its
     * Dungeon Heart (DKII.EXE 0x514100)
     *
     * @param giverId the keeper giving the gold
     * @param receiverId the keeper receiving the gold
     * @param requested the wanted amount, a negative one moves nothing
     * @return the amount that was moved, 0 when there is no such other keeper
     */
    @Override
    public int giveGold(short giverId, short receiverId, int requested) {
        Keeper receiver = players.get(receiverId);
        if (receiverId == giverId || receiver == null) {
            return 0;
        }
        int amount = Math.max(0, Math.min(requested, players.get(giverId).getGold()));
        substractGold(amount, giverId);
        int goldLeft = addGold(receiverId, amount);
        Point heart = receiver.getDungeonHeartLocation();
        if (goldLeft > 0 && heart != null) {
            objectsController.addLooseGold(heart.x, heart.y, goldLeft, (int) gameSettings.get(Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY).getValue());
        }
        return amount;
    }

    private void substractGoldCapacityFromPlayer(EntityId instance) {
        IRoomController roomController = mapController.getRoomController(instance);
        if (roomController.canStoreGold()) {
            RoomGoldControl roomGoldControl = roomController.getObjectControl(ObjectType.GOLD);
            PlayerGoldControl playerGoldControl = playerControllers.get(roomController.getOwnerId()).getGoldControl();
            playerGoldControl.setGoldMax(playerGoldControl.getGoldMax() - roomGoldControl.getMaxCapacity());
        }
    }

    private void addGoldCapacityToPlayer(EntityId instance) {
        IRoomController roomController = mapController.getRoomController(instance);
        if (roomController.canStoreGold()) {
            RoomGoldControl roomGoldControl = roomController.getObjectControl(ObjectType.GOLD);
            PlayerGoldControl playerGoldControl = playerControllers.get(roomController.getOwnerId()).getGoldControl();
            playerGoldControl.setGoldMax(playerGoldControl.getGoldMax() + roomGoldControl.getMaxCapacity());
        }
    }

    @Override
    public void build(Vector2f start, Vector2f end, short playerId, short roomId) {
        // Copy the coordinates: the client's selection vectors can be reused after submission.
        Vector2f first = start.clone();
        Vector2f last = end.clone();
        List<Point> changedTiles = new ArrayList<>();
        roomActions.add(WorldUtils.vectorToPoint(first), WorldUtils.vectorToPoint(last),
                () -> prepareRoomBuild(first, last, playerId, roomId, changedTiles),
                () -> notifyOnRoomSelectionComplete(playerId, changedTiles));
    }

    void processRoomActions() {
        roomActions.processTick();
    }

    void clearRoomActions() {
        roomActions.clear();
    }

    private Consumer<List<Point>> prepareRoomBuild(Vector2f start, Vector2f end, short playerId, short roomId,
            List<Point> changedTiles) {
        Keeper player = players.get(playerId);
        if (player == null) {
            return null;
        }
        RoomPlacementValidator.Result placement = RoomPlacementValidator.validate(
                kwdFile, mapController, this::isConstructionBlocked, start, end,
                playerId, roomId, player.getGold());
        if (!placement.isValid()) {
            return null;
        }
        Room room = kwdFile.getRoomById(roomId);
        ResearchableEntity researchableEntity = playerControllers.get(playerId).getRoomControl().getTypes().get(room);
        if (researchableEntity == null || !researchableEntity.isDiscovered()) {
            logger.log(Level.WARNING, "Room {0} is not available to player {1}", roomId, playerId);
            return null;
        }
        Map<Point, Short> selected = placement.plots().stream().collect(Collectors.toMap(
                point -> point, point -> mapController.getMapData().getTile(point).getTerrainId()));
        boolean bridge = room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_WATER)
                || room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_LAVA);
        return new Consumer<>() {
            private boolean placementAnnounced;

            @Override
            public void accept(List<Point> diagonal) {
                List<Point> built = new ArrayList<>(diagonal.size());
                for (Point tile : diagonal) {
                    // Queued tiles can have changed ownership, terrain or occupants.
                    // Bridge connectivity was validated for the whole footprint. Its release
                    // corner can appear before the tiles connecting it to the shore.
                    if (!selected.containsKey(tile) || isConstructionBlocked(tile)
                            || (bridge ? mapController.getMapData().getTile(tile).getTerrainId() != selected.get(tile)
                                    : !mapController.isBuildable(tile, playerId, roomId))
                            || !payForRoom(1, room, playerId)) {
                        continue;
                    }
                    buildRoomInstance(List.of(tile), room, playerId, built);
                }
                if (!built.isEmpty()) {
                    changedTiles.addAll(built);
                    notifyOnBuild(playerId, built);
                    notifyBuildEvents(room, placement.plots(), built, !placementAnnounced);
                    placementAnnounced = true;
                }
            }
        };
    }

    private void buildRoomInstance(List<Point> instancePlots, Room room, short playerId, List<Point> buildTiles) {

        // Build & mark
        Set<Point> updatableTiles = new HashSet<>();
        Set<Point> buildPlots = new HashSet<>();
        buildRoomTiles(instancePlots, room, playerId, buildTiles, buildPlots, updatableTiles);

        // See if we hit any of the adjacent rooms
        Set<EntityId> adjacentInstances = findAdjacentRoomInstances(buildPlots, room, playerId);
        mergeRoomInstances(adjacentInstances, instancePlots, updatableTiles);

        // Update
        mapController.updateRooms(updatableTiles.toArray(Point[]::new));

        // New room, calculate gold capacity
        IRoomController instance = mapController.getRoomControllerByCoordinates(instancePlots.getFirst());
        if (adjacentInstances.isEmpty()) {
            addGoldCapacityToPlayer(instance.getEntityId());
            //notifyOnBuild(instance.getOwnerId(), mapController.getRoomActuals().get(instance));
        }
    }

    /**
     * One event for the whole placement, at its top left tile, and one for each tile that appears
     */
    private void notifyBuildEvents(Room room, List<Point> plots, List<Point> buildTiles, boolean announcePlacement) {
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        for (Point plot : plots) {
            minX = Math.min(minX, plot.x);
            minY = Math.min(minY, plot.y);
        }
        if (announcePlacement) {
            gameEventService.emit(GameEventType.ROOM_TILES_LAID, ThingFlag.ROOM, room.getRoomId(), new Point(minX, minY));
        }
        for (Point tile : buildTiles) {
            gameEventService.emit(GameEventType.ROOM_TILE_BUILT, ThingFlag.ROOM, room.getRoomId(), tile);
        }
    }

    /**
     * Splits the plots into parts that are connected to each other, rooms are
     * never diagonally attached
     *
     * @param plots the plots
     * @return the connected parts
     */
    static List<List<Point>> getConnectedPlots(Collection<Point> plots) {
        Set<Point> remaining = new LinkedHashSet<>(plots);
        List<List<Point>> parts = new ArrayList<>();
        while (!remaining.isEmpty()) {
            Point start = remaining.iterator().next();
            remaining.remove(start);
            List<Point> part = new ArrayList<>();
            ArrayDeque<Point> open = new ArrayDeque<>();
            open.add(start);
            while (!open.isEmpty()) {
                Point p = open.removeFirst();
                part.add(p);
                addConnectedPlot(p.x, p.y - 1, remaining, open); // North
                addConnectedPlot(p.x + 1, p.y, remaining, open); // East
                addConnectedPlot(p.x, p.y + 1, remaining, open); // South
                addConnectedPlot(p.x - 1, p.y, remaining, open); // West
            }
            parts.add(part);
        }
        return parts;
    }

    private static void addConnectedPlot(int x, int y, Set<Point> remaining, ArrayDeque<Point> open) {
        Point plot = new Point(x, y);
        if (remaining.remove(plot)) {
            open.addLast(plot);
        }
    }

    /**
     * Whether a door, a trap or an obstacle stands on the tile. Only the
     * entities on the tile are looked at, not every one on the map
     *
     * @param tile the tile to build on
     * @return true if the tile can't be built on
     */
    boolean isConstructionBlocked(Point tile) {
        for (EntityId entityId : entityPositionLookup.getEntitiesInLocation(tile)) {
            Entity entity = entityData.getEntity(entityId, ObjectComponent.class, DoorComponent.class, TrapComponent.class);
            ObjectComponent objectComponent = entity.get(ObjectComponent.class);
            if (entity.get(DoorComponent.class) != null || entity.get(TrapComponent.class) != null
                    || (objectComponent != null && RoomPlacementValidator.isConstructionBlockingObject(kwdFile.getObject(objectComponent.objectId)))) {
                return true;
            }
        }
        return false;
    }

    private boolean payForRoom(int plotCount, Room room, short playerId) {
        int cost = plotCount * room.getCost();
        if (cost > players.get(playerId).getGold()) {
            return false;
        }
        substractGold(cost, playerId);
        playerControllers.get(playerId).getStatsControl().addGoldSpentOnBuilding(cost);
        return true;
    }

    private void buildRoomTiles(List<Point> instancePlots, Room room, short playerId,
            List<Point> buildTiles, Set<Point> buildPlots, Set<Point> updatableTiles) {
        for (Point p : instancePlots) {
            buildPlots.addAll(Arrays.asList(WorldUtils.getSurroundingTiles(mapController.getMapData(), p, false)));
            updatableTiles.addAll(Arrays.asList(WorldUtils.getSurroundingTiles(mapController.getMapData(), p, true)));

            IMapTileController tile = mapController.getMapData().getTile(p);
            tile.setOwnerId(playerId);
            tile.setTerrainId(room.getTerrainId());
            setHealthFromTerrain(tile, kwdFile.getTerrain(room.getTerrainId()));
            if (!room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_LAND)) {

                // A bridge tile gives its owner mana, a room keeps what the land under it gives (DKII.EXE 0x455B90)
                entityData.setComponent(tile.getEntityId(), new Mana(MapTileController.BRIDGE_MANA_GAIN));
            }
            if (room.getRoomId() == WOODEN_BRIDGE_ROOM_ID
                    && tile.getBridgeTerrainType() == Tile.BridgeTerrainType.LAVA) {
                double lifetime = gameSettings.get(Variable.MiscVariable.MiscType.WOOD_BRIDGE_LIFE_ON_LAVA_SECONDS).getValue();
                entityData.setComponent(tile.getEntityId(), new WoodenBridgeDecay(gameTimer.getGameTime() + lifetime));
            }
            buildTiles.add(tile.getLocation());
        }
    }

    /**
     * Give the tile the health of its terrain, a room tile has the health of
     * the room terrain (10000 for a Lair), not of the claimed path it was built
     * on
     *
     * @param tile the tile
     * @param terrain its new terrain
     */
    private void setHealthFromTerrain(IMapTileController tile, Terrain terrain) {
        tile.setMaxHealth(terrain.getMaxHealth());
        tile.setHealth(terrain.getStartingHealth());
    }

    private Set<EntityId> findAdjacentRoomInstances(Set<Point> buildPlots, Room room, short playerId) {
        Set<EntityId> adjacentInstances = new LinkedHashSet<>();
        for (Point p : buildPlots) {
            IRoomController adjacentInstance = mapController.getRoomControllerByCoordinates(p);
            if (adjacentInstance == null || !adjacentInstance.getRoom().equals(room) || adjacentInstances.contains(adjacentInstance.getEntityId())) {
                continue;
            }

            // Same room, see that we own it
            IMapTileController tile = mapController.getMapData().getTile(p.x, p.y);
            if (tile.getOwnerId() == playerId) {

                // Bingo!
                adjacentInstances.add(adjacentInstance.getEntityId());
            }
        }
        return adjacentInstances;
    }

    /**
     * Joins a captured room with the rooms of its type that the new owner has
     * next to it, the way building does. DK II does this once an Imp has
     * claimed the room (DKII.EXE 0x497BF0, 0x4EC900, 0x4ECB70)
     *
     * @param room the captured room, the others are merged to it
     */
    private void joinCapturedRoom(IRoomController room) {
        Set<Point> surroundings = new HashSet<>();
        for (Point p : room.getRoomInstance().getCoordinates()) {
            surroundings.addAll(Arrays.asList(WorldUtils.getSurroundingTiles(mapController.getMapData(), p, false)));
        }
        Set<EntityId> instances = new LinkedHashSet<>();
        instances.add(room.getEntityId());
        instances.addAll(findAdjacentRoomInstances(surroundings, room.getRoom(), room.getOwnerId()));
        if (instances.size() > 1) {
            mergeRoomInstances(instances, List.of(), new HashSet<>());
        }
    }

    private void mergeRoomInstances(Set<EntityId> adjacentInstances, List<Point> instancePlots,
            Set<Point> updatableTiles) {
        if (!adjacentInstances.isEmpty()) {
            // Add the mergeable rooms to updatable tiles as well
            EntityId firstInstance = null;
            Map<EntityId, Point> prisoners = new LinkedHashMap<>();
            for (EntityId instance : adjacentInstances) {
                // Merge to the first found room instance
                if (firstInstance == null) {
                    firstInstance = instance;
                    substractGoldCapacityFromPlayer(firstInstance); // Important to update the gold here
                    mapController.addRoomCoordinate(firstInstance, instancePlots);
                }

                for (Point p : mapController.getRoomController(instance).getRoomInstance().getCoordinates()) {
                    updatableTiles.addAll(Arrays.asList(WorldUtils.getSurroundingTiles(mapController.getMapData(), p, true)));
                    if (!firstInstance.equals(instance)) {
                        mapController.addRoomCoordinate(firstInstance, Collections.singletonList(p));
                    }
                }

                // Remove the merged room
                if (!firstInstance.equals(instance)) {
                    transferLairs(mapController.getRoomController(instance), mapController.getRoomController(firstInstance));
                    transferVictimsAndFighters(mapController.getRoomController(instance), mapController.getRoomController(firstInstance));
                    prisoners.putAll(detachPrisoners(mapController.getRoomController(instance), List.of()));
                    removeRoomInstance(instance);
                    mapController.removeRoomInstances(instance);
                }
            }
            // TODO: The room health! We need to make sure that the health is distributed evenly

            // Update the merged room
            IRoomController mergedRoom = mapController.getRoomController(firstInstance);
            mergedRoom.construct();
            addGoldCapacityToPlayer(firstInstance);
            reattachPrisoners(prisoners);
            storeLooseGold(mergedRoom.getRoomInstance().getCoordinates());
        }
    }

    @Override
    public void sell(Vector2f start, Vector2f end, short playerId) {
        // A trap or a door is sold on its own, one at a time and never together with rooms
        Point startTile = new Point((int) start.x, (int) start.y);
        if (startTile.equals(new Point((int) end.x, (int) end.y))
                && (sellTrap(startTile, playerId) || sellDoor(startTile, playerId))) {
            return;
        }

        // Native selling always sweeps from the maximum to the minimum map coordinates.
        Point first = new Point((int) Math.max(0, Math.min(start.x, end.x)),
                (int) Math.max(0, Math.min(start.y, end.y)));
        Point last = new Point((int) Math.min(kwdFile.getMap().getWidth() - 1, Math.max(start.x, end.x)),
                (int) Math.min(kwdFile.getMap().getHeight() - 1, Math.max(start.y, end.y)));
        if (first.x > last.x || first.y > last.y) {
            return;
        }
        List<Point> changedTiles = new ArrayList<>();
        roomActions.add(first, last, () -> {
            Set<Point> saleTiles = getSellableTiles(first, last, playerId);
            return diagonal -> sellRoomTiles(diagonal, playerId, saleTiles, changedTiles);
        }, () -> notifyOnRoomSelectionComplete(playerId, changedTiles));
    }

    private Set<Point> getSellableTiles(Point first, Point last, short playerId) {
        Set<Point> tiles = new LinkedHashSet<>();
        for (int x = first.x; x <= last.x; x++) {
            for (int y = first.y; y <= last.y; y++) {
                Point tile = new Point(x, y);
                if (mapController.isSellable(tile, playerId)) {
                    tiles.add(tile);
                }
            }
        }
        return tiles;
    }

    private void sellRoomTiles(List<Point> tiles, short playerId, Set<Point> saleTiles, List<Point> changedTiles) {
        Sale sale = sellTiles(tiles, playerId);
        if (sale.soldTiles.isEmpty()) {
            return;
        }

        Map<EntityId, Point> prisoners = new LinkedHashMap<>();
        List<EntityId> detachedLairs = removeSoldRoomInstances(sale, prisoners);
        mapController.updateRooms(sale.updatableTiles.toArray(Point[]::new));
        reattachLairs(detachedLairs);
        reattachPrisoners(prisoners);
        restoreGoldCapacity(sale.roomCoordinates);
        returnSaleRevenue(playerId, sale.moneyToReturnByPoint, saleTiles);
        changedTiles.addAll(sale.soldTiles);
        notifyOnSold(playerId, sale.soldTiles);
    }

    private boolean sellTrap(Point tile, short playerId) {
        if (mapController.getMapData().getTile(tile) == null) {
            return false;
        }

        // Only the entities on the tile, not every trap on the map
        for (EntityId entityId : entityPositionLookup.getEntitiesInLocation(tile)) {
            Entity entity = entityData.getEntity(entityId, TrapComponent.class, Owner.class);
            TrapComponent trapComponent = entity.get(TrapComponent.class);
            Owner owner = entity.get(Owner.class);
            if (trapComponent == null || owner == null || !TrapSellRules.isSellable(owner.ownerId, playerId)) {
                continue;
            }

            Trap trap = kwdFile.getTrapById(trapComponent.trapId);
            int saleValue = TrapSellRules.getSellValue(trap.getGoldCost(),
                    gameSettings.get(Variable.MiscVariable.MiscType.TRAP_SELL_VALUE_PERCENTAGE_OF_COST).getValue());
            trapsController.createController(entityId).remove();
            returnSaleRevenue(playerId, List.of(new AbstractMap.SimpleImmutableEntry<>(tile, saleValue)), Set.of());
            return true;
        }
        return false;
    }

    private boolean sellDoor(Point tile, short playerId) {
        if (mapController.getMapData().getTile(tile) == null) {
            return false;
        }

        // Only the entities on the tile, not every door on the map
        OptionalInt saleValue = doorsController.sellDoor(entityPositionLookup.getEntitiesInLocation(tile), playerId);
        if (saleValue.isEmpty()) {
            return false;
        }

        returnSaleRevenue(playerId, List.of(new AbstractMap.SimpleImmutableEntry<>(tile, saleValue.getAsInt())), Set.of());
        return true;
    }

    private Sale sellTiles(List<Point> tiles, short playerId) {
        Sale sale = new Sale();
        for (Point tile : tiles) {
            if (mapController.isSellable(tile, playerId)) {
                sellTile(tile, sale);
            }
        }
        return sale;
    }

    private void sellTile(Point p, Sale sale) {
        IMapTileController tile = mapController.getMapData().getTile(p);
        if (tile == null) {
            return;
        }
        sale.soldTiles.add(tile.getLocation());

        Room room = kwdFile.getRoomByTerrain(tile.getTerrainId());
        gameEventService.emit(GameEventType.ROOM_SOLD, ThingFlag.ROOM, room.getRoomId(), p);
        removeRoomFromTile(tile, room);

        int saleValue = (int) (room.getCost()
                * (gameSettings.get(Variable.MiscVariable.MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST).getValue() / 100));
        sale.moneyToReturnByPoint.add(new AbstractMap.SimpleImmutableEntry<>(p, saleValue));
        sale.soldInstances.add(tile.getRoomId());
        sale.updatableTiles.addAll(Arrays.asList(WorldUtils.getSurroundingTiles(mapController.getMapData(), p, true)));
    }

    private List<EntityId> removeSoldRoomInstances(Sale sale, Map<EntityId, Point> prisoners) {
        List<EntityId> detachedLairs = new ArrayList<>();
        for (EntityId roomInstance : sale.soldInstances) {
            IRoomController roomController = mapController.getRoomController(roomInstance);
            for (Point p : roomController.getRoomInstance().getCoordinates()) {
                sale.updatableTiles.addAll(Arrays.asList(WorldUtils.getSurroundingTiles(mapController.getMapData(), p, true)));
            }
            sale.roomCoordinates.addAll(roomController.getRoomInstance().getCoordinates());
            detachedLairs.addAll(detachLairs(roomController));
            prisoners.putAll(detachPrisoners(roomController, sale.soldTiles));
            removeRoomInstance(roomInstance);
        }
        mapController.removeRoomInstances(sale.soldInstances.toArray(EntityId[]::new));
        return detachedLairs;
    }

    private void reattachLairs(List<EntityId> detachedLairs) {
        // Reattach beds on surviving lair tiles. Beds on sold tiles are
        // deleted; their creatures will observe the missing entity and wake.
        for (EntityId lair : detachedLairs) {
            Position position = entityData.getComponent(lair, Position.class);
            IRoomController roomController = position != null
                    ? mapController.getRoomControllerByCoordinates(WorldUtils.vectorToPoint(position.position)) : null;
            if (roomController != null && roomController.hasObjectControl(ObjectType.LAIR)) {
                RoomLairControl roomLairControl = roomController.getObjectControl(ObjectType.LAIR);
                roomLairControl.addExistingItem(lair, WorldUtils.vectorToPoint(position.position));
            } else {
                removeLair(lair);
            }
        }
    }

    private void restoreGoldCapacity(List<Point> roomCoordinates) {
        Set<EntityId> newInstances = new HashSet<>();
        for (Point p : roomCoordinates) {
            EntityId instance = mapController.getMapData().getTile(p).getRoomId();
            if (instance != null && !newInstances.contains(instance)) {
                newInstances.add(instance);
                addGoldCapacityToPlayer(instance);
            }
        }
        storeLooseGold(roomCoordinates);
    }

    /**
     * Where the gold of a sold tile that fits in no store is left. A keeper
     * only gets hold of gold on own land and a sold bridge tile is nobody's, so
     * it goes on the keeper's floor next to the sale. Bridge tiles of the same
     * sale do not count, they are given back to the water or the lava as well
     *
     * @param sold the sold tile
     * @param playerId the selling keeper
     * @param sales the tiles sold just now with their revenue
     * @param saleTiles all the tiles of the whole sale, sold or still to be sold
     * @return the tile for the gold, the sold one if there is no other
     */
    private Point getRevenueTile(Point sold, short playerId, List<Map.Entry<Point, Integer>> sales,
            Set<Point> saleTiles) {
        if (mapController.getMapData().getTile(sold).getOwnerId() == playerId) {
            return sold;
        }
        Set<Point> checked = new HashSet<>();
        Set<Point> soldAlong = new LinkedHashSet<>();
        sales.forEach(sale -> soldAlong.add(sale.getKey()));
        soldAlong.addAll(saleTiles);
        for (Point neighbour : soldAlong) {
            for (Point p : WorldUtils.getSurroundingTiles(mapController.getMapData(), neighbour, false)) {
                if (!checked.add(p)) {
                    continue;
                }
                IMapTileController tile = mapController.getMapData().getTile(p);
                Terrain terrain = kwdFile.getTerrain(tile.getTerrainId());
                if (tile.getOwnerId() == playerId && terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE)
                        && !terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)
                        && !(saleTiles.contains(p) && isBridge(terrain))) {
                    return p;
                }
            }
        }
        return sold;
    }

    private boolean isBridge(Terrain terrain) {
        return terrain.getFlags().contains(Terrain.TerrainFlag.ROOM) && !kwdFile.getRoomByTerrain(terrain.getTerrainId())
                .getFlags().contains(Room.RoomFlag.PLACEABLE_ON_LAND);
    }

    private void returnSaleRevenue(short playerId, List<Map.Entry<Point, Integer>> moneyToReturnByPoint,
            Set<Point> saleTiles) {
        // Finally we have all the rooms and such, return the revenue to the player
        // Do it this point to avoid placing the profit to the actual room we were selling
        for (Map.Entry<Point, Integer> moneyToReturn : moneyToReturnByPoint) {
            int goldLeft = addGold(playerId, moneyToReturn.getValue());
            if (goldLeft > 0) {

                // Add loose gold to this tile
                Point drop = getRevenueTile(moneyToReturn.getKey(), playerId, moneyToReturnByPoint, saleTiles);
                objectsController.addLooseGold(drop.x, drop.y, goldLeft, (int) gameSettings.get(Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY).getValue());
            }
        }
    }

    private static final class Sale {

        private final List<Point> soldTiles = new ArrayList<>();
        private final Set<Point> updatableTiles = new HashSet<>();
        private final Set<EntityId> soldInstances = new HashSet<>();
        private final List<Point> roomCoordinates = new ArrayList<>();
        private final List<Map.Entry<Point, Integer>> moneyToReturnByPoint = new ArrayList<>();
    }

    @Override
    public void alterTerrain(Point p, short terrainId, short playerId) {
        IMapTileController tile = mapController.getMapData().getTile(p);
        if (tile == null || tile.getTerrainId() == terrainId) {
            return;
        }

        // Take the tile out of its room first, then build or set the new terrain (DKII.EXE 0x518AD0)
        destroyRoomTiles(List.of(p));
        Room room = kwdFile.getTerrain(terrainId).getFlags().contains(Terrain.TerrainFlag.ROOM)
                ? kwdFile.getRoomByTerrain(terrainId) : null;
        if (room == null) {
            mapController.alterTerrain(p, terrainId, playerId);
        } else {
            buildRoomInstance(List.of(p), room, playerId, new ArrayList<>());
        }
        gameEventService.emitEffect(ALTER_TERRAIN_EFFECT_ID, WorldUtils.pointToVector3f(p).setY(WorldUtils.FLOOR_HEIGHT), 0);
    }

    @Override
    public void destroyRoomTiles(Collection<Point> points) {
        Set<Point> updatableTiles = new HashSet<>();
        Set<EntityId> destroyedInstances = new HashSet<>();
        Map<Short, List<Point>> destroyedTilesByOwner = new java.util.HashMap<>();

        for (Point point : points) {
            destroyRoomTile(point, destroyedInstances, updatableTiles, destroyedTilesByOwner);
        }

        // Like in a sale, the beds on the other tiles stay (DKII.EXE 0x4C5DB0 does both)
        List<EntityId> detachedLairs = new ArrayList<>();
        for (EntityId instance : destroyedInstances) {
            IRoomController roomController = mapController.getRoomController(instance);
            if (roomController != null) {
                detachedLairs.addAll(detachLairs(roomController));
            }
        }

        if (destroyedTilesByOwner.isEmpty()) {
            return;
        }

        Map<EntityId, Point> prisoners = new LinkedHashMap<>();
        List<Point> roomCoordinates = removeDestroyedRoomInstances(destroyedInstances, updatableTiles, points, prisoners);
        mapController.removeRoomInstances(destroyedInstances.toArray(EntityId[]::new));
        mapController.updateRooms(updatableTiles.toArray(Point[]::new));

        reattachPrisoners(prisoners);
        restoreGoldCapacity(roomCoordinates);
        reattachLairs(detachedLairs);
        notifyDestroyedTiles(destroyedTilesByOwner);
    }

    private void destroyRoomTile(Point point, Set<EntityId> destroyedInstances,
            Set<Point> updatableTiles, Map<Short, List<Point>> destroyedTilesByOwner) {
        IMapTileController tile = mapController.getMapData().getTile(point);
        if (tile == null) {
            return;
        }
        Terrain terrain = kwdFile.getTerrain(tile.getTerrainId());
        if (!terrain.getFlags().contains(Terrain.TerrainFlag.ROOM)) {
            return;
        }

        Room room = kwdFile.getRoomByTerrain(tile.getTerrainId());
        if (room == null) {
            return;
        }
        destroyedTilesByOwner.computeIfAbsent(tile.getOwnerId(), ignored -> new ArrayList<>()).add(tile.getLocation());
        destroyedInstances.add(tile.getRoomId());
        removeRoomFromTile(tile, room);
        updatableTiles.addAll(Arrays.asList(
                WorldUtils.getSurroundingTiles(mapController.getMapData(), point, true)));
    }

    /**
     * Turn a sold or destroyed room tile into the terrain it becomes, with the
     * health of that terrain
     *
     * @param tile the tile
     * @param room the room the tile belongs to
     */
    private void removeRoomFromTile(IMapTileController tile, Room room) {
        entityData.removeComponent(tile.getEntityId(), WoodenBridgeDecay.class);
        if (room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_LAND)) {
            tile.setTerrainId(kwdFile.getTerrain(tile.getTerrainId()).getDestroyedTypeTerrainId());
        } else {
            removeBridge(tile);
        }
        setHealthFromTerrain(tile, kwdFile.getTerrain(tile.getTerrainId()));
    }

    /**
     * Gives a bridge tile back to the water or the lava under it, which belongs
     * to nobody
     *
     * @param tile the bridge tile
     */
    private void removeBridge(IMapTileController tile) {
        Terrain liquid = tile.getBridgeTerrainType() == Tile.BridgeTerrainType.LAVA
                ? kwdFile.getMap().getLava() : kwdFile.getMap().getWater();
        tile.setTerrainId(liquid.getTerrainId());
        tile.setOwnerId(Player.NEUTRAL_PLAYER_ID);
        entityData.setComponent(tile.getEntityId(), new Mana(liquid.getManaGain()));
    }

    private List<Point> removeDestroyedRoomInstances(Set<EntityId> destroyedInstances,
            Set<Point> updatableTiles, Collection<Point> destroyedTiles, Map<EntityId, Point> prisoners) {
        List<Point> roomCoordinates = new ArrayList<>();
        for (EntityId roomInstance : destroyedInstances) {
            IRoomController roomController = mapController.getRoomController(roomInstance);
            if (roomController == null) {
                continue;
            }
            for (Point point : roomController.getRoomInstance().getCoordinates()) {
                updatableTiles.addAll(Arrays.asList(WorldUtils.getSurroundingTiles(mapController.getMapData(), point, true)));
            }
            roomCoordinates.addAll(roomController.getRoomInstance().getCoordinates());
            prisoners.putAll(detachPrisoners(roomController, destroyedTiles));
            removeRoomInstance(roomInstance);
        }
        return roomCoordinates;
    }

    private void notifyDestroyedTiles(Map<Short, List<Point>> destroyedTilesByOwner) {
        for (Map.Entry<Short, List<Point>> entry : destroyedTilesByOwner.entrySet()) {
            notifyOnSold(entry.getKey(), entry.getValue());
            notifyOnRoomSelectionComplete(entry.getKey(), entry.getValue());
        }
    }

    /**
     * Mainly deals with gold removal when room is removed
     *
     * @param roomInstance the room to delete
     */
    private void removeRoomInstance(EntityId roomInstance) {

        // Gold
        substractGoldCapacityFromPlayer(roomInstance);
        IRoomController roomController = mapController.getRoomController(roomInstance);
        if (roomController.canStoreGold()) {
            RoomGoldControl roomGoldControl = roomController.getObjectControl(ObjectType.GOLD);
            PlayerGoldControl playerGoldControl = playerControllers.get(roomController.getOwnerId()).getGoldControl();
            playerGoldControl.subGold(roomGoldControl.getCurrentCapacity());
        }
    }

    private static Collection<EntityId> detachLairs(IRoomController roomController) {
        if (!roomController.hasObjectControl(ObjectType.LAIR)) {
            return Collections.emptyList();
        }
        RoomLairControl roomLairControl = roomController.getObjectControl(ObjectType.LAIR);
        return roomLairControl.detachAllItems();
    }

    /**
     * Takes the prisoners out of a Prison that is about to be rebuilt, without
     * freeing them. Like in DK II, a prisoner that still stands in a Prison
     * once the rooms are rebuilt stays a prisoner (DKII.EXE 0x4E2B30,
     * 0x473920). The ones on the tiles that go are left in, they go free with
     * the room.
     *
     * @param roomController the room
     * @param lostTiles the tiles that are taken out of the room
     * @return the prisoners to put back with {@link #reattachPrisoners(Map)}
     * and the tiles they stand on
     */
    private Map<EntityId, Point> detachPrisoners(IRoomController roomController, Collection<Point> lostTiles) {
        if (!roomController.hasObjectControl(ObjectType.PRISONER)) {
            return Collections.emptyMap();
        }
        Map<EntityId, Point> prisoners = new LinkedHashMap<>();
        RoomPrisonerControl prisonerControl = roomController.getObjectControl(ObjectType.PRISONER);
        for (EntityId prisoner : prisonerControl.getItems()) {
            Position position = entityData.getComponent(prisoner, Position.class);
            Point tile = position != null ? WorldUtils.vectorToPoint(position.position) : null;
            if (tile == null || lostTiles.contains(tile) || !roomController.getRoomInstance().hasCoordinate(tile)) {
                prisonerControl.free(prisoner);
            } else {
                prisoners.put(prisoner, tile);
            }
        }
        prisonerControl.detachAllItems();
        return prisoners;
    }

    private void reattachPrisoners(Map<EntityId, Point> prisoners) {

        // To the tiles they stood on, one that breaks out moves on in the meantime
        for (Map.Entry<EntityId, Point> entry : prisoners.entrySet()) {
            RoomPrisonerControl prisonerControl = mapController.getRoomControllerByCoordinates(entry.getValue()).getObjectControl(ObjectType.PRISONER);
            prisonerControl.addItem(entry.getKey(), entry.getValue());
        }
    }

    /**
     * Like in DK II, a Treasury whose size has changed takes in the loose gold
     * lying on its tiles (DKII.EXE 0x4F3B60). A Treasury that is rebuilt drops
     * its gold where it lies (0x4F38C0), so this is what keeps the gold of
     * the tiles that are left in the Treasury.
     *
     * @param tiles the tiles of the changed rooms
     */
    private void storeLooseGold(Collection<Point> tiles) {

        // Not with the entity lookup, it is refreshed once a tick and doesn't know the piles
        // the removed Treasury has just dropped
        for (EntityId pile : entityData.findEntities(new FieldFilter<>(ObjectComponent.class, "objectId", ObjectsController.OBJECT_GOLD_ID),
                ObjectComponent.class, Gold.class, Position.class)) {
            Point tile = WorldUtils.vectorToPoint(entityData.getComponent(pile, Position.class).position);
            IRoomController roomController = tiles.contains(tile) && entityData.getComponent(pile, InHand.class) == null
                    ? mapController.getRoomControllerByCoordinates(tile) : null;
            if (roomController == null || !roomController.canStoreGold()) {
                continue;
            }
            Gold gold = entityData.getComponent(pile, Gold.class);
            int goldLeft = addGold(roomController.getOwnerId(), tile, gold.gold);
            if (goldLeft > 0) {
                entityData.setComponent(pile, new Gold(goldLeft, gold.maxGold));
            } else {
                entityData.removeEntity(pile);
            }
        }
    }

    private void transferLairs(IRoomController source, IRoomController destination) {
        if (!source.hasObjectControl(ObjectType.LAIR) || !destination.hasObjectControl(ObjectType.LAIR)) {
            return;
        }
        RoomLairControl destinationControl = destination.getObjectControl(ObjectType.LAIR);
        for (EntityId lair : detachLairs(source)) {
            Position position = entityData.getComponent(lair, Position.class);
            if (position != null) {
                destinationControl.addExistingItem(lair, WorldUtils.vectorToPoint(position.position));
            } else {
                removeLair(lair);
            }
        }
    }

    /**
     * Like in DK II, what goes on in a room that is joined to another one goes
     * on in the joined room: the victims of a Torture Chamber are tortured on
     * (DKII.EXE 0x4F1FB0) and the fighters of a Combat Pit fight on (0x4D7E00,
     * 0x458270)
     */
    private static void transferVictimsAndFighters(IRoomController source, IRoomController destination) {
        if (source.hasObjectControl(ObjectType.TORTUREE)) {
            RoomTortureeControl destinationControl = destination.getObjectControl(ObjectType.TORTUREE);
            destinationControl.takeVictims(source.getObjectControl(ObjectType.TORTUREE));
        }
        if (source instanceof CombatPitController pit) {
            pit.moveFighters((CombatPitController) destination);
        }
    }

    private void removeLair(EntityId lair) {
        for (EntityId creature : entityData.findEntities(new FieldFilter(CreatureSleep.class, "lairObjectId", lair), CreatureSleep.class)) {
            CreatureSleep sleep = entityData.getComponent(creature, CreatureSleep.class);
            if (lair.equals(sleep.lairObjectId)) {
                CreatureSleep updated = new CreatureSleep(sleep);
                updated.lairObjectId = null;
                entityData.setComponent(creature, updated);
                break;
            }
        }
        entityData.removeEntity(lair);
    }

    @Override
    public void selectTiles(Vector2f start, Vector2f end, boolean select, short playerId) {
        mapController.selectTiles(start, end, select, playerId);
    }

    @Override
    public IMapController getMapController() {
        return mapController;
    }

    /**
     * If you want to get notified about player actions
     *
     * @param listener the listener
     */
    @Override
    public void addListener(PlayerActionListener listener) {
        listeners.add(listener);
    }

    /**
     * Stop listening to player actions
     *
     * @param listener the listener
     */
    @Override
    public void removeListener(PlayerActionListener listener) {
        listeners.remove(listener);
    }

    @Override
    public void addSpecialListener(SpecialListener listener) {
        specialListeners.add(listener);
    }

    @Override
    public void removeSpecialListener(SpecialListener listener) {
        specialListeners.remove(listener);
    }

    private void notifyOnSpecialActivated(short playerId, short objectId) {
        for (SpecialListener listener : specialListeners.getArray()) {
            listener.onSpecialActivated(playerId, objectId);
        }
    }

    private void notifyOnRoomSelectionComplete(short playerId, List<Point> changedTiles) {
        if (changedTiles.isEmpty()) {
            return;
        }
        List<Point> completedTiles = List.copyOf(changedTiles);
        for (PlayerActionListener listener : listeners.getArray()) {
            listener.onRoomSelectionComplete(playerId, completedTiles);
        }
    }

    private void notifyOnBuild(short playerId, List<Point> buildTiles) {
        for (PlayerActionListener listener : listeners.getArray()) {
            listener.onBuild(playerId, buildTiles);
        }
    }

    private void notifyOnSold(short playerId, List<Point> soldTiles) {
        for (PlayerActionListener listener : listeners.getArray()) {
            listener.onSold(playerId, soldTiles);
        }
    }

    @Override
    public void pickUp(EntityId entity, short playerId) {
        if (activateSpecialOnOwnLand(entity, playerId) || switchRoomFurniture(entity, playerId) || turnLevelIndicator(entity, 1)) {
            return;
        }

        PlayerHandControl playerHandControl = playerControllers.get(playerId).getHandControl();
        if (!playerHandControl.isFull() && canPickUpEntity(entity, playerId, entityData)) {
            putToKeeperHand(playerHandControl, entity, playerId);
        }
    }

    /**
     * The My Pet Dungeon level indicator never goes to the hand. Clicking it
     * turns it one level up and slapping it one level down, round from 10 to
     * 1 and back, and the Hero Toolbox creatures are set to its level
     * (DKII.EXE 0x4075E0 sends action 0x82 instead of picking it up, handled at
     * 0x514320; the slap is 0x49C2A0)
     *
     * @param entity the entity clicked on or slapped
     * @param levels how many levels to turn, negative turns down
     * @return {@code true} if the entity was a level indicator
     */
    private boolean turnLevelIndicator(EntityId entity, int levels) {
        LevelIndicator levelIndicator = entityData.getComponent(entity, LevelIndicator.class);
        if (levelIndicator == null) {
            return false;
        }

        levelIndicator = levelIndicator.turn(levels);
        entityData.setComponent(entity, levelIndicator);
        creaturesController.levelUpTools(levelIndicator.level);

        // Spin it, a new view state plays the animation again
        ObjectViewState viewState = entityData.getComponent(entity, ObjectViewState.class);
        if (viewState != null) {
            entityData.setComponent(entity, new ObjectViewState(viewState.objectId, viewState.state, viewState.animState, viewState.visible, viewState.lairCreatureTypeId));
        }
        return true;
    }

    /**
     * Specials execute their effect immediately and are consumed when clicked while sitting on the
     * clicking player's own land, instead of being picked up into the keeper's hand
     *
     * @param entity the entity clicked on
     * @param playerId the player who clicked
     * @return {@code true} if the entity was a special whose effect was activated
     */
    private boolean activateSpecialOnOwnLand(EntityId entity, short playerId) {
        ObjectComponent objectComponent = entityData.getComponent(entity, ObjectComponent.class);
        if (objectComponent == null || !kwdFile.getObject(objectComponent.objectId).getFlags().contains(GameObject.ObjectFlag.OBJECT_TYPE_SPECIAL)) {
            return false;
        }

        Position position = entityData.getComponent(entity, Position.class);
        if (position == null) {
            return false;
        }
        IMapTileController tile = mapController.getMapData().getTile(WorldUtils.vectorToPoint(position.position));
        if (tile == null || tile.getOwnerId() != playerId) {
            return false;
        }

        if (!activateSpecial(objectComponent.objectId, playerId, position)) {
            return false;
        }

        gameEventService.emit(GameEventType.SPECIAL_ACTIVATED, entity, position.position);

        // Also frees the room storage slot, if the special was stored in a room
        objectsController.createController(entity).remove();
        return true;
    }

    /**
     * Some furniture works as a switch when the keeper clicks it in their own
     * room, instead of being picked up, like the Prison Door Bar in DK II
     *
     * @param entity the entity clicked on
     * @param playerId the player who clicked
     * @return {@code true} if the entity was a switch and the room used it
     */
    private boolean switchRoomFurniture(EntityId entity, short playerId) {
        Position position = entityData.getComponent(entity, Position.class);
        if (position == null) {
            return false;
        }

        IRoomController room = mapController.getRoomControllerByCoordinates(WorldUtils.vectorToPoint(position.position));
        return room != null && room.getOwnerId() == playerId && room.switchFurniture(entity);
    }

    /**
     * Runs the effect for a known special object
     *
     * @param objectId the special's object ID
     * @param playerId the player whose land the special was activated on
     * @param position where the special was standing, for effects that spawn something on the spot
     * @return {@code true} if the object ID was a recognized special and its effect ran
     */
    private boolean activateSpecial(short objectId, short playerId, Position position) {
        switch (objectId) {
            case ObjectsController.OBJECT_SPECIAL_INCREASE_LEVEL_ID ->
                creaturesController.increaseLevelOfCreatures(playerId, 1);
            case ObjectsController.OBJECT_SPECIAL_REVEAL_MAP_ID ->
                mapController.disableFogOfWar(playerId);
            case ObjectsController.OBJECT_SPECIAL_MAKE_SAFE_ID ->
                makeSafe(playerId);
            case ObjectsController.OBJECT_SPECIAL_DESTROY_WALLS_ID ->
                destroyEnemyWalls(playerId);
            case ObjectsController.OBJECT_SPECIAL_INCREASE_GOLD_ID -> {

                // Like DK II (0x4A4710), what the gold rooms can't hold is left as loose gold where the special was
                int goldLeft = addGoldRoomByRoom(playerId, (int) gameSettings.get(Variable.MiscVariable.MiscType.SPECIAL_INCREASE_GOLD_AMOUNT).getValue());
                if (goldLeft > 0) {
                    dropLooseGold(WorldUtils.vectorToPoint(position.position), WorldUtils.vector3fToVector2f(position.position), goldLeft);
                }
            }
            case ObjectsController.OBJECT_SPECIAL_MANA_BOOST_ID ->
                playerControllers.get(playerId).getManaControl().addMana((int) gameSettings.get(Variable.MiscVariable.MiscType.SPECIAL_INCREASE_MANA_AMOUNT).getValue());
            case ObjectsController.OBJECT_SPECIAL_STUN_IMPS_ID ->
                stunEnemyImps(playerId);
            case ObjectsController.OBJECT_SPECIAL_RECEIVE_IMPS_ID ->
                receiveImps(playerId, position);
            case ObjectsController.OBJECT_SPECIAL_MAKE_HAPPY_ID ->
                creaturesController.makeCreaturesHappy(playerId);
            case ObjectsController.OBJECT_SPECIAL_MAKE_UNHAPPY_ID ->
                creaturesController.angerEnemyCreatures(playerId);
            case ObjectsController.OBJECT_SPECIAL_HEAL_ALL_ID ->
                creaturesController.healCreatures(playerId);
            case ObjectsController.OBJECT_SPECIAL_LOCATE_HIDDEN_LAND_ID ->
                notifyOnSpecialActivated(playerId, objectId);
            case ObjectsController.OBJECT_SPECIAL_KILL_CREATURES_ID -> {

                // It is used on a creature, so it goes to the hand and works when dropped on one
                return false;
            }
            default -> {
                logger.log(Level.WARNING, "Unknown special, objectId: {0}", objectId);
                return false;
            }
        }
        return true;
    }

    /**
     * The "Make Safe" special: around every open tile of the player, diagonals included, claims the
     * unclaimed solid walls and restores the player's own damaged walls to full health. Impenetrable
     * walls and other keepers' walls are left alone (DKII.EXE 0x4A43E0)
     *
     * @param playerId the player claiming the walls
     */
    private void makeSafe(short playerId) {
        var mapData = mapController.getMapData();
        for (int x = 0; x < mapData.getWidth(); x++) {
            for (int y = 0; y < mapData.getHeight(); y++) {
                IMapTileController open = mapData.getTile(x, y);
                if (open == null || open.getOwnerId() != playerId
                        || mapController.getTerrain(open).getFlags().contains(Terrain.TerrainFlag.SOLID)) {
                    continue;
                }

                for (Point p : WorldUtils.getSurroundingTiles(mapData, open.getLocation(), true)) {
                    IMapTileController tile = mapData.getTile(p);
                    Terrain terrain = mapController.getTerrain(tile);
                    if (!terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)
                            || terrain.getFlags().contains(Terrain.TerrainFlag.IMPENETRABLE)) {
                        continue;
                    }

                    if (tile.getOwnerId() == playerId) {
                        if (!tile.isAtFullHealth()) {
                            tile.setHealth(tile.getMaxHealth());
                        }
                    } else if (tile.getOwnerId() == Player.NEUTRAL_PLAYER_ID && terrain.getMaxHealthTypeTerrainId() != 0
                            && (terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE) ? !tile.isAtFullHealth()
                                    : terrain.getMaxHealthTypeTerrainId() != terrain.getTerrainId())) {
                        mapController.alterTerrain(p, terrain.getMaxHealthTypeTerrainId(), playerId);
                    }
                }
            }
        }
    }

    /**
     * The "Destroy Walls" special: unclaims every solid wall owned by another player on the whole map and
     * resets it back to its neutral rock terrain
     *
     * @param playerId the player activating the special, whose own walls are left untouched
     */
    private void destroyEnemyWalls(short playerId) {
        var mapData = mapController.getMapData();
        for (int x = 0; x < mapData.getWidth(); x++) {
            for (int y = 0; y < mapData.getHeight(); y++) {
                Point p = new Point(x, y);
                IMapTileController tile = mapData.getTile(p);
                if (tile == null) {
                    continue;
                }

                short ownerId = tile.getOwnerId();
                if (ownerId == Player.NEUTRAL_PLAYER_ID || ownerId == playerId) {
                    continue;
                }

                Terrain terrain = mapController.getTerrain(tile);
                if (!terrain.getFlags().contains(Terrain.TerrainFlag.SOLID) || !terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE)) {
                    continue;
                }

                Terrain unclaimedTerrain = getUnclaimedWallTerrain(terrain);
                if (unclaimedTerrain == null) {
                    continue;
                }

                mapController.alterTerrain(p, unclaimedTerrain.getTerrainId(), Player.NEUTRAL_PLAYER_ID);
            }
        }
    }

    /**
     * Finds the base, unclaimed wall terrain that heals into the given (already claimed) wall terrain
     *
     * @param claimedTerrain the claimed wall terrain
     * @return the matching unclaimed terrain, or {@code null} if none was found
     */
    private Terrain getUnclaimedWallTerrain(Terrain claimedTerrain) {
        for (Terrain candidate : kwdFile.getTerrainList()) {
            if (candidate.getMaxHealthTypeTerrainId() == claimedTerrain.getTerrainId()) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * The "Stun enemy imps" special: freezes every imp not owned by the activating player for a short time
     *
     * @param playerId the player activating the special
     */
    private void stunEnemyImps(short playerId) {
        for (IPlayerController otherPlayerController : playerControllers.values()) {
            short otherPlayerId = otherPlayerController.getKeeper().getId();
            if (otherPlayerId == playerId) {
                continue;
            }
            creaturesController.stunImps(otherPlayerId);
        }
    }

    /**
     * The "Receive imps" special: conjures new level 5 imps for the player. Like DK II (0x4A4980) they stand
     * in a ring round the player's Dungeon Heart, each facing a random way, or on the special's spot when
     * the player has no heart. The original skips the spell for these, so there is no cast sound.
     *
     * @param playerId the player receiving the imps
     * @param position where the special was
     */
    private void receiveImps(short playerId, Position position) {
        short impId = kwdFile.getImp().getCreatureId();
        IRoomController heart = playerControllers.get(playerId).getRoomControl().getDungeonHeart();
        int amount = (int) gameSettings.get(Variable.MiscVariable.MiscType.SPECIAL_RECEIVE_IMPS_AMOUNT).getValue();
        for (int i = 0; i < amount; i++) {
            Vector2f spot = heart != null ? getReceivedImpSpot(heart.getRoomInstance().getCenter(), i, amount)
                    : WorldUtils.vector3fToVector2f(position.position);
            EntityId imp = creaturesController.spawnCreature(impId, playerId, RECEIVE_IMPS_LEVEL, spot, ICreaturesController.SpawnType.CONJURE);
            Position impPosition = entityData.getComponent(imp, Position.class);
            entityData.setComponent(imp, new Position(Utils.getRandom().nextFloat() * FastMath.TWO_PI, impPosition.position));
        }
    }

    /**
     * Where a Receive Imps special puts one of its imps: like DK II (0x4A4980) 2 tiles from the middle of the
     * Dungeon Heart, the ring split in whole steps of DK II's 2048 angle units, starting north
     *
     * @param heartCenter the middle tile of the Dungeon Heart
     * @param index which of the imps
     * @param amount how many imps the special gives
     * @return the spot of the imp
     */
    static Vector2f getReceivedImpSpot(Point heartCenter, int index, int amount) {
        float angle = (index * (2048 / amount) & 0x7FF) * FastMath.TWO_PI / 2048;
        return new Vector2f(heartCenter.x + 2 * FastMath.sin(angle), heartCenter.y - 2 * FastMath.cos(angle));
    }

    private void putToKeeperHand(PlayerHandControl playerHandControl, EntityId entity, short playerId) {
        playerHandControl.push(entity, gameTimer.getGameTime());

        /**
         * TODO: Basically here we can have a concurrency problem, especially visible with things that have
         * AI. The AI or other systems may be still processing and manipulating stuff. One way to fix would be
         * to add this to game loop queue to be executed. That would introduce a delay though...
         */
        // Lose the position component on the entity, do it here since we have the knowledge on locations etc. keep the "hand" simple
        // And also no need to create a system for this which saves resources
        Position position = entityData.getComponent(entity, Position.class);
        gameEventService.emit(GameEventType.PICKED_UP, entity, position.position);
        entityData.removeComponent(entity, Navigation.class);
        entityData.removeComponent(entity, Position.class);
        entityData.removeComponent(entity, CreatureAi.class);

        // It stops what it was doing right here. The AI system does the same when it sees the AI gone for a tick,
        // but a creature that is dropped again in the same tick, like the computer player does, has its AI back by then
        if (entityData.getComponent(entity, CreatureComponent.class) != null) {
            var creatureController = creaturesController.createController(entity);
            creatureController.unassingCurrentTask();
            creatureController.getStateMachine().changeState(null);
        }
        entityData.removeComponent(entity, CreatureRecuperating.class);
        entityData.removeComponent(entity, CreatureTortured.class);
        entityData.removeComponent(entity, CreatureImprisoned.class);
        entityData.removeComponent(entity, PrisonEscape.class);
        entityData.removeComponent(entity, AttackTarget.class);
        entityData.removeComponent(entity, MeleeHit.class);
        entityData.removeComponent(entity, CombatPitFighter.class);
        entityData.removeComponent(entity, FollowTarget.class);
        entityData.removeComponent(entity, HauledBy.class);

        // TODO: Should we some sort of room component and notify the room handlers instead?
        // Handle stored stuff
        Stored roomStorage = entityData.getComponent(entity, Stored.class);
        IRoomController roomController = roomStorage != null ? mapController.getRoomController(roomStorage.room) : null;
        if (roomController != null) {
            IRoomObjectControl roomObjectControl = roomController.getObjectControl(roomStorage.objectType);
            roomObjectControl.removeItem(entity);

            // If it was gold... substract it from the player
            if (roomStorage.objectType == ObjectType.GOLD) {
                playerControllers.get(playerId).getGoldControl().subGold(entityData.getComponent(entity, Gold.class).gold);
            }
        }
    }

    private boolean canPickUpEntity(EntityId entityId, short playerId, EntityData entityData) {
        // TODO: Somewhere common shared static, can share the rules with the UI client

        // Check if picked up already
        InHand inHand = entityData.getComponent(entityId, InHand.class);
        if (inHand != null) {
            return false;
        }

        ObjectComponent objectComponent = entityData.getComponent(entityId, ObjectComponent.class);
        Owner owner = entityData.getComponent(entityId, Owner.class);
        if (!EntityPickupValidator.isValidOwner(objectComponent, owner, playerId, isTool(entityId, entityData))) {
            return false;
        }

        // A turncoat can't be picked up by either keeper
        if (entityData.getComponent(entityId, Turncoat.class) != null) {
            return false;
        }

        // Is it iteractable?
        Interaction interaction = entityData.getComponent(entityId, Interaction.class);
        if (interaction == null) {
            return false;
        }

        if (!interaction.pickUppable || isEntityIncapacitated(entityId, entityData)) {
            return false;
        }

        // Damage lands a tick later here. DK II deals it at once (0x4B2CE0), and a creature that is dying
        // can't be picked up (0x48E6A0), so one whose killing blow is on its way can't be saved by the hand
        Damage damage = entityData.getComponent(entityId, Damage.class);
        if (damage != null && damage.damage >= entityData.getComponent(entityId, Health.class).health) {
            return false;
        }
        if (interaction.dieWhenSlapped && entityData.getComponent(entityId, Slapped.class) != null) {
            return false;
        }

        return EntityPickupValidator.isValidLocation(
                objectComponent,
                owner,
                entityData.getComponent(entityId, Position.class),
                playerId,
                mapController.getMapData());
    }

    @Override
    public void interact(EntityId entity, short playerId) {

        // Creatures can only be slapped, also enemies held in our prison
        // TODO: Slap limit
        if (entityData.getComponent(entity, CreatureComponent.class) != null) {
            if (canSlapCreature(entity, playerId)) {
                entityData.setComponent(entity, new Slapped(gameTimer.getGameTime()));

                // Dealt here and not in the Slap System, so that a pick up in the same tick knows about it
                int damage = kwdFile.getCreature(entityData.getComponent(entity, CreatureComponent.class).creatureId).getAttributes().getSlapDamage();
                if (damage != 0) {
                    EntityController.setDamage(entityData, entity, damage);
                }
                notifySlap(entity, playerId);
            }
            return;
        }

        if (!canInteract(entity, playerId, entityData)) {
            return;
        }

        // Doors
        DoorComponent doorComponent = entityData.getComponent(entity, DoorComponent.class);
        if (doorComponent != null && !doorComponent.blueprint) {

            // A Barricade has no lock
            if (kwdFile.getDoorById(doorComponent.doorId).getFlags().contains(Door.DoorFlag.IS_BARRICADE)) {
                return;
            }

            entityData.setComponent(entity, new DoorComponent(doorComponent.doorId, !doorComponent.locked, doorComponent.blueprint));
            DoorViewState doorViewState = entityData.getComponent(entity, DoorViewState.class);
            if (doorViewState != null) {
                entityData.setComponent(entity, new DoorViewState(doorViewState.doorId, !doorComponent.locked, doorViewState.blueprint, !doorComponent.locked ? false : doorViewState.open));
            }

            return;
        }

        Interaction interaction = entityData.getComponent(entity, Interaction.class);

        // Objects
        ObjectComponent objectComponent = entityData.getComponent(entity, ObjectComponent.class);
        if (objectComponent != null && interaction.slappable) {
            entityData.setComponent(entity, new Slapped(gameTimer.getGameTime()));
            notifySlap(entity, playerId);
            turnLevelIndicator(entity, -1);
            return;
        }
    }

    private void notifySlap(EntityId entity, short playerId) {
        // The slap comes from the player's hand, so it has no place and only the player gets it
        gameEventService.emitToPlayer(GameEventType.HAND_SLAP, playerId);
        gameEventService.emit(GameEventType.SLAPPED, entity);
    }

    @Override
    public void drop(EntityId entity, Point tile, Vector2f coordinates, EntityId dropOnEntity, short playerId) {
        PlayerHandControl playerHandControl = playerControllers.get(playerId).getHandControl();
        // A queued drop may arrive after the item was already dropped or the hand changed.
        EntityId heldEntity = playerHandControl.peek();
        if (heldEntity == null || !heldEntity.equals(entity)) {
            return;
        }
        IMapTileInformation mapTile = mapController.getMapData().getTile(tile);
        Terrain terrain = mapTile != null ? mapController.getTerrain(mapTile) : null;
        if (canDropEntity(entity, playerId, entityData, mapTile, terrain)
                && !isDropBlocked(entity, tile)) {
            playerHandControl.pop();
            Vector3f dropPosition = new Vector3f(coordinates.x, 0, coordinates.y);
            gameEventService.emit(GameEventType.DROPPED, entity, dropPosition);

            // Stuff drop differently
            IRoomController roomController = mapController.getRoomControllerByCoordinates(tile);
            if (entityData.getComponent(entity, CreatureComponent.class) != null) {
                dropCreature(roomController, entity, tile, coordinates, playerId);
            } else {

                // See if it is gold given to a creature or added to a room
                ObjectComponent objectComponent = entityData.getComponent(entity, ObjectComponent.class);
                CreatureComponent dropOnCreature = dropOnEntity != null ? entityData.getComponent(dropOnEntity, CreatureComponent.class) : null;
                if (objectComponent != null && kwdFile.getObject(objectComponent.objectId).getFlags().contains(GameObject.ObjectFlag.OBJECT_TYPE_GOLD)) {
                    dropGold(entity, dropOnEntity, roomController, playerId, tile, coordinates);
                } else if (dropOnCreature != null && dropOnCreature.hungerFill > 0 && entityData.getComponent(entity, Food.class) != null) {

                    // Like in DK II, a chicken dropped on a creature that eats chickens is eaten by it, whoever owns it
                    creaturesController.createController(dropOnEntity).eat(objectsController.createController(entity));
                } else if (dropOnCreature != null && objectComponent != null
                        && objectComponent.objectId == ObjectsController.OBJECT_SPECIAL_KILL_CREATURES_ID) {

                    // Like in DK II (0x4A4D80), the Kill Creatures special takes all the health of a creature
                    // that is not the user's. It is used up either way (0x513760)
                    Owner owner = entityData.getComponent(dropOnEntity, Owner.class);
                    Health health = entityData.getComponent(dropOnEntity, Health.class);
                    if (owner != null && owner.ownerId != playerId && health != null) {
                        gameEventService.emit(GameEventType.SPECIAL_ACTIVATED, entity, dropPosition);
                        creaturesController.createController(dropOnEntity).setDamage(health.health);
                    }
                    entityData.removeEntity(entity);
                } else if (dropOnCreature != null && objectComponent != null
                        && objectComponent.objectId == ObjectsController.OBJECT_SPECIAL_TRANSFER_CREATURE_ID) {

                    // Like in DK II (0x4A3FC0), in single player the special takes one of the user's own creatures
                    // off the map and keeps its kind and level (0x560820, 0x5608B0) for the next level
                    Owner owner = entityData.getComponent(dropOnEntity, Owner.class);
                    CreatureExperience experience = entityData.getComponent(dropOnEntity, CreatureExperience.class);
                    if (owner != null && owner.ownerId == playerId && experience != null
                            && players.values().stream().filter(keeper -> !keeper.isAi()).count() == 1) {
                        gameEventService.emit(GameEventType.SPECIAL_ACTIVATED, entity, dropPosition);
                        entityData.setComponent(entityData.createEntity(),
                                new TransferredCreature(playerId, dropOnCreature.creatureId, experience.level));
                        creaturesController.createController(dropOnEntity).removePossession();
                        entityData.removeEntity(dropOnEntity);
                    }
                    entityData.removeEntity(entity);
                } else {
                    Vector3f pos = new Vector3f(coordinates.x, 1, coordinates.y);
                    entityData.setComponent(entity, new Position(0, pos));
                    if (roomController instanceof PrisonController prison && entityData.getComponent(entity, Food.class) != null) {
                        prison.foodDropped(tile);
                    }
                }
            }
        }
    }

    private void dropCreature(IRoomController roomController, EntityId entity, Point tile, Vector2f coordinates, short playerId) {
        boolean tortureOrImprisonment = false;
        boolean torture = false;
        boolean imprison = false;
        boolean pitFighter = false;
        CreatureState creatureState = null;
        Position devicePosition = null;

        CreatureState targetState = null;
        boolean leavingDungeon = false;

        // Creatures dropped into a temple's pool are sacrificed
        if (roomController instanceof TempleController temple && temple.isSacrificePool(tile)) {
            entityData.setComponent(entity, new Position(0, new Vector3f(coordinates.x, WorldUtils.FLOOR_HEIGHT, coordinates.y)));
            sacrificeController.sacrificeCreature(temple, entity);
            return;
        }

        // A creature dropped on the middle of its keeper's portal falls through the floor and leaves the dungeon
        if (roomController instanceof ThreeByThreeController portal) {
            Entity creature = entityData.getEntity(entity, Owner.class, CreatureComponent.class);
            boolean imp = creature.get(CreatureComponent.class).creatureId == kwdFile.getImp().getCreatureId();
            leavingDungeon = portal.isLeavingDungeon(tile, creature.get(Owner.class).ownerId, imp);
        }

        // TODO: Duplicated code with CreaturesController
        // TODO: capacities
        if (roomController != null) {
            Owner owner = entityData.getComponent(entity, Owner.class);
            boolean imp = entityData.getComponent(entity, CreatureComponent.class).creatureId == kwdFile.getImp().getCreatureId();
            CreatureState captiveState = getCaptiveState(roomController, owner.ownerId, imp);
            // Like in DK II, the Prison holds prisoners only inside its cage, around it the creature is just dropped
            if (captiveState == CreatureState.IMPRISONED && roomController instanceof PrisonController prison && prison.isCageTile(tile)) {
                roomController.getObjectControl(AbstractRoomController.ObjectType.PRISONER).addItem(entity, tile);
                creatureState = CreatureState.IMPRISONED;
                imprison = true;

                // Set the component, continue the jail time if such is possible
                CreatureImprisoned imprisoned = entityData.getComponent(entity, CreatureImprisoned.class);
                entityData.setComponent(entity, new CreatureImprisoned(imprisoned != null ? imprisoned.startTime : gameTimer.getGameTime(), gameTimer.getGameTime()));
            }
            if (captiveState == CreatureState.TORTURED) {

                // The victim goes on a free torture device. Like in DK II, a
                // full chamber takes no more victims, the creature is just dropped
                RoomTortureeControl torturees = roomController.getObjectControl(AbstractRoomController.ObjectType.TORTUREE);
                EntityId device = torturees.addItem(entity, tile);
                if (device != null) {
                    creatureState = CreatureState.TORTURED;
                    torture = true;
                    devicePosition = entityData.getComponent(device, Position.class);

                    // Set the component, continue the torturing time if such is possible
                    CreatureTortured tortured = entityData.getComponent(entity, CreatureTortured.class);
                    entityData.setComponent(entity, new CreatureTortured(tortured != null ? tortured.timeTortured : 0.0d, gameTimer.getGameTime(), gameTimer.getGameTime(), device));
                }
            }
            tortureOrImprisonment = imprison || torture;

            // Creatures dropped into the pit itself fight there, our prisoners too
            pitFighter = roomController instanceof CombatPitController combatPit && combatPit.addFighter(entity, tile);
            targetState = getLairRestTarget(roomController, entity, owner.ownerId, tortureOrImprisonment);
        }

        // Show the fall animation right away, before the position brings the model back to the map. A creature
        // falling into the portal doesn't fall over, it struggles and cries for help like in the hand
        if (!tortureOrImprisonment) {
            CreatureViewState viewState = entityData.getComponent(entity, CreatureViewState.class);
            entityData.setComponent(entity, new CreatureViewState(viewState.creatureId, gameTimer.getGameTime(),
                    leavingDungeon ? Creature.AnimationType.IN_HAND : Creature.AnimationType.FALLBACK));
        }

        // Add position
        // Maybe in the future the physics deal with this and we just need to detect that we are airborne
        Vector3f pos = new Vector3f(coordinates.x, (tortureOrImprisonment ? WorldUtils.FLOOR_HEIGHT : WorldUtils.HAND_DROP_HEIGHT), coordinates.y);
        if (devicePosition != null) {

            // The victim is on the device and faces the way the device does
            entityData.setComponent(entity, new Position(devicePosition.rotation,
                    new Vector3f(devicePosition.position.x, WorldUtils.FLOOR_HEIGHT, devicePosition.position.z)));
        } else {
            entityData.setComponent(entity, new Position(0, pos));
        }

        restoreDroppedCreatureAi(entity, creatureState, targetState);

        // A dropped worker first looks for work right around it. What it was doing before it was picked up doesn't
        // carry over to where it lands
        CreatureComponent creatureComponent = entityData.getComponent(entity, CreatureComponent.class);
        if (creatureComponent.worker) {
            entityData.setComponent(entity, new JobPicked(null, tortureOrImprisonment ? null : tile));
        }

        // Add the dropping component to the creature
        if (!tortureOrImprisonment) {
            entityData.setComponent(entity, new CreatureFall(leavingDungeon ? CreatureFall.FallType.PORTAL_DROP : CreatureFall.FallType.DROPPED));
        } else {

            // No fall, so no touchdown for the fall system to announce
            gameEventService.emit(GameEventType.CREATURE_LAND, entity, pos);
        }

        // Also get rid of possible jailed or tortured status, we don't immediately remove them on picking up since the creature might be just displaced to another jail/torture room
        if (imprison) {
            entityData.removeComponent(entity, CreatureTortured.class);
        }
        if (torture) {
            entityData.removeComponent(entity, CreatureImprisoned.class);
        }

        // Set the control
        Owner owner = entityData.getComponent(entity, Owner.class);
        if (tortureOrImprisonment) {
            entityData.setComponent(entity, new Owner(owner.ownerId, playerId));
        } else if (!pitFighter) {
            entityData.setComponent(entity, new Owner(owner.ownerId, owner.ownerId));
        }
    }

    /**
     * Get the state of a creature the keeper drops into a room. Like in DK II
     * (DKII.EXE 0x46EAB0), a prison imprisons and a torture chamber tortures
     * any creature, also the keeper's own except its Imps, only enemies can be
     * converted there.
     *
     * @param roomController the room the creature is dropped into, may be
     * {@code null}
     * @param creatureOwnerId the owner of the creature
     * @param imp whether the creature is an Imp
     * @return {@link CreatureState#IMPRISONED}, {@link CreatureState#TORTURED}
     * or {@code null} if the creature is just dropped
     */
    static CreatureState getCaptiveState(IRoomController roomController, short creatureOwnerId, boolean imp) {
        if (roomController == null || (imp && roomController.getRoomInstance().getOwnerId() == creatureOwnerId)) {
            return null;
        }
        if (roomController.hasObjectControl(AbstractRoomController.ObjectType.TORTUREE)) {
            return CreatureState.TORTURED;
        }
        return roomController.hasObjectControl(AbstractRoomController.ObjectType.PRISONER) ? CreatureState.IMPRISONED : null;
    }

    /** Restores captive AI or a pending rest target; falling creatures wait for landing. */
    private void restoreDroppedCreatureAi(EntityId entity, CreatureState creatureState, CreatureState targetState) {
        if (creatureState != null || targetState != null) {
            CreatureComponent creatureComponent = entityData.getComponent(entity, CreatureComponent.class);
            entityData.setComponent(entity, new CreatureAi(gameTimer.getGameTime(),
                    creatureState != null ? creatureState : CreatureState.FALLEN,
                    creatureComponent.creatureId, targetState));
        }
    }

    /**
     * Requests rest for a non-captive drop into an owned Lair. The creature
     * controller validates its current room and assigned bed after getting up.
     */
    private CreatureState getLairRestTarget(IRoomController roomController, EntityId entity, short ownerId, boolean captive) {
        return !captive && roomController.getOwnerId() == ownerId
                && roomController.hasObjectControl(ObjectType.LAIR)
                && entityData.getComponent(entity, CreatureSleep.class) != null
                        ? CreatureState.GO_TO_SLEEP : null;
    }

    private void dropGold(EntityId entity, EntityId dropOnEntity, IRoomController roomController, short playerId, Point tile, Vector2f coordinates) {
        Gold gold = entityData.getComponent(entity, Gold.class);
        CreatureComponent creature = dropOnEntity != null ? entityData.getComponent(dropOnEntity, CreatureComponent.class) : null;
        if (creature != null && creature.pay > 0) {

            // Like in DK II, gold dropped on a creature that takes pay is its pay
            creaturesController.createController(dropOnEntity).takePay(gold.gold);
        } else if (roomController != null && roomController.canStoreGold()) {
            int leftOverGold = addGold(playerId, tile, gold.gold);

            // The treasury is filled first, the rest forms a loose pile in the treasury
            if (leftOverGold > 0) {
                dropLooseGold(tile, null, leftOverGold);
            }
        } else {
            dropLooseGold(tile, coordinates, gold.gold);
        }
        entityData.removeEntity(entity);
    }

    /**
     * Drops loose gold from the hand. Like in DK II, the gold is added to a
     * loose gold pile already lying on the tile, there is no limit to the pile
     * size. Like in DK II, the gold dropped from the hand has no owner, the
     * land it lies on decides who can take it
     *
     * @param tile the tile to drop the gold to
     * @param coordinates exact coordinates for a new pile, {@code null} for
     * anywhere on the tile
     * @param amount the amount of gold
     */
    private void dropLooseGold(Point tile, Vector2f coordinates, int amount) {
        EntityId goldPile = findLooseGoldPile(entityData, entityPositionLookup, tile);
        if (goldPile != null) {
            Gold gold = entityData.getComponent(goldPile, Gold.class);
            entityData.setComponent(goldPile, new Gold(gold.gold + amount, gold.maxGold));
            entityData.setComponent(goldPile, new Owner(Player.NEUTRAL_PLAYER_ID, Player.NEUTRAL_PLAYER_ID));
            return;
        }

        EntityId newGold = objectsController.addLooseGold(tile.x, tile.y, amount, (int) gameSettings.get(Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY).getValue());
        if (coordinates != null) {
            Vector3f pos = new Vector3f(coordinates.x, 1, coordinates.y);
            entityData.setComponent(newGold, new Position(0, pos));
        }
    }

    /**
     * Finds a loose gold pile lying on the given tile. Gold stored in rooms
     * and gold carried by creatures don't count. Only the entities on the
     * tile are looked at, not all the gold on the map
     *
     * @param entityData the entity data
     * @param entityPositionLookup the entities by tile
     * @param tile the tile to search
     * @return the gold pile, {@code null} if there is none
     */
    public static EntityId findLooseGoldPile(EntityData entityData, IEntityPositionLookup entityPositionLookup, Point tile) {
        for (EntityId entityId : entityPositionLookup.getEntitiesInLocation(tile)) {
            ObjectComponent objectComponent = entityData.getComponent(entityId, ObjectComponent.class);
            if (objectComponent != null && objectComponent.objectType == ObjectType.GOLD
                    && entityData.getComponent(entityId, Gold.class) != null
                    && entityData.getComponent(entityId, Stored.class) == null) {
                return entityId;
            }
        }
        return null;
    }

    private boolean isDropBlocked(EntityId entity, Point tile) {
        return dropBlocker(entity, tile) != DropValidator.BlockRefusal.NONE;
    }

    DropValidator.BlockRefusal dropBlocker(EntityId entity, Point tile) {
        Set<Point> doorTiles = Set.of();
        for (EntityId entityId : entityPositionLookup.getEntitiesInLocation(tile)) {
            DoorComponent doorComponent = entityData.getComponent(entityId, DoorComponent.class);
            if (doorComponent != null && !doorComponent.blueprint) {
                doorTiles = Set.of(tile);
            }
        }
        CreatureComponent creatureComponent = entityData.getComponent(entity, CreatureComponent.class);
        return DropValidator.blockRefusal(kwdFile, mapController.getMapData(), doorTiles, tile,
                creatureComponent != null && !creatureComponent.worker);
    }

    private static boolean canDropEntity(EntityId entityId, short playerId, EntityData entityData, IMapTileInformation tile, Terrain terrain) {

        // Check if picked up in the first place
        InHand inHand = entityData.getComponent(entityId, InHand.class);
        if (inHand == null) {
            return false;
        }

        // The same rules as the client
        Interaction interaction = entityData.getComponent(entityId, Interaction.class);
        return DropValidator.canDrop(interaction, isTool(entityId, entityData), tile, terrain, playerId);
    }

    /**
     * A Hero Toolbox creature of My Pet Dungeon ("I am a tool") goes to the
     * hand of any keeper, like DKII.EXE 0x48E6A0 lets anyone pick up a creature
     * with the tool flag
     *
     * @param entityId the entity
     * @param entityData the entity data
     * @return {@code true} if the entity is a Hero Toolbox creature
     */
    static boolean isTool(EntityId entityId, EntityData entityData) {
        CreatureComponent creatureComponent = entityData.getComponent(entityId, CreatureComponent.class);
        return creatureComponent != null && creatureComponent.tool;
    }

    @Override
    public void getGold(int amount, short playerId) {
        int maxGold = (int) gameSettings.get(Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY).getValue();
        int realAmount = Math.min(amount, maxGold);
        PlayerHandControl playerHandControl = playerControllers.get(playerId).getHandControl();
        if (!playerHandControl.isFull()) {
            int leftOverRequest = substractGold(realAmount, playerId);
            realAmount -= leftOverRequest;
            if (realAmount > 0) {
                EntityId goldEntity = objectsController.addLooseGold(0, 0, realAmount, maxGold);
                putToKeeperHand(playerHandControl, goldEntity, playerId);
            }
        }
    }

    private static boolean canInteract(EntityId entityId, short playerId, EntityData entityData) {

        // The owner only
        Owner owner = entityData.getComponent(entityId, Owner.class);
        if (owner == null || owner.ownerId != playerId) {
            return false;
        }

        // Is it interactable?
        Interaction interaction = entityData.getComponent(entityId, Interaction.class);
        if (interaction == null) {
            return false;
        }

        return !isEntityIncapacitated(entityId, entityData);
    }

    boolean canSlapCreature(EntityId entityId, short playerId) {
        Owner owner = entityData.getComponent(entityId, Owner.class);
        Interaction interaction = entityData.getComponent(entityId, Interaction.class);
        if (owner == null || interaction == null || !interaction.slappable || isEntityIncapacitated(entityId, entityData)) {
            return false;
        }

        boolean imprisoned = entityData.getComponent(entityId, CreatureImprisoned.class) != null;
        return SlapRules.canSlapCreature(playerId, owner.ownerId, owner.controlId, imprisoned);
    }

    private static boolean isEntityIncapacitated(EntityId entityId, EntityData entityData) {
        Health health = entityData.getComponent(entityId, Health.class);
        if (health == null || entityData.getComponent(entityId, Unconscious.class) != null) {
            return true;
        }

        // Like in DK II, the hand can't touch a creature that was just dropped and is still falling (0x48E6A0).
        // The fall is moved by the animation loop, so its position is not ours to take away either
        return entityData.getComponent(entityId, CreatureFall.class) != null;
    }

    @Override
    public void castKeeperSpell(short keeperSpellId, EntityId target, Point tile, Vector2f position, short playerId) {
        KeeperSpell keeperSpell = kwdFile.getKeeperSpellById(keeperSpellId);
        if (keeperSpell == null) {
            logger.log(Level.WARNING, "Invalid spell ID for spell casting received, was: {0}", keeperSpellId);
            return;
        }

        IMapTileInformation mapTile = mapController.getMapData().getTile(tile);
        if (target != null) {
            mapTile = entityPositionLookup.getEntityLocation(target);
        }
        if (mapTile == null) {
            logger.log(Level.WARNING, "Invalid map location for spell casting received, was: {0}", tile);
            return;
        }

        Keeper player = players.get(playerId);
        if (player == null) {
            logger.log(Level.WARNING, "Invalid player for spell casting received, was: {0}", playerId);
            return;
        }

        ResearchableEntity researchableEntity = playerControllers.get(playerId).getSpellControl().getTypes().get(keeperSpell);
        if (researchableEntity == null || !researchableEntity.isDiscovered()) {
            logger.log(Level.WARNING, "Player spell is not available", playerId);
            return;
        }

        // Validate. The workers get more expensive the more of them there are
        int manaCost = KeeperSpellCost.getManaCost(keeperSpell, playerControllers.get(playerId).getCreatureControl().getImpCount(),
                (int) gameSettings.get(Variable.MiscVariable.MiscType.MINIMUM_IMP_THRESHOLD).getValue());
        if (!isCastValid(keeperSpell, target, mapTile, player, manaCost)) {
            return;
        }

        double gameTime = gameTimer.getGameTime();
        if (!KeeperSpellCastValidator.isRecharged(keeperSpell, entityData, playerId, gameTime)) {
            return;
        }

        // Deduct the mana
        playerControllers.get(playerId).getManaControl().addMana(-manaCost);

        // Start the recharge
        EntityId lastCast = KeeperSpellCastValidator.findLastCast(entityData, playerId, keeperSpellId);
        if (lastCast == null) {
            lastCast = entityData.createEntity();
        }
        entityData.setComponent(lastCast, new KeeperSpellCast(playerId, keeperSpellId, gameTime));

        // Cast the spell
        boolean spellUpgraded = researchableEntity.isUpgraded();
        int shotData1 = spellUpgraded ? keeperSpell.getBonusShotData1() : keeperSpell.getShotData1();
        int shotData2 = spellUpgraded ? keeperSpell.getBonusShotData2() : keeperSpell.getShotData2();
        gameEventService.emit(GameEventType.SHOT_LAUNCH, ThingFlag.KEEPER_SPELL, keeperSpell.getKeeperSpellId(), WorldUtils.vector2fToVector3(position));
        short shotTypeId = spellUpgraded && kwdFile.getShotById(keeperSpell.getBonusShotTypeId()) != null
                ? keeperSpell.getBonusShotTypeId() : keeperSpell.getShotTypeId();
        shotsController.createShot(shotTypeId, shotData1, shotData2, playerId, WorldUtils.vector2fToVector3(position), target, null);
    }

    /**
     * Whether the rules of a cast allow the spell on a tile, or on a target creature, now: the mana, the ground, the
     * target and the Horned Reaper rule. The recharge is not part of it, see
     * {@link KeeperSpellCastValidator#isRecharged}. The server checks it for every cast, and a caller can ask it to say
     * why a cast would be dropped without a word
     *
     * @param keeperSpell the spell
     * @param target the targeted entity, {@code null} if the cast has none
     * @param mapTile the tile of the cast (the one the target stands on, if there is a target)
     * @param player the casting keeper
     * @param manaCost the mana the cast costs
     * @return whether the cast is allowed
     */
    public boolean isCastValid(KeeperSpell keeperSpell, EntityId target, IMapTileInformation mapTile, Keeper player, int manaCost) {
        Creature targetCreature = null;
        Short targetOwner = null;
        boolean targetChicken = false;
        boolean targetFullHealth = false;
        if (target != null) {
            CreatureComponent creatureComponent = entityData.getComponent(target, CreatureComponent.class);
            if (creatureComponent != null) {
                targetCreature = kwdFile.getCreature(creatureComponent.creatureId);
            }
            Owner ownerComponent = entityData.getComponent(target, Owner.class);
            if (ownerComponent != null) {
                targetOwner = ownerComponent.controlId;
            }
            CreatureAi creatureAi = entityData.getComponent(target, CreatureAi.class);
            targetChicken = creatureAi != null && creatureAi.getCreatureState() == CreatureState.CHICKEN;
            Health health = entityData.getComponent(target, Health.class);
            targetFullHealth = health != null && health.health == health.maxHealth;
        }
        return KeeperSpellCastValidator.isValidCast(keeperSpell, kwdFile, mapController, mapTile, player, targetCreature, targetOwner, targetChicken, targetFullHealth, manaCost)
                && ReaperSummoner.checkReaperRule(keeperSpell, kwdFile, player, entityData);
    }

    @Override
    public void placeDoor(short doorId, Point tile, short playerId) {
        Door door = kwdFile.getDoorById(doorId);
        if (door == null) {
            logger.log(Level.WARNING, "Invalid door ID for door placement received, was: {0}", doorId);
            return;
        }

        IMapTileInformation mapTile = mapController.getMapData().getTile(tile);
        if (mapTile == null) {
            logger.log(Level.WARNING, "Invalid map location for door placement received, was: {0}", tile);
            return;
        }

        Keeper player = players.get(playerId);
        if (player == null) {
            logger.log(Level.WARNING, "Invalid player for door placement received, was: {0}", playerId);
            return;
        }

        ResearchableEntity researchableEntity = playerControllers.get(playerId).getDoorControl().getTypes().get(door);
        if (researchableEntity == null || !researchableEntity.isDiscovered()) {
            logger.log(Level.WARNING, "Player door is not available", playerId);
            return;
        }

        // Validate. Like DK II (0x4C33B0), a keeper without the gold for it is told so
        DoorPlacementValidator.Failure failure = doorPlacementFailure(door, tile, playerId);
        if (failure == DoorPlacementValidator.Failure.NOT_ENOUGH_GOLD) {
            gameEventService.emitToPlayer(GameEventType.NOT_ENOUGH_GOLD, playerId);
        }
        if (failure != DoorPlacementValidator.Failure.NONE) {
            return;
        }

        if (!payForDoor(door, playerId)) {
            return;
        }

        // The blueprint, the workshop manufactures the door for it
        doorsController.addDoorBlueprint(doorId, tile, playerId);
    }

    /**
     * Why a door can't be placed on a tile by the placement rules of the game, which the server checks before it
     * charges the gold: the terrain, an occupied tile, the walls and the gold. Not whether the keeper has the door
     *
     * @param door the door
     * @param tile the tile
     * @param playerId the placing keeper
     * @return the reason, {@link DoorPlacementValidator.Failure#NONE} if it can be placed
     */
    public DoorPlacementValidator.Failure doorPlacementFailure(Door door, Point tile, short playerId) {
        return DoorPlacementValidator.validate(mapController, getTrapBlockingTiles(tile), tile, playerId, door,
                players.get(playerId).getGold());
    }

    /**
     * Why a trap can't be placed on a tile by the placement rules of the game, which the server checks before it
     * charges the gold: the Workshop, the terrain, an occupied tile and the gold. Not whether the keeper has the trap
     *
     * @param trap the trap
     * @param tile the tile
     * @param playerId the placing keeper
     * @return the reason, {@link TrapPlacementValidator.Failure#NONE} if it can be placed
     */
    public TrapPlacementValidator.Failure trapPlacementFailure(Trap trap, Point tile, short playerId) {
        boolean hasWorkshop = playerControllers.get(playerId).getRoomControl()
                .getTypeCount(kwdFile.getRoomById(TrapPlacementValidator.WORKSHOP_ROOM_ID)) > 0;
        return TrapPlacementValidator.validate(mapController, getTrapBlockingTiles(tile), tile, playerId, trap, hasWorkshop,
                players.get(playerId).getGold());
    }

    private boolean payForDoor(Door door, short playerId) {
        int cost = door.getGoldCost();
        if (cost > players.get(playerId).getGold()) {
            return false;
        }
        substractGold(cost, playerId);
        playerControllers.get(playerId).getStatsControl().addGoldSpentOnBuilding(cost);
        return true;
    }

    @Override
    public void placeTrap(short trapId, Point tile, short playerId) {
        Trap trap = kwdFile.getTrapById(trapId);
        if (trap == null) {
            logger.log(Level.WARNING, "Invalid trap ID for trap placement received, was: {0}", trapId);
            return;
        }

        IMapTileInformation mapTile = mapController.getMapData().getTile(tile);
        if (mapTile == null) {
            logger.log(Level.WARNING, "Invalid map location for trap placement received, was: {0}", tile);
            return;
        }

        Keeper player = players.get(playerId);
        if (player == null) {
            logger.log(Level.WARNING, "Invalid player for trap placement received, was: {0}", playerId);
            return;
        }

        ResearchableEntity researchableEntity = playerControllers.get(playerId).getTrapControl().getTypes().get(trap);
        if (researchableEntity == null || !researchableEntity.isDiscovered()) {
            logger.log(Level.WARNING, "Player trap is not available", playerId);
            return;
        }

        // Validate
        TrapPlacementValidator.Failure failure = trapPlacementFailure(trap, tile, playerId);

        // Like DK II (0x4C3860), a keeper without the gold for it is told so
        if (failure == TrapPlacementValidator.Failure.NOT_ENOUGH_GOLD) {
            gameEventService.emitToPlayer(GameEventType.NOT_ENOUGH_GOLD, playerId);
        }
        if (failure != TrapPlacementValidator.Failure.NONE) {
            return;
        }

        if (!payForTrap(trap, playerId)) {
            return;
        }

        // The blueprint, the workshop manufactures the trap for it
        trapsController.addTrapBlueprint(trapId, tile, playerId);
    }

    private boolean payForTrap(Trap trap, short playerId) {
        int cost = trap.getGoldCost();
        if (cost > players.get(playerId).getGold()) {
            return false;
        }
        substractGold(cost, playerId);
        playerControllers.get(playerId).getStatsControl().addGoldSpentOnBuilding(cost);
        return true;
    }

    /**
     * The tile if a trap or a door already stands on it. Only the entities on
     * the tile are looked at, not every trap and door on the map
     *
     * @param tile the tile to place a trap or a door on
     * @return the tile if it is taken, otherwise nothing
     */
    private Set<Point> getTrapBlockingTiles(Point tile) {
        for (EntityId entityId : entityPositionLookup.getEntitiesInLocation(tile)) {
            Entity entity = entityData.getEntity(entityId, TrapComponent.class, DoorComponent.class);
            if (entity.get(TrapComponent.class) != null || entity.get(DoorComponent.class) != null) {
                return Set.of(tile);
            }
        }
        return Set.of();
    }

    @Override
    public ICreaturesController getCreaturesController() {
        return creaturesController;
    }

    @Override
    public IDoorsController getDoorsController() {
        return doorsController;
    }

    @Override
    public GameEventService getGameEventService() {
        return gameEventService;
    }

    @Override
    public IObjectsController getObjectsController() {
        return objectsController;
    }

    @Override
    public ITrapsController getTrapsController() {
        return trapsController;
    }

    @Override
    public IShotsController getShotsController() {
        return shotsController;
    }

    public void setEntityPositionLookup(IEntityPositionLookup entityPositionLookup) {
        this.entityPositionLookup = entityPositionLookup;
        mapController.setEntityPositionLookup(entityPositionLookup);
    }

    @Override
    public RoomAttackMessages getRoomAttackMessages() {
        return roomAttackMessages;
    }

    /**
     * Set the messages that tell the keepers of their rooms under attack and
     * lost
     *
     * @param roomAttackMessages the room attack messages
     */
    public void setRoomAttackMessages(RoomAttackMessages roomAttackMessages) {
        this.roomAttackMessages = roomAttackMessages;
    }
}
