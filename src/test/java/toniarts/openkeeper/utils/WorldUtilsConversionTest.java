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

import com.jme3.math.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Conversions between the map tiles and the world
 */
class WorldUtilsConversionTest {

    @Test
    void worldXzBecomesAMapVector() {
        assertEquals(3f, WorldUtils.vector3fToVector2(new Vector3f(3, 9, 4)).x);
        assertEquals(4f, WorldUtils.vector3fToVector2(new Vector3f(3, 9, 4)).y);
    }

    @Test
    void distanceIsManhattanAndUnknownPointsAreFarAway() {
        assertEquals(7, WorldUtils.calculateDistance(new Point(1, 2), new Point(4, 6)));
        assertEquals(Short.MAX_VALUE, WorldUtils.calculateDistance(null, new Point(1, 1)));
        assertEquals(Short.MAX_VALUE, WorldUtils.calculateDistance(new Point(1, 1), null));
    }
}
