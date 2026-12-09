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
package toniarts.openkeeper.tools.convert.map;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FilePathTest {

    private static final FilePath MAP = new FilePath(MapDataTypeEnum.MAP, "a.kld");
    private static final FilePath TERRAIN = new FilePath(MapDataTypeEnum.TERRAIN, "b.kwd");
    private static final FilePath ROOMS = new FilePath(MapDataTypeEnum.ROOMS, "c.kwd");

    @Test
    void mapComesFirstAndTheOrderIsAntisymmetric() {
        assertTrue(MAP.compareTo(TERRAIN) < 0);
        assertTrue(TERRAIN.compareTo(MAP) > 0);
        assertEquals(0, TERRAIN.compareTo(ROOMS));
        assertEquals(0, ROOMS.compareTo(TERRAIN));
    }

    @Test
    void sortingKeepsTheOtherEntriesInOrder() {
        List<FilePath> paths = new ArrayList<>(List.of(ROOMS, TERRAIN, MAP));
        Collections.sort(paths);
        assertEquals(List.of(MAP, ROOMS, TERRAIN), paths);
        assertSame(ROOMS, paths.get(1), "the sort is stable");
    }

    @Test
    void equalityIsByTypeOnly() {
        assertEquals(MAP, new FilePath(MapDataTypeEnum.MAP, "other"));
        assertEquals(MAP.hashCode(), new FilePath(MapDataTypeEnum.MAP, "other").hashCode());
        assertNotEquals(MAP, TERRAIN);
        assertFalse(MAP.equals(null));
        assertNotEquals(MAP, "x");
        assertEquals("MAP, a.kld", MAP.toString());
    }
}
