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
package toniarts.openkeeper.game.controller.creature;

import com.badlogic.gdx.ai.fsm.StateMachine;
import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import toniarts.openkeeper.game.component.GuardCall;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.utils.Point;
import java.util.function.Consumer;
import toniarts.openkeeper.game.controller.entity.IEntityController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.data.ObjectiveType;
import toniarts.openkeeper.game.logic.IGameLogicUpdatable;
import toniarts.openkeeper.game.navigation.pathfinding.INavigable;
import toniarts.openkeeper.game.task.Task;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Thing;

/**
 * Controls creature entities
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public interface ICreatureController extends IGameLogicUpdatable, INavigable, IEntityController {

    /** Move to the authored end position after a completed Portal entrance animation. */
    public void completeDungeonEntrance();

    public boolean shouldFleeOrAttack();

    /**
     * A fighter with no enemy creature to fight goes for the nearest enemy
     * trap it sees, as DKII.EXE does
     *
     * @return true if there is such a trap and we are on it
     */
    public boolean attackVisibleTrap();

    /**
     * An idle fighter hits an enemy door that is next to it, as DKII.EXE does
     *
     * @return true if there is such a door and we are on it
     */
    public boolean attackAdjacentDoor();

    /**
     * Checks what the creature sees and hears
     */
    public void checkSurroundings();

    public void unassingCurrentTask();

    public void navigateToRandomPoint();

    /**
     * The walk of a creature under the Chicken spell: to a random spot in the
     * nearest Hatchery of its keeper that it can get to, and with no such
     * Hatchery a step to a neighbouring tile that is not solid, water or lava
     * (DKII.EXE 0x463BE0)
     */
    public void navigateAsChicken();

    /**
     * Walks to a random tile in the Combat Pit we fight in, off its edge
     */
    public void navigateToRandomPointInCombatPit();

    /**
     * A prisoner with nothing to do. Now and then it walks to a tile of the
     * cage next to the one it stands on. When it is hungry, or food was
     * dropped into the cage, it eats the food in the Prison, the nearest
     * first
     */
    public void idleInPrison();

    /**
     * @return the party, {@code null} if it never was in one or has left it
     */
    public IPartyController getParty();

    public StateMachine<ICreatureController, CreatureState> getStateMachine();

    public boolean hasObjective();

    public boolean followObjective();

    public boolean needsLair();

    public boolean hasLair();

    public boolean findLair();

    public boolean isNeedForSleep();

    public boolean goToSleep();

    /**
     * Handles the manual rest target after landing and getting up. Rest can be
     * assigned without fatigue debt, provided the creature's bed is in that Lair.
     * Also sends a hurt creature to bed right after it has made its home.
     *
     * @return whether a sleep task was assigned
     */
    public boolean goToSleepAfterLairDrop();

    public void findWork(Consumer<Boolean> workResult);

    public boolean isWorker();

    public boolean isTooMuchGold();

    public boolean dropGoldToTreasury();

    /**
     * A worker walking to its work claims the floor that digging has left when
     * it is on such a tile, as in the original (DKII.EXE 0x464170)
     *
     * @return true if the worker now claims the tile it is on
     */
    public boolean claimDugFloorOnTheWay();

    public boolean isStopped();

    public void navigateToAssignedTask();

    public boolean isAtAssignedTaskTarget();

    public void dropGold();

    /**
     * Takes the creature off the map for good, as the level script action
     * Remove From Map does (DKII.EXE 0x49AC80, type 0x23). The creature is
     * neither killed nor does it drop its gold, it just ceases to exist.
     */
    public void removeFromMap();

    public boolean isWorkNavigationRequired();

    public boolean isAssignedTaskValid();

    /**
     * Gets the creature, or the enemy Dungeon Heart, we are fighting. Picks a
     * new target if we don't have a valid one.
     *
     * @return the target to attack, or {@code null} if there is none
     */
    public IEntityController getAttackTarget();

    /**
     * Tells if the creature we are after is out of our reach
     *
     * @return true if we have a creature as our target and can't hit it from
     * where we are
     */
    public boolean isChasing();

    public boolean isWithinAttackDistance(EntityId attackTarget);

    /**
     * Does the creature have an attacking spell it can cast now
     *
     * @return has a ranged attack ready
     */
    public boolean hasRangedAttackReady();

    /**
     * Has the creature landed its blow on the Training Dummy, and so should
     * pick a new spot
     *
     * @return true if the blow has landed
     */
    public boolean hasTrainingBlowLanded();

    /**
     * Casts the first attacking spell that is ready at the target, without
     * hurting it, like a trainee at a wall target
     *
     * @param target what to cast at
     */
    public void castTrainingShot(EntityId target);

    public void stopCreature();

    /**
     * Turns towards the target at the creature's turn speed, a creature only
     * attacks the target it faces
     *
     * @param attackTarget the target
     * @return true if we face the target
     */
    public boolean turnToAttackTarget(EntityId attackTarget);

    public void executeAttack(EntityId attackTarget);

    /**
     * Casts a spell on one of our own creatures in the fight, if we have one
     * ready and somebody needs it
     *
     * @return true if we cast a spell
     */
    public boolean castSupportSpell();

    /**
     * Lets the shot of the spell being cast leave once the cast has reached
     * the spell's shot delay
     */
    public void releaseCastShot();

    /**
     * Drops the shot of an interrupted cast
     */
    public void cancelCastShot();

    /**
     * Lands the hit of the melee swing once the swing has reached the
     * creature's shot delay
     */
    public void releaseMeleeHit();

    /**
     * Is the hit of the melee swing still to land
     *
     * @return true while the swing hasn't hit yet
     */
    public boolean hasPendingMeleeHit();

    /**
     * Drops the hit of an interrupted melee swing
     */
    public void cancelMeleeHit();

    public void navigateToAttackTarget(EntityId attackTarget);

    public ICreatureController getFollowTarget();

    public Task getAssignedTask();

    public float getDistanceToCreature(EntityId target);

    public void navigateToRandomPointAroundTarget(EntityId target, int radius);

    public void resetFollowTarget();

    /**
     * Withdraws, going to the flee state first. A keeper's creature withdraws
     * home, as DK II's withdraw (0x4611D0) does, and one that finds nowhere to
     * go doesn't withdraw at all and stays in its state. Any other creature
     * runs from its threat.
     *
     * @return true if we withdrew
     */
    public boolean flee();

    /**
     * Takes word of the enemy we fight to a Guard Room. Only a scout does, when
     * its side is no match for the enemy's (DK II 0x4752B0)
     *
     * @return true if we are on our way there
     */
    public boolean reportThreat();

    /**
     * Sets off at a run on a guard call, to the Guard Room as a scout or to the
     * reported enemy as a guard, with the ordinary walk (DK II 0x4752B0,
     * 0x475660)
     *
     * @param destination where to go
     * @param call the call
     * @return true if there is a way there and we set off
     */
    public boolean goOnGuardCall(Point destination, GuardCall call);

    /** Deliver a scout's report on arrival or finish a guard's response. */
    public void updateGuardCall();

    public void clearGuardCall();

    /** Whether a hostile fighter targeting us is close enough to strike. */
    public boolean isInMeleeDanger();

    /**
     * After a withdraw, a creature other than an Imp walks back to where it
     * withdrew from once it has over three quarters of its health, if that was
     * less than 500 turns ago (DK II 0x4773D0). Starts the walk if so
     *
     * @return true if we walk back
     */
    public boolean goBackToWhereWeFought();

    /**
     * Weighs the threat of the enemies we fight against our fear. Call once on
     * every turn of a fight, it takes a few turns in a row to scare us
     *
     * @return true if we are scared and should back off
     */
    public boolean isScared();

    /**
     * Whether we are cornered: no tile next to us that we can walk to is free
     * of an enemy that fights us. A cornered creature doesn't back off or
     * withdraw, it fights on (DK II 0x460C50)
     *
     * @return true if we are cornered
     */
    public boolean isCornered();

    /**
     * Tells whether the enemy creature we fight is in or near one of our
     * keeper's Guard Rooms: inside the room's bounds widened by the level's
     * guard room reporting distance. A scared creature doesn't withdraw from
     * such an enemy when its back-off time runs out. Never so for neutral
     * creatures and heroes (DK II 0x460B50)
     *
     * @return true if our target is at one of our Guard Rooms
     */
    public boolean isEnemyAtOurGuardRoom();

    /**
     * Drops out of the fight without withdrawing: we go idle, and look for an
     * enemy again on another tile or some turns later (DK II 0x4602E0, 0x45E9F0)
     */
    public void dropOutOfFight();

    /**
     * Starts backing off from the attack target, sets how long we back off
     */
    public void startBackOff();

    /**
     * Tells whether a back-off would step back from the attack target, rather
     * than walk away at once
     *
     * @return true if we would step back
     */
    public boolean canStepBack();

    /**
     * Checks if our time to back off is over
     *
     * @return true if the back-off is over
     */
    public boolean isBackOffOver();

    /**
     * Backs away from the attack target, or stands if it is far enough
     *
     * @return false if we can't back away
     */
    public boolean backOff();

    /**
     * Our Dungeon Heart calls us to an enemy near it. We run there when we are
     * idle, working, eating or on our way to bed, will fight, have more than a
     * quarter of our health and can get there. The Horned Reaper never answers,
     * and nobody does while our keeper has a Call to Arms banner up (DK II
     * 0x4D9690, 0x4888C0)
     *
     * @param enemyPosition where the enemy stands
     * @return true if we set off
     */
    public boolean answerHeartCall(Vector2f enemyPosition);

    /**
     * A hero set to return to the hero lair withdraws there from a fight when
     * it is badly hurt. Starts the walk to the hero lair if so
     *
     * @return true if we withdraw to the hero lair
     */
    public boolean withdrawToHeroLair();

    /**
     * A keeper's creature withdraws from a fight towards its Dungeon Heart when
     * it is badly hurt and far from the heart
     *
     * @return true if we should withdraw to our heart
     */
    public boolean shouldWithdrawToHeart();

    /**
     * Tells whether we are hurt too badly to fight on, away from our own
     * Dungeon Heart. Such a creature withdraws rather than fights
     *
     * @return true if we should withdraw from a fight
     */
    public boolean isBadlyHurt();

    /**
     * Walks to a tile of our own land some way off, as a recuperating hero
     * does until its health is back
     */
    public void wanderOnOwnLand();

    public boolean isAttacked();

    public boolean isEnoughSleep();

    public boolean isIncapacitated();

    /**
     * Is the creature fighting in a Combat Pit
     *
     * @return true if dropped into a Combat Pit to fight
     */
    public boolean isCombatPitFighter();

    public boolean isTimeToReEvaluate();

    public void resetReEvaluationTimer();

    public int getGold();

    public int getMaxGold();

    public void substractGold(int amount);

    public Point getLairLocation();

    public boolean isUnconscious();

    /**
     * Wakes up a knocked out creature, like when it is carried to a Lair. It
     * keeps the health that was left of its dying time
     */
    public void wakeUp();

    public Point getCreatureCoordinates();

    public void setAssignedTask(Task task);

    public void executeAssignedTask();

    public Creature getCreature();

    /**
     * Tells that something happened to the creature type, e.g. it claimed a tile
     *
     * @param type the event
     * @param location the tile where it happened
     */
    public void fireEvent(GameEventType type, Point location);

    public void addGold(int amount);

    /**
     * The keeper pays the creature by hand, by dropping gold on it. The
     * creature keeps half of the gold, up to what it can carry, and the rest
     * is gone. However little it got, it is owed nothing more
     *
     * @param amount the gold dropped on the creature
     */
    public void takePay(int amount);

    public int getObjectiveTargetActionPointId();

    public void setObjectiveTargetActionPointId(int actionPointId);

    public Thing.HeroParty.Objective getObjective();

    public void setObjective(Thing.HeroParty.Objective objective);

    public boolean isDead();

    public boolean isImprisoned();

    public boolean isTortured();

    public boolean isStunned();

    public int getLevel();

    public void attachPortalGem();

    public void setObjectiveTargetPlayerId(short playerId);

    public short getObjectiveTargetPlayerId();

    public void setPlayerObjective(ObjectiveType objective);

    public void setCreatureLair(EntityId lairId);

    /**
     * Evaluates the time spent in current state and compares it to the
     * creatures target time in a state. The target time would be set by either
     * animation or level variable
     *
     * @return {@code true} if state should be changed
     */
    public boolean isStateTimeExceeded();

    public void sleep();

    /**
     * Knocks the creature off its feet, it falls back and gets up again like
     * after being dropped from the hand. Whatever it was doing is dropped. A
     * creature already down stays down longer. Does nothing to a creature
     * that is not on its own feet to begin with, i.e. in hand, falling,
     * possessed or out cold.
     */
    public void knockDown();

    /**
     * Takes a prisoner or a torture victim out of the room that holds it, as it
     * is knocked down or frozen. Does nothing to a creature that isn't held
     */
    public void leaveCaptivity();

    /**
     * Gives a creature that is no longer held in a room back to its owner
     */
    public void returnToOwner();

    /**
     * Set a target for us to follow
     *
     * @param target target to follow
     */
    public void setFollowTarget(EntityId target);

    public boolean shouldNavigateToFollowTarget();

    /**
     * Sends us to a Call to Arms banner, if we can get there
     *
     * @param banner the banner
     * @return true if we answered the call
     */
    public boolean answerCallToArms(EntityId banner);

    /**
     * Gathers at the Call to Arms banner we answered and fights what comes
     * close to it
     *
     * @return false when the banner is gone or we can't get to it
     */
    public boolean heedCallToArms();

    public boolean isSlapped();

    /**
     * One tick of Jack out of its box: it loses 1 health and walks on to the
     * tile diagonally past the middle of its keeper's Dungeon Heart, and once
     * it stands there it loses 50 health a tick (DKII.EXE 0x46E820)
     */
    public void walkToHeartToDie();

    public boolean isPortalGemInPosession();

    /**
     * When a creature is hauled to prison, call this to properly seal the enemy
     * to the prison
     *
     * @param playerId the imprisoner player
     * @param roomId the room in which to imprison
     */
    public void imprison(short playerId, EntityId roomId);

    /**
     * Is the (neutral) creature claimed
     *
     * @return returns {@code true} if the creature is owned by a keeper
     */
    public boolean isClaimed();

    public boolean isHungry();

    public boolean goToEat();

    /**
     * Sends the creature to gamble in the Casino, if it wants to: a keeper's
     * creature that holds more gold than the stake of the Casino's money mode
     *
     * @return {@code true} if the creature was given a place to gamble
     */
    public boolean goGambling();

    /**
     * Sends the creature that has just taken its pay gambling, from the
     * training or research duty it is on (DKII.EXE 0x472740). The wish
     * is used up whether it succeeds or not.
     *
     * @return {@code true} if the creature was given a place to gamble
     */
    public boolean goGamblingAfterPay();

    /**
     * Sends the creature to collect the pay it is owed, if it is owed any and
     * it is time to try. A try that finds no gold to collect is counted
     *
     * @return true if the creature is on its way to a gold room
     */
    public boolean goToCollectPay();

    /**
     * Makes the creature eat the target
     *
     * @param target the devouree
     */
    public void eat(IEntityController target);

    /**
     * Marks that we have eaten a single ration of food
     */
    public void sate();

    /**
     * Sends the creature to collect its jackpot, if it is the big winner of a
     * Casino
     *
     * @return true if the creature was assigned to collect its winnings
     */
    public boolean collectWinnings();

    /**
     * Sends the creature to dance in its keeper's Casino, if one is in disco
     * mode
     *
     * @return true if the creature is in the disco or on its way there
     */
    public boolean goToDisco();

    /**
     * Is the creature standing in its keeper's Casino while it is in disco mode
     *
     * @return true if the creature is at the disco
     */
    public boolean isAtDisco();

    /**
     * Makes the creature hungry
     */
    public void makeHungry();

    /**
     * Sets whether the creature will fight. One that won't doesn't start or
     * join a fight and drops the one it is in, but it can still be attacked
     *
     * @param willFight true if the creature may fight
     */
    public void setWillFight(boolean willFight);

    /**
     * Get the research points the creature makes on this game tick in the
     * library. A slapped creature makes extra points on the first tick of
     * every second.
     *
     * @return research points of this tick
     */
    public int getResearchPerTick();

    /**
     * Get the manufacture points the creature makes on each game tick in the
     * workshop
     *
     * @return manufacture points per tick
     */
    public int getManufacturePerTick();

    /**
     * Gives object to creature
     *
     * @param object the object, might be food, gold, or what ever
     */
    public void giveObject(IObjectController object);

    public void stopRecuperating();

    /**
     * Is the creature recuperating safely in its own bed
     *
     * @return true if recuperating
     */
    public boolean isRecuperating();

    /**
     * Asked when the creature picks what to do next: a hero with the party
     * flag FREE_FRIENDS_ON_JAIL_BREAK that stands in the Prison of an enemy,
     * with friends held inside, goes for the jail break
     *
     * @return {@code true} if the creature started a jail break
     */
    public boolean startJailBreak();

    /**
     * The jail break of a hero: walks to the door of the enemy Prison it
     * stands in and, once there, sends the imprisoned friends inside on
     * their way out
     */
    public void freePrisoners();

    /**
     * The way out of a prisoner in a jail break, for a prisoner that was let
     * out: walks to the tile of the cage below the door of the Prison, then
     * onto the door, and is free once it stands on it
     *
     * @return true if the prisoner is in a jail break, false if it just stays in the Prison
     */
    public boolean escapePrison();

    /**
     * Turns the creature into a chicken for a while, as by the Chicken spell.
     * Creatures immune to the spell stay as they are
     *
     * @param duration how long, in seconds
     */
    public void turnIntoChicken(double duration);

    /**
     * Plays an animation once from its start, such as an outburst
     *
     * @param animation the animation
     */
    public void playAnimation(Creature.AnimationType animation);

    /**
     * Sets creature possession on/off
     *
     * @param possessed should the creature be posessed or AI driven
     */
    public void setPossession(boolean possessed);

    /**
     * Selects the current AI movement speed from the creature runtime attributes.
     * The current path and traversal capabilities are preserved. This is not a
     * permanent override of subsequent movement commands or possessed input.
     *
     * @param running true for running, false for walking
     */
    void setMovementSpeed(boolean running);

    /**
     * Sets the movement intent for a possessed creature, as steered by its keeper
     *
     * @param direction movement direction on the map plane, may be a zero vector
     * @param rotation the wanted rotation
     * @param pitch the pitch of the view, positive looking up, in radians
     * @param speedMode one of {@link toniarts.openkeeper.game.component.PossessedMovement}'s speed constants
     */
    public void setPossessedMovement(Vector2f direction, float rotation, float pitch, byte speedMode);

    /**
     * Sets the attack intent for a possessed creature, as given by its keeper.
     * The swings happen on the game logic thread, see
     * {@link #executePossessedAttack()}.
     *
     * @param attacking whether the attack button is held down
     * @param spell 0 for the melee attack, 1 to 3 for the creature's spells
     */
    public void setPossessedAttack(boolean attacking, int spell);

    /**
     * Swings the melee attack of a possessed creature, if it has recharged.
     * Hits the nearest creature in front of it on the tiles around it, or if
     * there is none, a worker digs the tile it is facing. Or casts the chosen
     * spell, if the creature has it at its level and it has recharged.
     */
    public void executePossessedAttack();

    /**
     * Converts creature to another player's bidding
     *
     * @param playerId the new player ID
     */
    public void convertCreature(short playerId);

    /**
     * Makes the creature fight for another player for a while, as by the
     * Turncoat spell. It stays owned by its keeper. Creatures immune to the
     * spell stay as they are
     *
     * @param playerId the player the creature fights for
     * @param duration how long, in seconds
     */
    public void turncoat(short playerId, double duration);

    /**
     * Turns on the keeper. Like in DK II, the creature joins the heroes and
     * goes after the keeper it served
     */
    public void rebel();

}
