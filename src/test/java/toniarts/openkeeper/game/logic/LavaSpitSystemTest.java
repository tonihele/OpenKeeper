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
package toniarts.openkeeper.game.logic;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.random.RandomGenerator;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

class LavaSpitSystemTest {

    private static final int WIDTH = 10;
    private static final int HEIGHT = 8;

    private final Queue<Integer> rolls = new ArrayDeque<>();
    private final List<Integer> bounds = new ArrayList<>();
    private final List<Object[]> effects = new ArrayList<>();
    private Point lava;
    private final LavaSpitSystem system = new LavaSpitSystem(map(), events(), new RandomGenerator() {
        @Override
        public long nextLong() {
            throw new UnsupportedOperationException();
        }

        @Override
        public int nextInt(int bound) {
            bounds.add(bound);
            return rolls.remove();
        }
    });

    @Test
    void lavaTileSpitsAFireballFromATileAboveItsMiddle() {
        lava = new Point(8, 6);
        rolls.addAll(List.of(7, 5, 4, 512));

        system.processTick(0.25f);

        // A tile inside the edge of the map, then the firework roll and the direction
        assertEquals(List.of(WIDTH - 2, HEIGHT - 2, 1000, 2048), bounds);
        assertEquals(1, effects.size());
        assertArrayEquals(new Object[]{302, new Vector3f(8, WorldUtils.FLOOR_HEIGHT + WorldUtils.TILE_HEIGHT, 6), FastMath.HALF_PI},
                effects.get(0));
    }

    @Test
    void fourRollsInAThousandAreTheFourFireworksFromTheFloor() {
        lava = new Point(1, 1);
        for (int roll = 0; roll < 4; roll++) {
            rolls.addAll(List.of(0, 0, roll, 0));
            system.processTick(0.25f);
        }

        assertEquals(List.of(316, 317, 318, 319), effects.stream().map(effect -> effect[0]).toList());
        assertEquals(new Vector3f(1, WorldUtils.FLOOR_HEIGHT, 1), effects.get(0)[1]);
    }

    @Test
    void otherTilesSpitNothing() {
        lava = new Point(1, 1);
        rolls.addAll(List.of(3, 3));

        system.processTick(0.25f);

        assertTrue(effects.isEmpty());
        assertTrue(rolls.isEmpty());
    }

    private IMapInformation<?> map() {
        IMapDataInformation<?> data = (IMapDataInformation<?>) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IMapDataInformation.class}, (proxy, method, args) -> method.getName().equals("getWidth") ? WIDTH : HEIGHT);
        return (IMapInformation<?>) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IMapInformation.class}, (proxy, method, args) -> method.getName().equals("isLava") ? args[0].equals(lava) : data);
    }

    private GameEventService events() {
        return (GameEventService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{GameEventService.class}, (proxy, method, args) -> effects.add(args));
    }
}
