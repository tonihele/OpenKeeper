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
import java.util.random.RandomGenerator;
import toniarts.openkeeper.game.component.CombatPitBody;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.CombatPitController;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.map.WallSection;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.Utils;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Clears the knocked out fighters out of the Combat Pits. As in DK II (0x459850
 * and 0x4599D0) a creature that has been lying in the pit for ten ticks sinks
 * into the floor, and rises again on a random tile of the edge of the pit, where
 * the workers pick it up.
 */
public final class CombatPitBodySystem implements IGameLogicUpdatable {

    /**
     * The "Sinking/ rising body effect"
     */
    private static final int SINKING_BODY_EFFECT_ID = 329;
    private static final int TICKS_BEFORE_SINKING = 10;
    private static final float HEIGHT_PER_TICK = WorldUtils.TILE_HEIGHT / 8;

    /**
     * The body comes up in the top left quarter of the tile, facing its middle
     */
    private static final float RISING_OFFSET = -WorldUtils.TILE_WIDTH / 4;
    private static final float RISING_ROTATION = FastMath.QUARTER_PI;

    private final EntityData entityData;
    private final IKwdFile kwdFile;
    private final IMapController mapController;
    private final IGameTimer gameTimer;
    private final GameEventService gameEventService;
    private final RandomGenerator random = Utils.getRandom();
    private final EntitySet knockedOut;

    public CombatPitBodySystem(EntityData entityData, IKwdFile kwdFile, IMapController mapController, IGameTimer gameTimer,
            GameEventService gameEventService) {
        this.entityData = entityData;
        this.kwdFile = kwdFile;
        this.mapController = mapController;
        this.gameTimer = gameTimer;
        this.gameEventService = gameEventService;
        knockedOut = entityData.getEntities(Unconscious.class);
    }

    @Override
    public void processTick(float tpf) {
        knockedOut.applyChanges();
        for (Entity entity : knockedOut.getRemovedEntities()) {
            entityData.removeComponent(entity.getId(), CombatPitBody.class);
        }

        for (Entity entity : knockedOut) {
            EntityId entityId = entity.getId();
            Position position = entityData.getComponent(entityId, Position.class);
            if (position == null) {
                continue;
            }

            CombatPitBody body = entityData.getComponent(entityId, CombatPitBody.class);
            if (body != null) {
                move(entityId, body, position);
            } else if (isDueToSink(entity, position)) {
                entityData.setComponent(entityId, new CombatPitBody(false));
                gameEventService.emitEffect(SINKING_BODY_EFFECT_ID, position.position, position.rotation);
            }
        }
    }

    private boolean isDueToSink(Entity entity, Position position) {
        double timeLying = gameTimer.getGameTime() - entity.get(Unconscious.class).startTime;
        return timeLying * kwdFile.getGameLevel().getTicksPerSec() > TICKS_BEFORE_SINKING
                && entityData.getComponent(entity.getId(), HauledBy.class) == null
                && getPit(position) != null;
    }

    /**
     * The Combat Pit the creature lies in, null if it isn't in the pit itself
     */
    private CombatPitController getPit(Position position) {
        Point tile = WorldUtils.vectorToPoint(position.position);
        return mapController.getRoomControllerByCoordinates(tile) instanceof CombatPitController pit
                && pit.isFightingTile(tile) ? pit : null;
    }

    private void move(EntityId entityId, CombatPitBody body, Position position) {

        // A worker that has reached the body already just pulls it up
        if (!body.rising && entityData.getComponent(entityId, HauledBy.class) == null) {
            float height = position.position.y - HEIGHT_PER_TICK;
            if (height > WorldUtils.UNDERFLOOR_HEIGHT) {
                setHeight(entityId, position, height);
            } else {
                comeUp(entityId, position);
            }
            return;
        }

        float height = position.position.y + HEIGHT_PER_TICK;
        if (height >= WorldUtils.FLOOR_HEIGHT) {
            height = WorldUtils.FLOOR_HEIGHT;
            entityData.removeComponent(entityId, CombatPitBody.class);
        }
        setHeight(entityId, position, height);
    }

    private void setHeight(EntityId entityId, Position position, float height) {
        entityData.setComponent(entityId, new Position(position.rotation, new Vector3f(position.position.x, height, position.position.z)));
    }

    /**
     * The body is under the floor, it comes up again on the edge of the pit.
     * Not next to an ornate piece of the walls (0x4E8430)
     */
    private void comeUp(EntityId entityId, Position position) {
        entityData.setComponent(entityId, new CombatPitBody(true));
        CombatPitController pit = getPit(position);
        List<Point> tiles = pit != null ? pit.getSpectatorTiles() : List.of();
        if (!tiles.isEmpty()) {
            tiles.removeAll(WallSection.findOrnateWallTiles(pit.getRoomInstance()).keySet());
        }
        if (tiles.isEmpty()) {
            setHeight(entityId, position, WorldUtils.UNDERFLOOR_HEIGHT);
            return;
        }

        Point tile = tiles.get(random.nextInt(tiles.size()));
        Vector3f place = WorldUtils.pointToVector3f(tile).addLocal(RISING_OFFSET, 0, RISING_OFFSET).setY(WorldUtils.UNDERFLOOR_HEIGHT);
        entityData.setComponent(entityId, new Position(RISING_ROTATION, place));
        gameEventService.emitEffect(SINKING_BODY_EFFECT_ID, place, RISING_ROTATION);
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        knockedOut.release();
    }

}
