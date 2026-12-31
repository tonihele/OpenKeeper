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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.OptionLevel;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.listener.MapListener;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * Who owns a wall once it is dug out or repaired, what mining gems gives, and
 * what is left of the traps on an enemy floor that is taken
 */
class DugOutWallTest {

    private static final short KEEPER_ID = 3;
    private static final short HERO_ID = Player.GOOD_PLAYER_ID;
    private static final short WALL_ID = 9;

    @Test
    void wallDugOutByAnEnemyBelongsToNobody() {

        // A wall falls to its destroyed type, left at 0 here, which the level gives as rock
        Terrain wall = TerrainFixtures.terrain(WALL_ID, flags(Terrain.TerrainFlag.SOLID, Terrain.TerrainFlag.OWNABLE), 0, 10, 10, WALL_ID);
        Terrain rock = TerrainFixtures.terrain((short) 0, flags(Terrain.TerrainFlag.SOLID), 0, 100, 100, WALL_ID);
        GameMap map = new GameMap(1, 1);
        map.getTiles()[0][0] = new Tile() {

            @Override
            public short getTerrainId() {
                return WALL_ID;
            }

            @Override
            public short getPlayerId() {
                return KEEPER_ID;
            }
        };
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                (short) args[0] == WALL_ID ? wall : rock;
            case "getGameLevel" ->
                CreatureSleepFixtures.level(4);
            case "getThings" ->
                List.of();
            default ->
                throw new UnsupportedOperationException(name);
        });
        Keeper keeper = new Keeper(false, KEEPER_ID);
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> "getPlayer".equals(name) ? keeper : Map.of(KEEPER_ID, keeper));
        MapController mapController = new MapController(kwdFile, null,
                Map.of(MiscType.DIG_ENEMY_WALL_HEALTH, CreatureSleepFixtures.variable(MiscType.DIG_ENEMY_WALL_HEALTH, 100)),
                null, new DefaultEntityData(), levelInfo, proxy(GameEventService.class, (name, args) -> null));

        mapController.damageTile(new Point(0, 0), HERO_ID, null);

        IMapTileController tile = mapController.getMapData().getTile(0, 0);
        assertEquals(0, tile.getTerrainId());
        assertEquals(Player.NEUTRAL_PLAYER_ID, tile.getOwnerId());
    }

    /**
     * With the fog of war option off, the whole map is revealed to every
     * keeper when the game starts (DK II 0x50C800)
     */
    @Test
    void fogOfWarOptionOffRevealsTheMapToEveryKeeper() {
        Terrain wall = TerrainFixtures.terrain(WALL_ID, flags(Terrain.TerrainFlag.SOLID), 0, 10, 10, WALL_ID);
        GameMap map = new GameMap(1, 1);
        map.getTiles()[0][0] = new Tile() {

            @Override
            public short getTerrainId() {
                return WALL_ID;
            }

            @Override
            public short getPlayerId() {
                return Player.NEUTRAL_PLAYER_ID;
            }
        };
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                wall;
            case "getThings" ->
                List.of();
            default ->
                throw new UnsupportedOperationException(name);
        });
        short otherKeeperId = 4;
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> Map.of(KEEPER_ID, new Keeper(false, KEEPER_ID),
                otherKeeperId, new Keeper(true, otherKeeperId),
                HERO_ID, new Keeper(false, HERO_ID),
                Player.NEUTRAL_PLAYER_ID, new Keeper(false, Player.NEUTRAL_PLAYER_ID)));
        MapController mapController = new MapController(kwdFile, null, Map.of(), null, new DefaultEntityData(), levelInfo,
                proxy(GameEventService.class, (name, args) -> null));
        List<Short> revealed = new ArrayList<>();
        mapController.addListener(proxy(MapListener.class, (name, args) -> {
            if (name.equals("onFogOfWarDisabled")) {
                revealed.add((Short) args[0]);
            }
            return null;
        }));

        mapController.setFogOfWar(true);
        assertEquals(List.of(), revealed);

        mapController.setFogOfWar(false);
        revealed.sort(null);
        assertEquals(List.of(KEEPER_ID, otherKeeperId), revealed);
    }

    @Test
    void gemsPayOnEveryBlowAndTakeNoDamage() {
        Terrain gems = TerrainFixtures.terrain(WALL_ID, flags(Terrain.TerrainFlag.SOLID, Terrain.TerrainFlag.IMPENETRABLE), 1, 100, 100, WALL_ID);
        GameMap map = new GameMap(1, 1);
        map.getTiles()[0][0] = new Tile() {

            @Override
            public short getTerrainId() {
                return WALL_ID;
            }
        };
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                gems;
            case "getGameLevel" ->
                CreatureSleepFixtures.level(4);
            case "getThings" ->
                List.of();
            default ->
                throw new UnsupportedOperationException(name);
        });
        Keeper keeper = new Keeper(false, KEEPER_ID);
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> "getPlayer".equals(name) ? keeper : Map.of(KEEPER_ID, keeper));
        MapController mapController = new MapController(kwdFile, null,
                Map.of(MiscType.MINE_GOLD_HEALTH, CreatureSleepFixtures.variable(MiscType.MINE_GOLD_HEALTH, 75),
                        MiscType.GOLD_MINED_FROM_GEMS, CreatureSleepFixtures.variable(MiscType.GOLD_MINED_FROM_GEMS, 25)),
                null, new DefaultEntityData(), levelInfo, proxy(GameEventService.class, (name, args) -> null));

        for (int blow = 0; blow < 3; blow++) {
            assertEquals(25, mapController.damageTile(new Point(0, 0), KEEPER_ID, null));
        }

        assertEquals(100, mapController.getMapData().getTile(0, 0).getHealth());
    }

    @Test
    void goldDensityOptionHalvesOrDoublesTheGoldOfTheSeams() {

        // A blow that takes half of the health of the seam releases half of its gold
        assertEquals(1500, goldMinedWithABlow(OptionLevel.NORMAL));
        assertEquals(750, goldMinedWithABlow(OptionLevel.LOW));
        assertEquals(3000, goldMinedWithABlow(OptionLevel.HIGH));
    }

    private static int goldMinedWithABlow(OptionLevel goldDensity) {
        short goldId = 6;
        short gemsId = 7;
        Map<Short, Terrain> terrains = Map.of(
                goldId, TerrainFixtures.terrain(goldId, flags(Terrain.TerrainFlag.SOLID), 3000, 660, 660, goldId),
                gemsId, TerrainFixtures.terrain(gemsId, flags(Terrain.TerrainFlag.SOLID, Terrain.TerrainFlag.IMPENETRABLE), 1, 100, 100, gemsId));
        GameMap map = TerrainFixtures.map(new short[][]{{goldId, gemsId}},
                new short[][]{{Player.NEUTRAL_PLAYER_ID, Player.NEUTRAL_PLAYER_ID}});
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                terrains.get((Short) args[0]);
            case "getGameLevel" ->
                CreatureSleepFixtures.level(4);
            case "getThings" ->
                List.of();
            default ->
                throw new UnsupportedOperationException(name);
        });
        Keeper keeper = new Keeper(false, KEEPER_ID);
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> name.equals("getPlayer") ? keeper : Map.of(KEEPER_ID, keeper));
        DefaultEntityData entityData = new DefaultEntityData();
        MapController mapController = new MapController(kwdFile, null,
                Map.of(MiscType.MINE_GOLD_HEALTH, CreatureSleepFixtures.variable(MiscType.MINE_GOLD_HEALTH, 1320)),
                null, entityData, levelInfo, proxy(GameEventService.class, (name, args) -> null));

        mapController.setGoldDensity(goldDensity);

        assertEquals(1, mapController.getMapData().getTile(1, 0).getGold(), "The gems stay as they are");
        int gold = mapController.damageTile(new Point(0, 0), KEEPER_ID, null);
        assertEquals(gold, mapController.getMapData().getTile(0, 0).getGold(), "Half of the gold is left in the seam");

        mapController.setGoldDensity(OptionLevel.NORMAL);
        assertEquals(2 * gold, entityData.getComponent(mapController.getMapData().getTile(0, 0).getEntityId(), Gold.class).maxGold,
                "The normal setting leaves a mined seam as it is");
        return gold;
    }

    @Test
    void nobodysWallIsRepairedAndStaysNobodys() {
        Terrain wall = TerrainFixtures.terrain(WALL_ID, flags(Terrain.TerrainFlag.SOLID, Terrain.TerrainFlag.OWNABLE), 0, 400, 900, WALL_ID);
        GameMap map = new GameMap(1, 1);
        map.getTiles()[0][0] = new Tile() {

            @Override
            public short getTerrainId() {
                return WALL_ID;
            }

            @Override
            public short getPlayerId() {
                return Player.NEUTRAL_PLAYER_ID;
            }
        };
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                wall;
            case "getThings" ->
                List.of();
            case "getGameLevel" ->
                CreatureSleepFixtures.level(4);
            default ->
                throw new UnsupportedOperationException(name);
        });
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> Map.of(KEEPER_ID, new Keeper(false, KEEPER_ID),
                Player.NEUTRAL_PLAYER_ID, new Keeper(false, Player.NEUTRAL_PLAYER_ID)));
        MapController mapController = new MapController(kwdFile, null,
                Map.of(MiscType.REINFORCE_WALL_HEALTH, CreatureSleepFixtures.variable(MiscType.REINFORCE_WALL_HEALTH, 100)),
                null, new DefaultEntityData(), levelInfo, proxy(GameEventService.class, (name, args) -> null));
        IMapTileController tile = mapController.getMapData().getTile(0, 0);

        mapController.applyClaimTile(new Point(0, 0), KEEPER_ID, null);
        assertTrue(tile.getHealth() > 400);
        for (int blow = 0; blow < 100; blow++) {
            mapController.applyClaimTile(new Point(0, 0), KEEPER_ID, null);
        }

        assertEquals(900, tile.getHealth());
        assertEquals(WALL_ID, tile.getTerrainId());
        assertEquals(Player.NEUTRAL_PLAYER_ID, tile.getOwnerId());
    }

    @Test
    void takingAnEnemyFloorDestroysTheTrapsOnIt() {
        short floorId = 10;
        Terrain floor = TerrainFixtures.terrain(floorId, flags(Terrain.TerrainFlag.OWNABLE), 0, 1000, 1000, floorId);
        Terrain path = TerrainFixtures.terrain((short) 0, flags(), 0, 10, 10, (short) 0);
        GameMap map = new GameMap(2, 1);
        for (int x = 0; x < 2; x++) {
            map.getTiles()[x][0] = new Tile() {

                @Override
                public short getTerrainId() {
                    return floorId;
                }

                @Override
                public short getPlayerId() {
                    return KEEPER_ID;
                }
            };
        }
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                (short) args[0] == floorId ? floor : path;
            case "getThings" ->
                List.of();
            case "getGameLevel" ->
                ShotFixtures.gameLevel(4);
            default ->
                throw new UnsupportedOperationException(name);
        });
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> "getPlayer".equals(name) ? new Keeper(false, KEEPER_ID)
                : Map.of(KEEPER_ID, new Keeper(false, KEEPER_ID)));
        EntityData entityData = new DefaultEntityData();
        EntityId trapOnTheFloor = trap(entityData, 0);
        EntityId trapNextToIt = trap(entityData, 1);
        MapController mapController = new MapController(kwdFile, null,
                Map.of(MiscType.ATTACK_TILE_HEALTH, CreatureSleepFixtures.variable(MiscType.ATTACK_TILE_HEALTH, 100)),
                null, entityData, levelInfo, proxy(GameEventService.class, (name, args) -> null));
        mapController.setEntityPositionLookup(proxy(IEntityPositionLookup.class,
                (name, args) -> ((Point) args[0]).x == 0 ? List.of(trapOnTheFloor) : List.of()));

        mapController.damageTile(new Point(0, 0), HERO_ID, null);
        assertNull(entityData.getComponent(trapOnTheFloor, Damage.class));
        while (mapController.getMapData().getTile(0, 0).getOwnerId() == KEEPER_ID) {
            mapController.damageTile(new Point(0, 0), HERO_ID, null);
        }

        assertEquals(50, entityData.getComponent(trapOnTheFloor, Damage.class).damage);
        assertNull(entityData.getComponent(trapNextToIt, Damage.class));
    }

    private static EntityId trap(EntityData entityData, int x) {
        EntityId trap = entityData.createEntity();
        entityData.setComponents(trap, new TrapComponent((short) 1), new Health(50, 50),
                new Position(0, new Vector3f(x, 0, 0)));
        return trap;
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
