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
import toniarts.openkeeper.game.data.GameResult;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.ITaskManager;
import toniarts.openkeeper.game.trigger.TriggerControl;
import toniarts.openkeeper.tools.convert.map.Variable;

import java.util.List;
import java.util.Map;

/**
 * Game controller. Controls the game
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public interface IGameController {

    /**
     * Breaks alliance between two players
     *
     * @param playerOneId player ID 1
     * @param playerTwoId player ID 2
     */
    void breakAlliance(short playerOneId, short playerTwoId);

    /**
     * Creates alliance between two players
     *
     * @param playerOneId player ID 1
     * @param playerTwoId player ID 2
     */
    void createAlliance(short playerOneId, short playerTwoId);

    /**
     * A keeper offers an alliance to another keeper, or takes its offer back
     *
     * @param playerId the keeper making the offer
     * @param otherPlayerId the keeper it is offered to
     * @param offer {@code false} takes the offer back
     */
    void offerAlliance(short playerId, short otherPlayerId, boolean offer);

    /**
     * A keeper accepts the alliance another keeper has offered to it. The two
     * become allies of each other
     *
     * @param playerId the keeper accepting
     * @param otherPlayerId the keeper who made the offer
     */
    void acceptAlliance(short playerId, short otherPlayerId);

    /**
     * A keeper leaves its alliance with another keeper. It ends both ways and
     * the two are told
     *
     * @param playerId the keeper leaving the alliance
     * @param otherPlayerId the keeper it was allied with
     */
    void leaveAlliance(short playerId, short otherPlayerId);

    /** Delivers a tile-work breach on the simulation thread, before terrain replacement. */
    void onEnemyBreached(short playerId);

    /** Delivers the breached wall owner event on the simulation thread. */
    void onDungeonBreached(short playerId);

    GameResult getGameResult();

    IPlayerController getPlayerController(short playerId);

    Map<Short, IPlayerController> getPlayerControllers();

    ITaskManager getTaskManager();

    ILevelInfo getLevelInfo();

    IGameTimer getGameTimer();

    /**
     * Get every trigger control: the level's, the players', the parties', the
     * action points' and the things'
     *
     * @return the trigger controls
     */
    List<TriggerControl> getTriggerControls();

    float getLevelVariable(Variable.MiscVariable.MiscType variable);

    /**
     * End the game (for one player)
     *
     * @param playerId the player
     * @param win if true, then he won, if not, well, he lost
     */
    void endGame(short playerId, boolean win);

    public INavigationService getNavigationService();

    public IEntityPositionLookup getEntityLookupService();

    public IGameWorldController getGameWorldController();

    GameEventService getGameEventService();

    /** Enables or disables a map effect generator, leaving unknown IDs unchanged. */
    void setEffectGeneratorEnabled(short generatorId, boolean enabled);

    /**
     * Set player possession mode on/off
     *
     * @param target possession target, null if possession ends
     * @param playerId player ID that posesses
     */
    public void setPossession(EntityId target, short playerId);

}
