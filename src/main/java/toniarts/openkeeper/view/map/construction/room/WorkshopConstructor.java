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
package toniarts.openkeeper.view.map.construction.room;

import com.jme3.asset.AssetManager;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.RoomObjectLayout;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.map.construction.NormalConstructor;

/**
 * The workshop
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class WorkshopConstructor extends NormalConstructor {

    public WorkshopConstructor(AssetManager assetManager, toniarts.openkeeper.common.RoomInstance roomInstance) {
        super(assetManager, roomInstance);
    }

    @Override
    public boolean useBigFloorTile(int x, int y) {

        // The big tile is where the furniture stands (DK II 0x454110)
        // There is also catch, not always the big tile (a grill), sometimes normal + saw table (0x444970)
        Point p = roomInstance.localCoordinateToWorldCoordinate(x, y);
        return RoomObjectLayout.isChessboardTile(p.x, p.y);
    }

}
