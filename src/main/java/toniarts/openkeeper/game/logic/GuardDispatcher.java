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
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.GuardCall;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.component.Threat;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Sends the creatures on guard in a Guard Room to an enemy, for a Guard Post
 * that reports one and for a scout that comes running for help
 */
public final class GuardDispatcher {

    /**
     * How far, in tiles, the creatures around a spot count and how near to the
     * enemy a creature already on its way holds the others back
     */
    private static final int STRENGTH_DISTANCE = 5;

    private final EntityData entityData;
    private final IMapController mapController;
    private final IEntityPositionLookup entityPositionLookup;
    private final ICreaturesController creaturesController;

    /**
     * The dispatch of the guards
     *
     * @param entityData the entity data
     * @param mapController the map, for the Guard Rooms
     * @param entityPositionLookup finds the creatures around a spot
     * @param creaturesController the creatures that are sent
     */
    public GuardDispatcher(EntityData entityData, IMapController mapController, IEntityPositionLookup entityPositionLookup,
            ICreaturesController creaturesController) {
        this.entityData = entityData;
        this.mapController = mapController;
        this.entityPositionLookup = entityPositionLookup;
        this.creaturesController = creaturesController;
    }

    /**
     * Finds the player's Guard Room nearest to a tile
     *
     * @param tile the tile
     * @param ownerId the player
     * @return the Guard Room, null if the player has none
     */
    public IRoomController getNearestGuardRoom(Point tile, short ownerId) {
        IRoomController nearest = null;
        for (IRoomController room : mapController.getRoomsByFunction(ObjectType.GUARD, ownerId)) {
            if (nearest == null || room.getRoomInstance().getCenter().distance(tile)
                    < nearest.getRoomInstance().getCenter().distance(tile)) {
                nearest = room;
            }
        }

        return nearest;
    }

    /**
     * Adds up the threat of a player's creatures within 5 tiles of a position
     * (DKII.EXE 0x4FAC40)
     *
     * @param ownerId the player
     * @param position the position
     * @return the threat
     */
    public int getThreat(short ownerId, Vector3f position) {
        int threat = 0;
        Point tile = WorldUtils.vectorToPoint(position);
        for (int x = tile.x - STRENGTH_DISTANCE; x <= tile.x + STRENGTH_DISTANCE; x++) {
            for (int y = tile.y - STRENGTH_DISTANCE; y <= tile.y + STRENGTH_DISTANCE; y++) {
                for (EntityId entityId : entityPositionLookup.getEntitiesInLocation(x, y)) {
                    Owner owner = entityData.getComponent(entityId, Owner.class);
                    Threat creatureThreat = entityData.getComponent(entityId, Threat.class);
                    if (owner != null && owner.ownerId == ownerId && creatureThreat != null && isStanding(entityId)
                            && isWithin(entityId, position, STRENGTH_DISTANCE)) {
                        threat += creatureThreat.threat;
                    }
                }
            }
        }

        return threat;
    }

    /**
     * Is one of the player's creatures already on its way to a spot within 5
     * tiles of the enemy, or to a Guard Room with the news of it (DKII.EXE
     * 0x4754D0)
     *
     * @param ownerId the player
     * @param enemyTile where the enemy is
     * @return true if somebody is
     */
    public boolean isSomebodyOnTheWay(short ownerId, Point enemyTile) {
        for (EntityId entityId : entityData.findEntities(null, CreatureAi.class, Navigation.class, Owner.class)) {
            if (entityData.getComponent(entityId, Owner.class).ownerId != ownerId) {
                continue;
            }
            Point target = switch (entityData.getComponent(entityId, CreatureAi.class).getCreatureState()) {
                case HEART_CALL ->
                    entityData.getComponent(entityId, Navigation.class).target;
                case FETCH_GUARDS ->
                    entityData.getComponent(entityId, GuardCall.class).enemyTile;
                default ->
                    null;
            };
            if (target != null && (target.x - enemyTile.x) * (target.x - enemyTile.x)
                    + (target.y - enemyTile.y) * (target.y - enemyTile.y) < STRENGTH_DISTANCE * STRENGTH_DISTANCE) {
                return true;
            }
        }

        return false;
    }

    /**
     * Sends the creatures on guard in a Guard Room to the enemy, one after
     * another until their threat makes up the difference
     *
     * @param guardRoom the Guard Room
     * @param ownerId the player
     * @param enemyTile where the enemy is
     * @param threatToMeet the threat they have to exceed
     */
    public void send(IRoomController guardRoom, short ownerId, Point enemyTile, int threatToMeet) {
        for (EntityId guard : entityData.findEntities(null, TaskComponent.class, CreatureComponent.class, Owner.class, Threat.class)) {
            TaskComponent task = entityData.getComponent(guard, TaskComponent.class);
            Owner owner = entityData.getComponent(guard, Owner.class);
            if (task.taskType == TaskType.GUARD && owner.ownerId == ownerId && owner.controlId == ownerId
                    && !entityData.getComponent(guard, CreatureComponent.class).worker && task.targetLocation != null
                    && guardRoom.equals(mapController.getRoomControllerByCoordinates(task.targetLocation))
                    && creaturesController.createController(guard).answerHeartCall(enemyTile)) {
                threatToMeet -= entityData.getComponent(guard, Threat.class).threat;
                if (threatToMeet < 0) {
                    break;
                }
            }
        }
    }

    boolean isStanding(EntityId entityId) {
        Health health = entityData.getComponent(entityId, Health.class);
        return entityData.getComponent(entityId, CreatureComponent.class) != null && health != null && health.health > 0
                && entityData.getComponent(entityId, Unconscious.class) == null
                && entityData.getComponent(entityId, InHand.class) == null;
    }

    boolean isWithin(EntityId entityId, Vector3f position, int distance) {
        Vector3f creaturePosition = entityData.getComponent(entityId, Position.class).position;
        float distanceX = creaturePosition.x - position.x;
        float distanceY = creaturePosition.z - position.z;

        return distanceX * distanceX + distanceY * distanceY < distance * distance;
    }

}
