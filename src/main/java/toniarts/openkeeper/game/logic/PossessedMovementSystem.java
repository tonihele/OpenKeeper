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
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.PossessedAbility;
import toniarts.openkeeper.game.component.PossessedMovement;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.pathfinding.INavigable;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Moves possessed creatures according to the movement intent sent by their
 * keeper. Replaces the steering of {@link MovementSystem}, which does not
 * handle possessed creatures since they have no navigation.
 */
public final class PossessedMovementSystem implements IGameLogicUpdatable {

    /**
     * How close a possessed creature is allowed to approach a wall or door
     * it cannot pass through. Creatures stop at the centre of their own
     * tile, i.e. half a tile short of the obstacle, instead of walking
     * right up against it.
     */
    private static final float WALL_APPROACH_GAP = WorldUtils.TILE_WIDTH / 6f;

    /**
     * A carried worker is held half a tile in front of the creature
     */
    private static final float CARRY_DISTANCE = WorldUtils.TILE_WIDTH / 2;

    private final EntityData entityData;
    private final IMapController mapController;
    private final IEntityPositionLookup entityPositionLookup;
    private final ICreaturesController creaturesController;
    private final EntitySet possessedEntities;

    public PossessedMovementSystem(EntityData entityData, IMapController mapController,
            IEntityPositionLookup entityPositionLookup, ICreaturesController creaturesController) {
        this.entityData = entityData;
        this.mapController = mapController;
        this.entityPositionLookup = entityPositionLookup;
        this.creaturesController = creaturesController;

        // Position is not in the set, a set gets every change of its components, and Position changes with every step of every creature
        possessedEntities = entityData.getEntities(Possessed.class, PossessedMovement.class);
    }

    @Override
    public void processTick(float tpf) {
        possessedEntities.applyChanges();

        for (Entity entity : possessedEntities) {

            // Like DK II (0x40E910), a frozen possessed creature can neither move nor look around
            if (entityData.getComponent(entity.getId(), Frozen.class) != null) {
                continue;
            }

            PossessedMovement movement = entity.get(PossessedMovement.class);
            Position position = entityData.getComponent(entity.getId(), Position.class);
            if (position == null) {
                continue;
            }
            Vector3f newPosition = position.position.clone();
            if (!movement.direction.equals(Vector2f.ZERO)) {
                INavigable navigable = creaturesController.createController(entity.getId());
                float speed = movement.speed * getSpeedFactor(entity.getId(), newPosition);
                float x = newPosition.x + movement.direction.x * speed * tpf;
                float z = newPosition.z + movement.direction.y * speed * tpf;

                // Slide along walls by trying the axes separately, this way we
                // only ever cross into an orthogonally adjacent tile
                newPosition.x = limitApproach(navigable, newPosition.x, newPosition.z, x, true);
                newPosition.z = limitApproach(navigable, newPosition.x, newPosition.z, z, false);
            }

            if (!newPosition.equals(position.position) || movement.rotation != position.rotation) {
                entityData.setComponent(entity.getId(), new Position(movement.rotation, newPosition));
            }
            holdCarriedWorker(entity.getId(), newPosition, movement.rotation);
        }
    }

    /**
     * Like DK II (0x48ABB0), a possessed creature that isn't a worker moves at
     * a fifth of its speed below a fifth of its health. One that doesn't fly
     * moves at half speed in water and half as fast again on lava.
     *
     * @param entityId the possessed creature
     * @param position where it stands
     * @return what its speed is multiplied by
     */
    private float getSpeedFactor(EntityId entityId, Vector3f position) {
        float factor = 1f;
        CreatureComponent creatureComponent = entityData.getComponent(entityId, CreatureComponent.class);
        Health health = entityData.getComponent(entityId, Health.class);
        if (creatureComponent != null && !creatureComponent.worker && health != null
                && health.health < health.maxHealth * 20 / 100) {
            factor = 0.2f;
        }

        Mobile mobile = entityData.getComponent(entityId, Mobile.class);
        IMapTileInformation tile = mapController.getMapData().getTile(WorldUtils.vectorToPoint(position));
        if (tile != null && (mobile == null || !mobile.canFly)) {
            Terrain terrain = mapController.getTerrain(tile);
            if (terrain != null && terrain.getFlags().contains(Terrain.TerrainFlag.WATER)) {
                factor *= 0.5f;
            } else if (terrain != null && terrain.getFlags().contains(Terrain.TerrainFlag.LAVA)) {
                factor *= 1.5f;
            }
        }
        return factor;
    }

    /**
     * A worker the possessed creature carries is held in front of it, at the
     * height of the creature (0x4831D0)
     */
    private void holdCarriedWorker(EntityId entityId, Vector3f position, float rotation) {
        PossessedAbility possessedAbility = entityData.getComponent(entityId, PossessedAbility.class);
        Position workerPosition = possessedAbility != null && possessedAbility.entity != null
                ? entityData.getComponent(possessedAbility.entity, Position.class) : null;
        if (workerPosition == null) {
            return;
        }

        float height = creaturesController.createController(entityId).getCreature().getAttributes().getHeight();
        Vector3f carryPosition = position.add(FastMath.sin(rotation) * CARRY_DISTANCE, height, FastMath.cos(rotation) * CARRY_DISTANCE);
        if (!carryPosition.equals(workerPosition.position) || rotation != workerPosition.rotation) {
            entityData.setComponent(possessedAbility.entity, new Position(rotation, carryPosition));
        }
    }

    /**
     * Uses the same rules as path finding (solid terrain, doors, room
     * obstacles, water & lava abilities) to limit movement along one axis.
     * If the tile ahead, in the direction of travel, is not passable the
     * returned value is clamped so that the entity stops
     * {@link #WALL_APPROACH_GAP} short of it, i.e. at the centre of its own
     * tile, rather than walking right up against the wall or door.
     */
    private float limitApproach(INavigable navigable, float fromX, float fromZ, float toValue, boolean isX) {
        float fromValue = isX ? fromX : fromZ;
        if (toValue == fromValue) {
            return toValue;
        }

        Point fromPoint = WorldUtils.vectorToPoint(fromX, fromZ);
        int direction = toValue > fromValue ? 1 : -1;
        Point aheadPoint = isX ? new Point(fromPoint.x + direction, fromPoint.y)
                : new Point(fromPoint.x, fromPoint.y + direction);

        IMapTileInformation from = mapController.getMapData().getTile(fromPoint);
        IMapTileInformation ahead = mapController.getMapData().getTile(aheadPoint);
        boolean blocked = ahead == null || navigable.getCost(from, ahead, mapController, entityPositionLookup) == null
                || isHeroGate(aheadPoint);
        if (!blocked) {
            return toValue;
        }

        float wallFace = (isX ? fromPoint.x : fromPoint.y) * WorldUtils.TILE_WIDTH + direction * (WorldUtils.TILE_WIDTH / 2f);
        float limit = wallFace - direction * WALL_APPROACH_GAP;
        return direction > 0 ? Math.min(toValue, limit) : Math.max(toValue, limit);
    }

    /**
     * A possessed creature may not step onto a Hero Gate, whoever owns it
     * (DKII.EXE 0x40F6B0). Path finding allows it, heroes walk out of the gates.
     * The Portal centre and the Temple pool are already refused by their room
     * controllers.
     */
    private boolean isHeroGate(Point tile) {
        IRoomController room = mapController.getRoomControllerByCoordinates(tile);
        if (room == null) {
            return false;
        }
        return switch (room.getRoomInstance().getRoom().getTileConstruction()) {
            case HERO_GATE, HERO_GATE_2_BY_2, HERO_GATE_3_BY_1 -> true;
            default -> false;
        };
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        possessedEntities.release();
    }

}
