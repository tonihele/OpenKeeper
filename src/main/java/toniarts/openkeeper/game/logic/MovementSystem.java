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
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.navigation.steering.EntitySteeringBehavior;
import toniarts.openkeeper.game.navigation.steering.EntitySteeringFactory;
import toniarts.openkeeper.game.navigation.steering.ISteerableEntity;
import toniarts.openkeeper.game.navigation.steering.SteerableEntity;
import toniarts.openkeeper.game.navigation.steering.SteeringUtils;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Handles moving of the entities
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class MovementSystem implements IGameLogicUpdatable {
    
    private final SafeArrayList<EntitySteeringBehavior> steeringBehaviors = new SafeArrayList<>(EntitySteeringBehavior.class);
    private final Map<EntityId, ISteerableEntity> steerableEntitiesByEntityId = new HashMap<>();
    private final Map<ISteerableEntity, EntitySteeringBehavior> steeringBehaviorsBySteerableEntity = new HashMap<>();
    private final Map<EntitySteeringBehavior, ISteerableEntity> steerableEntitiesBySteeringBehavior = new HashMap<>();
    private final Map<EntitySteeringBehavior, EntityId> entityIdsBySteeringBehavior = new HashMap<>();

    private final Map<EntityId, Navigation> navigationsByEntityId = new HashMap<>();

    /**
     * This is for saving in object creation
     */
    private final Map<EntitySteeringBehavior, SteeringAcceleration<Vector2>> steeringOutputsBySteeringBehaviors = new HashMap<>();
    private final EntitySet movableEntities;
    private final EntityData entityData;
    private final IMapInformation mapInformation;

    private final IKwdFile level;

    public MovementSystem(EntityData entityData, IMapInformation mapInformation) {
        this(entityData, mapInformation, null);
    }

    public MovementSystem(EntityData entityData, IMapInformation mapInformation, IKwdFile level) {
        this.level = level;
        this.entityData = entityData;
        this.mapInformation = mapInformation;
        movableEntities = entityData.getEntities(Position.class, Mobile.class, Navigation.class);

        processAddedEntities(movableEntities);
    }

    @Override
    public void processTick(float tpf) {
        if (movableEntities.applyChanges()) {
            processDeletedEntities(movableEntities.getRemovedEntities());

            processAddedEntities(movableEntities.getAddedEntities());

            processChangedEntities(movableEntities.getChangedEntities());
        }

        // Process ticks
        for (EntitySteeringBehavior steeringBehavior : steeringBehaviors.getArray()) {
            EntityId entityId = entityIdsBySteeringBehavior.get(steeringBehavior);
            ISteerableEntity steerableEntity = steerableEntitiesBySteeringBehavior.get(steeringBehavior);
            CreatureComponent creature = entityData.getComponent(entityId, CreatureComponent.class);
            steerableEntity.setMaxLinearSpeed(getMaxSpeed(entityId, creature, movableEntities.getEntity(entityId).get(Mobile.class), steerableEntity.getPosition()));

            // Calculate steering acceleration
            SteeringAcceleration<Vector2> steeringOutput = steeringOutputsBySteeringBehaviors.get(steeringBehavior);
            steeringBehavior.calculateSteering(steeringOutput);

            boolean followingPath = creature != null && steeringBehavior.steerAlongPath(steeringOutput, tpf);
            applySteering(entityId, steerableEntity, steeringBehavior, steeringOutput, followingPath, tpf);
        }
    }

    /**
     * Get the speed of the entity for this step. A creature other than a worker
     * walks at half speed below a fifth of its health. Walking through water
     * halves the speed and lava speeds it up by half, flying is not affected
     *
     * @param entityId the entity
     * @param creature creature properties, if present
     * @param mobile the mobility of the entity
     * @param position the position of the entity
     * @return the maximum speed
     */
    private float getMaxSpeed(EntityId entityId, CreatureComponent creature, Mobile mobile, Vector2 position) {
        float speed = mobile.maxSpeed;
        Health health = entityData.getComponent(entityId, Health.class);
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
            addEntity(entity, null);
        }
    }

    private void addEntity(Entity entity, Vector2 previousVelocity) {
        Mobile mobile = entity.get(Mobile.class);
        Navigation navigation = entity.get(Navigation.class);
        Position position = entity.get(Position.class);

        // Steering orientation is the rotation negated, as applySteering writes it back
        ISteerableEntity steerableEntity = new SteerableEntity(entity.getId(), mobile.maxSpeed, 0.25f, position.position.x, position.position.z, -position.rotation);
        CreatureComponent creature = entityData.getComponent(entity.getId(), CreatureComponent.class);
        if (creature != null && previousVelocity != null && navigation.navigationPath.size() > 1) {
            steerableEntity.getLinearVelocity().set(previousVelocity);
        }
        if (level != null && creature != null) {
            Creature definition = level.getCreature(creature.creatureId);
            steerableEntity.setMaxAngularSpeed(SteeringUtils.angularSpeed(definition.getTurningRate(), level.getGameLevel().getTicksPerSec()));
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
        navigationsByEntityId.put(entity.getId(), navigation);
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
        navigationsByEntityId.remove(entity.getId());
    }

    private void processChangedEntities(Set<Entity> changedEntities) {
        for (Entity entity : changedEntities) {

            // Pursuit and fleeing can replace a route while the creature is still moving.
            Navigation navigation = entity.get(Navigation.class);
            if (navigation != navigationsByEntityId.get(entity.getId())) {
                ISteerableEntity previous = steerableEntitiesByEntityId.get(entity.getId());
                deleteEntity(entity);
                addEntity(entity, previous == null ? null : previous.getLinearVelocity());
                continue;
            }

            // We are only prepared for the changes in Mobile
            // Not the position, the position is managed by us only
            Mobile mobile = entity.get(Mobile.class);

            ISteerableEntity steerableEntity = steerableEntitiesByEntityId.get(entity.getId());
            steerableEntity.setMaxLinearSpeed(mobile.maxSpeed);
        }
    }

    private void applySteering(EntityId entityId, ISteerableEntity steerableEntity, EntitySteeringBehavior behavior,
            SteeringAcceleration<Vector2> steering, boolean followingPath, float tpf) {
        boolean arrived = !followingPath && steering.linear.isZero()
                && steerableEntity.getLinearVelocity().isZero(steerableEntity.getZeroLinearSpeedThreshold());
        if (!arrived) {
            if (steering.linear.isZero() && !steerableEntity.getLinearVelocity().isZero()) {
                steerableEntity.getLinearVelocity().scl(0.8f);
            }
            steerableEntity.getLinearVelocity().mulAdd(steering.linear, tpf).limit(steerableEntity.getMaxLinearSpeed());
            steerableEntity.getPosition().add(steerableEntity.getLinearVelocity().x * tpf, steerableEntity.getLinearVelocity().y * tpf);
        }

        boolean aligned = !followingPath && behavior.updateOrientation(tpf, arrived);

        // Also update the real components
        Position oldPosition = entityData.getComponent(entityId, Position.class);
        if (oldPosition != null) {

            // Re-use the vector, the position might be already removed from another thread
            oldPosition.position.x = steerableEntity.getPosition().x;
            oldPosition.position.z = steerableEntity.getPosition().y;
            entityData.setComponent(entityId, new Position(-steerableEntity.getOrientation(), oldPosition.position));
        }
        if (arrived && aligned) {
            entityData.removeComponent(entityId, Navigation.class);
        }
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        movableEntities.release();
        steeringBehaviors.clear();
        steerableEntitiesByEntityId.clear();
        steerableEntitiesBySteeringBehavior.clear();
        steeringBehaviorsBySteerableEntity.clear();
        steeringOutputsBySteeringBehaviors.clear();
        entityIdsBySteeringBehavior.clear();
        navigationsByEntityId.clear();
    }

}
