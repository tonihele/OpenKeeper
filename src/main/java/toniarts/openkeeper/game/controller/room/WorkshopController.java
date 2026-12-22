/*
 * Copyright (C) 2014-2015 OpenKeeper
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
import com.jme3.math.Vector2f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import toniarts.openkeeper.utils.Point;
import java.util.ArrayList;
import java.util.List;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.room.storage.RoomCrateControl;
import toniarts.openkeeper.game.controller.room.storage.RoomManufacturerControl;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * The workshop
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class WorkshopController extends NormalRoomController {

    /**
     * How far from the middle of the tile a pillar stands, 0x82A of DK II's
     * 0x1000 units to a tile
     */
    private static final float PILLAR_DISTANCE = 0x82A / 4096f * WorldUtils.TILE_WIDTH;
    /**
     * The direction of the first pillar from north towards east, 0x10C of DK
     * II's 0x800 units to a full turn. The other corners are quarter turns on
     */
    private static final float FIRST_PILLAR_ANGLE = 0x10C / 2048f * FastMath.TWO_PI;

    private final IGameTimer gameTimer;

    public WorkshopController(EntityId entityId, EntityData entityData, IKwdFile kwdFile, RoomInstance roomInstance, IObjectsController objectsController,
            IGameTimer gameTimer) {
        super(entityId, entityData, kwdFile, roomInstance, objectsController, ObjectType.MANUFACTURER);
        this.gameTimer = gameTimer;
    }

    @Override
    public void construct() {
        super.construct();

        // The creatures work at the furniture, the crates are stored on the floor
        addObjectControl(new RoomManufacturerControl(kwdFile, this, entityData, gameTimer) {
            @Override
            protected int getNumberOfAccessibleTiles() {

                // One worker per piece of furniture, plus one, like in DK II
                int furnitureCount = getFurnitureCount();
                return furnitureCount > 0 ? furnitureCount + 1 : 0;
            }
        });
        addObjectControl(new RoomCrateControl(kwdFile, this, entityData, gameTimer) {
            @Override
            protected int getNumberOfAccessibleTiles() {
                return getCoordinates().size();
            }
        });
    }

    @Override
    protected List<EntityId> constructPillars() {

        // We have very different logic than the normal
        // Go through all the points and see if they are fit for pillar placement
        List<EntityId> pillars = new ArrayList<>();
        for (Point p : roomInstance.getCoordinates()) {

            // One pillar in every corner of the tile where neither the two sides nor the diagonal are part of the room,
            // so a tile can have up to 4 (DKII.EXE 0x4F5650)
            int x = p.x - start.x;
            int y = p.y - start.y;
            for (int corner = 0; corner < 4; corner++) {
                int stepX = corner < 2 ? 1 : -1; // North-east, south-east, south-west and north-west
                int stepY = corner == 1 || corner == 2 ? 1 : -1;
                if (!hasSameTile(map, x + stepX, y) && !hasSameTile(map, x, y + stepY) && !hasSameTile(map, x + stepX, y + stepY)) {
                    pillars.add(constructPillar(p, FIRST_PILLAR_ANGLE + corner * FastMath.HALF_PI));
                }
            }
        }
        return pillars;
    }

    private EntityId constructPillar(Point p, float angle) {

        // The model is centered, so move it towards the corner. DK II doesn't turn it
        Vector2f pos = WorldUtils.pointToVector2f(p).addLocal(FastMath.sin(angle) * PILLAR_DISTANCE, -FastMath.cos(angle) * PILLAR_DISTANCE);
        return objectsController.loadObject(getPillarObject(roomInstance.getRoom().getRoomId()), roomInstance.getOwnerId(), pos, 0);
    }

    @Override
    protected RoomObjectLayout getRoomObjectLayout() {
        return RoomObjectLayout.ALLOW_DIAGONAL_NEIGHBOUR_ONLY;
    }

}
