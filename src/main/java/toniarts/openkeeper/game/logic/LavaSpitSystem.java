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
import java.util.random.RandomGenerator;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Lava spits fireballs. Like in DK II (0x4BB130), every game tick one random
 * tile inside the edge of the map is looked at, and if it is lava a fireball
 * rises from its middle. Four times in a thousand it is one of the four
 * fireworks instead.
 */
public final class LavaSpitSystem implements IGameLogicUpdatable {

    /**
     * "Lava Fireball Effect"
     */
    private static final int LAVA_FIREBALL_EFFECT_ID = 302;
    /**
     * "Firework 1", the first of the four fireworks
     */
    private static final int FIREWORK_EFFECT_ID = 316;
    private static final int FIREWORKS = 4;
    private static final int FIREWORK_ROLL = 1000;
    /**
     * DK II's directions, 2048 to the circle
     */
    private static final int DIRECTIONS = 2048;

    private final IMapInformation<?> map;
    private final GameEventService events;
    private final RandomGenerator random;

    public LavaSpitSystem(IMapInformation<?> map, GameEventService events, RandomGenerator random) {
        this.map = map;
        this.events = events;
        this.random = random;
    }

    @Override
    public void processTick(float tpf) {
        Point tile = new Point(random.nextInt(map.getMapData().getWidth() - 2) + 1,
                random.nextInt(map.getMapData().getHeight() - 2) + 1);
        if (!map.isLava(tile)) {
            return;
        }

        // The fireball starts a tile above the floor, a firework on the floor
        int roll = random.nextInt(FIREWORK_ROLL);
        boolean firework = roll < FIREWORKS;
        Vector3f position = WorldUtils.pointToVector3f(tile)
                .setY(firework ? WorldUtils.FLOOR_HEIGHT : WorldUtils.FLOOR_HEIGHT + WorldUtils.TILE_HEIGHT);
        events.emitEffect(firework ? FIREWORK_EFFECT_ID + roll : LAVA_FIREBALL_EFFECT_ID, position,
                random.nextInt(DIRECTIONS) * FastMath.TWO_PI / DIRECTIONS);
    }

    @Override
    public void start() {
    }

    @Override
    public void stop() {
    }
}
