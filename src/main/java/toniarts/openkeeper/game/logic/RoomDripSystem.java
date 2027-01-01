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
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntitySet;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.game.component.RoomDrips;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.map.WallSection;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.Utils;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Lets water drip from the ceiling of the Combat Pits and the Torture Chambers,
 * and flies buzz in them. As in DK II (0x4D7A60 and 0x4F1D60) the room puts its
 * first effect, the "Drip Effect", on a random tile every 0 to 4 seconds, and
 * its second one, the "Flies Effect", every 0 to 32 seconds.
 */
public final class RoomDripSystem implements IGameLogicUpdatable {

    private static final short TORTURE_CHAMBER_ROOM_ID = 12;
    private static final short COMBAT_PIT_ROOM_ID = 16;
    private static final int DRIP_EFFECT_INDEX = 0;
    private static final int FLIES_EFFECT_INDEX = 1;
    private static final int DRIP_INTERVAL_SECONDS = 4;
    private static final int FLIES_INTERVAL_SECONDS = 32;

    private final EntityData entityData;
    private final IKwdFile kwdFile;
    private final IMapController mapController;
    private final IGameTimer gameTimer;
    private final GameEventService gameEventService;
    private final RandomGenerator random = Utils.getRandom();
    private final EntitySet rooms;

    public RoomDripSystem(EntityData entityData, IKwdFile kwdFile, IMapController mapController, IGameTimer gameTimer,
            GameEventService gameEventService) {
        this.entityData = entityData;
        this.kwdFile = kwdFile;
        this.mapController = mapController;
        this.gameTimer = gameTimer;
        this.gameEventService = gameEventService;
        rooms = entityData.getEntities(RoomComponent.class);
    }

    @Override
    public void processTick(float tpf) {
        rooms.applyChanges();

        double gameTime = gameTimer.getGameTime();
        for (Entity entity : rooms) {
            RoomComponent roomComponent = entity.get(RoomComponent.class);
            IRoomController room = mapController.getRoomController(entity.getId());
            if (roomComponent.roomId != TORTURE_CHAMBER_ROOM_ID && roomComponent.roomId != COMBAT_PIT_ROOM_ID
                    || roomComponent.destroyed || room == null) {
                continue;
            }

            // Both are due at once in a new room
            RoomDrips timers = entityData.getComponent(entity.getId(), RoomDrips.class);
            boolean drips = timers == null || timers.nextDripTime <= gameTime;
            boolean flies = timers == null || timers.nextFliesTime <= gameTime;
            if (!drips && !flies) {
                continue;
            }
            entityData.setComponent(entity.getId(), new RoomDrips(
                    drips ? gameTime + getInterval(DRIP_INTERVAL_SECONDS) : timers.nextDripTime,
                    flies ? gameTime + getInterval(FLIES_INTERVAL_SECONDS) : timers.nextFliesTime));

            RoomInstance roomInstance = room.getRoomInstance();
            List<Point> insideTiles = roomInstance.getCoordinates().stream().filter(roomInstance::isInsideTile).toList();
            if (drips) {

                // Water also drips on the tiles along the ornate pieces of the walls (0x4E8210)
                Set<Point> tiles = new LinkedHashSet<>(insideTiles);
                tiles.addAll(WallSection.findOrnateWallTiles(roomInstance).keySet());
                emitEffect(room, DRIP_EFFECT_INDEX, new ArrayList<>(tiles));
            }
            if (flies) {
                emitEffect(room, FLIES_EFFECT_INDEX, insideTiles);
            }
        }
    }

    private void emitEffect(IRoomController room, int effectIndex, List<Point> tiles) {
        int effectId = room.getRoom().getEffects().get(effectIndex);
        if (effectId != 0 && !tiles.isEmpty()) {
            Point tile = tiles.get(random.nextInt(tiles.size()));
            gameEventService.emitEffect(effectId, WorldUtils.pointToVector3f(tile).setY(WorldUtils.FLOOR_HEIGHT), 0);
        }
    }

    /**
     * DK II counts a random number of whole game ticks down to 0, and acts in
     * the tick after that
     */
    private double getInterval(int seconds) {
        int ticksPerSecond = kwdFile.getGameLevel().getTicksPerSec();
        return (random.nextInt(seconds * ticksPerSecond) + 1) / (double) ticksPerSecond;
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        rooms.release();
    }

}
