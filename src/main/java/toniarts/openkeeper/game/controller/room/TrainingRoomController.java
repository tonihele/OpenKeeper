/*
 * Copyright (C) 2014-2023 OpenKeeper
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
package toniarts.openkeeper.game.controller.room;

import com.jme3.math.FastMath;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.room.storage.RoomTraineeControl;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;

/**
 * The training room
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class TrainingRoomController extends NormalRoomController {

    /** Training Dummy, object 0x0E (0x4EDFC0, 0x485310). */
    private static final short TRAINING_DUMMY = 14;

    private final IGameTimer gameTimer;

    public TrainingRoomController(EntityId entityId, EntityData entityData, IKwdFile kwdFile, RoomInstance roomInstance, IObjectsController objectsController,
            IGameTimer gameTimer) {
        super(entityId, entityData, kwdFile, roomInstance, objectsController, ObjectType.TRAINEE);

        this.gameTimer = gameTimer;
    }

    @Override
    protected EntityId constructFloorObject(short objectId, Point p) {
        if (objectId != TRAINING_DUMMY) {
            return super.constructFloorObject(objectId, p);
        }

        // DK II turns each dummy by a tile-seeded random yaw of 0x800 units per turn (0x4EDFC0)
        float rotation = getTileRandom(p, 0x800) * FastMath.TWO_PI / 0x800;
        return objectsController.loadObject(objectId, (short) 0, p.x, p.y, rotation);
    }

    @Override
    public void construct() {
        super.construct();

        addObjectControl(new RoomTraineeControl(kwdFile, this, entityData, gameTimer) {

            @Override
            protected int getNumberOfAccessibleTiles() {

                // One trainee per Training Dummy or Training Target, plus one, like in DK II
                int furnitureCount = getFurnitureCount();
                return furnitureCount > 0 ? furnitureCount + 1 : 0;
            }
        });
    }
}
