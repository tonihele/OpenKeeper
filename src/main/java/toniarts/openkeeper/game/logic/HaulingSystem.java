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

import com.jme3.math.Vector3f;
import com.jme3.math.FastMath;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntitySet;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TaskComponent;

/**
 * Manages hauled entities. Basically moves them as their hauler moves.
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class HaulingSystem implements IGameLogicUpdatable {

    private final EntityData entityData;
    private final EntitySet hauledEntities;

    public HaulingSystem(EntityData entityData) {
        this.entityData = entityData;

        // Position is not in the set, a set gets every change of its components, and Position changes with every step of every creature
        hauledEntities = entityData.getEntities(HauledBy.class);
    }

    @Override
    public void processTick(float tpf) {

        // Add new & remove old
        hauledEntities.applyChanges();

        // Process ticks
        for (Entity entity : hauledEntities) {
            HauledBy hauledBy = entity.get(HauledBy.class);
            Position position = entityData.getComponent(entity.getId(), Position.class);
            if (position == null) {
                continue;
            }
            Position haulerPosition = entityData.getComponent(hauledBy.entityId, Position.class);

            // A hauler that has left its job, like an Imp that runs away, puts it down. Held on to, a knocked out
            // creature would never bleed out and nobody would pick it up again
            if (haulerPosition == null || entityData.getComponent(hauledBy.entityId, TaskComponent.class) == null) {
                entityData.removeComponent(entity.getId(), HauledBy.class);
                continue;
            }

            Vector3f newPos = haulerPosition.position.clone();
            ObjectComponent object = entityData.getComponent(entity.getId(), ObjectComponent.class);
            // TODO (#1330): extend shared height/opposite facing to crates and
            // bodies in a separate change. Native runtime measurements:
            // https://github.com/tonihele/OpenKeeper/issues/1330#issuecomment-7009251810
            boolean special = object != null && object.objectType == ObjectType.SPECIAL;
            if (!special) {
                newPos.y = position.position.y;
            }
            float rotation = special ? haulerPosition.rotation + FastMath.PI : position.rotation;
            entityData.setComponent(entity.getId(), new Position(rotation, newPos));
        }
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        hauledEntities.release();
    }

}
