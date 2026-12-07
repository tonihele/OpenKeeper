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
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.game.component.WorkshopSteam;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Lets the Workshops steam, whether anybody works in them or not. As in the
 * original (DKII.EXE 0x4F4B20) a Workshop puts its "Workshop Steam" effect, the
 * third effect of the room data, on one of its furniture tiles every 8 to 24
 * seconds and hisses from there.
 */
public final class WorkshopSteamSystem implements IGameLogicUpdatable {

    /**
     * Which of the room's effects is the steam
     */
    private static final int STEAM_EFFECT_INDEX = 2;
    private static final int FIRST_INTERVAL_RANGE_SECONDS = 4;
    private static final int MIN_INTERVAL_SECONDS = 8;
    private static final int INTERVAL_RANGE_SECONDS = 16;

    private final EntityData entityData;
    private final IKwdFile kwdFile;
    private final IMapController mapController;
    private final IGameTimer gameTimer;
    private final GameEventService gameEventService;
    private final Random random = new Random();
    private final EntitySet rooms;

    public WorkshopSteamSystem(EntityData entityData, IKwdFile kwdFile, IMapController mapController, IGameTimer gameTimer,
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
        int ticksPerSecond = kwdFile.getGameLevel().getTicksPerSec();
        for (Entity entity : rooms) {
            IRoomController room = mapController.getRoomController(entity.getId());
            if (entity.get(RoomComponent.class).destroyed || room == null || !room.hasObjectControl(ObjectType.MANUFACTURER)) {
                continue;
            }

            // The original counts whole game ticks, a new Workshop waits less than four seconds for its first steam
            WorkshopSteam steam = entityData.getComponent(entity.getId(), WorkshopSteam.class);
            if (steam == null) {
                entityData.setComponent(entity.getId(), new WorkshopSteam(gameTime
                        + random.nextInt(FIRST_INTERVAL_RANGE_SECONDS * ticksPerSecond) / (double) ticksPerSecond));
            } else if (steam.nextTime <= gameTime) {
                entityData.setComponent(entity.getId(), new WorkshopSteam(gameTime + MIN_INTERVAL_SECONDS
                        + random.nextInt(INTERVAL_RANGE_SECONDS * ticksPerSecond) / (double) ticksPerSecond));
                steam(room);
            }
        }
    }

    /**
     * Steam rises from the floor of a random furniture tile. The original picks among the inside tiles of the room
     * that are on the furniture chessboard, which are the tiles the floor furniture stands on
     */
    private void steam(IRoomController room) {
        List<Integer> effects = room.getRoom().getEffects();
        Set<EntityId> furniture = room.getFloorFurniture();
        if (effects.size() <= STEAM_EFFECT_INDEX || effects.get(STEAM_EFFECT_INDEX) == 0 || furniture.isEmpty()) {
            return;
        }
        EntityId piece = furniture.stream().skip(random.nextInt(furniture.size())).findFirst().orElseThrow();
        Position position = entityData.getComponent(piece, Position.class);
        if (position != null) {
            Vector3f place = new Vector3f(position.position.x, WorldUtils.FLOOR_HEIGHT, position.position.z);
            gameEventService.emitEffect(effects.get(STEAM_EFFECT_INDEX), place, 0);
            gameEventService.emit(GameEventType.WORKSHOP_STEAM, ThingFlag.ROOM, room.getRoom().getRoomId(), place);
        }
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        rooms.release();
    }

}
