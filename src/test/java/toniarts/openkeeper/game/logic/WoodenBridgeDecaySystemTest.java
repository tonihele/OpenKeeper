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
package toniarts.openkeeper.game.logic;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.MapTile;
import toniarts.openkeeper.game.component.WoodenBridgeDecay;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.tools.convert.map.BridgeRoomFixtures;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class WoodenBridgeDecaySystemTest {

    private static final int TICKS_PER_SECOND = 4;
    private static final int BEAT = 5 * TICKS_PER_SECOND;
    private static final int BURN_EFFECT = 37;

    private final EntityData entityData = new DefaultEntityData();
    private final EntityId room = new EntityId(1000);
    private final List<Point> destroyed = new ArrayList<>();
    private final List<Vector3f> effects = new ArrayList<>();
    private int tick;

    @Test
    void woodenBridgeOnLavaBurns() {
        EntityId tile = entityData.createEntity();

        startSystem(BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID, Tile.BridgeTerrainType.LAVA, tile);

        assertNotNull(entityData.getComponent(tile, WoodenBridgeDecay.class));
        assertEquals(0, getStage(tile));
    }

    /**
     * The room's id shifts its beat, as in DK II
     */
    @Test
    void stageGoesUpWithTheBeatOfTheRoom() {
        EntityId tile = burningTile(0, room, 0);
        EntityId other = burningTile(1, new EntityId(room.getId() + 3), 0);
        WoodenBridgeDecaySystem system = createSystem();

        tick(system, BEAT - 4);
        assertEquals(0, getStage(other));
        tick(system, 1);
        assertEquals(1, getStage(other));
        assertEquals(0, getStage(tile));
        tick(system, 3);
        assertEquals(1, getStage(tile));
        tick(system, BEAT - 1);
        assertEquals(1, getStage(tile));
        tick(system, 1);
        assertEquals(2, getStage(tile));
    }

    @Test
    void bridgeGoesOneTilePerTickWithTheEffectOfTheRoom() {
        for (int x = 0; x < 3; x++) {
            burningTile(x, room, 0);
        }
        WoodenBridgeDecaySystem system = createSystem();

        tick(system, 8 * BEAT - 1);
        assertEquals(List.of(), destroyed);

        for (int x = 0; x < 3; x++) {
            tick(system, 1);
            assertEquals(x + 1, destroyed.size());
            assertEquals(new Point(x, 0), destroyed.getLast());
            assertEquals(new Vector3f(x, WorldUtils.FLOOR_HEIGHT, 0), effects.getLast());
        }
        tick(system, BEAT);
        assertEquals(3, destroyed.size());
        assertEquals(3, effects.size());
    }

    @Test
    void tileBuiltLaterHasItsOwnStage() {
        EntityId old = burningTile(0, room, 7);
        EntityId added = burningTile(1, room, 0);
        WoodenBridgeDecaySystem system = createSystem();

        tick(system, BEAT);

        assertEquals(List.of(new Point(0, 0)), destroyed);
        assertNull(entityData.getComponent(old, WoodenBridgeDecay.class));
        assertEquals(1, getStage(added));
    }

    @Test
    void woodenBridgeOnWaterDoesNotBurn() {
        EntityId tile = entityData.createEntity();

        startSystem(BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID, Tile.BridgeTerrainType.WATER, tile);

        assertNull(entityData.getComponent(tile, WoodenBridgeDecay.class));
    }

    @Test
    void stoneBridgeOnLavaDoesNotBurn() {
        EntityId tile = entityData.createEntity();

        startSystem(BridgeRoomFixtures.STONE_BRIDGE_TERRAIN_ID, Tile.BridgeTerrainType.LAVA, tile);

        assertNull(entityData.getComponent(tile, WoodenBridgeDecay.class));
    }

    @Test
    void heroStoneBridgeOnLavaDoesNotBurn() {
        EntityId tile = entityData.createEntity();

        startSystem(BridgeRoomFixtures.HERO_STONE_BRIDGE_TERRAIN_ID, Tile.BridgeTerrainType.LAVA, tile);

        assertNull(entityData.getComponent(tile, WoodenBridgeDecay.class));
    }

    private void startSystem(short terrainId, Tile.BridgeTerrainType bridgeTerrainType, EntityId tileEntity) {
        new WoodenBridgeDecaySystem(entityData, () -> 0, null, kwdFile(),
                mapController(oneTileMap(tile(terrainId, bridgeTerrainType, tileEntity))), null);
    }

    private EntityId burningTile(int x, EntityId room, int stage) {
        MapTile mapTile = new MapTile(0, BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID, Tile.BridgeTerrainType.LAVA,
                new Point(x, 0), x);
        mapTile.room = room;
        EntityId tile = entityData.createEntity();
        entityData.setComponents(tile, mapTile, new WoodenBridgeDecay(stage));
        return tile;
    }

    private int getStage(EntityId tile) {
        return entityData.getComponent(tile, WoodenBridgeDecay.class).stage;
    }

    /**
     * A system on a map with just the burning tiles
     */
    private WoodenBridgeDecaySystem createSystem() {
        IGameWorldController gameWorldController = proxy(IGameWorldController.class, (method, args) -> {
            for (Object p : (Collection<?>) args[0]) {
                destroyed.add((Point) p);
                entityData.findEntities(null, MapTile.class, WoodenBridgeDecay.class).stream()
                        .filter(id -> entityData.getComponent(id, MapTile.class).p.equals(p))
                        .forEach(id -> entityData.removeComponent(id, WoodenBridgeDecay.class));
            }
            return null;
        });
        GameEventService gameEventService = proxy(GameEventService.class, (method, args) -> {
            assertEquals(BURN_EFFECT, args[0]);
            effects.add((Vector3f) args[1]);
            return null;
        });
        IMapDataInformation<IMapTileController> emptyMap = proxy(IMapDataInformation.class, (method, args) -> 0);
        return new WoodenBridgeDecaySystem(entityData, () -> tick / (double) TICKS_PER_SECOND, gameWorldController, kwdFile(),
                mapController(emptyMap), gameEventService);
    }

    private void tick(WoodenBridgeDecaySystem system, int ticks) {
        for (int i = 0; i < ticks; i++) {
            tick++;
            system.processTick(1f / TICKS_PER_SECOND);
        }
    }

    private static IKwdFile kwdFile() {
        Map<Short, Room> roomsByTerrain = Map.of(
                BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID, BridgeRoomFixtures.woodenBridge(),
                BridgeRoomFixtures.STONE_BRIDGE_TERRAIN_ID, BridgeRoomFixtures.stoneBridge(),
                BridgeRoomFixtures.HERO_STONE_BRIDGE_TERRAIN_ID, BridgeRoomFixtures.heroStoneBridge());
        List<Terrain> terrains = List.of(
                bridgeTerrain(BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID),
                bridgeTerrain(BridgeRoomFixtures.STONE_BRIDGE_TERRAIN_ID),
                bridgeTerrain(BridgeRoomFixtures.HERO_STONE_BRIDGE_TERRAIN_ID));
        return proxy(IKwdFile.class, (method, args) -> switch (method) {
            case "getTerrainList" -> terrains;
            case "getRoomByTerrain" -> roomsByTerrain.get((Short) args[0]);
            case "getRoomById" -> roomsByTerrain.get(BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID);
            case "getGameLevel" -> CreatureSleepFixtures.level(TICKS_PER_SECOND);
            default -> throw new UnsupportedOperationException(method);
        });
    }

    private static Terrain bridgeTerrain(short terrainId) {
        return TerrainFixtures.terrain(terrainId, TerrainFixtures.flags(Terrain.TerrainFlag.OWNABLE,
                Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.ATTACKABLE), 0, 2000, 2000, (short) 0);
    }

    private static IMapTileController tile(short terrainId, Tile.BridgeTerrainType bridgeTerrainType,
            EntityId entityId) {
        return proxy(IMapTileController.class, (method, args) -> switch (method) {
            case "getTerrainId" -> terrainId;
            case "getBridgeTerrainType" -> bridgeTerrainType;
            case "getEntityId" -> entityId;
            default -> throw new UnsupportedOperationException(method);
        });
    }

    private static IMapDataInformation<IMapTileController> oneTileMap(IMapTileController tile) {
        return proxy(IMapDataInformation.class, (method, args) -> switch (method) {
            case "getWidth", "getHeight" -> 1;
            case "getTile" -> tile;
            default -> throw new UnsupportedOperationException(method);
        });
    }

    private static IMapController mapController(IMapDataInformation<IMapTileController> mapData) {
        return proxy(IMapController.class, (method, args) -> switch (method) {
            case "getMapData" -> mapData;
            default -> throw new UnsupportedOperationException(method);
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<?> type, Handler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.invoke(method.getName(), args));
    }

    @FunctionalInterface
    private interface Handler {

        Object invoke(String method, Object[] args);
    }
}
