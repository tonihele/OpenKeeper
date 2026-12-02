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
package toniarts.openkeeper.game.controller.room;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.RoomObjectLayout;

class RoomFurnitureLayoutTest {

    @Test
    void chessboardFollowsAbsoluteCoordinateParity() {
        // 3x3 room at (10..12, 10..12): the centre (11, 11) is even
        assertTrue(RoomObjectLayout.isChessboardTile(11, 11));
        // 3x3 room at (10..12, 11..13): the centre (11, 12) is odd
        assertFalse(RoomObjectLayout.isChessboardTile(11, 12));
        // Orthogonal neighbours never both qualify, diagonal ones do
        assertFalse(RoomObjectLayout.isChessboardTile(2, 1));
        assertTrue(RoomObjectLayout.isChessboardTile(3, 3));
    }
}
