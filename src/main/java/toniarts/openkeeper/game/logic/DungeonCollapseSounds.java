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
package toniarts.openkeeper.game.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Sound timing for the local keeper's collapsing dungeon. OpenKeeper releases
 * land immediately, so remember its extent before ownership changes. Model the
 * Destructor's links here without casting damaging lightning or changing tiles.
 */
final class DungeonCollapseSounds {

    private static final short DESTRUCTOR = 98;
    private static final short DECONSTRUCTOR_SHOT = 63;
    private static final short PORTAL = 3;
    private final Set<Point> remaining = new HashSet<>();
    private final List<Point> seeds = new ArrayList<>();
    private final List<Branch> branches = new ArrayList<>();
    private final IKwdFile level;
    private final IGameController game;
    private final IMapController map;
    private final double defeatTime;
    private final int ticksPerSecond;
    private int lastTurn;

    private record Branch(Point source, List<Point> targets, int fireTurn) {
    }

    DungeonCollapseSounds(double defeatTime, IKwdFile level, IGameController game, IMapController map) {
        this.defeatTime = defeatTime;
        this.level = level;
        this.game = game;
        this.map = map;
        ticksPerSecond = level.getGameLevel().getTicksPerSec();
    }

    void remember(Point tile, IRoomController room) {
        if (room == null || (!room.isDungeonHeart() && room.getRoomId() != PORTAL)) {
            seeds.add(tile);
            remaining.add(tile);
        }
    }

    boolean update(double now) {
        // The Heart controller starts after 15 seconds plus one turn (0x4DB1AF).
        // Heart and Portal tiles cannot originate a bolt. The next turn can
        // seed a controller on the remaining land (0x4DB387).
        int turn = (int) Math.round((now - defeatTime) * ticksPerSecond);
        if (turn <= 15 * ticksPerSecond + 1 || turn <= lastTurn) {
            return !remaining.isEmpty() || !branches.isEmpty();
        }
        if (lastTurn == 0) {
            if (level.getObject(DESTRUCTOR) == null || level.getShotById(DECONSTRUCTOR_SHOT) == null) {
                return false;
            }
            Collections.shuffle(seeds, ThreadLocalRandom.current());
        }
        lastTurn = turn;

        if (branches.isEmpty() && !remaining.isEmpty()) {
            while (!seeds.isEmpty()) {
                Point seed = seeds.removeLast();
                if (remaining.remove(seed) && available(seed)) {
                    start(seed, turn);
                    break;
                }
            }
        } else {
            List<Point> next = new ArrayList<>();
            for (var it = branches.iterator(); it.hasNext();) {
                Branch branch = it.next();
                if (turn < branch.fireTurn()) {
                    continue;
                }
                it.remove();
                if (available(branch.source())) {
                    for (Point target : branch.targets()) {
                        if (available(target)) {
                            // The Heart bank plays at the source for each valid link (0x4A32C6).
                            game.getGameEventService().emit(GameEventType.DUNGEON_HEART_STORM, branch.source());
                            next.add(target);
                        }
                    }
                }
            }
            for (Point source : next) {
                if (branches.size() < 2) {
                    start(source, turn);
                }
            }
        }
        return !remaining.isEmpty() || !branches.isEmpty();
    }

    private boolean available(Point point) {
        var tile = map.getMapData().getTile(point);
        return tile != null && (tile.getOwnerId() == Player.NEUTRAL_PLAYER_ID || tile.getOwnerId() == Player.KEEPER1_ID);
    }

    private void start(Point source, int turn) {
        // Two searches of the surrounding 7x7 square, each starting at a
        // random offset and wrapping once (0x4A2DA0). Reserve each tile once.
        List<Point> targets = new ArrayList<>(2);
        for (int i = 0; i < 2; i++) {
            int offset = ThreadLocalRandom.current().nextInt(49);
            for (int j = 0; j < 49; j++) {
                int index = (offset + j) % 49;
                Point target = new Point(source.x + index % 7 - 3, source.y + index / 7 - 3);
                if (remaining.contains(target) && available(target)
                        && game.getEntityLookupService().hasLineOfSight(WorldUtils.pointToVector3f(source),
                                WorldUtils.pointToVector3f(target))) {
                    targets.add(target);
                    remaining.remove(target);
                    break;
                }
            }
        }
        if (!targets.isEmpty()) {
            int delay = ticksPerSecond / 2 + ThreadLocalRandom.current().nextInt(ticksPerSecond); // 0x4A2D3F
            branches.add(new Branch(source, targets, turn + Math.max(1, delay)));
        }
    }
}
