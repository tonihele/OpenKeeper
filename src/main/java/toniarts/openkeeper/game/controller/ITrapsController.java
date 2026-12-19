/*
 * Copyright (C) 2014-2018 OpenKeeper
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
package toniarts.openkeeper.game.controller;

import com.simsilica.es.EntityId;
import toniarts.openkeeper.game.controller.trap.ITrapController;
import toniarts.openkeeper.utils.Point;

/**
 * Handles traps
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public interface ITrapsController extends IEntityWrapper<ITrapController> {

    enum TrapCountMode { ALL, BLUEPRINTS, BUILT }

    /**
     * Counts placed owned traps, including blueprints. Type zero selects all
     * types. Ordinary typed boulder-trap counts also include owned boulders.
     */
    int getTrapCount(short playerId, short trapId, TrapCountMode mode);

    /**
     * Places an armed trap, as a level script does (DKII.EXE script action
     * 0x518AD0, case 0x28)
     *
     * @param trapId the trap
     * @param tile the tile to place it on
     * @param ownerId the owning keeper
     * @return the trap entity
     */
    public EntityId addTrap(short trapId, Point tile, short ownerId);

    /**
     * Places a trap blueprint. The trap isn't armed, it waits for its crate
     * from the workshop
     *
     * @param trapId the trap
     * @param tile the tile to place it on
     * @param ownerId the owning keeper
     * @return the trap entity
     */
    public EntityId addTrapBlueprint(short trapId, Point tile, short ownerId);

    /**
     * Arms a blueprint when its crate is delivered, it becomes a working trap
     *
     * @param blueprint the blueprint, nothing happens if it is not a blueprint
     * (anymore)
     */
    public void armTrap(EntityId blueprint);

}
