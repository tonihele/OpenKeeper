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

import com.jme3.math.FastMath;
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
 * seconds and hisses from there. On a timer of its own it blows its "Workshop
 * Smoke", the fourth effect, off one of its walls.
 */
public final class WorkshopSteamSystem implements IGameLogicUpdatable {

    /**
     * Which of the room's effects is the steam
     */
    private static final int STEAM_EFFECT_INDEX = 2;
    private static final int SMOKE_EFFECT_INDEX = 3;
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

            // The original counts whole game ticks, a new Workshop waits less than four seconds on each timer
            WorkshopSteam timers = entityData.getComponent(entity.getId(), WorkshopSteam.class);
            if (timers == null) {
                entityData.setComponent(entity.getId(), new WorkshopSteam(
                        gameTime + random.nextInt(FIRST_INTERVAL_RANGE_SECONDS * ticksPerSecond) / (double) ticksPerSecond,
                        gameTime + random.nextInt(FIRST_INTERVAL_RANGE_SECONDS * ticksPerSecond) / (double) ticksPerSecond));
                continue;
            }
            double nextTime = timers.nextTime;
            double nextSmokeTime = timers.nextSmokeTime;
            if (nextTime <= gameTime) {
                nextTime = gameTime + getInterval(ticksPerSecond);
                steam(room);
            }
            if (nextSmokeTime <= gameTime) {
                nextSmokeTime = gameTime + getInterval(ticksPerSecond);
                smoke(room);
            }
            if (nextTime != timers.nextTime || nextSmokeTime != timers.nextSmokeTime) {
                entityData.setComponent(entity.getId(), new WorkshopSteam(nextTime, nextSmokeTime));
            }
        }
    }

    /**
     * 8 to 24 seconds, in whole game ticks
     */
    private double getInterval(int ticksPerSecond) {
        return MIN_INTERVAL_SECONDS + random.nextInt(INTERVAL_RANGE_SECONDS * ticksPerSecond) / (double) ticksPerSecond;
    }

    /**
     * Steam rises from the floor of a random furniture tile. The original picks among the inside tiles of the room
     * that are on the furniture chessboard, which are the tiles the floor furniture stands on
     */
    private void steam(IRoomController room) {
        Position piece = pickPiece(room.getFloorFurniture());
        if (piece != null) {
            blow(room, STEAM_EFFECT_INDEX, piece.position, 0, GameEventType.WORKSHOP_STEAM);
        }
    }

    /**
     * Smoke comes off a random wall. The original picks the wall tiles with the same test (0x454230) and goes as far
     * towards the wall as for the wall furniture, so that is where the wall furniture stands. The smoke is turned to
     * the wall, the furniture away from it
     */
    private void smoke(IRoomController room) {
        Position piece = pickPiece(room.getWallFurniture());
        if (piece != null) {
            blow(room, SMOKE_EFFECT_INDEX, piece.position, piece.rotation + FastMath.PI, GameEventType.WORKSHOP_SMOKE);
        }
    }

    private Position pickPiece(Set<EntityId> furniture) {
        if (furniture.isEmpty()) {
            return null;
        }
        EntityId piece = furniture.stream().skip(random.nextInt(furniture.size())).findFirst().orElseThrow();
        return entityData.getComponent(piece, Position.class);
    }

    private void blow(IRoomController room, int effectIndex, Vector3f position, float yaw, GameEventType event) {
        List<Integer> effects = room.getRoom().getEffects();
        if (effects.size() <= effectIndex || effects.get(effectIndex) == 0) {
            return;
        }
        Vector3f place = new Vector3f(position.x, WorldUtils.FLOOR_HEIGHT, position.z);
        gameEventService.emitEffect(effects.get(effectIndex), place, yaw);
        gameEventService.emit(event, ThingFlag.ROOM, room.getRoom().getRoomId(), place);
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        rooms.release();
    }

}
