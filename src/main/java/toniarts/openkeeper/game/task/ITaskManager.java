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
package toniarts.openkeeper.game.task;

import com.simsilica.es.EntityId;
import java.util.function.Consumer;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.utils.Point;

/**
 * Simple task manager for creatures
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public interface ITaskManager {

    /**
     * Assigns closest room task to a given creature of requested type
     *
     * @param creature the creature to assign to
     * @param objectType the type of room service
     * @param target the entity target, i.e. creature or object you might be
     * hauling
     * @return true if the task was assigned
     */
    boolean assignClosestRoomTask(ICreatureController creature, AbstractRoomController.ObjectType objectType, EntityId target);

    /**
     * Assigns closest room task to a given creature of requested type or check
     * for validity
     *
     * @param creature the creature to assign to
     * @param objectType the type of room service
     * @param target the entity target, i.e. creature or object you might be
     * hauling
     * @param assign whether to actually assign the creature to the task or just
     * test
     * @return true if the task was, or could be, assigned
     */
    boolean assignClosestRoomTask(ICreatureController creature, AbstractRoomController.ObjectType objectType, EntityId target, boolean assign);

    /**
     * Assigns gold to treasury task to the given creature
     *
     * @param creature the creature to assign to
     * @return true if the task was assigned
     */
    boolean assignGoldToTreasuryTask(ICreatureController creature);

    /**
     * A worker on its way to digging, claiming, wall work or loose gold claims
     * the floor that digging has left when it walks over it, more than 2 tiles
     * from its work and with no digging tagged around it (DKII.EXE 0x464170,
     * 0x469600). It lets go of its work and claims the tile instead
     *
     * @param creature the walking worker
     * @return true if the worker got the claim of the tile it is on
     */
    boolean assignDugFloorOnTheWay(ICreatureController creature);

    /**
     * Assign a task according to the creature's objectives
     *
     * @param creature the creature
     * @param objective the objective
     * @return true if the objective task could be accomplished
     */
    boolean assignObjectiveTask(ICreatureController creature, Thing.HeroParty.Objective objective);

    /**
     * Assigns a hero the wrecking of the keeper's room tile he has stepped on
     *
     * @param creature the hero with the DESTROY_ROOMS flag
     * @param tile the tile the hero is on
     * @return true if there is a room tile to wreck and the task was assigned
     */
    boolean assignDestroyRoomTask(ICreatureController creature, Point tile);

    /**
     * Assigns a go to sleep task to the player if the lair is accessible
     *
     * @param creature the creature wanting to go to sleep
     * @return true if the task was assigned
     */
    boolean assignSleepTask(ICreatureController creature);

    /**
     * Assigns a creature to given task type
     *
     * @param creature the creature asking for the task
     * @param jobType the job type to ask for
     * @return true if the task was assigned
     */
    boolean assignTask(ICreatureController creature, Creature.JobType jobType);

    /**
     * Test if a given task type is available
     *
     * @param creature the creature asking for the task
     * @param jobType the job type to ask for
     * @return true if task type is available
     */
    boolean isTaskAvailable(ICreatureController creature, Creature.JobType jobType);

    /**
     * Get a task by its ID
     *
     * @param taskId ID of the task
     * @return the task
     */
    Task getTaskById(long taskId);

    /**
     * Assigns a go to eat task to the creature if food is accessible
     *
     * @param creature the creature wanting to feast
     * @return true if the task was assigned
     */
    boolean assignEatTask(ICreatureController creature);

    /**
     * Assigns the big winner of a Casino to collect its jackpot from the
     * nearest Treasury or Dungeon Heart it can reach
     *
     * @param creature the big winner
     * @return true if the task was assigned
     */
    boolean assignCollectWinningsTask(ICreatureController creature);

    /**
     * Sends the creature to collect its pay from the nearest of its keeper's
     * gold rooms that holds gold and that it can reach
     *
     * @param creature the creature that is owed pay
     * @return true if the task was assigned
     */
    boolean assignCollectPayTask(ICreatureController creature);

    /**
     * Adds a creature to unemployment queue. You need to separately process the
     * queue
     *
     * @param creature the unemployed creature
     * @param workResult result callback
     */
    void addToUnemployedWorkerQueue(ICreatureController creature, Consumer<Boolean> workResult);

    /**
     * Processes the unemployed workers
     */
    void processUnemployedWorkerQueue();

    /**
     * Adds a task to the player's task queue
     *
     * @param playerId the player
     * @param task the task
     */
    void addTask(short playerId, Task task);

}
