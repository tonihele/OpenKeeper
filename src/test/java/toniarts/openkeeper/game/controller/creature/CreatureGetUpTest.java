/*
 * Copyright (C) 2026 OpenKeeper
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
package toniarts.openkeeper.game.controller.creature;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.CreatureFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.*;

class CreatureGetUpTest {

    private static final float GOBLIN_OFFSET = 1331 / 4096f;
    private static final Vector3f START = new Vector3f(1.6f, 1, 1.6f);

    @Test
    void stepsBackAlongFacingAcrossOpenTileEdge() {
        Position result = getUp(FastMath.HALF_PI, false, null);
        assertEquals(START.x - GOBLIN_OFFSET, result.position.x, 1e-6f);
        assertEquals(START.z, result.position.z, 1e-6f);
        assertEquals(FastMath.HALF_PI, result.rotation);
        assertEquals(START.z - GOBLIN_OFFSET, getUp(0, false, null).position.z, 1e-6f);
    }

    @Test
    void staysAtTheDropPointIfTheStepWouldEnterAWall() {
        assertEquals(START, getUp(0, true, null).position);
    }

    @Test
    void cannotStepIntoOrOutOfARoomInterior() {
        assertEquals(START, getUp(0, false, new Point(2, 1)).position);
        assertEquals(START, getUp(0, false, new Point(2, 2)).position);
    }

    private Position getUp(float yaw, boolean solid, Point interior) {
        var terrain = TerrainFixtures.terrain((short) 1, solid ? TerrainFixtures.flags(Terrain.TerrainFlag.SOLID)
                : TerrainFixtures.flags(), 0, 0, 0, (short) 0);
        var tile = stub(IMapTileInformation.class, (name, args) -> null);
        var mapData = stub(IMapDataInformation.class, (name, args) -> tile);
        var room = stub(IRoomController.class, (name, args) -> false);
        var map = stub(IMapController.class, (name, args) -> switch (name) {
            case "getMapData" -> mapData;
            case "getTerrain" -> terrain;
            case "getRoomControllerByCoordinates" -> args[0].equals(interior) ? room : null;
            default -> throw new AssertionError(name);
        });
        var data = new DefaultEntityData();
        var id = data.createEntity();
        data.setComponent(id, new Position(yaw, START.clone()));
        var controller = new CreatureController(id, data, CreatureFixtures.creatureWithGetUpOffset(GOBLIN_OFFSET),
                null, null, null, java.util.Map.of(), null, null, map, null, null, null, null);
        controller.completeGetUp();
        Position result = data.getComponent(id, Position.class);
        data.close();
        return result;
    }

    private static <T> T stub(Class<T> type, BiFunction<String, Object[], Object> answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> answer.apply(method.getName(), args)));
    }
}
