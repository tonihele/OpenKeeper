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

import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import toniarts.openkeeper.game.component.MapTile;
import toniarts.openkeeper.game.component.WoodenBridgeDecay;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.utils.WorldUtils;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Burns the wooden bridges over lava away. As in DK II (DKII.EXE 0x4D5FA0) each tile has its own stage, and all tiles of a
 * room go up one every 5 seconds. Of the tiles that have reached the last one, a room loses one per game tick. DK II starts
 * the rest of the bridge again from 0 when it loses a tile (0x4ED7B0). That looks like a bug, so here they keep their stage.
 */
public final class WoodenBridgeDecaySystem implements IGameLogicUpdatable {

    private static final short WOODEN_BRIDGE_ROOM_ID = 8;
    private static final int STAGE_SECONDS = 5;

    private final EntityData entityData;
    private final EntitySet decayingTiles;
    private final IGameTimer gameTimer;
    private final IGameWorldController gameWorldController;
    private final IKwdFile kwdFile;
    private final GameEventService gameEventService;

    public WoodenBridgeDecaySystem(EntityData entityData, IGameTimer gameTimer,
            IGameWorldController gameWorldController, IKwdFile kwdFile,
            IMapController mapController, GameEventService gameEventService) {
        this.entityData = entityData;
        this.gameTimer = gameTimer;
        this.gameWorldController = gameWorldController;
        this.kwdFile = kwdFile;
        this.gameEventService = gameEventService;
        initializeExistingBridges(mapController);
        decayingTiles = entityData.getEntities(WoodenBridgeDecay.class, MapTile.class);
    }

    private void initializeExistingBridges(IMapController mapController) {
        Set<Short> woodenBridgeTerrainIds = new HashSet<>();
        for (Terrain terrain : kwdFile.getTerrainList()) {
            Room room = kwdFile.getRoomByTerrain(terrain.getTerrainId());
            if (room != null && room.getRoomId() == WOODEN_BRIDGE_ROOM_ID) {
                woodenBridgeTerrainIds.add(terrain.getTerrainId());
            }
        }

        for (int x = 0; x < mapController.getMapData().getWidth(); x++) {
            for (int y = 0; y < mapController.getMapData().getHeight(); y++) {
                IMapTileInformation tile = mapController.getMapData().getTile(x, y);
                if (woodenBridgeTerrainIds.contains(tile.getTerrainId())
                        && tile.getBridgeTerrainType() == Tile.BridgeTerrainType.LAVA
                        && entityData.getComponent(tile.getEntityId(), WoodenBridgeDecay.class) == null) {
                    entityData.setComponent(tile.getEntityId(), new WoodenBridgeDecay(0));
                }
            }
        }
    }

    @Override
    public void processTick(float tpf) {
        decayingTiles.applyChanges();
        int ticksPerSecond = kwdFile.getGameLevel().getTicksPerSec();
        long tick = Math.round(gameTimer.getGameTime() * ticksPerSecond);
        Map<EntityId, MapTile> goneByRoom = new HashMap<>();
        for (Entity entity : decayingTiles) {
            MapTile tile = entity.get(MapTile.class);
            int stage = entity.get(WoodenBridgeDecay.class).stage;
            if (stage < WoodenBridgeDecay.GONE_STAGE
                    && (tick + tile.room.getId()) % (STAGE_SECONDS * ticksPerSecond) == 0) {
                stage++;
                entityData.setComponent(entity.getId(), new WoodenBridgeDecay(stage));
            }
            if (stage >= WoodenBridgeDecay.GONE_STAGE) {
                goneByRoom.merge(tile.room, tile, (first, second) -> first.index < second.index ? first : second);
            }
        }
        if (!goneByRoom.isEmpty()) {
            gameWorldController.destroyRoomTiles(goneByRoom.values().stream().map(tile -> tile.p).toList());
            int effectId = kwdFile.getRoomById(WOODEN_BRIDGE_ROOM_ID).getEffects().getFirst();
            if (effectId != 0) {
                for (MapTile tile : goneByRoom.values()) {
                    // DK II lifts what starts under the floor up to it (0x446C70)
                    gameEventService.emitEffect(effectId, WorldUtils.pointToVector3f(tile.p).setY(WorldUtils.FLOOR_HEIGHT), 0);
                }
            }
        }
    }

    @Override
    public void start() {
    }

    @Override
    public void stop() {
        decayingTiles.release();
    }
}
