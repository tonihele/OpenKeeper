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
package toniarts.openkeeper.game.controller;

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import com.simsilica.es.filter.FieldFilter;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CombatPitFighter;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.CombatPitController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.storage.RoomTortureeControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * DK II rebuilds a room when a tile of it is sold or it is joined with
 * another one. The gold on the tiles that stay is taken into the Treasury
 * again (DKII.EXE 0x4F38C0, 0x4F3B60) and the prisoners still standing in the
 * Prison stay prisoners (0x4E2B30, 0x473920)
 */
class RoomRebuildKeepsContentsTest {

    private static final short KEEPER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final short PATH_ID = 0;
    private static final short TREASURY_TERRAIN_ID = 20;
    private static final short PRISON_TERRAIN_ID = 21;
    private static final short TORTURE_CHAMBER_TERRAIN_ID = 22;
    private static final short COMBAT_PIT_TERRAIN_ID = 23;
    private static final short TORTURE_WHEEL_ID = 8;

    private final Terrain path = TerrainFixtures.terrain(PATH_ID, flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Terrain treasuryTerrain = TerrainFixtures.terrain(TREASURY_TERRAIN_ID,
            flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Terrain prisonTerrain = TerrainFixtures.terrain(PRISON_TERRAIN_ID,
            flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Terrain tortureChamberTerrain = TerrainFixtures.terrain(TORTURE_CHAMBER_TERRAIN_ID,
            flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Terrain combatPitTerrain = TerrainFixtures.terrain(COMBAT_PIT_TERRAIN_ID,
            flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Room treasury = RoomFixtures.room("Treasury", (short) 1, TREASURY_TERRAIN_ID, Room.TileConstruction.NORMAL,
            Room.RoomFlag.PLACEABLE_ON_LAND, Room.RoomFlag.BUILDABLE);
    private final Room prison = RoomFixtures.room("Prison", (short) 11, PRISON_TERRAIN_ID, Room.TileConstruction.DOUBLE_QUAD,
            Room.RoomFlag.PLACEABLE_ON_LAND, Room.RoomFlag.BUILDABLE);
    private final Room tortureChamber = RoomFixtures.room("Torture Chamber", (short) 12, TORTURE_CHAMBER_TERRAIN_ID, Room.TileConstruction.NORMAL,
            List.of(TORTURE_WHEEL_ID, (short) 0, (short) 0, (short) 0, (short) 0, (short) 0, (short) 0, (short) 0),
            Room.RoomFlag.PLACEABLE_ON_LAND, Room.RoomFlag.BUILDABLE, Room.RoomFlag.SPECIAL_TILES);
    private final Room combatPit = RoomFixtures.room("Combat Pit", (short) 16, COMBAT_PIT_TERRAIN_ID, Room.TileConstruction.DOUBLE_QUAD,
            Room.RoomFlag.PLACEABLE_ON_LAND, Room.RoomFlag.BUILDABLE);
    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private final PlayerGoldControl goldControl = new PlayerGoldControl(keeper);
    private final PlayerRoomControl roomControl = new PlayerRoomControl(keeper, List.of(treasury, prison, tortureChamber, combatPit));
    private final DefaultEntityData entityData = new DefaultEntityData();
    private final GameWorldController world = world();

    @Test
    void sellingATreasuryTileKeepsTheGoldOnTheOtherTiles() {
        world.addGold(KEEPER_ID, new Point(1, 1), 500);
        world.addGold(KEEPER_ID, new Point(2, 1), 700);

        sell(new Point(2, 1));

        assertEquals(500, keeper.getGold());
        assertEquals(500, stored(new Point(1, 1)));
        assertEquals(List.of(700), looseGold());
    }

    @Test
    void joiningTreasuriesKeepsTheGoldOfBoth() {
        world.addGold(KEEPER_ID, new Point(1, 1), 500);
        world.addGold(KEEPER_ID, new Point(4, 1), 700);

        world.alterTerrain(new Point(3, 1), TREASURY_TERRAIN_ID, KEEPER_ID);

        assertEquals(1, world.getMapController().getRoomControllers().stream().filter(IRoomController::canStoreGold).count());
        assertEquals(1200, keeper.getGold());
        assertEquals(1200, stored(new Point(3, 1)));
        assertEquals(List.of(), looseGold());
    }

    /**
     * DK II joins a room an Imp has claimed with the claimer's rooms next to it
     * (DKII.EXE 0x497BF0, 0x4EC900)
     */
    @Test
    void claimedTreasuryJoinsTheOwnOneNextToIt() {
        world.getMapController().changeRoomOwner(new Point(4, 1), ENEMY_ID);
        world.alterTerrain(new Point(3, 1), TREASURY_TERRAIN_ID, KEEPER_ID);
        world.addGold(KEEPER_ID, new Point(3, 1), 500);

        world.getMapController().applyClaimTile(new Point(4, 1), KEEPER_ID, null);

        assertEquals(1, roomControl.getTypeCount(treasury));
        assertEquals(4 * 3000, goldControl.getGoldMax());
        assertEquals(500, stored(new Point(4, 1)));

        sell(new Point(1, 1));

        assertEquals(1, roomControl.getTypeCount(treasury));
        assertEquals(3 * 3000, goldControl.getGoldMax());
        assertEquals(500, keeper.getGold());
        assertEquals(500, stored(new Point(4, 1)));
    }

    /**
     * The victims of both chambers go on being tortured (DKII.EXE 0x4F1FB0)
     */
    @Test
    void victimsStayOnTheDevicesWhenACapturedTortureChamberIsJoined() {
        Point ownTile = new Point(2, 9);
        Point capturedTile = new Point(5, 9);
        world.getMapController().changeRoomOwner(capturedTile, ENEMY_ID);
        EntityId ownVictim = victim(ownTile);
        EntityId capturedVictim = victim(capturedTile);

        capture(capturedTile);

        IRoomController room = world.getMapController().getRoomControllerByCoordinates(ownTile);
        assertEquals(room, world.getMapController().getRoomControllerByCoordinates(capturedTile));
        assertEquals(2, room.getUsedCapacity(ObjectType.TORTUREE));
        Set<EntityId> devices = new HashSet<>();
        for (EntityId victim : List.of(ownVictim, capturedVictim)) {
            assertEquals(room.getEntityId(), entityData.getComponent(victim, Stored.class).room);
            CreatureTortured tortured = entityData.getComponent(victim, CreatureTortured.class);
            assertEquals(5, tortured.timeTortured);
            devices.add(tortured.device);
        }
        assertEquals(2, devices.size());
        assertTrue(room.getFloorFurniture().containsAll(devices));
    }

    /**
     * The fighters of both pits fight on (DKII.EXE 0x4D7E00, 0x458270)
     */
    @Test
    void fightersFightOnWhenACapturedCombatPitIsJoined() {
        Point ownTile = new Point(2, 13);
        Point capturedTile = new Point(5, 13);
        world.getMapController().changeRoomOwner(capturedTile, ENEMY_ID);
        EntityId ownFighter = fighter(ownTile);
        EntityId capturedFighter = fighter(capturedTile);

        capture(capturedTile);

        EntityId pit = world.getMapController().getRoomControllerByCoordinates(ownTile).getEntityId();
        assertEquals(pit, world.getMapController().getRoomControllerByCoordinates(capturedTile).getEntityId());
        for (EntityId fighter : List.of(ownFighter, capturedFighter)) {
            assertEquals(pit, entityData.getComponent(fighter, CombatPitFighter.class).pit);
            assertEquals(ENEMY_ID, entityData.getComponent(fighter, Owner.class).ownerId);
            assertEquals(KEEPER_ID, entityData.getComponent(fighter, Owner.class).controlId);
        }
    }

    private EntityId victim(Point tile) {
        EntityId victim = entityData.createEntity();
        RoomTortureeControl control = world.getMapController().getRoomControllerByCoordinates(tile).getObjectControl(ObjectType.TORTUREE);
        entityData.setComponent(victim, new CreatureTortured(5, 0, 0, control.addItem(victim, tile)));
        return victim;
    }

    private EntityId fighter(Point tile) {
        EntityId fighter = entityData.createEntity();
        entityData.setComponents(fighter, new Owner(ENEMY_ID, ENEMY_ID), new CreatureComponent());
        ((CombatPitController) world.getMapController().getRoomControllerByCoordinates(tile)).addFighter(fighter, tile);
        return fighter;
    }

    private void capture(Point tile) {
        while (world.getMapController().getMapData().getTile(tile).getOwnerId() != KEEPER_ID) {
            world.getMapController().applyClaimTile(tile, KEEPER_ID, null);
        }
    }

    @Test
    void sellingAPrisonTileKeepsThePrisonersOnTheOtherTiles() {
        EntityId inside = prisoner(new Point(2, 5));
        EntityId onSoldTile = prisoner(new Point(4, 5));

        sell(new Point(4, 5));

        IRoomController room = world.getMapController().getRoomControllerByCoordinates(new Point(2, 5));
        assertEquals(room.getEntityId(), entityData.getComponent(inside, Stored.class).room);
        assertEquals(1, room.getUsedCapacity(ObjectType.PRISONER));
        assertNotNull(entityData.getComponent(inside, CreatureImprisoned.class));
        assertNull(entityData.getComponent(onSoldTile, Stored.class));
    }

    private EntityId prisoner(Point tile) {
        EntityId prisoner = entityData.createEntity();
        entityData.setComponent(prisoner, new Position(0, WorldUtils.pointToVector3f(tile)));
        entityData.setComponent(prisoner, new CreatureImprisoned(0, 0));
        world.getMapController().getRoomControllerByCoordinates(tile).getObjectControl(ObjectType.PRISONER).addItem(prisoner, tile);
        return prisoner;
    }

    private void sell(Point tile) {
        world.sell(new Vector2f(tile.x, tile.y), new Vector2f(tile.x, tile.y), KEEPER_ID);
        world.processRoomActions();
    }

    private int stored(Point tile) {
        return world.getMapController().getRoomControllerByCoordinates(tile).getObjectControl(ObjectType.GOLD).getCurrentCapacity();
    }

    private List<Integer> looseGold() {
        return entityData.findEntities(new FieldFilter<>(Owner.class, "ownerId", Player.NEUTRAL_PLAYER_ID), Owner.class, Gold.class).stream()
                .map(id -> entityData.getComponent(id, Gold.class).gold).filter(gold -> gold > 0).toList();
    }

    /**
     * A map of the keeper's path. Treasuries on (1, 1) to (2, 1) and on
     * (4, 1), a Prison from (1, 4) to (4, 6), a Torture Chamber from (1, 8) to
     * (3, 10) and a Combat Pit from (1, 12) to (3, 14). Next to those two are
     * another chamber and pit, up to x = 6, that don't belong to the keeper
     */
    private GameWorldController world() {
        GameMap map = new GameMap(8, 16);
        for (int x = 0; x < 8; x++) {
            for (int y = 0; y < 16; y++) {
                boolean fightOrTorture = x >= 1 && x <= 6 && (y >= 8 && y <= 10 || y >= 12 && y <= 14);
                short ownerId = fightOrTorture && x >= 4 ? ENEMY_ID : KEEPER_ID;
                short terrainId = y == 1 && (x == 1 || x == 2 || x == 4) ? TREASURY_TERRAIN_ID
                        : x >= 1 && x <= 4 && y >= 4 && y <= 6 ? PRISON_TERRAIN_ID
                        : fightOrTorture ? y <= 10 ? TORTURE_CHAMBER_TERRAIN_ID : COMBAT_PIT_TERRAIN_ID : PATH_ID;
                map.getTiles()[x][y] = new Tile() {

                    @Override
                    public short getTerrainId() {
                        return terrainId;
                    }

                    @Override
                    public short getPlayerId() {
                        return ownerId;
                    }
                };
            }
        }
        GameObject goldPile = GameObjectFixtures.goldPile();
        GameObject furniture = GameObjectFixtures.gameObject("Furniture");
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getGameLevel" ->
                CreatureSleepFixtures.level(4);
            case "getTerrain" ->
                switch ((short) args[0]) {
                    case PATH_ID -> path;
                    case PRISON_TERRAIN_ID -> prisonTerrain;
                    case TORTURE_CHAMBER_TERRAIN_ID -> tortureChamberTerrain;
                    case COMBAT_PIT_TERRAIN_ID -> combatPitTerrain;
                    default -> treasuryTerrain;
                };
            case "getRoomByTerrain" ->
                switch ((short) args[0]) {
                    case PRISON_TERRAIN_ID -> prison;
                    case TORTURE_CHAMBER_TERRAIN_ID -> tortureChamber;
                    case COMBAT_PIT_TERRAIN_ID -> combatPit;
                    default -> treasury;
                };
            case "getRoomById" ->
                Stream.of(prison, tortureChamber, combatPit).filter(room -> room.getRoomId() == ((Number) args[0]).shortValue()).findFirst().orElse(treasury);
            case "getObject" ->
                ((Number) args[0]).shortValue() == ObjectsController.OBJECT_GOLD_ID || ((Number) args[0]).shortValue() == ObjectsController.OBJECT_GOLD_PILE_ID ? goldPile : furniture;
            case "getPlayer" ->
                new Player();
            case "getThings", "getPlayers" ->
                List.of();
            default ->
                null;
        });
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" ->
                kwdFile;
            case "getPlayers" ->
                Map.of(KEEPER_ID, keeper);
            default ->
                keeper;
        });
        IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (name, args) -> List.of());
        Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> settings = Map.of(
                Variable.MiscVariable.MiscType.CONVERT_ROOM_HEALTH,
                VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.CONVERT_ROOM_HEALTH, 40),
                Variable.MiscVariable.MiscType.MAX_GOLD_PER_TREASURY_TILE,
                VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.MAX_GOLD_PER_TREASURY_TILE, 3000),
                Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY,
                VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY, 9999),
                Variable.MiscVariable.MiscType.PIT_PERCENTAGE_DAMAGE_TAKEN_OF_NORMAL_COMBAT,
                VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.PIT_PERCENTAGE_DAMAGE_TAKEN_OF_NORMAL_COMBAT, 20),
                Variable.MiscVariable.MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST,
                VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST, 50));

        // The traps listen to the tiles and look the map up through the game world
        GameWorldController[] worldHolder = new GameWorldController[1];
        GameWorldController gameWorld = new GameWorldController(
                proxy(IGameController.class, (name, args) -> switch (name) {
                    case "getEntityLookupService" ->
                        lookup;
                    case "getGameWorldController" ->
                        worldHolder[0];
                    default ->
                        null;
                }),
                levelInfo, entityData, settings,
                Map.of(KEEPER_ID, proxy(IPlayerController.class, (name, args) -> switch (name) {
                    case "getRoomControl" ->
                        roomControl;
                    case "getGoldControl" ->
                        goldControl;
                    default ->
                        null;
                })), null, proxy(GameEventService.class, (name, args) -> null));
        worldHolder[0] = gameWorld;
        gameWorld.setEntityPositionLookup(lookup);
        return gameWorld;
    }

    @FunctionalInterface
    private interface Handler {

        Object handle(String name, Object[] args);
    }

    private static <T> T proxy(Class<T> type, Handler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.handle(method.getName(), args)));
    }
}
