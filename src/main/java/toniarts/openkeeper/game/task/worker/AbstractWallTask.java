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
package toniarts.openkeeper.game.task.worker;

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Base class for the work on a wall, done from the keeper's land around it. As
 * in DK II's search for it (0x46AEA0), each open side of the wall takes one
 * worker
 */
abstract class AbstractWallTask extends DigTileTask {

    private final Map<Point, ICreatureController> workersBySide = new HashMap<>();

    protected AbstractWallTask(final INavigationService navigationService, final IMapController mapController, Point p, short playerId) {
        super(navigationService, mapController, p, playerId);
    }

    @Override
    public int getMaxAllowedNumberOfAsignees() {
        return getOpenSides().size();
    }

    private List<Point> getOpenSides() {
        List<Point> sides = new ArrayList<>(4);
        for (Point p : WorldUtils.getSurroundingTiles(mapController.getMapData(), getTaskLocation(), false)) {
            IMapTileInformation tile = mapController.getMapData().getTile(p);
            if (!mapController.isSolid(p) && tile.getOwnerId() == playerId) {
                sides.add(p);
            }
        }
        return sides;
    }

    /**
     * The side a worker has, or the one it would get: the nearest that is free
     * or held by a worker farther from the wall, that isn't at work there yet
     */
    @Override
    public Vector2f getTarget(ICreatureController creature) {
        for (Entry<Point, ICreatureController> side : workersBySide.entrySet()) {
            if (side.getValue().equals(creature)) {
                return WorldUtils.pointToVector2f(side.getKey());
            }
        }
        Vector3f position = creature.getPosition();
        return getOpenSides().stream()
                .filter(side -> !workersBySide.containsKey(side) || losesTo(workersBySide.get(side), creature))
                .map(WorldUtils::pointToVector2f)
                .sorted(Comparator.comparingDouble(side -> side.distanceSquared(position.x, position.z)))
                .filter(side -> isReachable(creature, side))
                .findFirst()
                .orElse(null);
    }

    /**
     * With every side taken too, the worker may take one of them over
     */
    @Override
    public boolean canAssign(ICreatureController creature) {
        return isValid(creature) && isReachable(creature);
    }

    @Override
    public boolean makeRoomFor(ICreatureController creature) {
        return canAssign(creature);
    }

    @Override
    public void assign(ICreatureController creature, boolean setToCreature) {
        ICreatureController farther = workersBySide.put(WorldUtils.vectorToPoint(getTarget(creature)), creature);
        if (farther != null) {

            // Walking on, it could be the nearer one again by its next search
            farther.stopCreature();
            release(farther);
        }
        super.assign(creature, setToCreature);
    }

    @Override
    public void unassign(ICreatureController creature) {
        workersBySide.values().remove(creature);
        super.unassign(creature);
    }

}
