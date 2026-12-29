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
package toniarts.openkeeper.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A creature let go of by the hand starts to fall from two tiles above the
 * floor, like in DK II (0x2000 where a tile is 0x1000)
 */
class HandDropHeightTest {

    @Test
    void dropIsTwoTilesAboveFloor() {
        assertEquals(WorldUtils.FLOOR_HEIGHT + 2f * WorldUtils.TILE_HEIGHT, WorldUtils.HAND_DROP_HEIGHT);
    }

}
