/*
 * Copyright (C) 2014-2018 OpenKeeper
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

import com.badlogic.gdx.ai.steer.SteeringAcceleration;
import com.badlogic.gdx.math.Vector2;
import com.jme3.util.SafeArrayList;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import toniarts.openkeeper.utils.Point;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.steering.FurnitureCollision;
import toniarts.openkeeper.game.navigation.steering.CreatureSizing;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.game.navigation.steering.EntitySteeringBehavior;
import toniarts.openkeeper.game.navigation.steering.EntitySteeringFactory;
import toniarts.openkeeper.game.navigation.steering.ISteerableEntity;
import toniarts.openkeeper.game.navigation.steering.SteerableEntity;
import toniarts.openkeeper.game.navigation.steering.SteeringUtils;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Handles moving of the entities
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class MovementSystem implements IGameLogicUpdatable {
    
    private final static boolean INDEPENDENT_FACING = false;
    
    private final SafeArrayList<EntitySteeringBehavior> steeringBehaviors = new SafeArrayList<>(EntitySteeringBehavior.class);
    private final Map<EntityId, ISteerableEntity> steerableEntitiesByEntityId = new HashMap<>();
    private final Map<ISteerableEntity, EntitySteeringBehavior> steeringBehaviorsBySteerableEntity = new HashMap<>();
    private final Map<EntitySteeringBehavior, ISteerableEntity> steerableEntitiesBySteeringBehavior = new HashMap<>();
    private final Map<EntitySteeringBehavior, EntityId> entityIdsBySteeringBehavior = new HashMap<>();

    // For tracking the changes in navigation itself, for now it might be enough to just see that if the target has been changed
    private final Map<EntityId, Point> targetPointsByEntityId = new HashMap<>();

    /**
     * This is for saving in object creation
     */
    private final Map<EntitySteeringBehavior, SteeringAcceleration<Vector2>> steeringOutputsBySteeringBehaviors = new HashMap<>();
    private final EntitySet movableEntities;
    private final EntityData entityData;
    private final IMapInformation mapInformation;
    private final IKwdFile level;
    private final FurnitureCollision furnitureCollision;
    private final IEntityPositionLookup positionLookup;
    private final ICreaturesController creaturesController;
    private final CreatureMovementCollision movementCollision = new CreatureMovementCollision();

    public MovementSystem(EntityData entityData, IMapInformation mapInformation) {
        this(entityData, mapInformation, null);
    }

    public MovementSystem(EntityData entityData, IMapInformation mapInformation, IKwdFile level) {
        this(entityData, mapInformation, level, null, null);
    }

    public MovementSystem(EntityData entityData, IMapInformation mapInformation, IKwdFile level,
            IEntityPositionLookup positionLookup, ICreaturesController creaturesController) {
        this.entityData = entityData;
        this.mapInformation = mapInformation;
        this.positionLookup = positionLookup;
        this.creaturesController = creaturesController;
        this.level = level;
        furnitureCollision = level == null ? null : new FurnitureCollision(entityData, level);
        movableEntities = entityData.getEntities(Position.class, Mobile.class, Navigation.class);

        processAddedEntities(movableEntities);
    }

    @Override
    public void processTick(float tpf) {
        if (furnitureCollision != null) {
            furnitureCollision.update();
        }
        if (movableEntities.applyChanges()) {
            processDeletedEntities(movableEntities.getRemovedEntities());

            processAddedEntities(movableEntities.getAddedEntities());

            processChangedEntities(movableEntities.getChangedEntities());
        }

        // Process ticks
        for (EntitySteeringBehavior steeringBehavior : steeringBehaviors.getArray()) {
            EntityId entityId = entityIdsBySteeringBehavior.get(steeringBehavior);
            ISteerableEntity steerableEntity = steerableEntitiesBySteeringBehavior.get(steeringBehavior);
            steerableEntity.setMaxLinearSpeed(getMaxSpeed(entityId, movableEntities.getEntity(entityId).get(Mobile.class), steerableEntity.getPosition()));

            // Calculate steering acceleration
            SteeringAcceleration<Vector2> steeringOutput = steeringOutputsBySteeringBehaviors.get(steeringBehavior);
            steeringBehavior.setUpdateInterval(tpf);
            steeringBehavior.calculateSteering(steeringOutput);
            Navigation navigation = movableEntities.getEntity(entityId).get(Navigation.class);
            if (steeringOutput.linear.isZero() && !navigation.navigationPath.isEmpty()
                    && steeringBehavior.isOnFinalPathSegment()
                    && steerableEntity.getPosition().dst2(navigation.navigationPath.getLast()) <= .1f * .1f) {
                // Arrival has finished linear travel. Residual velocity would
                // drift out of tolerance and oscillate at the logic tick rate.
                steerableEntity.getLinearVelocity().setZero();
            }
            if (furnitureCollision != null && entityData.getComponent(entityId, CreatureComponent.class) != null
                    && navigation.navigationPath.size() > 1) {
                furnitureCollision.constrain(steerableEntity, steeringOutput,
                        steeringBehavior.isOnFinalPathSegment() ? navigation.navigationPath.getLast() : null);
            }

            /*
             * Here you might want to add a motor control layer filtering steering accelerations.
             *
             * For instance, a car in a driving game has physical constraints on its movement: it cannot turn while stationary; the
             * faster it moves, the slower it can turn (without going into a skid); it can brake much more quickly than it can
             * accelerate; and it only moves in the direction it is facing (ignoring power slides).
             */
            // Apply steering acceleration
            applySteering(entityId, steerableEntity, steeringOutput, tpf);
        }
    }

    /**
     * Get the speed of the entity for this step. A creature other than a worker
     * walks at half speed below a fifth of its health. Walking through water
     * halves the speed and lava speeds it up by half, flying is not affected
     *
     * @param entityId the entity
     * @param mobile the mobility of the entity
     * @param position the position of the entity
     * @return the maximum speed
     */
    private float getMaxSpeed(EntityId entityId, Mobile mobile, Vector2 position) {
        float speed = mobile.maxSpeed;
        Health health = entityData.getComponent(entityId, Health.class);
        CreatureComponent creature = entityData.getComponent(entityId, CreatureComponent.class);
        if (health != null && creature != null && !creature.worker && health.health < health.maxHealth * 20 / 100) {
            speed *= 0.5f;
        }
        if (!mobile.canFly) {
            Point p = WorldUtils.vectorToPoint(position);
            if (mapInformation.isWater(p)) {
                speed *= 0.5f;
            } else if (mapInformation.isLava(p)) {
                speed *= 1.5f;
            }
        }
        return speed;
    }

    private void processAddedEntities(Set<Entity> addedEntities) {
        for (Entity entity : addedEntities) {
            addEntity(entity);
        }
    }

    private void addEntity(Entity entity) {
        Mobile mobile = entity.get(Mobile.class);
        Navigation navigation = entity.get(Navigation.class);
        Position position = entity.get(Position.class);

        // Steering orientation is the rotation negated, as applySteering writes it back
        ISteerableEntity steerableEntity = new SteerableEntity(entity.getId(), mobile.maxSpeed, getRadius(entity), position.position.x, position.position.z, -position.rotation);
        CreatureComponent creature = entityData.getComponent(entity.getId(), CreatureComponent.class);
        if (level != null && creature != null) {
            var definition = level.getCreature(creature.creatureId);
            if (definition != null) {
                steerableEntity.setMaxAngularSpeed(definition.getTurnSpeed());
            }
        }
        EntitySteeringBehavior steeringBehavior = EntitySteeringFactory.navigateToPoint(navigation.navigationPath, navigation.faceTarget, steerableEntity, navigation.target);
        if (steeringBehavior == null) {

            // The fug, can't navigate, are we there already??
            entityData.removeComponent(entity.getId(), Navigation.class);
            return;
        }
        steerableEntitiesByEntityId.put(entity.getId(), steerableEntity);
        steeringBehaviorsBySteerableEntity.put(steerableEntity, steeringBehavior);
        steerableEntitiesBySteeringBehavior.put(steeringBehavior, steerableEntity);
        int index = Collections.binarySearch(steeringBehaviors, steeringBehavior);
        steeringBehaviors.add(~index, steeringBehavior);
        steeringOutputsBySteeringBehaviors.put(steeringBehavior, new SteeringAcceleration<>(new Vector2()));
        entityIdsBySteeringBehavior.put(steeringBehavior, entity.getId());
        targetPointsByEntityId.put(entity.getId(), navigation.target);
    }

    private float getRadius(Entity entity) {
        CreatureComponent creature = entityData.getComponent(entity.getId(), CreatureComponent.class);
        return level != null && creature != null
                ? CreatureSizing.getBodyRadius(level.getCreature(creature.creatureId)) : 0.25f;
    }

    private void processDeletedEntities(Set<Entity> removedEntities) {
        for (Entity entity : removedEntities) {
            deleteEntity(entity);
        }
    }

    private void deleteEntity(Entity entity) {
        ISteerableEntity steerableEntity = steerableEntitiesByEntityId.remove(entity.getId());
        EntitySteeringBehavior steeringBehavior = steeringBehaviorsBySteerableEntity.remove(steerableEntity);
        steerableEntitiesBySteeringBehavior.remove(steeringBehavior);
        if (steeringBehavior != null) {
            int index = Collections.binarySearch(steeringBehaviors, steeringBehavior);
            steeringBehaviors.remove(index);
        }
        steeringOutputsBySteeringBehaviors.remove(steeringBehavior);
        entityIdsBySteeringBehavior.remove(steeringBehavior);
        targetPointsByEntityId.remove(entity.getId());
    }

    private void processChangedEntities(Set<Entity> changedEntities) {
        for (Entity entity : changedEntities) {

            // Dirty trick to try to see if the navigation has changed
            Navigation navigation = entity.get(Navigation.class);
            if (!navigation.target.equals(targetPointsByEntityId.get(entity.getId()))) {
                deleteEntity(entity);
                addEntity(entity);
                continue;
            }

            // We are only prepared for the changes in Mobile
            // Not the position, the position is managed by us only
            Mobile mobile = entity.get(Mobile.class);

            ISteerableEntity steerableEntity = steerableEntitiesByEntityId.get(entity.getId());
            steerableEntity.setMaxLinearSpeed(mobile.maxSpeed);
        }
    }

    private boolean canMoveTo(EntityId id, Vector2 fromPosition, Vector2 candidate) {
        if (creaturesController == null || entityData.getComponent(id, CreatureComponent.class) == null) {
            return true;
        }
        Point from = WorldUtils.vectorToPoint(fromPosition);
        Point to = WorldUtils.vectorToPoint(candidate);
        if (from.equals(to)) {
            return true;
        }
        IMapController map = (IMapController) mapInformation;
        IMapTileInformation destination = map.getMapData().getTile(to);
        var controller = creaturesController.createController(id);
        if (destination != null && positionLookup != null
                && positionLookup.isTileBlocked(to, controller.getOwnerId())) {
            // A route may include breaking this door, or predate its placement.
            // Keep physical walking tile-based and let AI replan/attack it.
            entityData.removeComponent(id, Navigation.class);
            return false;
        }
        return destination != null && controller.getCost(
                map.getMapData().getTile(from), destination, map, positionLookup) != null;
    }

    private void applySteering(EntityId entityId, ISteerableEntity steerableEntity, SteeringAcceleration<Vector2> steering, float tpf) {

        // We are done
        if (steering.isZero()
                && steerableEntity.getLinearVelocity().isZero(steerableEntity.getZeroLinearSpeedThreshold())
                && isZeroAngular(steerableEntity.getAngularVelocity(), steerableEntity.getZeroLinearSpeedThreshold())) {
            Navigation navigation = movableEntities.getEntity(entityId).get(Navigation.class);
            if (navigation.navigationPath.isEmpty()
                    || steerableEntity.getPosition().dst2(navigation.navigationPath.getLast()) <= 0.1f * 0.1f) {
                entityData.removeComponent(entityId, Navigation.class);
            }
            return;
        }

        // trim speed if have no forces
        if (steering.linear.isZero() && !steerableEntity.getLinearVelocity().isZero()) {
            steerableEntity.getLinearVelocity().scl((float) Math.pow(.8f, tpf * 60));
        }
        // apply linear
        steerableEntity.getLinearVelocity().mulAdd(steering.linear, tpf).limit(steerableEntity.getMaxLinearSpeed());
        Vector2 position = steerableEntity.getPosition();
        movementCollision.move(position, steerableEntity.getLinearVelocity(), tpf,
                candidate -> canMoveTo(entityId, position, candidate));

        // Update orientation and angular velocity
        if (INDEPENDENT_FACING
                || steerableEntity.getLinearVelocity().isZero(steerableEntity.getZeroLinearSpeedThreshold())) {
            // trim speed if have no forces
            if (steering.angular == 0 && steerableEntity.getAngularVelocity() != 0) {
                steerableEntity.setAngularVelocity(steerableEntity.getAngularVelocity()
                        * (float) Math.pow(.7f, tpf * 60));
            }
            // Update angular velocity. Velocity is trimmed to maximum speed
            steerableEntity.setAngularVelocity(steerableEntity.getAngularVelocity()
                    + limitAngular(steering.angular, steerableEntity.getMaxAngularAcceleration()) * tpf);
            steerableEntity.setAngularVelocity(limitAngular(steerableEntity.getAngularVelocity(), steerableEntity.getMaxAngularSpeed()));
            // apply
            if (!isZeroAngular(steerableEntity.getAngularVelocity(), steerableEntity.getZeroLinearSpeedThreshold())) {
                steerableEntity.setOrientation(steerableEntity.getOrientation() + steerableEntity.getAngularVelocity() * tpf);
            }
        } else {
            float newOrientation = SteeringUtils.calculateVectorToAngle(steerableEntity.getLinearVelocity());
            // DKII bounds body yaw independently of instantaneous movement
            // direction. Convert the steering convention to body yaw for the
            // circular turn, then convert back when applying the change.
            float turn = -SteeringUtils.calculateTurnDelta(-steerableEntity.getOrientation(),
                    -newOrientation, steerableEntity.getMaxAngularSpeed() * tpf);
            steerableEntity.setAngularVelocity(tpf > 0 ? turn / tpf : 0);
            steerableEntity.setOrientation((steerableEntity.getOrientation() + turn) % (float) (Math.PI * 2));
        }

        // Also update the real components
        Position oldPosition = entityData.getComponent(entityId, Position.class);
        if (oldPosition != null) {

            // Re-use the vector, the position might be already removed from another thread
            oldPosition.position.x = steerableEntity.getPosition().x;
            oldPosition.position.z = steerableEntity.getPosition().y;
            entityData.setComponent(entityId, new Position(-steerableEntity.getOrientation(), oldPosition.position));
        }
    }

    /**
     * Limit angular speed or acceleration
     *
     * @param angular
     * @param limit
     * @return
     */
    public float limitAngular(float angular, float limit) {
        return (Math.abs(angular) > limit) ? Math.copySign(limit, angular) : angular;
    }

    public boolean isZeroAngular(float angular, float threshold) {
        return Math.abs(angular) < threshold;
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        movableEntities.release();
        if (furnitureCollision != null) {
            furnitureCollision.release();
        }
        steeringBehaviors.clear();
        steerableEntitiesByEntityId.clear();
        steerableEntitiesBySteeringBehavior.clear();
        steeringBehaviorsBySteerableEntity.clear();
        steeringOutputsBySteeringBehaviors.clear();
        entityIdsBySteeringBehavior.clear();
        targetPointsByEntityId.clear();
    }

}
