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
package toniarts.openkeeper.game.logic;

import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.util.SafeArrayList;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import toniarts.openkeeper.game.component.CombatPitSpectator;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureFall;
import toniarts.openkeeper.game.component.CreatureMeleeAttack;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Drunk;
import toniarts.openkeeper.game.component.FoodHunt;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.PortalGem;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.PossessedMovement;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import static toniarts.openkeeper.game.controller.creature.CreatureState.MELEE_ATTACK;
import toniarts.openkeeper.game.task.TaskType;
import static toniarts.openkeeper.game.task.TaskType.TRAIN;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.GameTimeCounter;

/**
 * Handles creature animation states. These are based on the creature states and such. I'm not entirely sure
 * is this the way this would work but hey...
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class CreatureViewSystem extends GameTimeCounter {

    static final short ELECTRIC_CHAIR_OBJECT_ID = 61;
    /**
     * DK II electrocutes the victim on the chair for 3 seconds, then lets it
     * sit for 3 seconds
     */
    private static final double ELECTROCUTION_TIME = 3;

    private static final Set<Creature.AnimationType> WALK_ANIMATIONS = EnumSet.of(Creature.AnimationType.WALK,
            Creature.AnimationType.RUN, Creature.AnimationType.DRUNKED_WALK);
    /**
     * How many times a gambler plays an animation before it picks the next
     */
    public static final int GAMBLE_PLAYS = 4;
    private static final Set<Creature.AnimationType> GAMBLE_ANIMATIONS = EnumSet.of(Creature.AnimationType.RESEARCHING,
            Creature.AnimationType.HAPPY, Creature.AnimationType.IDLE_1);
    private static final Set<Creature.AnimationType> DRINK_ANIMATIONS = EnumSet.of(Creature.AnimationType.DRINKING,
            Creature.AnimationType.DRUNKED_IDLE, Creature.AnimationType.IDLE_1);
    /**
     * How long a creature stays drunk, in seconds. DK II has this number in
     * its code (0x456B70), it doesn't read the level's drunken duration
     */
    private static final int DRUNK_SECONDS = 45;

    private final EntityData entityData;
    private final IKwdFile kwdFile;
    private final EntitySet creatureViewEntities;

    // TODO: The creature shouldn't be able to access the world like this, needs breaking up to pieces
    private final SafeArrayList<EntityId> creatureEntities = new SafeArrayList<>(EntityId.class);

    public CreatureViewSystem(EntityData entityData, IKwdFile kwdFile) {
        this.entityData = entityData;
        this.kwdFile = kwdFile;

        // Position is not in the set, a set gets every change of its components, and Position changes with every step of every creature
        creatureViewEntities = entityData.getEntities(CreatureViewState.class);
        processAddedEntities(creatureViewEntities);
    }

    @Override
    public void processTick(float tpf) {
        super.processTick(tpf);
        // Add new & remove old
        if (creatureViewEntities.applyChanges()) {
            processAddedEntities(creatureViewEntities.getAddedEntities());
            processDeletedEntities(creatureViewEntities.getRemovedEntities());
        }

        // Process ticks
        for (EntityId entityId : creatureEntities.getArray()) {
            if (entityData.getComponent(entityId, Position.class) == null) {
                continue;
            }

            // Determine what animation to show
            CreatureViewState state = entityData.getComponent(entityId, CreatureViewState.class);
            Creature.AnimationType currentState = state.state;
            Creature.AnimationType targetState = currentState;
            boolean restart = false;
            CreatureFall creatureFall = entityData.getComponent(entityId, CreatureFall.class);
            if (creatureFall != null) {

                // A conjured creature comes down standing, only a dropped one tumbles and lands dazed. Falling
                // into the portal, the creature struggles like in the hand instead of falling over
                targetState = switch (creatureFall.fallType) {
                    case DROPPED -> Creature.AnimationType.FALLBACK;
                    case CONJURED -> Creature.AnimationType.IDLE_1;
                    case PORTAL_DROP -> Creature.AnimationType.IN_HAND;
                };
            } else if (entityData.getComponent(entityId, Navigation.class) != null) {
                targetState = getWalkAnimation(entityId, state);
            } else if (entityData.getComponent(entityId, Death.class) != null) {
                targetState = Creature.AnimationType.DEATH_POSE;
            } else if (entityData.getComponent(entityId, Unconscious.class) != null) {
                targetState = Creature.AnimationType.DIE;
            } else if (entityData.getComponent(entityId, Possessed.class) != null) {
                targetState = getPossessedAnimation(entityId, state);
            } else if (WALK_ANIMATIONS.contains(currentState) && !isStateNew(entityId, tpf)) {

                // The walk ended in this turn and DK II stands the creature at once (0x48BE50). It starts what it came
                // for in its next turn
                targetState = Creature.AnimationType.STAND_STILL;
            } else {
                TaskComponent taskComponent = entityData.getComponent(entityId, TaskComponent.class);
                if (taskComponent != null && taskComponent.taskType == TaskType.GAMBLE) {

                    // A gambler plays an animation four times, then picks the next one, which can be the same: DK II asks
                    // for three (0x4567D0), and an animation it repeats plays once more than asked for (0x496AA0).
                    // The target of its task is the Alcove Barrels when it stands at them, there it drinks
                    boolean drinking = taskComponent.targetEntity != null;
                    restart = !(drinking ? DRINK_ANIMATIONS : GAMBLE_ANIMATIONS).contains(currentState)
                            || !isPlaying(state, GAMBLE_PLAYS);
                    if (restart) {
                        Creature creature = kwdFile.getCreature(state.creatureId);
                        targetState = drinking ? getDrinkAnimation(entityId, creature) : getGambleAnimation(creature);
                    }
                } else if (taskComponent != null && taskComponent.taskType == TaskType.WATCH_COMBAT_PIT) {

                    // The spectator cheers or idles, as its task tells
                    CombatPitSpectator spectator = entityData.getComponent(entityId, CombatPitSpectator.class);
                    targetState = spectator != null ? spectator.animation : Creature.AnimationType.STAND_STILL;
                } else if (taskComponent != null && taskComponent.taskType == TaskType.TORTURE) {
                    targetState = getTorturerAnimation(taskComponent.targetEntity, state);
                } else if (taskComponent != null && taskComponent.taskType == TaskType.SULK) {

                    // Like in DK II (0x482F80), the sulker stands and plays its angry animation once each time it sulks out loud
                    targetState = currentState == Creature.AnimationType.ANGRY && isPlaying(state, 1)
                            ? Creature.AnimationType.ANGRY : Creature.AnimationType.STAND_STILL;
                } else if (taskComponent != null) {
                    targetState = taskComponent.taskType == TaskType.MANUFACTURE
                            ? getManufactureAnimation(kwdFile.getCreature(state.creatureId))
                            : getAnimation(taskComponent);
                } else {
                    CreatureAi aiState = entityData.getComponent(entityId, CreatureAi.class);
                    if (aiState != null && aiState.getCreatureState() == CreatureState.CELEBRATING) {
                        targetState = getCelebrationAnimation(state);
                    } else if (aiState != null && aiState.getCreatureState() == CreatureState.TORTURED) {
                        CreatureTortured tortured = entityData.getComponent(entityId, CreatureTortured.class);
                        targetState = getTortureAnimation(tortured != null ? tortured.device : null, state);
                    } else if (aiState != null && aiState.getCreatureState() == CreatureState.IMPRISONED) {

                        // A prisoner eats the chicken it has caught (DKII.EXE 0x473750), and is angry only now and then,
                        // for as long as its state says (0x473350)
                        FoodHunt foodHunt = entityData.getComponent(entityId, FoodHunt.class);
                        if (foodHunt != null && timeElapsed < foodHunt.eatingUntil) {
                            targetState = Creature.AnimationType.EATING;
                        } else {
                            targetState = timeElapsed < aiState.stateStartTime + aiState.stateDuration
                                    ? Creature.AnimationType.ANGRY : Creature.AnimationType.STAND_STILL;
                        }
                    } else if (aiState != null) {
                        targetState = getAnimation(aiState.getCreatureState());
                        CreatureMeleeAttack meleeAttack = entityData.getComponent(entityId, CreatureMeleeAttack.class);
                        if (aiState.getCreatureState() == MELEE_ATTACK && meleeAttack != null && meleeAttack.swipe) {
                            targetState = Creature.AnimationType.SWIPE;
                        }
                    } else if (entityData.getComponent(entityId, PortalGem.class) != null) {

                        // The Horned Reaper picks up the Portal Gem. His pick-up animation, REA3_PickUpGem4, is in
                        // his praying slot. DK II's pick-up state (0x4744F0) plays it for 13 seconds
                        targetState = Creature.AnimationType.PRAYING;
                    }
                }
            }

            // Change!
            if (currentState != targetState || restart) {
                entityData.setComponent(entityId, new CreatureViewState(state.creatureId, timeElapsed, targetState));
            }
        }
    }

    /**
     * Has the creature's AI state begun in this turn
     */
    private boolean isStateNew(EntityId entityId, float tpf) {
        CreatureAi aiState = entityData.getComponent(entityId, CreatureAi.class);
        return aiState == null || aiState.stateStartTime > timeElapsed - tpf / 2;
    }

    private Creature.AnimationType getMovementAnimation(EntityId entityId, CreatureViewState state) {
        Mobile mobile = entityData.getComponent(entityId, Mobile.class);
        if (mobile != null && mobile.running) {
            Creature creature = kwdFile.getCreature(state.creatureId);
            ArtResource run = creature == null ? null : creature.getAnimation(Creature.AnimationType.RUN);
            if (run != null && run.getType() != ArtResource.ArtResourceType.NONE) {
                return Creature.AnimationType.RUN;
            }
        }
        return Creature.AnimationType.WALK;
    }

    /**
     * A possessed creature has no AI to tell its animation. It walks or stands
     * as its keeper steers it. A melee swing shows for half of the attack's
     * recharge time, so that the next swing starts the animation again.
     */
    private Creature.AnimationType getPossessedAnimation(EntityId entityId, CreatureViewState state) {
        CreatureMeleeAttack meleeAttack = entityData.getComponent(entityId, CreatureMeleeAttack.class);
        if ((state.state == Creature.AnimationType.MELEE_ATTACK || state.state == Creature.AnimationType.DIG) && meleeAttack != null
                && timeElapsed < state.stateStartTime + meleeAttack.rechargeTime / 2) {
            return state.state;
        }

        PossessedMovement movement = entityData.getComponent(entityId, PossessedMovement.class);
        if (movement != null && !Vector2f.ZERO.equals(movement.direction)) {
            return Creature.AnimationType.WALK;
        }
        return Creature.AnimationType.STAND_STILL;
    }

    private void processAddedEntities(Set<Entity> entities) {
        for (Entity entity : entities) {
            int index = Collections.binarySearch(creatureEntities, entity.getId());
            creatureEntities.add(~index, entity.getId());
        }
    }

    private void processDeletedEntities(Set<Entity> entities) {
        for (Entity entity : entities) {
            int index = Collections.binarySearch(creatureEntities, entity.getId());
            creatureEntities.remove(index);
        }
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        creatureViewEntities.release();
        creatureEntities.clear();
    }

    /**
     * Get the animation of a torture victim. A victim on the Electric Chair is
     * shown as its skeleton while it is electrocuted, and sits in the chair in
     * between. Like in DK II, the first shock comes when it sits down. The
     * others are on the Torture Wheel.
     */
    private Creature.AnimationType getTortureAnimation(EntityId device, CreatureViewState state) {
        if (device != null) {
            ObjectComponent deviceObject = entityData.getComponent(device, ObjectComponent.class);
            if (deviceObject != null && deviceObject.objectId == ELECTRIC_CHAIR_OBJECT_ID) {
                if (isShockDue(state, timeElapsed)) {
                    return Creature.AnimationType.TORTURED_CHAIR_SKELETON;
                }
                if (state.state == Creature.AnimationType.TORTURED_CHAIR_SKELETON
                        && timeElapsed - state.stateStartTime >= ELECTROCUTION_TIME) {
                    return Creature.AnimationType.TORTURED_CHAIR;
                }
                return state.state;
            }
        }
        return Creature.AnimationType.TORTURED_WHEEL;
    }

    /**
     * Get the animation of a creature doing the Torture job: like in the
     * original (action 0x3F, 0x483E90) it whips its victim with its first
     * special animation, or it is tortured on the device itself
     */
    private Creature.AnimationType getTorturerAnimation(EntityId target, CreatureViewState state) {
        if (target != null && entityData.getComponent(target, CreatureComponent.class) != null) {
            return Creature.AnimationType.SPECIAL_1;
        }
        return getTortureAnimation(target, state);
    }

    /**
     * Tells if a victim on the Electric Chair gets a shock now: when it sits
     * down, and after it has sat in the chair for the time of a shock
     *
     * @param state the animation state of the victim
     * @param time the game time now
     * @return true if the victim is electrocuted from now on
     */
    static boolean isShockDue(CreatureViewState state, double time) {
        if (state.state == Creature.AnimationType.TORTURED_CHAIR_SKELETON) {
            return false;
        }
        return state.state != Creature.AnimationType.TORTURED_CHAIR || time - state.stateStartTime >= ELECTROCUTION_TIME;
    }

    private static Creature.AnimationType getAnimation(CreatureState creatureState) {
        switch (creatureState) {
            case IDLE:
                return Creature.AnimationType.IDLE_1;
            case STUNNED:
                return Creature.AnimationType.STUNNED;
            case FALLEN:
                return Creature.AnimationType.FALLBACK;
            case GETTING_UP:
                return Creature.AnimationType.GET_UP;
            case ENTERING_DUNGEON:
                return Creature.AnimationType.ENTRANCE;
            case TORTURED:
                return Creature.AnimationType.TORTURED_WHEEL; // hmmm....
            case SLEEPING:
            case RECUPERATING:
                return Creature.AnimationType.SLEEPING;
            case MELEE_ATTACK:
            case TELLING_OFF:
                return Creature.AnimationType.MELEE_ATTACK;
            case CAST_SPELL:
                return Creature.AnimationType.CAST_SPELL;
            case DANCING:
                return Creature.AnimationType.DANCE;
            case CELEBRATING:
                return Creature.AnimationType.HAPPY;
            case EATING:
                return Creature.AnimationType.EATING;
            default:
                return Creature.AnimationType.STAND_STILL;
        }
    }

    private static Creature.AnimationType getAnimation(TaskComponent taskComponent) {
        switch (taskComponent.taskType) {
            case CLAIM_ROOM:
            case CLAIM_TILE:
                return Creature.AnimationType.EATING;
            case REPAIR_WALL:
            case CLAIM_WALL:
                return Creature.AnimationType.SLEEPING;
            case DESTROY_ROOM_TILE:

                // The blows are timed from the melee attack animation
                return Creature.AnimationType.MELEE_ATTACK;
            case DIG_TILE:
                return Creature.AnimationType.DIG;
            case TRAIN:

                // Hitting a Training Dummy, or casting at a wall target
                return taskComponent.targetEntity == null ? Creature.AnimationType.MELEE_ATTACK : Creature.AnimationType.CAST_SPELL;
            case RESEARCH:
                return Creature.AnimationType.RESEARCHING;
            case PRAY:
                return Creature.AnimationType.PRAYING;
            default:
                return Creature.AnimationType.STAND_STILL;
        }
    }

    /**
     * The original (0x4567D0) has no gambling animation. Half of the time the
     * gambler plays its research animation, if it has one and a happy one too.
     * Otherwise it is happy three times out of four and idles for the rest. A
     * creature without a happy animation only idles. In the money pay out mode
     * the original plays the angry animation instead of the happy one, but the
     * pay out can't be switched yet.
     */
    private static Creature.AnimationType getGambleAnimation(Creature creature) {
        boolean happy = hasAnimation(creature, Creature.AnimationType.HAPPY);
        int roll = FastMath.rand.nextInt(100);
        if (happy && roll < 50 && hasAnimation(creature, Creature.AnimationType.RESEARCHING)) {
            return Creature.AnimationType.RESEARCHING;
        }
        if (happy && roll < 75) {
            return Creature.AnimationType.HAPPY;
        }
        return Creature.AnimationType.IDLE_1;
    }

    /**
     * At the Alcove Barrels the original (0x456B70) lets the creature sway
     * with its drunk idle animation one time out of four, if it has one.
     * Otherwise it drinks, and one drink out of four makes a creature that has
     * a drunk walk animation drunk for 45 seconds, starting over if it is
     * drunk already.
     */
    private Creature.AnimationType getDrinkAnimation(EntityId entityId, Creature creature) {
        if (FastMath.rand.nextInt(100) >= 75 && hasAnimation(creature, Creature.AnimationType.DRUNKED_IDLE)) {
            return Creature.AnimationType.DRUNKED_IDLE;
        }
        if (FastMath.rand.nextInt(100) < 25 && hasAnimation(creature, Creature.AnimationType.DRUNKED_WALK)) {
            entityData.setComponent(entityId, new Drunk(timeElapsed + DRUNK_SECONDS));
        }
        return hasAnimation(creature, Creature.AnimationType.DRINKING)
                ? Creature.AnimationType.DRINKING : Creature.AnimationType.IDLE_1;
    }

    /**
     * A drunk creature walks with its drunk walk animation until it has
     * sobered up, nothing else about it changes (0x48BE50)
     */
    private Creature.AnimationType getWalkAnimation(EntityId entityId, CreatureViewState state) {
        Drunk drunk = entityData.getComponent(entityId, Drunk.class);
        if (drunk == null) {
            return getMovementAnimation(entityId, state);
        }
        if (timeElapsed < drunk.endTime) {
            return Creature.AnimationType.DRUNKED_WALK;
        }
        entityData.removeComponent(entityId, Drunk.class);
        return getMovementAnimation(entityId, state);
    }

    /**
     * The big winner dances once, if it can, and then cheers until it goes to
     * collect its winnings, as in the original (0x456EC0)
     */
    private Creature.AnimationType getCelebrationAnimation(CreatureViewState state) {
        if (state.state != Creature.AnimationType.HAPPY
                && hasAnimation(kwdFile.getCreature(state.creatureId), Creature.AnimationType.DANCE)
                && (state.state != Creature.AnimationType.DANCE || isPlaying(state, 1))) {
            return Creature.AnimationType.DANCE;
        }
        return Creature.AnimationType.HAPPY;
    }

    /**
     * Is the creature still playing its animation the given number of times,
     * with the start part before and the end part after them (DKII.EXE
     * 0x4B3C10)
     */
    private boolean isPlaying(CreatureViewState state, int plays) {
        ArtResource animation = kwdFile.getCreature(state.creatureId).getAnimation(state.state);
        if (animation == null) {
            return false;
        }

        // A second for an animation without timing
        Number frames = animation.getData(ArtResource.KEY_FRAMES);
        Number fps = animation.getData(ArtResource.KEY_FPS);
        if (frames == null || fps == null || fps.intValue() <= 0) {
            return timeElapsed < state.stateStartTime + plays;
        }
        double length = plays * frames.doubleValue();
        if (animation.getFlags().contains(ArtResource.ArtResourceFlag.HAS_START_ANIMATION)) {
            length += animation.<Number>getData(ArtResource.KEY_START_AF).doubleValue();
        }
        if (animation.getFlags().contains(ArtResource.ArtResourceFlag.HAS_END_ANIMATION)) {
            length += animation.<Number>getData(ArtResource.KEY_END_AF).doubleValue();
        }
        return timeElapsed < state.stateStartTime + length / fps.doubleValue();
    }

    private static boolean hasAnimation(Creature creature, Creature.AnimationType animation) {
        ArtResource resource = creature.getAnimation(animation);
        return resource != null && resource.getType() != ArtResource.ArtResourceType.NONE;
    }

    /**
     * Only the Bile Demon has an animation of its own for the workshop, the
     * others, like the Troll, swing their hammer, their melee attack
     *
     * @param creature the creature manufacturing
     * @return the animation to show
     */
    public static Creature.AnimationType getManufactureAnimation(Creature creature) {
        ArtResource manufacturing = creature.getAnimation(Creature.AnimationType.MANUFACTURING);
        if (manufacturing != null && manufacturing.getType() != ArtResource.ArtResourceType.NONE) {
            return Creature.AnimationType.MANUFACTURING;
        }
        return Creature.AnimationType.MELEE_ATTACK;
    }

}
