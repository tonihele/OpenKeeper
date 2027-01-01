/*
 * Copyright (C) 2014-2017 OpenKeeper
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
package toniarts.openkeeper.game.state.session;

import com.jme3.math.Vector2f;
import com.jme3.network.service.rmi.Asynchronous;
import com.simsilica.es.EntityId;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.game.state.CheatState;

/**
 * Listener for the service. To listen to clients' requests
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public interface GameSessionServiceListener {

    /**
     * We should start the game, players have loaded
     */
    @Asynchronous
    public void onStartGame();

    /**
     * Build a building to the wanted area
     *
     * @param start start coordinates
     * @param end end coordinates
     * @param roomId room to build
     * @param playerId the player who builds the room
     */
    @Asynchronous
    public void onBuild(Vector2f start, Vector2f end, short roomId, short playerId);

    /**
     * Sell building(s) from the wanted area
     *
     * @param start start coordinates
     * @param end end coordinates
     * @param playerId the player who sells the tile
     */
    @Asynchronous
    public void onSell(Vector2f start, Vector2f end, short playerId);

    /**
     * Set some tiles selected/undelected
     *
     * @param start start coordinates
     * @param end end coordinates
     * @param select select or unselect
     * @param playerId the player who selected the tile
     */
    @Asynchronous
    public void onSelectTiles(Vector2f start, Vector2f end, boolean select, short playerId);

    /**
     * Player wants to interact with an entity
     *
     * @param entity the entity to be interacted upon
     * @param playerId the player who interacts
     */
    @Asynchronous
    public void onInteract(EntityId entity, short playerId);

    /**
     * Player wants to pick up an entity
     *
     * @param entity the entity to be picked up
     * @param playerId the player who picks up
     */
    @Asynchronous
    public void onPickUp(EntityId entity, short playerId);

    /**
     * Player wants to drop an entity
     *
     * @param entity the entity to be dropped
     * @param tile the tile 2D coordinates to drop to
     * @param coordinates the real world coordinates on the tile
     * @param dropOnEntity if there is an entity to which we drop this one to
     * @param playerId the player who drops
     */
    @Asynchronous
    public void onDrop(EntityId entity, Point tile, Vector2f coordinates, EntityId dropOnEntity, short playerId);

    /**
     * Player wants to make a withdrawal of funds
     *
     * @param amount the amount requested
     * @param playerId who requested
     */
    @Asynchronous
    public void onGetGold(int amount, short playerId);

    /**
     * Player wants to give gold to another keeper
     *
     * @param receiverId the keeper to give the gold to
     * @param amount the amount requested
     * @param playerId the player who gives
     */
    @Asynchronous
    public void onGiveGold(short receiverId, int amount, short playerId);

    /**
     * Player wants to take down the Call to Arms banner
     *
     * @param playerId who wants it
     */
    @Asynchronous
    public void onCancelCallToArms(short playerId);

    /**
     * Player UI transition has ended
     *
     * @param playerId the player whose transition ended
     */
    @Asynchronous
    public void onTransitionEnd(short playerId);

    /**
     * Player has requested to pause the game
     *
     * @param playerId the player who wants to pause the game
     */
    @Asynchronous
    public void onPauseRequest(short playerId);

    /**
     * Player has requested to resume the game
     *
     * @param playerId the player who wants to resume the game
     */
    @Asynchronous
    public void onResumeRequest(short playerId);

    /**
     * Player has exited the game
     *
     * @param playerId the player who quits the game
     */
    @Asynchronous
    public void onExitGame(short playerId);

    /**
     * Player has triggered a cheat
     *
     * @param cheat the cheat triggered
     * @param playerId the player who wants to cheat
     */
    @Asynchronous
    public void onCheatTriggered(CheatState.CheatType cheat, short playerId);

    /**
     * Player has triggered a creature spawning cheat
     *
     * @param creatureId the creature to spawn
     * @param level the creature level
     * @param amount how many creatures to spawn
     * @param playerId the player who wants to cheat
     */
    @Asynchronous
    public void onSpawnCreatureCheatTriggered(short creatureId, int level, int amount, short playerId);

    /**
     * Player has triggered a cheat that adds gold
     *
     * @param amount how much gold to add
     * @param playerId the player who wants to cheat
     */
    @Asynchronous
    public void onAddGoldCheatTriggered(int amount, short playerId);

    /**
     * Player has triggered a cheat that adds mana
     *
     * @param amount how much mana to add
     * @param playerId the player who wants to cheat
     */
    @Asynchronous
    public void onAddManaCheatTriggered(int amount, short playerId);

    /**
     * Player wants to give mana to another keeper
     *
     * @param receiverId the keeper to give the mana to
     * @param amount the amount requested
     * @param playerId the player who gives
     */
    @Asynchronous
    public void onGiveMana(short receiverId, int amount, short playerId);

    /**
     * Player wants to steer the possessed creature
     *
     * @param direction normalized movement direction on the map plane
     * @param rotation the facing of the creature
     * @param pitch the pitch of the view, positive looking up, in radians
     * @param speedMode one of the {@code PossessedMovement.SPEED_*} constants
     * @param playerId the player who is possessing
     */
    @Asynchronous
    public void onSetPossessedMovement(Vector2f direction, float rotation, float pitch, byte speedMode, short playerId);

    /**
     * Player starts or stops attacking with the possessed creature
     *
     * @param attacking whether the attack button is held down
     * @param spell 0 for the melee attack, 1 to 3 for the creature's spells
     * @param playerId the player who is possessing
     */
    @Asynchronous
    public void onSetPossessedAttack(boolean attacking, int spell, short playerId);

    /**
     * Player uses a first person ability of the possessed creature
     *
     * @param ability 1 or 2, the creature's first or second ability
     * @param playerId the player who is possessing
     */
    @Asynchronous
    public void onUsePossessedAbility(int ability, short playerId);

    /**
     * Player wants the creature the possessed creature looks at in its group
     *
     * @param playerId the player who is possessing
     */
    @Asynchronous
    public void onAddPossessedFollower(short playerId);

    /**
     * Player wants the group of the possessed creature to stop following it
     *
     * @param playerId the player who is possessing
     */
    @Asynchronous
    public void onDismissPossessedGroup(short playerId);

    /**
     * Player wants to stop possessing
     *
     * @param playerId the player who is possessing
     */
    @Asynchronous
    public void onEndPossession(short playerId);

    /**
     * Player wants to cast a spell
     *
     * @param keeperSpellId the spell to cast
     * @param target the target to cast on
     * @param tile the tile to cast
     * @param position the actual cast position
     * @param playerId the player who wants to cast the spell
     */
    @Asynchronous
    public void onCastKeeperSpell(short keeperSpellId, EntityId target, Point tile, Vector2f position, short playerId);

    /**
     * Player wants to place a door
     *
     * @param doorId the door ID
     * @param tile the tile the door should be placed on
     * @param playerId the player who wants to place a door
     */
    @Asynchronous
    public void onPlaceDoor(short doorId, Point tile, short playerId);

    /**
     * Player wants to place a trap
     *
     * @param trapId the trap ID
     * @param tile the tile the trap should be placed on
     * @param playerId the player who wants to place a trap
     */
    @Asynchronous
    public void onPlaceTrap(short trapId, Point tile, short playerId);

}
