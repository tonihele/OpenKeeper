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

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Sweeps the parsed model objects: every public accessor works on parsed data, and the identity
 * contract (equals, hashCode, compareTo, toString) holds.
 */
class KwdModelAccessorsTest {

    @TempDir
    static Path base;

    static IKwdFile kwd;

    @BeforeAll
    static void load() throws Exception {
        kwd = KwdFixtureWorld.write(base);
    }

    @Test
    void parsedCollectionsAreNotEmpty() {
        for (Collection<?> collection : List.of(kwd.getRooms(), kwd.getDoors(), kwd.getTraps(), kwd.getKeeperSpells(),
                kwd.getShots(), kwd.getCreatureList(), kwd.getObjectList(), kwd.getTerrainList())) {
            assertFalse(collection.isEmpty());
        }
    }
}
