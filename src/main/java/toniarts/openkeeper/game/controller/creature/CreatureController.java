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

import com.badlogic.gdx.ai.fsm.DefaultStateMachine;
import com.badlogic.gdx.ai.fsm.StateMachine;
import com.badlogic.gdx.ai.pfa.GraphPath;
import com.badlogic.gdx.math.Vector2;
import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.filter.FieldFilter;
import toniarts.openkeeper.game.component.Armour;
import toniarts.openkeeper.game.component.Attack;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.BackOff;
import toniarts.openkeeper.game.component.CallToArms;
import toniarts.openkeeper.game.component.CasinoBigWinner;
import toniarts.openkeeper.game.component.CasinoDisco;
import toniarts.openkeeper.game.component.CastShot;
import toniarts.openkeeper.game.component.ChaseBackOff;
import toniarts.openkeeper.game.component.CombatPitFighter;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.CreatureFall;
import toniarts.openkeeper.game.component.CreatureHunger;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureMeleeAttack;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.CreatureMoodJob;
import toniarts.openkeeper.game.component.CreaturePay;
import toniarts.openkeeper.game.component.CreatureRecuperating;
import toniarts.openkeeper.game.component.CreatureSleep;
import toniarts.openkeeper.game.component.CreatureSpell;
import toniarts.openkeeper.game.component.CreatureSpells;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorTarget;
import toniarts.openkeeper.game.component.Fearless;
import toniarts.openkeeper.game.component.GamblingFearless;
import toniarts.openkeeper.game.component.FollowTarget;
import toniarts.openkeeper.game.component.Food;
import toniarts.openkeeper.game.component.FoodHunt;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.GamblingAfterPay;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.GuardCall;
import toniarts.openkeeper.game.component.GuardedRoom;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Invisible;
import toniarts.openkeeper.game.component.Invulnerable;
import toniarts.openkeeper.game.component.JailBreaker;
import toniarts.openkeeper.game.component.JobPicked;
import toniarts.openkeeper.game.component.Mana;
import toniarts.openkeeper.game.component.MeleeHit;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Objective;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Party;
import toniarts.openkeeper.game.component.PathRetry;
import toniarts.openkeeper.game.component.Peaceful;
import toniarts.openkeeper.game.component.PlayerObjective;
import toniarts.openkeeper.game.component.PortalGem;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.PrisonEscape;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.PossessedMovement;
import toniarts.openkeeper.game.component.ReturnToHeroLair;
import toniarts.openkeeper.game.component.RoomDestroyer;
import toniarts.openkeeper.game.component.Senses;
import toniarts.openkeeper.game.component.Sidestep;
import toniarts.openkeeper.game.component.Slapped;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.component.Threat;
import toniarts.openkeeper.game.component.TrainingBlow;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.component.Turncoat;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.component.WithdrawnFrom;
import toniarts.openkeeper.game.controller.GameWorldController;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.controller.IShotsController;
import toniarts.openkeeper.game.controller.entity.EntityController;
import toniarts.openkeeper.game.controller.entity.IEntityController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.controller.room.CombatPitController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.PrisonController;
import toniarts.openkeeper.game.controller.room.storage.RoomPrisonerControl;
import toniarts.openkeeper.game.data.ActionPoint;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.ObjectiveType;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.PlayerCreature;
import toniarts.openkeeper.game.event.ServerEvents;
import toniarts.openkeeper.game.logic.CreatureMoodSystem;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.navigation.steering.SteeringUtils;
import toniarts.openkeeper.game.task.ITaskManager;
import toniarts.openkeeper.game.task.Task;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.kmf.ControlPointType;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureSpell.CreatureSpellFlag;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Material;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.Utils;
import toniarts.openkeeper.utils.WorldUtils;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Controls an entity with {@link CreatureAi} component. Basically supports the
 * AI state machine.
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
// Controllers inherit entity-ID equality and hashing; mutable sleep state is not identity.
// skipcq: JAVA-W0100
public final class CreatureController extends EntityController implements ICreatureController {

    /**
     * Fight turns in a row with the threat over our fear that scare us
     */
    private static final int SCARED_OVER_THREAT_CHECKS = 3;
    /**
     * Within this many tiles of our own Dungeon Heart, the threat to us is
     * taken lighter the nearer we are
     */
    private static final int HEART_THREAT_DISTANCE = 10;
    /**
     * The least distance, in tiles, a creature backs off from its target
     */
    private static final float BACK_OFF_RANGE = 2f;
    /**
     * Within this many tiles of our own Dungeon Heart, a badly hurt creature
     * still fights (DK II 0x45EDA0)
     */
    private static final int BADLY_HURT_HEART_DISTANCE = 5;

    private static final Logger logger = System.getLogger(CreatureController.class.getName());

    /**
     * How far from the threat, in tiles, a fleeing creature aims. The distance
     * DKII.EXE adds to the effect radius is 2, the radius is guessed at 5
     */
    private static final int FLEE_DISTANCE = 7;
    /**
     * The bridges, which a keeper's creature never withdraws to: the Wooden,
     * Stone and Hero Stone Bridge (DK II 0x4C63D0 skips room types 8, 0x11
     * and 0x16)
     */
    private static final Set<Short> BRIDGE_ROOM_IDS = Set.of((short) 8, (short) 17, (short) 22);
    /**
     * How many random rooms a withdrawing creature tries (DK II 0x4611D0)
     */
    private static final int WITHDRAW_ROOM_TRIES = 3;
    /**
     * How far, in tiles, a recuperating hero wanders on its own land (DK II
     * 0x461B50 asks 0x461BB0 for a tile this far)
     */
    private static final int OWN_LAND_WANDER_DISTANCE = 10;

    private static final float FACING_TOLERANCE = 0.2f; // Radians
    private static final int FACE_DISTANCE = 32; // Tiles
    private static final int IMP_TELEPORT_OUT_EFFECT = 321;
    private static final int IMP_TELEPORT_IN_EFFECT = 322;

    /**
     * Possessed movement speed relative to walking forward
     */
    private static final float POSSESSED_BACKWARD_SPEED_FACTOR = 0.5f;
    private static final float POSSESSED_STRAFE_SPEED_FACTOR = 0.667f;
    // DK II's 0xD000, under 13 square tiles from the heart's centre
    private static final float NEAR_OWN_HEART_DISTANCE_SQUARED = 13 * WorldUtils.TILE_WIDTH * WorldUtils.TILE_WIDTH;

    /**
     * A creature picks its target again this often, in game turns, an Imp
     * more often (0x45E9F0)
     */
    private static final int TARGET_PICK_TURNS = 10;
    private static final int IMP_TARGET_PICK_TURNS = 4;

    /**
     * How long a creature that gave up a chase leaves those that run away
     * alone, in game turns (0x488930)
     */
    private static final int CHASE_BACK_OFF_TURNS = 60;

    /**
     * An enemy of the other alignment counts as this much nearer when we look
     * for one to fight. DK II takes 7/8 of the squared distance (0x45B140).
     */
    private static final float OTHER_ALIGNMENT_DISTANCE_FACTOR = (float) Math.sqrt(7 / 8f);
    /**
     * How long the big winner of the Casino celebrates its jackpot, as in DK II (DKII.EXE 0x456EC0)
     */
    private static final float BIG_WINNER_CELEBRATION_SECONDS = 10f;
    private static final int EAT_ATTEMPT_INTERVAL_TICKS = 4;
    private static final int MOOD_JOB_INTERVAL_SECONDS = 5;
    /**
     * How long a creature that got a job from its job list doesn't pick from the list again, as in DK II (DKII.EXE
     * 0x4780E0)
     */
    private static final float JOB_PICK_INTERVAL_SECONDS = 5f;

    /**
     * Out of 100 each tick an idle prisoner rolls: below the first it plays
     * an animation, below the second it moves on (DKII.EXE 0x473350)
     */
    private static final int PRISONER_ANIMATION_ROLL = 10;
    private static final int PRISONER_MOVE_ROLL = 20;
    private static final Point[] NEIGHBOUR_TILES = {new Point(0, -1), new Point(1, 0), new Point(0, 1), new Point(-1, 0)};
    /**
     * How long an idle hero does nothing before it tries its objective again, as in DK II (DKII.EXE 0x477850)
     */
    private static final int HERO_IDLE_TICKS = 12;
    /**
     * How long after a withdraw a creature still goes back to where it fought, as in DK II (DKII.EXE 0x4773D0)
     */
    private static final int RETURN_TO_FIGHT_TICKS = 500;
    /**
     * The effects of a melee hit, "Physical Hit Effect" and "Spark shower effect" (DKII.EXE 0x4998A0)
     */
    private static final int PHYSICAL_HIT_EFFECT_ID = 237;
    private static final int SPARK_SHOWER_EFFECT_ID = 313;
    /**
     * Where the melee hit effects appear on the attacker's model, the first point of its attack trail (0x498E30)
     */
    private static final int STRIKE_POINT = ControlPointType.ATTACK_TRAIL.getFirstId();
    /**
     * The "Reaper Blood Drip Effect" that falls from the tip of the Horned Reaper's scythe after a hit
     */
    private static final int BLOOD_DRIP_EFFECT_ID = 280;

    /**
     * Every creature's work modifier, which the attack recharges are divided
     * by. DK II starts it at 0.8 (0x4872A0) and the creature data of the
     * original creatures never raises it.
     */
    private static final float ATTACK_WORK_MODIFIER = 0.8f;

    /**
     * The possessed melee attack hits what is at most 341/2048 of a full
     * circle (about 60 degrees) off the creature's facing, as the cosine of
     * that angle
     */
    private static final float POSSESSED_ATTACK_MIN_FACING = FastMath.cos(341 / 2048f * FastMath.TWO_PI);

    /**
     * The states the Chicken spell interrupts, the creature is going about its own business in these
     */
    private static final Set<CreatureState> CHICKEN_INTERRUPTIBLE_STATES = EnumSet.of(CreatureState.IDLE,
            CreatureState.WANDER, CreatureState.WORK, CreatureState.FIGHT, CreatureState.FOLLOW, CreatureState.FLEE,
            CreatureState.SLEEPING, CreatureState.MELEE_ATTACK, CreatureState.CAST_SPELL, CreatureState.EATING,
            CreatureState.CHICKEN);

    /**
     * The steps of a creature under the Chicken spell that has no Hatchery to
     * go to, in DK II's order (0x463BE0)
     */
    private static final int[][] CHICKEN_STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /**
     * The states a meal interrupts. Like in DK II, a creature busy with
     * something else, say fighting, sleeping or held in prison, gets the food
     * of a chicken it is given without stopping to eat it
     */
    private static final Set<CreatureState> EAT_INTERRUPTIBLE_STATES = EnumSet.of(CreatureState.IDLE,
            CreatureState.WANDER, CreatureState.WORK, CreatureState.DANCING);

    /**
     * Of the attack spells, the one that was ready first: the smallest last
     * cast plus recharge, and the earlier slot on a tie (DK II 0x45CB00,
     * 0x48C800). A spell never cast counts as cast at 0.
     */
    private static final Comparator<CreatureSpell> READY_FIRST = Comparator.comparingDouble(
            creatureSpell -> (creatureSpell.attactStartTime != null ? creatureSpell.attactStartTime : 0) + creatureSpell.rechargeTime);

    /**
     * DK II's fight states (state class 0x16). A creature has a fight target
     * only in these: changing to any other state clears it (0x476D30 runs the
     * class's exit 0x47A980, which calls 0x45ADC0)
     */
    private static final Set<CreatureState> FIGHT_STATES = EnumSet.of(CreatureState.FIGHT,
            CreatureState.MELEE_ATTACK, CreatureState.CAST_SPELL, CreatureState.BACK_OFF);

    /**
     * A possessed creature's spell aims at creatures closer than this, 91
     * square tiles (0x5B000 in DK II's fixed point)
     */
    private static final float POSSESSED_SPELL_REACH_SQUARED = 91;

    /**
     * How near its last point a walk ends, the arrival tolerance the path
     * following uses (EntitySteeringFactory)
     */
    private static final float WALK_END_TOLERANCE = 0.1f;

    /**
     * How near its work spot a creature that stopped can work. Well above
     * the end of a walk, or it keeps stepping around the spot
     */
    private static final float WORK_SPOT_TOLERANCE = 0.25f;

    private final INavigationService navigationService;
    private final ITaskManager taskManager;
    private final IGameTimer gameTimer;
    private final Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings;
    private final ICreaturesController creaturesController;
    private final IEntityPositionLookup entityPositionLookup;
    private final ILevelInfo levelInfo;
    private final IShotsController shotsController;
    private final GameEventService gameEventService;
    // TODO: All the data is not supposed to be on entities as they become too big, but I don't want these here either
    private final Creature creature;
    private final StateMachine<ICreatureController, CreatureState> stateMachine;
    private float motionless = 0;

    public CreatureController(EntityId entityId, EntityData entityData, Creature creature, INavigationService navigationService,
            ITaskManager taskManager, IGameTimer gameTimer, Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings,
            ICreaturesController creaturesController, IEntityPositionLookup entityPositionLookup, IMapController mapController,
            ILevelInfo levelInfo, IObjectsController objectsController, IShotsController shotsController, GameEventService gameEventService) {
        super(entityId, entityData, objectsController, mapController);
        this.navigationService = navigationService;
        this.taskManager = taskManager;
        this.creature = creature;
        this.gameTimer = gameTimer;
        this.gameSettings = Collections.unmodifiableMap(gameSettings);
        this.creaturesController = creaturesController;
        this.entityPositionLookup = entityPositionLookup;
        this.levelInfo = levelInfo;
        this.shotsController = shotsController;
        this.gameEventService = gameEventService;
        this.stateMachine = new DefaultStateMachine<>(this) {
            @Override
            public void changeState(CreatureState newState) {
                CreatureAi ai = entityData.getComponent(entityId, CreatureAi.class);
                CreatureState target = ai == null ? null : ai.getTargetState();
                if (newState == CreatureState.IDLE && target != null) {
                    newState = target;
                }
                if (newState != null && newState == target) {
                    // Consume before enter(): a failed target may immediately fall back to IDLE.
                    entityData.setComponent(entityId, new CreatureAi(ai.stateStartTime,
                            ai.getCreatureState(), ai.creatureId));
                }
                if (!FIGHT_STATES.contains(newState)) {
                    setAttackTarget(null);
                }
                super.changeState(newState);
            }
        };
    }

    @Override
    public void completeDungeonEntrance() {
        Position position = entityData.getComponent(entityId, Position.class);
        var offset = creature.getAnimationOffsets(Creature.OffsetType.PORTAL_ENTRANCE);
        if (position == null || offset == null) {
            return;
        }
        // DKII 0x459c91..0x459d2d adds offset slot 0 in world XY (no rotation),
        // then replaces Z with floor height before switching to idle.
        entityData.setComponent(entityId, new Position(position.rotation,
                new Vector3f(position.position.x + offset.x, WorldUtils.FLOOR_HEIGHT,
                        position.position.z + offset.y)));
    }

    @Override
    public boolean shouldFleeOrAttack() {
        checkSurroundings();

        // One that dropped out of a fight has no target until it is time to pick one again
        BackOff backOff = entityData.getComponent(entityId, BackOff.class);
        if (backOff != null && backOff.dropOutTile != null && !isTimeToPickTarget(backOff.dropOutTime, backOff.dropOutTile)) {
            return false;
        }

        // A fighter that finds an enemy goes into the fight with it, and only there weighs the threat against
        // its fear and backs off when scared. Only a badly hurt one withdraws instead (DK II 0x45CB00, 0x45EDA0)
        boolean fighter = creature.getFightStyle() != Creature.FightStyle.NON_FIGHTER;
        IEntityController fighterTarget = fighter && (stateMachine.isInState(CreatureState.FIGHT) || isNearCallToArms())
                ? getAttackTarget() : null;
        if (fighterTarget != null) {

            // With nowhere to withdraw to it fights on (0x45F030). One that got to where it withdrew to and is
            // still in danger withdraws again
            if (isBadlyHurt() && (stateMachine.isInState(CreatureState.FLEE) && !isStopped() || flee())) {
                return true;
            }
            if (!stateMachine.isInState(CreatureState.FIGHT)) {
                stateMachine.changeState(CreatureState.FIGHT);
            }
            return true;
        }

        // A non-fighter (imp) only hits back at an enemy in reach and otherwise keeps working
        IEntityController enemyInReach = fighter ? null : getAttackTarget();
        // DK II gives it a reach of one tile (0x45BDF0)
        if (enemyInReach != null && !isInRange(WorldUtils.TILE_WIDTH, enemyInReach.getEntityId())) {
            setAttackTarget(null);
            enemyInReach = null;
        }

        if (fighter && sidestepFromTrap()) {
            return true;
        }

        // Check fleeing, TODO: Always flee? A non-fighter withdraws as soon as an enemy fighter picks it as
        // its target, wherever it is (0x45EC80). A fighter doesn't withdraw from one at our Guard Rooms (0x460B50),
        // and a non-fighter works on there when its side is a match for the enemy (0x45BDF0)
        boolean canWithdraw = !isFearless() && !isCombatPitFighter();
        EntityId attacker = canWithdraw && !fighter ? targetingEnemyFighter(enemy -> !isAtOurGuardRoom(enemy)
                || reinforcementStrength(entityData.getComponent(enemy, Owner.class).ownerId) >= 0) : null;
        if (fighter ? canWithdraw && isThreatTooHigh() && (getAttackTarget() == null || !isEnemyAtOurGuardRoom()) : attacker != null) {

            // Fighters no longer flee from DHeart, our own one that still stands
            IRoomController roomController = fighter ? mapController.getRoomControllerByCoordinates(getCreatureCoordinates()) : null;
            if (roomController == null || !roomController.isDungeonHeart()
                    || roomController.getOwnerId() != getOwnerId() || roomController.isDestroyed()) {
                // With nowhere to withdraw to, it carries on as if nothing was after it (0x45BDF0, 0x45CB00)
                if (stateMachine.isInState(CreatureState.FLEE) || flee(attacker)) {
                    return true;
                }
            }
        }

        // Should we attack, try to avoid i.e. imps engaging in a fight. Near their own heart they
        // hit back at an enemy in reach. An enemy Imp in reach they take on anywhere (0x45BDF0)
        IEntityController attackTarget = fighter ? getAttackTarget()
                : isNearOwnHeart() && enemyInReach != null ? enemyInReach : getEnemyImpInReach();
        if (attackTarget != null && (stateMachine.isInState(CreatureState.FIGHT) || isNearCallToArms())) {
            if (!stateMachine.isInState(CreatureState.FIGHT) && !stateMachine.isInState(CreatureState.MELEE_ATTACK)) {
                stateMachine.changeState(CreatureState.FIGHT);
            }
            return true;
        }

        // With nobody to fight, a dead body is worth a spell
        return castCorpseSpell();
    }

    /**
     * Casts our spell for dead bodies, Raise Dead, on the nearest dead body we
     * sense within the spell's range (0x45CB00)
     *
     * @return true if we cast the spell
     */
    private boolean castCorpseSpell() {
        CreatureSpells creatureSpells = entityData.getComponent(entityId, CreatureSpells.class);
        if (creatureSpells == null) {
            return false;
        }

        for (EntityId creatureSpellEntity : creatureSpells.creatureSpells) {
            CreatureSpell spell = entityData.getComponent(creatureSpellEntity, CreatureSpell.class);
            toniarts.openkeeper.tools.convert.map.CreatureSpell creatureSpell = levelInfo.getLevelData().getCreatureSpellById(spell.creatureSpellId);
            if (!isAttackRecharged(spell) || !creatureSpell.getFlags().contains(CreatureSpellFlag.IS_DEFENSIVE)) {
                continue;
            }

            // The Imp's Teleport is defensive too, but it has no shot
            Shot shot = levelInfo.getLevelData().getShotById(creatureSpell.getShotTypeId());
            if (shot == null || shot.getCollideType() != Shot.CollideType.DEAD_BODIES) {
                continue;
            }

            EntityId deadBody = getNearestDeadBody(spell.range);
            if (deadBody != null) {
                entityData.setComponent(creatureSpellEntity, new CreatureSpell(spell, gameTimer.getGameTime()));
                stopCreature();
                stateMachine.changeState(CreatureState.CAST_SPELL);
                entityData.setComponent(entityId, new CastShot(spell.creatureSpellId, deadBody, spell.range,
                        gameTimer.getGameTime() + getShotDelay(spell.creatureSpellId)));

                return true;
            }
        }

        return false;
    }

    private EntityId getNearestDeadBody(float range) {
        EntityId nearestDeadBody = null;
        float nearestDistance = range;
        for (EntityId entity : entityPositionLookup.getSensedEntities(entityId)) {
            if (entityData.getComponent(entity, Death.class) != null && entityData.getComponent(entity, CreatureComponent.class) != null
                    && getDistanceToCreature(entity) <= nearestDistance) {
                nearestDistance = getDistanceToCreature(entity);
                nearestDeadBody = entity;
            }
        }

        return nearestDeadBody;
    }

    /**
     * Finds an enemy Imp in reach of a non-fighter. DK II's non-fighters take
     * on an enemy Imp wherever they are, other enemies only near their own
     * heart. One that runs away counts too, as DK II only asks whether it
     * can be attacked (0x45BDF0)
     *
     * @return the enemy Imp to fight, or {@code null} if there is none
     */
    private IEntityController getEnemyImpInReach() {
        short impId = levelInfo.getLevelData().getImp().getCreatureId();
        for (EntityId entity : getEntitiesInNoticeRange()) {
            CreatureComponent other = entityData.getComponent(entity, CreatureComponent.class);
            if (other != null && other.creatureId == impId && creaturesController.isValidEntity(entity)
                    && isEnemy(entity) && !(isIncapacitated(entity) || isCaptive(entity))
                    && isNoticed(entity) && isInRange(WorldUtils.TILE_WIDTH, entity)) {
                setAttackTarget(entity);
                return creaturesController.createController(entity);
            }
        }
        return null;
    }

    /**
     * DK II's non-fighters fight an enemy in reach within 13 square tiles of the
     * centre of their own Dungeon Heart (0xD000 in 0x45BDF0), as long as it stands
     */
    private boolean isNearOwnHeart() {
        Keeper keeper = levelInfo.getPlayer(getOwnerId());
        Point heart = keeper != null ? keeper.getDungeonHeartLocation() : null;
        if (heart == null) {
            return false;
        }
        IRoomController room = mapController.getRoomControllerByCoordinates(heart);
        if (room == null || room.isDestroyed()) {
            return false;
        }
        Vector3f position = getPosition();
        return WorldUtils.pointToVector2f(heart).distanceSquared(position.x, position.z) < NEAR_OWN_HEART_DISTANCE_SQUARED;
    }

    /**
     * Tells whether the threat to us, less the threat we cause, is over our
     * fear while no fellow fighters are with us. A creature that always flees
     * doesn't count on fellow fighters
     *
     * @return true if we should flee
     */
    private boolean isThreatTooHigh() {
        Threat threatComponent = entityData.getComponent(entityId, Threat.class);
        int threat = threatComponent != null ? threatComponent.threat : 0;
        int fear = entityData.getComponent(entityId, CreatureComponent.class).fear;
        int threatToUs = getEnemyThreat();
        int threatCaused = creature.getFlags().contains(Creature.CreatureFlag.ALWAYS_FLEE) ? threat : getOurThreat();
        return threatToUs - threatCaused > fear && (getFellowFighters() == 0
                || creature.getFlags().contains(Creature.CreatureFlag.ALWAYS_FLEE));
    }

    /**
     * Outside a fight, a creature scared by a thing that is not a creature, a
     * trap, takes one random step away from it when it is near, and doesn't
     * flee or withdraw (DK II 0x488930)
     *
     * @return true if we are on the step
     */
    private boolean sidestepFromTrap() {
        if (entityData.getComponent(entityId, Sidestep.class) != null) {
            if (!isStopped()) {
                return true;
            }
            entityData.removeComponent(entityId, Sidestep.class);
        }
        if (isFearless() || isCombatPitFighter()
                || stateMachine.isInState(CreatureState.FIGHT) || getAttackTarget() != null || !isThreatTooHigh()) {
            return false;
        }

        // The strongest of what scares us
        Point ourLocation = getCreatureCoordinates();
        EntityId strongest = null;
        for (EntityId entity : entityPositionLookup.getSensedEntities(entityId)) {
            if (isEnemy(entity) && isThreat(entity) && ThreatSource.isThreateningUs(entityData, entity, entityId)
                    && (strongest == null || getThreat(entity) > getThreat(strongest))) {
                strongest = entity;
            }
        }
        IMapTileInformation tile = strongest != null ? entityPositionLookup.getEntityLocation(strongest) : null;
        if (tile == null || !ThreatSource.isSidestepThreat(entityData, strongest, tile.getLocation().distance(ourLocation))) {
            return false;
        }
        Optional<Point> destination = createFleeDestinationFinder(ourLocation).findRunningFrom(ourLocation, tile.getLocation(), 5);
        if (destination.isEmpty()) {
            return false;
        }
        createNavigation(ourLocation, destination.get(), null);
        entityData.setComponent(entityId, new Sidestep(destination.get()));
        return true;
    }

    @Override
    public void checkSurroundings() {

        // A neutral creature looks for a creature of a keeper, not the heroes, within its sight
        // range on both axes and with nothing in between: walls and every door but a Barricade
        // block the sight. It joins the first one's keeper. An imprisoned one joins nobody
        // (DKII.EXE 0x4790A0, line of sight 0x4512F0 and 0x4511A0)
        Senses senses = entityData.getComponent(entityId, Senses.class);
        if (getOwnerId() != Player.NEUTRAL_PLAYER_ID || senses == null || isImprisoned()) {
            return;
        }

        Point tile = getCreatureCoordinates();
        int range = (int) senses.distanceCanSee;
        for (int x = tile.x - range + 1; x < tile.x + range; x++) {
            for (int y = tile.y - range + 1; y < tile.y + range; y++) {
                for (EntityId entity : entityPositionLookup.getEntitiesInLocation(x, y)) {
                    Owner owner = entityData.getComponent(entity, Owner.class);
                    Position position = entityData.getComponent(entity, Position.class);
                    if (owner != null && owner.ownerId != Player.NEUTRAL_PLAYER_ID && owner.ownerId != Player.GOOD_PLAYER_ID
                            && position != null && entityData.getComponent(entity, CreatureComponent.class) != null
                            && hasFreeLineTo(entity)) {
                        convertCreature(owner.ownerId);
                        return;
                    }
                }
            }
        }
    }

    private boolean hasFreeLineTo(EntityId entity) {
        Vector3f position = getPosition(entityData, entity);
        return position != null && entityPositionLookup.hasLineOfSight(getPosition(), position,
                door -> !door.blueprint && !levelInfo.getLevelData().getDoorById(door.doorId).getFlags().contains(Door.DoorFlag.IS_BARRICADE));
    }

    @Override
    public boolean isInMeleeDanger() {
        return targetingEnemyFighter(enemy -> {
            CreatureMeleeAttack attack = entityData.getComponent(enemy, CreatureMeleeAttack.class);
            return attack != null && isThreat(enemy) && getPosition(entityData, enemy) != null && isInRange(attack.range, enemy);
        }) != null;
    }

    private EntityId targetingEnemyFighter() {
        return targetingEnemyFighter(enemy -> true);
    }

    private EntityId targetingEnemyFighter(Predicate<EntityId> filter) {

        // Whoever is after us counts, an archer shoots from farther than a worker senses
        for (EntityId entity : entityData.findEntities(new FieldFilter<>(AttackTarget.class, "entityId", entityId), AttackTarget.class)) {
            if (isEnemy(entity) && getEntityFightingStyle(entity) != Creature.FightStyle.NON_FIGHTER && filter.test(entity)) {
                return entity;
            }
        }

        return null;
    }

    private int getFellowFighters() {
        int fellowFighters = 0;
        for (EntityId entity : entityPositionLookup.getSensedEntities(entityId)) {
            if (isAlly(entity) && !isIncapacitated(entity) && getEntityFightingStyle(entity) != Creature.FightStyle.NON_FIGHTER) {
                fellowFighters++;
            }
        }

        return fellowFighters;
    }

    /**
     * Gets the total threat caused by the enemies visible
     *
     * @return total enemy threat
     */
    private int getEnemyThreat() {
        int enemyThreat = 0;
        for (EntityId entity : entityPositionLookup.getSensedEntities(entityId)) {
            if (isEnemy(entity) && isThreat(entity) && ThreatSource.isThreateningUs(entityData, entity, entityId)) {
                enemyThreat += getThreat(entity);
            }
        }

        return enemyThreat;
    }

    /**
     * Checks if the given entity posseses a threat to anyone at all
     *
     * @param entity the entity to check
     * @return is the entity a threat to anyone
     */
    private boolean isThreat(EntityId entity) {
        return !isIncapacitated(entity) && !isCaptive(entity) && !isChicken(entity);
    }

    /**
     * Checks if the given entity is a captive. Unable to join a fight and also
     * posses no threat to anyone
     *
     * @param entity the entity
     * @return is entity a captive
     */
    private boolean isCaptive(EntityId entity) {
        // Fighting in the Combat Pit is kind of captivity too
        return isImprisoned(entityData, entity) || isTortured(entityData, entity)
                || entityData.getComponent(entity, CombatPitFighter.class) != null;
    }

    /**
     * Gets the total threat caused by us. Meaning the band of brothers visible
     * to us
     *
     * @return total threat caused by us
     */
    private int getOurThreat() {
        int ourThreat = 0;
        for (EntityId entity : entityPositionLookup.getSensedEntities(entityId)) {
            if (isAlly(entity) && isThreat(entity)) {
                ourThreat += getThreat(entity);
            }
        }

        return ourThreat;
    }

    @Override
    public void unassingCurrentTask() {
        Task assignedTask = getAssignedTask();
        if (assignedTask != null) {
            assignedTask.unassign(this);

            // The blow at a Training Dummy belongs to the task, so the next Train task can swing again
            entityData.removeComponent(entityId, TrainingBlow.class);
        }

        // Also when the task manager doesn't know the task, a worker would keep hold of what it hauls
        entityData.removeComponent(entityId, TaskComponent.class);
    }

    @Override
    public void navigateToRandomPoint() {
        final Position position = entityData.getComponent(entityId, Position.class);
        final Mobile mobile = entityData.getComponent(entityId, Mobile.class);
        final Owner owner = entityData.getComponent(entityId, Owner.class);
        if (position != null && mobile != null && owner != null) {
            Point start = WorldUtils.vectorToPoint(position.position);
            Point destination = navigationService.findRandomAccessibleTile(start, 10, this);
            if (destination != null) {
                createNavigation(start, destination, null);
            }
        }
    }

    @Override
    public void navigateAsChicken() {
        if (entityData.getComponent(entityId, Position.class) == null) {
            return;
        }
        Point start = getCreatureCoordinates();

        // The nearest Hatchery of our keeper that we can get to, measured to its middle as in DK II (0x4C6750)
        List<IRoomController> hatcheries = new ArrayList<>(mapController.getRoomsByFunction(AbstractRoomController.ObjectType.FOOD, getOwnerId()));
        hatcheries.sort(Comparator.comparingInt(hatchery -> {
            Point middle = hatchery.getRoomInstance().getCenter();
            return (middle.x - start.x) * (middle.x - start.x) + (middle.y - start.y) * (middle.y - start.y);
        }));
        for (IRoomController hatchery : hatcheries) {
            List<Point> coordinates = new ArrayList<>(hatchery.getRoomInstance().getCoordinates());
            coordinates.removeIf(p -> !hatchery.isTileAccessible(null, p));
            Point destination = Utils.getRandomItem(coordinates);
            if (destination != null && !createNavigation(start, destination, null)) {
                return;
            }
        }

        // No Hatchery, a step east, west, south or north, starting from a random one of them
        int first = Utils.getRandom().nextInt(CHICKEN_STEPS.length);
        for (int i = 0; i < CHICKEN_STEPS.length; i++) {
            int[] step = CHICKEN_STEPS[(first + i) % CHICKEN_STEPS.length];
            Point p = new Point(start.x + step[0], start.y + step[1]);
            if (mapController.getMapData().getTile(p) != null && !mapController.isSolid(p) && !mapController.isWater(p) && !mapController.isLava(p)) {
                createNavigation(start, p, null);
                return;
            }
        }
    }

    @Override
    public void navigateToRandomPointInCombatPit() {
        CombatPitFighter pitFighter = entityData.getComponent(entityId, CombatPitFighter.class);
        if (pitFighter != null && mapController.getRoomController(pitFighter.pit) instanceof CombatPitController pit) {

            // Waiting in the pit is no work, DK II adds the no work anger each time too (0x478B80)
            addNoWorkAnger();
            createNavigation(getCreatureCoordinates(), pit.getRandomFightingTile(getCreatureCoordinates()), null);
        }
    }

    /**
     * Like in DK II (DKII.EXE 0x473350, 0x4731F0, 0x4E50F0), an idle prisoner
     * rolls 100 every tick. One in ten it moves on: starting from a random
     * one, it takes the first of the four tiles next to it that is in the cage
     * with it and walks there. Another one in ten, if it has the animation, it
     * is angry instead, three to five times over, and rolls for nothing until
     * that is done: DK II asks for two to four times, and an animation it
     * repeats plays once more than asked for (0x496AA0). A creature without
     * the animation moves on then too.
     * <br>
     * A hungry prisoner goes after food instead of moving on, no more often
     * than a free creature tries to eat (0x4731F0), and so does every
     * prisoner when food is dropped into the cage. A prisoner after food
     * walks to the nearest food in the Prison (0x473550) and eats it when it
     * stands on its tile: one chicken fills a prisoner, gives it the health a
     * chicken gives and takes its anger about food away (0x473750). Full, it
     * plays its eating animation once and waits for it to end (0x473730),
     * then it goes for the next one, and when no food is left it gets its anger for
     * having no food and is idle again
     */
    @Override
    public void idleInPrison() {
        Point tile = getCreatureCoordinates();
        if (!(mapController.getRoomControllerByCoordinates(tile) instanceof PrisonController prison)) {
            return;
        }
        FoodHunt foodHunt = entityData.getComponent(entityId, FoodHunt.class);
        if (foodHunt != null) {
            if (gameTimer.getGameTime() >= foodHunt.eatingUntil) {
                huntFoodInPrison(prison, tile);
            }
            return;
        }

        // The state lasts as long as the animation plays
        CreatureAi ai = entityData.getComponent(entityId, CreatureAi.class);
        double gameTime = gameTimer.getGameTime();
        if (ai != null && gameTime < ai.stateStartTime + ai.stateDuration) {
            return;
        }
        int roll = Utils.getRandom().nextInt(100);
        ArtResource angry = creature.getAnimation(Creature.AnimationType.ANGRY);
        if (roll < PRISONER_ANIMATION_ROLL && ai != null && angry != null && angry.getType() != ArtResource.ArtResourceType.NONE) {
            entityData.setComponent(entityId, new CreatureAi(gameTime, CreatureState.IMPRISONED, ai.creatureId, ai.getTargetState(),
                    (3 + Utils.getRandom().nextInt(3)) * getAnimationTime(creature, Creature.AnimationType.ANGRY)));
            return;
        }
        if (roll >= PRISONER_MOVE_ROLL) {
            return;
        }
        if (isHungry() && startEatAttempt()) {
            entityData.setComponent(entityId, new FoodHunt());
            huntFoodInPrison(prison, tile);
            return;
        }
        int first = Utils.getRandom().nextInt(NEIGHBOUR_TILES.length);
        for (int i = 0; i < NEIGHBOUR_TILES.length; i++) {
            Point offset = NEIGHBOUR_TILES[(first + i) % NEIGHBOUR_TILES.length];
            Point next = new Point(tile.x + offset.x, tile.y + offset.y);

            // Not the door, a prisoner in the cage stays in it
            if (mapController.getRoomControllerByCoordinates(next) == prison && prison.isCageTile(next) == prison.isCageTile(tile)
                    && prison.isTileAccessible(tile, next)) {
                createNavigation(tile, next, null);
                return;
            }
        }
    }

    private void huntFoodInPrison(PrisonController prison, Point tile) {
        CreatureMood mood = entityData.getComponent(entityId, CreatureMood.class);
        EntityId food = getFood(tile);
        if (food != null) {
            entityPositionLookup.getEntityController(food).remove();
            entityData.setComponent(entityId, new CreatureHunger(gameTimer.getGameTime(), 0));
            setDamage(-creature.getAttributes().getHpFromChicken());
            if (mood != null) {
                entityData.setComponent(entityId, mood.clear(CreatureMood.REASON_NO_FOOD));
            }

            // Full, it plays its eating animation once before it looks for more food
            ArtResource eating = creature.getAnimation(Creature.AnimationType.EATING);
            double eatingTime = eating != null && eating.getType() != ArtResource.ArtResourceType.NONE
                    ? getAnimationTime(creature, Creature.AnimationType.EATING) : 0;
            entityData.setComponent(entityId, new FoodHunt(gameTimer.getGameTime() + eatingTime));
            return;
        }

        Point nearest = null;
        int nearestDistance = Integer.MAX_VALUE;
        for (Point p : prison.getRoomInstance().getCoordinates()) {
            int distance = (p.x - tile.x) * (p.x - tile.x) + (p.y - tile.y) * (p.y - tile.y);
            if (distance < nearestDistance && getFood(p) != null) {
                nearest = p;
                nearestDistance = distance;
            }
        }

        // Like in DK II, it doesn't go over the edge of its cage. It gives up then, also with other food in the cage (0x4C8BD0)
        if (nearest != null && (prison.isCageTile(nearest) != prison.isCageTile(tile) || !prison.isSameInside(tile, nearest))) {
            entityData.removeComponent(entityId, FoodHunt.class);
            return;
        }
        if (nearest != null && !createNavigation(tile, nearest, null)) {
            return;
        }

        // No food left, or no way to it
        entityData.removeComponent(entityId, FoodHunt.class);
        if (nearest == null && mood != null) {
            entityData.setComponent(entityId, mood.add(CreatureMood.REASON_NO_FOOD,
                    CreatureMood.toRuntimeValue(creature.getAttributes().getAngerNoFood())));
        }
    }

    private EntityId getFood(Point tile) {
        for (EntityId thing : entityPositionLookup.getEntitiesInLocation(tile)) {
            if (entityData.getComponent(thing, Food.class) != null) {
                return thing;
            }
        }
        return null;
    }

    @Override
    public IPartyController getParty() {
        Party party = entityData.getComponent(entityId, Party.class);
        if (party != null && party.activeMember) {
            return creaturesController.getPartyById(party.partyId);
        }
        return null;
    }

    @Override
    public StateMachine<ICreatureController, CreatureState> getStateMachine() {
        return stateMachine;
    }

    @Override
    public boolean hasObjective() {
        Objective creatureObjective = entityData.getComponent(entityId, Objective.class);
        return (creatureObjective != null && creatureObjective.objective != null);
    }

    @Override
    public boolean followObjective() {
        return taskManager.assignObjectiveTask(this, entityData.getComponent(entityId, Objective.class).objective);
    }

    @Override
    public boolean needsLair() {
        // Creatures without a lair object (the princes, King Reginald...) never make a home
        return getOwnerId() >= Player.KEEPER1_ID && creature.getLairObjectId() != 0
                && entityData.getComponent(entityId, CreatureSleep.class) != null;
    }

    @Override
    public boolean hasLair() {
        CreatureSleep creatureSleep = entityData.getComponent(entityId, CreatureSleep.class);
        return creatureSleep != null && creatureSleep.lairObjectId != null && entityData.getComponent(creatureSleep.lairObjectId, Position.class) != null;
    }

    @Override
    public boolean findLair() {
        return taskManager.assignClosestRoomTask(this, AbstractRoomController.ObjectType.LAIR, null);
    }

    @Override
    public boolean isNeedForSleep() {
        CreatureSleep creatureSleep = entityData.getComponent(entityId, CreatureSleep.class);
        // CREATURE_SLEEPS_WHEN_BELOW_PERCENT_HEALTH triggers the native attempt path,
        // but its assigned-bed gate (0x46f47b) still requires positive debt. The
        // 250/1000 HP, zero-debt probe stayed awake; manual Lair placement bypasses it.
        return needsLair() && isNeedForSleep(creatureSleep,
                creature.getAttributes().getTimeSleep());
    }

    static boolean isNeedForSleep(CreatureSleep sleep, int timeSleep) {
        return sleep != null && timeSleep > 0 && sleep.sleepNeed > 0;
    }

    @Override
    public boolean goToSleepAfterLairDrop() {
        if (shouldFleeOrAttack()) {
            return false;
        }
        if (!needsLair() || creature.getAttributes().getTimeSleep() <= 0 || !hasLair()) {
            return false;
        }
        IRoomController room = mapController.getRoomControllerByCoordinates(getCreatureCoordinates());
        CreatureSleep sleep = entityData.getComponent(entityId, CreatureSleep.class);
        Stored bed = entityData.getComponent(sleep.lairObjectId, Stored.class);
        if (room == null || room.isDestroyed() || room.isRemoved()
                || room.getOwnerId() != getOwnerId()
                || !room.hasObjectControl(AbstractRoomController.ObjectType.LAIR)
                || bed == null || bed.objectType != AbstractRoomController.ObjectType.LAIR
                || !room.getEntityId().equals(bed.room)) {
            return false;
        }
        // Native manual placement bypasses the autonomous debt/retry gates.
        return taskManager.assignSleepTask(this);
    }

    @Override
    public boolean goToSleep() {
        double gameTime = gameTimer.getGameTime();
        CreatureSleep sleep = entityData.getComponent(entityId, CreatureSleep.class);
        if (sleep == null || gameTime - sleep.lastSleepAttemptTime < 1) {
            return false;
        }
        // Native autonomous attempts are throttled to one per four native ticks.
        CreatureSleep updated = new CreatureSleep(sleep);
        updated.lastSleepAttemptTime = gameTime;
        entityData.setComponent(entityId, updated);
        return taskManager.assignSleepTask(this);
    }

    @Override
    public void findWork(Consumer<Boolean> workResult) {

        // See if we have some available work
        if (isWorker()) {
            taskManager.addToUnemployedWorkerQueue(this, workResult);
            return;
        }

        // DKII sends a creature that has stood guard back to guard duty before it picks from its jobs. Guard duty is the
        // only job it returns to like that (0x4778E0 tries the job 0x462850 has set)
        if (entityData.getComponent(entityId, GuardedRoom.class) != null && taskManager.assignTask(this, Creature.JobType.GUARD)) {
            workResult.accept(true);
            return;
        }

        short owner = getOwnerId();
        if (owner == Player.NEUTRAL_PLAYER_ID || owner == Player.GOOD_PLAYER_ID) {

            // Currently no creature specific jobs offered for neutral or good players
            workResult.accept(false);
            return;
        }

        // Like in DK II, discontent comes before the jobs the creature likes
        if (findMoodJob()) {
            workResult.accept(true);
            return;
        }
        // DKII doesn't let a creature pick from its jobs again for 5 seconds after a pick that got it one. Until
        // then it goes on to its other choices, and the lack of work doesn't anger it (0x4780E0)
        JobPicked jobPicked = entityData.getComponent(entityId, JobPicked.class);
        boolean pickedLately = jobPicked != null && gameTimer.getGameTime() - jobPicked.time < JOB_PICK_INTERVAL_SECONDS;

        // A job of its own: like DK II, roll 0 to 99 against the chances of all of its jobs, and when the job rolled
        // can't be started, take the first one of the list that can (0x4780E0)
        // FIXME: moods
        Creature.JobPreference[] jobs = !pickedLately && creature.getHappyJobs() != null ? creature.getHappyJobs() : new Creature.JobPreference[0];
        Creature.JobPreference rolled = rollJob(jobs);
        if (rolled != null && taskManager.isTaskAvailable(this, rolled.getJobType()) && taskManager.assignTask(this, rolled.getJobType())) {
            entityData.setComponent(entityId, new JobPicked(gameTimer.getGameTime()));
            workResult.accept(true);
            return;
        }
        for (Creature.JobPreference job : jobs) {
            if (job != rolled && taskManager.isTaskAvailable(this, job.getJobType()) && taskManager.assignTask(this, job.getJobType())) {
                entityData.setComponent(entityId, new JobPicked(gameTimer.getGameTime()));
                workResult.accept(true);
                return;
            }
        }

        // DKII angers a creature each time it looks for a job and finds none, before it goes on to its other
        // choices (0x4780E0, then 0x478680)
        if (!pickedLately) {
            addNoWorkAnger();
        }

        // With none of its own jobs to start, the creature trains, like in DK II (0x478680)
        if (!creature.getFlags().contains(Creature.CreatureFlag.NOT_TRAIN_WHEN_IDLE)
                && taskManager.isTaskAvailable(this, Creature.JobType.TRAIN)
                && taskManager.assignTask(this, Creature.JobType.TRAIN)) {
            workResult.accept(true);
            return;
        }

        // Then it watches a fight in the Combat Pit
        if (taskManager.isTaskAvailable(this, Creature.JobType.COMBAT_PIT_SPECTATE)
                && taskManager.assignTask(this, Creature.JobType.COMBAT_PIT_SPECTATE)) {
            workResult.accept(true);
            return;
        }

        // Then it gambles in the Casino (job 9)
        if (taskManager.isTaskAvailable(this, Creature.JobType.DRINK) && taskManager.assignTask(this, Creature.JobType.DRINK)) {
            workResult.accept(true);
            return;
        }

        workResult.accept(false);
    }

    /**
     * Like in DK II, an angry creature takes a job from its angry list, and an
     * unhappy creature, or an angry one that got none, from its unhappy list.
     * Once a list gave a job, it rests for a while. The creature tick
     * (DKII.EXE 0x476FC0) rolls no mood job when it holds back the need anger
     * (0x478D00 has the same checks), so not under the Call to Arms either
     *
     * @return true if the creature got a job
     */
    private boolean findMoodJob() {
        CreatureMood mood = entityData.getComponent(entityId, CreatureMood.class);
        int state = mood == null ? 0 : mood.getState(
                CreatureMood.toRuntimeThreshold(creature.getAttributes().getUnhappyThreshold()));
        if (state == 0 || CreatureMoodSystem.isNeedAngerHeld(entityData, entityId, creature)) {
            return false;
        }
        double gameTime = gameTimer.getGameTime();
        CreatureMoodJob moodJob = entityData.getComponent(entityId, CreatureMoodJob.class);
        if (moodJob == null) {
            moodJob = new CreatureMoodJob(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY);
        }
        if (state == 2 && gameTime - moodJob.angryJobTime >= MOOD_JOB_INTERVAL_SECONDS
                && assignMoodJob(creature.getAngryJobs())) {
            entityData.setComponent(entityId, new CreatureMoodJob(moodJob.unhappyJobTime, gameTime));
            return true;
        }
        if (gameTime - moodJob.unhappyJobTime >= MOOD_JOB_INTERVAL_SECONDS
                && assignMoodJob(creature.getUnhappyJobs())) {
            entityData.setComponent(entityId, new CreatureMoodJob(gameTime, moodJob.angryJobTime));
            return true;
        }
        return false;
    }

    /**
     * Starts the job a roll of 100 lands on, or else the first job on the list
     * that the creature can start
     */
    private boolean assignMoodJob(Creature.JobPreference[] moodJobs) {
        if (moodJobs == null) {
            return false;
        }
        List<Creature.JobPreference> jobs = new ArrayList<>(List.of(moodJobs));
        int roll = FastMath.rand.nextInt(100);
        int chance = 0;
        for (Creature.JobPreference job : moodJobs) {
            chance += job.getChance();
            if (roll <= chance) {
                jobs.addFirst(job);
                break;
            }
        }
        for (Creature.JobPreference job : jobs) {
            if (taskManager.assignTask(this, job.getJobType())) {
                return true;
            }
        }
        return false;
    }

    private void addNoWorkAnger() {
        CreatureMood mood = entityData.getComponent(entityId, CreatureMood.class);
        if (mood != null) {
            entityData.setComponent(entityId, mood.add(CreatureMood.REASON_NO_WORK,
                    CreatureMood.toRuntimeValue(creature.getAttributes().getAngerNoWork())));
        }
    }

    /**
     * Rolls 0 to 99 against the jobs' chances laid end to end. A range takes
     * both of its ends, so a roll on the border goes to the earlier job. With
     * chances adding up to less than 100 the roll can miss them all
     *
     * @param jobs the creature's jobs
     * @return the job rolled, {@code null} for none
     */
    private static Creature.JobPreference rollJob(Creature.JobPreference[] jobs) {
        int roll = FastMath.rand.nextInt(100);
        int end = 0;
        for (Creature.JobPreference job : jobs) {
            end += job.getChance();
            if (roll <= end) {
                return job;
            }
        }
        return null;
    }

    @Override
    public boolean isWorker() {
        return entityData.getComponent(entityId, CreatureComponent.class).worker;
    }

    @Override
    public void executeAssignedTask() {
        TaskComponent taskComponent = entityData.getComponent(entityId, TaskComponent.class);
        if (!taskComponent.taskStarted) {
            entityData.setComponent(entityId, new TaskComponent(taskComponent.taskId, taskComponent.targetEntity, taskComponent.targetLocation, taskComponent.taskType, taskComponent.taskDuration, true));
        }
        if (isAssignedTaskValid()) {
            Task task = getAssignedTask();
            if (!task.moveToOtherSpot(this, taskComponent.taskDuration)) {
                task.executeTask(this, taskComponent.taskDuration);
            }
        }
    }

    /**
     * Whether a worker counts as full. As in DK II (0x464360), that is the
     * level's margin short of the gold it can carry, so an Imp takes its gold
     * home once it holds 1060 of its 1400, after the fourth swing at a seam
     *
     * @return true if a worker should take its gold home
     */
    @Override
    public boolean isTooMuchGold() {
        return getGold() >= getFullGold() && isWorker();
    }

    private int getFullGold() {
        return getMaxGold() - (int) gameSettings.get(Variable.MiscVariable.MiscType.WORKER_FULL_GOLD_MARGIN).getValue();
    }

    @Override
    public boolean dropGoldToTreasury() {
        if (getGold() > 0 && getOwnerId() >= Player.KEEPER1_ID && isWorker()) {
            if (taskManager.assignGoldToTreasuryTask(this)) {
                navigateToAssignedTask();
                return true;
            }
        }

        return false;
    }

    @Override
    public boolean claimDugFloorOnTheWay() {
        if (taskManager.assignDugFloorOnTheWay(this)) {

            // It is still on its way to its old work
            stopCreature();
            navigateToAssignedTask();
            return true;
        }

        return false;
    }

    @Override
    public boolean isStopped() {
        return entityData.getComponent(entityId, Navigation.class) == null;
    }

    @Override
    public void walkToHeartToDie() {
        EntityController.setDamage(entityData, entityId, 1);
        Keeper keeper = levelInfo.getPlayer(getOwnerId());
        if (keeper == null || keeper.getDungeonHeartLocation() == null) {
            return;
        }

        Point deathbed = new Point(keeper.getDungeonHeartLocation().x + 1, keeper.getDungeonHeartLocation().y + 1);
        if (deathbed.equals(getCreatureCoordinates())) {
            EntityController.setDamage(entityData, entityId, 50);
        } else if (isStopped()) {
            createNavigation(getCreatureCoordinates(), deathbed, null);
        }
    }

    @Override
    public void navigateToAssignedTask() {
        if (isWaitingToRetryPath()) {
            return;
        }
        Task assignedTask = getAssignedTask();
        if (assignedTask != null) {
            Vector2f loc = assignedTask.getTarget(this);
            Vector2f workPosition = assignedTask.getWorkPosition(this);
            if (workPosition != null && workPosition.equals(loc)) {
                workPosition = null;
            }

            // The middle of the target tile is near enough, unless the task wants us somewhere else on the tile. DK II
            // always walks a creature to such a spot (0x470110), a quarter of a tile off it can be inside the furniture
            boolean there = workPosition != null ? isAt(workPosition, WALK_END_TOLERANCE) : loc != null && isNear(loc);
            if (loc != null && !there) {
                //workNavigationRequired = false;

                Point destination = WorldUtils.vectorToPoint(loc);
                createNavigation(getCreatureCoordinates(), destination, assignedTask.isFaceTarget() ? assignedTask.getFaceLocation() : null, workPosition);
            } else if (there && assignedTask.isFaceTarget() && isStopped()) {

                // Already in place, say dropped there, it still turns to face its target before it starts (DK II 0x4654F0)
                entityData.setComponent(entityId, new Navigation(getCreatureCoordinates(), assignedTask.getFaceLocation(), List.of()));
            }
        }
    }

    private boolean createNavigation(Point currentLocation, Point destination, Point faceTarget) {
        return createNavigation(currentLocation, destination, faceTarget, null);
    }

    private boolean createNavigation(Point currentLocation, Point destination, Point faceTarget, Vector2f workPosition) {
        GraphPath<IMapTileInformation> path = navigationService.findPath(currentLocation, destination, this);
        if (path == null) {
            entityData.setComponent(entityId, new PathRetry(destination, gameTimer.getGameTime()));
            logger.log(Level.WARNING, "No path from {0} to {1}", getCreatureCoordinates(), destination);
            return true;
        }

        // An enemy door in the way is not walked through, it is broken down
        List<Point> tiles = new ArrayList<>(path.getCount());
        path.forEach(tile -> tiles.add(tile.getLocation()));
        int doorIndex = DoorAttackTarget.getDoorIndex(tiles, this::isDoorToBreak);
        EntityId door = doorIndex >= DoorAttackTarget.ADJACENT_DOOR_INDEX ? getBlockingDoor(tiles.get(doorIndex)) : null;
        if (doorIndex == DoorAttackTarget.ADJACENT_DOOR_INDEX
                || door != null && isDoorInReach(door, WorldUtils.vector3fToVector2f(getPosition()))) {
            breakDoor(door);
            return false;
        } else if (door != null) {

            // The walk ends on the first tile from where the door is in reach, at the latest on the one next to it
            int stop = DoorAttackTarget.ADJACENT_DOOR_INDEX;
            while (stop < doorIndex - 1 && !isDoorInReach(door, WorldUtils.pointToVector2f(tiles.get(stop)))) {
                stop++;
            }
            path = DoorAttackTarget.stopBefore(path, stop + 1);
            destination = tiles.get(stop);
            faceTarget = tiles.get(doorIndex);
            workPosition = null;
        } else {
            entityData.removeComponent(entityId, DoorTarget.class);
        }

        List<Vector2> navigationPath = SteeringUtils.pathToList(path);
        if (workPosition != null) {
            Vector3f position = getPosition();
            SteeringUtils.pathToPosition(navigationPath, new Vector2(position.x, position.z), new Vector2(workPosition.x, workPosition.y));
        }
        entityData.setComponent(entityId, new Navigation(destination, faceTarget, navigationPath));
        return false;
    }

    /**
     * Tells if the assigned task is where a search for a path found nothing
     * lately. Searching again at once, on every tick, would only fail again
     */
    private boolean isWaitingToRetryPath() {
        Task assignedTask = getAssignedTask();
        Vector2f target = assignedTask != null ? assignedTask.getTarget(this) : null;
        PathRetry pathRetry = entityData.getComponent(entityId, PathRetry.class);
        return target != null && pathRetry != null && pathRetry.isWaiting(WorldUtils.vectorToPoint(target), gameTimer.getGameTime());
    }

    @Override
    public boolean attackVisibleTrap() {
        // Ordinary trap selection uses the same willingness gate as creature combat (DK II 0x45A6D0).
        if (entityData.getComponent(entityId, Peaceful.class) != null
                || !TrapAttackTarget.attacksTraps(creature.getFightStyle(), getOwnerId())) {
            return false;
        }
        EntityId trap = TrapAttackTarget.findNearest(entityPositionLookup.getSensedEntities(entityId), this::isTrapToAttack,
                this::getDistanceToCreature, creature.getAttributes().getDistanceCanSee(), isWorker(),
                target -> isWithinAttackDistance(target) || hasPathToEntity(target));
        if (trap == null) {
            return false;
        }

        if (isWithinAttackDistance(trap)) {
            stopCreature();
            executeAttack(trap);
        } else {
            navigateToAttackTarget(trap);
        }
        return true;
    }

    private boolean isTrapToAttack(EntityId entity) {
        return TrapAttackTarget.isAttackable(entityData, entity) && isEnemy(entity);
    }

    public boolean attackAdjacentDoor() {
        // The native idle door scan checks willingness before looking at adjacent tiles (0x481400).
        if (entityData.getComponent(entityId, Peaceful.class) != null
                || !DoorAttackTarget.attacksAdjacentWhenIdle(getOwnerId())) {
            return false;
        }
        Position position = entityData.getComponent(entityId, Position.class);
        Point tile = position != null ? WorldUtils.vectorToPoint(position.position) : null;

        // The door we break stays our target while it is in our reach, also after we backed off from it (0x45F030)
        DoorTarget doorTarget = entityData.getComponent(entityId, DoorTarget.class);
        EntityId door = doorTarget != null && tile != null && canBreakDoor(doorTarget.door)
                && isDoorInReach(doorTarget.door, WorldUtils.vector3fToVector2f(position.position))
                ? doorTarget.door : DoorAttackTarget.findAdjacent(tile, this::getBlockingDoor, this::canBreakDoor);
        if (door == null) {
            entityData.removeComponent(entityId, DoorTarget.class);
            return false;
        }
        breakDoor(door);
        return true;
    }

    @Override
    public boolean canBreakDoor(EntityId door) {
        // A follower keeps behind its leader, and the leader breaks the door (DKII.EXE 0x462130 walks with
        // the own-doors-only flag, see 0x4C8BD0)
        IPartyController party = getParty();
        if (party != null && !party.isPartyLeader(this)) {
            return false;
        }
        return DoorAttackTarget.canBreak(entityData, door, creature.getFightStyle(), isEnemy(door));
    }

    private boolean isDoorToBreak(Point tile) {
        EntityId door = getBlockingDoor(tile);
        return door != null && canBreakDoor(door);
    }

    private EntityId getBlockingDoor(Point tile) {
        return entityPositionLookup.getBlockingDoor(tile.x, tile.y, getOwnerId());
    }

    /**
     * Breaks a door in our way: attacks it when it is in reach, and otherwise
     * steps up to it first, the door then being next to us. The door is a
     * target of the original's fight state like any other (0x481400), and we
     * keep it with the attack we go for it with.
     *
     * @param door the door
     */
    private void breakDoor(EntityId door) {
        DoorTarget doorTarget = entityData.getComponent(entityId, DoorTarget.class);
        boolean melee = getDoorAttackSpell(door).isEmpty();
        if (doorTarget == null || !door.equals(doorTarget.door) || doorTarget.melee != melee) {
            entityData.setComponent(entityId, new DoorTarget(door, melee));
        }

        Vector3f position = getPosition();
        if (isDoorInReach(door, WorldUtils.vector3fToVector2f(position))) {
            attackDoor(door);
            return;
        }

        Point tile = getCreatureCoordinates();
        Point doorTile = getCreatureCoordinates(entityData, door);
        Vector2f spot = DoorAttackTarget.getApproachPoint(doorTile, tile, getDoorReach(door));
        entityData.setComponent(entityId, new Navigation(tile, doorTile, new ArrayList<>(List.of(
                new Vector2(position.x, position.z), new Vector2(spot.x, spot.y)))));
    }

    /**
     * Is a door in reach from a spot. Like DK II (0x45E8F0), the door also
     * needs to be in sight.
     *
     * @param door the door
     * @param from the spot
     * @return true if we can attack the door from the spot
     */
    private boolean isDoorInReach(EntityId door, Vector2f from) {
        Vector3f doorPosition = getPosition(entityData, door);
        return WorldUtils.vector3fToVector2f(doorPosition).distance(from) < getDoorReach(door)
                && entityPositionLookup.hasLineOfSight(new Vector3f(from.x, doorPosition.y, from.y), doorPosition);
    }

    /**
     * How far from a door's centre we attack it: the range of the attack spell
     * we cast at it, or else our melee reach for a door (0x45CB00)
     *
     * @param door the door
     * @return the reach
     */
    private float getDoorReach(EntityId door) {
        Optional<CreatureSpell> spell = getDoorAttackSpell(door);
        return spell.isPresent() ? spell.get().range : DoorAttackTarget.getMeleeReach(levelInfo.getLevelData().getDoorById(
                entityData.getComponent(door, DoorComponent.class).doorId), getMeleeRange());
    }

    /**
     * The attack spell we cast at a door. DK II picks it as against other
     * targets, the one that was ready first, but leaves out the spells that
     * only work on creatures, and a support creature also takes one that
     * still recharges and waits for it (0x45CB00, 0x45F030). A door is a
     * target given to the creature, so DK II doesn't look at its distance
     * here: the spell is cast even from right next to the door. Once the
     * creature goes for the door in melee it doesn't pick again (0x45F030).
     *
     * @param door the door
     * @return the spell, empty to hit the door in melee
     */
    private Optional<CreatureSpell> getDoorAttackSpell(EntityId door) {
        DoorTarget doorTarget = entityData.getComponent(entityId, DoorTarget.class);
        if (doorTarget != null && doorTarget.melee && door.equals(doorTarget.door)) {
            return Optional.empty();
        }

        boolean support = creature.getFightStyle() == Creature.FightStyle.SUPPORT;
        return getCreatureSpells()
                .stream()
                .filter(creatureSpell -> {
                    EnumSet<CreatureSpellFlag> flags = levelInfo.getLevelData().getCreatureSpellById(creatureSpell.creatureSpellId).getFlags();
                    return (support || isAttackRecharged(creatureSpell)) && flags.contains(CreatureSpellFlag.IS_ATTACKING)
                            && !flags.contains(CreatureSpellFlag.CAST_ONLY_ON_CREATURES);
                })
                .min(READY_FIRST);
    }

    /**
     * Attacks a door in reach as often as the attack recharges, with the
     * attack spell or else in melee. The creature turns to it before every
     * attack, and the hit is a normal melee hit (0x45F030, 0x498E30).
     *
     * @param door the door
     */
    private void attackDoor(EntityId door) {
        Optional<CreatureSpell> spell = getDoorAttackSpell(door);
        boolean waitingForSpell = spell.isPresent() && !isAttackRecharged(spell.get());
        if (waitingForSpell && !isStopped() || !faceAttackTarget(door)) {
            return; // Waiting for its spell, a support creature first finishes its step back
        }

        CreatureMeleeAttack creatureMeleeAttack = entityData.getComponent(entityId, CreatureMeleeAttack.class);
        if (spell.isPresent()) {
            if (waitingForSpell) {
                backOffFromDoor(door, spell.get().range);
            } else {
                castAttackSpell(spell.get(), door);
            }
        } else if (creatureMeleeAttack != null && isAttackRecharged(creatureMeleeAttack)) {

            // The swing leads into the fight, which only sets the run speed when it doesn't come from a swing
            if (!stateMachine.isInState(CreatureState.FIGHT)) {
                setMovementSpeed(true);
            }
            swingMelee(door, creatureMeleeAttack);
        }
    }

    /**
     * A support creature that waits for its spell nearer to the door than half
     * the spell's range and half the distance it can see backs away from it,
     * facing it. DK II shuffles it straight back, or else along the wall
     * behind it (0x45F030, 0x460DA0). Here it steps back a tile.
     *
     * @param door the door
     * @param range the range of the spell
     */
    private void backOffFromDoor(EntityId door, float range) {
        Vector3f position = getPosition();
        Vector2f away = WorldUtils.vector3fToVector2f(position).subtractLocal(WorldUtils.vector3fToVector2f(getPosition(entityData, door)));
        float distance = away.length();
        if (distance >= range / 2 || distance >= creature.getAttributes().getDistanceCanSee() / 2 || distance == 0) {
            return;
        }

        Point tile = getCreatureCoordinates();
        away.divideLocal(distance);
        int x = Math.round(away.x);
        int y = Math.round(away.y);
        for (Point step : List.of(new Point(tile.x + x, tile.y + y), new Point(tile.x, tile.y + y), new Point(tile.x + x, tile.y))) {
            if (!step.equals(tile) && navigationService.findPath(tile, step, this) != null) {
                entityData.setComponent(entityId, new Navigation(step, getCreatureCoordinates(entityData, door), new ArrayList<>(List.of(
                        new Vector2(position.x, position.z), WorldUtils.pointToVector2(step)))));
                return;
            }
        }
    }

    @Override
    public boolean isAtAssignedTaskTarget() {
        Task assignedTask = getAssignedTask();

        // Stopped or at the end of the walk comes first and the target is asked once, a task may search a path for its target
        if (assignedTask == null || !(isStopped() || isAtWalkEnd())) {
            return false;
        }
        Vector2f target = assignedTask.getTarget(this);
        if (target == null) {
            return false;
        }

        // A task may want us somewhere else on the tile, such as a trainee standing around its dummy
        if (isNear(target)) {
            return true;
        }
        Vector2f workPosition = assignedTask.getWorkPosition(this);
        return workPosition != null && isAt(workPosition, WORK_SPOT_TOLERANCE);
    }

    /**
     * DK II's walk is done on the tick the creature reaches its last point. The walk state (0x470C80) stops the
     * creature right there (0x48ECE0) and goes on to the next state, it doesn't wait for it to come to rest
     */
    private boolean isAtWalkEnd() {
        Navigation navigation = entityData.getComponent(entityId, Navigation.class);
        if (navigation == null || navigation.navigationPath == null || navigation.navigationPath.isEmpty()) {
            return false;
        }
        Vector3f currentPos = getPosition();
        return navigation.navigationPath.getLast().dst2(currentPos.x, currentPos.z) < WALK_END_TOLERANCE * WALK_END_TOLERANCE;
    }

    private boolean isNear(Vector2f target) {
        Vector3f currentPos = getPosition();
        return (target.distanceSquared(currentPos.x, currentPos.z) < 0.5f);
    }

    /**
     * Standing on the spot, not just on the tile
     */
    private boolean isAt(Vector2f target, float tolerance) {
        Vector3f currentPos = getPosition();
        return target.distanceSquared(currentPos.x, currentPos.z) < tolerance * tolerance;
    }

    @Override
    public void dropGold() {
        // TODO:
    }

    @Override
    public boolean isWorkNavigationRequired() {
        // TODO:
        return false;
    }

    @Override
    public boolean isAssignedTaskValid() {
        Task assignedTask = getAssignedTask();
        return (assignedTask != null && assignedTask.isValid(this));
    }

    @Override
    public IEntityController getAttackTarget() {
        CombatPitFighter pitFighter = entityData.getComponent(entityId, CombatPitFighter.class);
        if (pitFighter != null) {
            return getCombatPitOpponent(pitFighter.pit);
        }

        // One that won't fight neither picks a target nor keeps the one it has (DK II 0x45A6D0, 0x45F030)
        if (entityData.getComponent(entityId, Peaceful.class) != null) {
            setAttackTarget(null);
            return null;
        }
        AttackTarget attackTarget = entityData.getComponent(entityId, AttackTarget.class);
        EntityId target = attackTarget != null && isTargetToKeep(attackTarget.entityId) ? attackTarget.entityId : null;

        // The original picks its target again when it steps onto another tile or every 10 turns, and keeps the one it
        // has when it finds none (0x45E9F0). Chasing a creature, it drops it and picks again every turn, so it only
        // chases on while it picks the same one (0x470E30), except a Horned Reaper, who hunts his prey over the whole map
        // (0x45E1B0). Fighting a creature in reach, it keeps it: 0x45E9F0 does
        // not pick in the fight states, and the fight state picks only when it has no target (0x45F030)
        boolean creatureTarget = target != null && !DungeonHeartTarget.isDungeonHeart(entityData, target);
        boolean chasing = creatureTarget && !isWithinAttackDistance(target);
        boolean fighting = creatureTarget && (stateMachine.isInState(CreatureState.FIGHT) || stateMachine.isInState(CreatureState.MELEE_ATTACK));
        boolean picked = target == null || chasing || !fighting && isTimeToPickTarget(attackTarget.time, attackTarget.tile);
        if (picked) {
            EntityId enemy = pickAttackTarget(target);
            if (enemy != null || chasing && !creature.getFlags().contains(Creature.CreatureFlag.IS_HORNY)) {
                target = enemy;
            }
        }

        // Too far from its keeper's Call to Arms banner it drops the creature it is after, in the middle of a chase
        // too (0x45A6D0, checked by the fight state 0x4602E0). A heart it attacks it keeps: where we stand to hit
        // one can be further from the banner than in DK II, and it would never get a hit in
        if (target == null || !DungeonHeartTarget.isDungeonHeart(entityData, target) && !isNearCallToArms()) {
            setAttackTarget(null);
            return null;
        }

        // It counts how long it chases one that runs away, and gives up on it after the chase duration of its side
        // (0x470E30). Then it leaves those that run away alone for a while. A Horned Reaper hunts his prey down even when
        // it runs (0x45E1B0), so he never gives up
        double chaseStartTime = Double.NaN;
        if (isFleeing(target)) {
            chaseStartTime = attackTarget != null && !Double.isNaN(attackTarget.chaseStartTime) ? attackTarget.chaseStartTime
                    : isWithinAttackDistance(target) ? Double.NaN : gameTimer.getGameTime();
            if (gameTimer.getGameTime() - chaseStartTime >= getChaseDuration() && !isWithinAttackDistance(target)
                    && !creature.getFlags().contains(Creature.CreatureFlag.IS_HORNY)) {
                entityData.setComponent(entityId, new ChaseBackOff(gameTimer.getGameTime()));
                setAttackTarget(null);
                return null;
            }
        }
        if (picked) {
            entityData.setComponent(entityId, new AttackTarget(target, gameTimer.getGameTime(), getCreatureCoordinates(), chaseStartTime));
        } else if (Double.compare(chaseStartTime, attackTarget.chaseStartTime) != 0) {
            entityData.setComponent(entityId, new AttackTarget(target, attackTarget.time, attackTarget.tile, chaseStartTime));
        }

        return DungeonHeartTarget.isDungeonHeart(entityData, target) ? objectsController.createController(target)
                : creaturesController.createController(target);
    }

    @Override
    public boolean isChasing() {
        AttackTarget attackTarget = entityData.getComponent(entityId, AttackTarget.class);

        // One that was picked up or is gone has no place on the map to go after
        return attackTarget != null && entityData.getComponent(attackTarget.entityId, CreatureComponent.class) != null
                && entityData.getComponent(attackTarget.entityId, Position.class) != null && !isWithinAttackDistance(attackTarget.entityId);
    }

    private boolean isTargetToKeep(EntityId target) {

        // One that has left the map, picked up or gone, is no target any more
        if (entityData.getComponent(target, Position.class) == null) {
            return false;
        }
        if (DungeonHeartTarget.isDungeonHeart(entityData, target)) {
            return isHeartToAttack(target);
        }
        return isEnemy(target) && !(isIncapacitated(target) || isCaptive(target) || isInvisible(target) || isUnreachable(target));
    }

    private boolean isTimeToPickTarget(double lastTime, Point lastTile) {
        int turns = creature.getFightStyle() == Creature.FightStyle.NON_FIGHTER ? IMP_TARGET_PICK_TURNS : TARGET_PICK_TURNS;
        return !getCreatureCoordinates().equals(lastTile) || gameTimer.getGameTime() - lastTime >= getTurns(turns);
    }

    /**
     * How long we chase an enemy that runs away, 3 seconds for a good creature
     * and 7 for an evil one
     */
    private double getChaseDuration() {
        Variable.MiscVariable chaseDuration = gameSettings.get(getOwnerId() == Player.GOOD_PLAYER_ID
                ? Variable.MiscVariable.MiscType.GOOD_CREATURES_CHASE_ENEMY_DURATION_SECONDS
                : Variable.MiscVariable.MiscType.EVIL_CREATURES_CHASE_ENEMY_DURATION_SECONDS);
        return chaseDuration != null ? chaseDuration.getValue() : 0;
    }

    private boolean isBackingOff() {
        ChaseBackOff backOff = entityData.getComponent(entityId, ChaseBackOff.class);
        return backOff != null && gameTimer.getGameTime() - backOff.time < getTurns(CHASE_BACK_OFF_TURNS);
    }

    private double getTurns(int turns) {
        return (double) turns / levelInfo.getLevelData().getGameLevel().getTicksPerSec();
    }

    /**
     * Picks the enemy to attack: the nearest one, or with no one but workers
     * to fight, an enemy heart in sight that is nearer. A creature hitting a
     * heart leaves it for any fighter that shows up. A worker, even one that
     * attacks it, only draws it away when it is nearer than the heart's
     * nearest pillar, so only on its way there: next to the pillar the
     * original stands closer to it than a worker can come (0x45CB00).
     *
     * @param current the target we have now, if any
     * @return the enemy to attack, {@code null} if there is none
     */
    private EntityId pickAttackTarget(EntityId current) {
        boolean hittingHeart = current != null && DungeonHeartTarget.isDungeonHeart(entityData, current);
        EntityId enemy = getNearestEnemy(false);
        if (enemy != null) {
            if (!creaturesController.createController(enemy).isWorker()) {
                return enemy;
            }

            // Only a worker in the way needs a second look for the fighters behind it
            EntityId fighter = getNearestEnemy(true);
            if (fighter != null) {
                return hittingHeart ? fighter : enemy;
            }
            if (hittingHeart && (isWithinAttackDistance(current) || getDistanceToCreature(enemy) >= getDistanceToHeart(current))) {
                return current;
            }
        }
        EntityId heart = getNearestEnemyHeart(enemy != null ? getDistanceToCreature(enemy) : Float.MAX_VALUE);
        return heart != null ? heart : enemy;
    }

    /**
     * Gets the creature we fight in the Combat Pit. An enemy fighter comes
     * first, then the nearest one of our own side.
     *
     * @param pit the Combat Pit we fight in
     * @return the opponent, or {@code null} if there is none
     */
    private ICreatureController getCombatPitOpponent(EntityId pit) {
        AttackTarget attackTarget = entityData.getComponent(entityId, AttackTarget.class);
        if (attackTarget != null && isCombatPitOpponent(attackTarget.entityId, pit)) {
            return creaturesController.createController(attackTarget.entityId);
        }

        // We beat our opponent, winning cheers us up. Picking the next opponent clears the beaten one, so this is once a win
        CombatPitFighter beaten = attackTarget != null ? entityData.getComponent(attackTarget.entityId, CombatPitFighter.class) : null;
        CreatureMood mood = entityData.getComponent(entityId, CreatureMood.class);
        if (beaten != null && pit.equals(beaten.pit) && isIncapacitated(attackTarget.entityId) && mood != null) {
            entityData.setComponent(entityId, mood.add(CreatureMood.REASON_OTHER,
                    (int) gameSettings.get(Variable.MiscVariable.MiscType.MODIFY_ANGER_OF_COMBAT_PIT_VICTOR).getValue()));
        }

        EntityId nearestEnemy = null;
        float nearestEnemyDistance = Float.MAX_VALUE;
        EntityId nearestOther = null;
        float nearestOtherDistance = Float.MAX_VALUE;
        if (!isAtTopCombatPitLevel(entityId)) {
            for (EntityId entity : entityData.findEntities(new FieldFilter<>(CombatPitFighter.class, "pit", pit), CombatPitFighter.class)) {
                if (!isCombatPitOpponent(entity, pit)) {
                    continue;
                }
                float distance = getDistanceToCreature(entity);
                if (isEnemy(entity)) {
                    if (distance < nearestEnemyDistance) {
                        nearestEnemyDistance = distance;
                        nearestEnemy = entity;
                    }
                } else if (distance < nearestOtherDistance) {
                    nearestOtherDistance = distance;
                    nearestOther = entity;
                }
            }
        }

        EntityId opponent = nearestEnemy != null ? nearestEnemy : nearestOther;
        setAttackTarget(opponent);
        return opponent != null ? creaturesController.createController(opponent) : null;
    }

    private boolean isCombatPitOpponent(EntityId entity, EntityId pit) {
        CombatPitFighter pitFighter = entityData.getComponent(entity, CombatPitFighter.class);
        return !entity.equals(entityId) && pitFighter != null && pit.equals(pitFighter.pit)
                && !isIncapacitated(entity) && !isAtTopCombatPitLevel(entity) && isInSameCombatPit(entity, pit);
    }

    /**
     * A Combat Pit room can have several pits in it, the fighters of one don't
     * get to those of another
     */
    private boolean isInSameCombatPit(EntityId entity, EntityId pit) {
        Vector3f ourPosition = getPosition();
        Vector3f theirPosition = getPosition(entityData, entity);
        return ourPosition != null && theirPosition != null
                && mapController.getRoomController(pit) instanceof CombatPitController pitController
                && pitController.isSameInside(WorldUtils.vectorToPoint(ourPosition), WorldUtils.vectorToPoint(theirPosition));
    }

    /**
     * Creatures at the top level the Combat Pit teaches neither fight nor are
     * fought there
     */
    private boolean isAtTopCombatPitLevel(EntityId entity) {
        CreatureExperience creatureExperience = entityData.getComponent(entity, CreatureExperience.class);
        return creatureExperience != null && creatureExperience.level >= (int) gameSettings.get(Variable.MiscVariable.MiscType.COMBAT_PIT_MAX_EXPERIENCE_LEVEL).getValue();
    }

    /**
     * Finds the enemy creature we sense and can fight, the nearest enemy
     * already attacking us first
     *
     * @param fightersOnly leave the workers out
     * @return the creature, or {@code null} if there is none
     */
    private EntityId getNearestEnemy(boolean fightersOnly) {
        EntityId nearestEnemy = null;
        float nearestDistance = Float.MAX_VALUE;
        EntityId nearestAttacker = null;
        float nearestAttackerDistance = Float.MAX_VALUE;
        for (EntityId entity : getEntitiesInNoticeRange()) {
            if (creaturesController.isValidEntity(entity)
                    && isEnemy(entity)
                    && !(isIncapacitated(entity) || isCaptive(entity) || isInvisible(entity))
                    && !(isFleeing(entity) && isBackingOff() && !isWithinAttackDistance(entity))
                    && !(fightersOnly && creaturesController.createController(entity).isWorker())
                    && isNoticed(entity)
                    && hasRoomForAttacker(entity)
                    && (hasPathToEntity(entity) || isWithinAttackDistance(entity))) {
                float distance = getDistanceToCreature(entity);
                if (distance < nearestDistance) {
                    nearestDistance = distance;
                    nearestEnemy = entity;
                }
                if (distance < nearestAttackerDistance && isAttacking(entity, entityId)) {
                    nearestAttackerDistance = distance;
                    nearestAttacker = entity;
                }
            }
        }

        return nearestAttacker != null ? nearestAttacker : nearestEnemy;
    }

    /**
     * Finds the nearest enemy Dungeon Heart we see and can get next to
     *
     * @param maxDistance the heart needs to be nearer than this
     * @return the heart, or {@code null} if there is none
     */
    private EntityId getNearestEnemyHeart(float maxDistance) {
        EntityId nearestHeart = null;
        float nearestDistance = maxDistance;
        for (EntityId entity : getEntitiesInNoticeRange()) {
            if (DungeonHeartTarget.isDungeonHeart(entityData, entity) && isHeartToAttack(entity)
                    && isHeartInSight(entity) && getHeartAttackTile(entity) != null) {
                float distance = getDistanceToHeart(entity);
                if (distance < nearestDistance) {
                    nearestDistance = distance;
                    nearestHeart = entity;
                }
            }
        }

        return nearestHeart;
    }

    /**
     * Whether we see the centre of the heart. DK II sees it up to the sight
     * distance in a straight line over the map (0x45CB00), with no wall and no
     * door but a Barricade in between (0x4512F0, 0x4511A0). A heart is never
     * heard.
     */
    private boolean isHeartInSight(EntityId heart) {
        Senses senses = entityData.getComponent(entityId, Senses.class);
        if (senses == null) {
            return true; // Only the position lookup limits what it notices
        }
        Vector3f ourPosition = getPosition();
        Vector3f heartPosition = getPosition(entityData, heart);
        float distance = WorldUtils.vector3fToVector2f(ourPosition).distance(WorldUtils.vector3fToVector2f(heartPosition));
        return distance <= senses.distanceCanSee * WorldUtils.TILE_WIDTH
                && entityPositionLookup.hasLineOfSight(heartPosition, ourPosition, door -> !door.blueprint
                && !levelInfo.getLevelData().getDoorById(door.doorId).getFlags().contains(Door.DoorFlag.IS_BARRICADE));
    }

    private float getMeleeRange() {
        return entityData.getComponent(entityId, CreatureMeleeAttack.class).range;
    }

    /**
     * How far the creature reaches a target in melee. DK II adds half the
     * width of a creature target to the melee range (0x45A550) and measures
     * from centre to centre (0x45E8F0).
     *
     * @param target the target
     * @return the reach
     */
    private float getMeleeReach(EntityId target) {
        CreatureComponent creatureComponent = entityData.getComponent(target, CreatureComponent.class);
        if (creatureComponent == null) {
            return getMeleeRange();
        }
        return getMeleeRange() + levelInfo.getLevelData().getCreature(creatureComponent.creatureId).getAttributes().getWidth() / 2;
    }

    private boolean isHeartToAttack(EntityId heart) {
        Health health = entityData.getComponent(heart, Health.class);
        return health != null && health.health > 0 && isEnemy(heart)
                && creature.getFightStyle() != Creature.FightStyle.NON_FIGHTER;
    }

    /**
     * How far the heart's nearest pillar is, the original goes for the pillars
     */
    private float getDistanceToHeart(EntityId heart) {
        Vector3f position = getPosition();
        Vector2f ourPosition = new Vector2f(position.x, position.z);
        return DungeonHeartTarget.getNearestPillar(ourPosition, getHeartTile(heart)).distance(ourPosition);
    }

    private Point getHeartTile(EntityId heart) {
        return WorldUtils.vectorToPoint(getPosition(entityData, heart));
    }

    private Point getHeartAttackTile(EntityId heart) {
        Point ourPosition = getCreatureCoordinates();
        return DungeonHeartTarget.getAttackTile(ourPosition, getHeartTile(heart), getMeleeRange(),
                tile -> tile.equals(ourPosition) || isWalkable(tile) && navigationService.isReachable(ourPosition, tile, this));
    }

    /**
     * A cheap check to save a path search to a wall
     */
    private boolean isWalkable(Point tile) {
        IMapTileInformation mapTile = mapController.getMapData().getTile(tile);
        return mapTile != null && !mapController.getTerrain(mapTile).getFlags().contains(Terrain.TerrainFlag.SOLID);
    }

    /**
     * Tells if a target is out of reach with no way to it. DK II's fight
     * state picks a target again whenever its target is out of reach, and only
     * one it can walk to (0x45F030, 0x45CB00), so such a target is dropped.
     * One already walked to has a way to it.
     *
     * @param entity the target
     * @return true if it can't be hit nor walked to
     */
    private boolean isUnreachable(EntityId entity) {
        return entityData.getComponent(entityId, Navigation.class) == null && !isWithinAttackDistance(entity)
                && !hasPathToEntity(entity);
    }

    private boolean isAttacking(EntityId attacker, EntityId target) {
        AttackTarget attackTarget = entityData.getComponent(attacker, AttackTarget.class);
        return attackTarget != null && target.equals(attackTarget.entityId);
    }

    /**
     * Checks that the target can take one more attacker, we may already be one
     * of them. Like DK II (0x45A9A0), the melee attackers and the ones with
     * attack spells have room for 8 each, and one with spells that finds no
     * room among them fights in melee (0x45A550)
     *
     * @param target the creature we would like to attack
     * @return true if we can join the fight against the target
     */
    private boolean hasRoomForAttacker(EntityId target) {
        int meleeAttackers = 0;
        int rangedAttackers = 0;
        for (EntityId attacker : entityData.findEntities(new FieldFilter<>(AttackTarget.class, "entityId", target), AttackTarget.class)) {
            if (attacker.equals(entityId)) {
                return true;
            }
            if (hasAttackSpell(attacker)) {
                rangedAttackers++;
            } else {
                meleeAttackers++;
            }
        }
        meleeAttackers += Math.max(0, rangedAttackers - CombatRules.MAX_RANGED_ATTACKERS);

        return meleeAttackers < CombatRules.MAX_MELEE_ATTACKERS
                || rangedAttackers < CombatRules.MAX_RANGED_ATTACKERS && hasAttackSpell(entityId);
    }

    private boolean hasAttackSpell(EntityId creature) {
        CreatureSpells creatureSpells = entityData.getComponent(creature, CreatureSpells.class);
        if (creatureSpells != null) {
            for (EntityId creatureSpellEntity : creatureSpells.creatureSpells) {
                CreatureSpell spell = entityData.getComponent(creatureSpellEntity, CreatureSpell.class);
                if (spell != null && levelInfo.getLevelData().getCreatureSpellById(spell.creatureSpellId).getFlags().contains(CreatureSpellFlag.IS_ATTACKING)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Whether we can walk to the creature. DK II picks a creature it notices
     * only when there is a path to it (0x45CB00 through 0x4D0E60).
     */
    private boolean hasPathToEntity(EntityId entity) {
        Point ourPos = WorldUtils.vectorToPoint(getPosition());
        Point theirPos = WorldUtils.vectorToPoint(getPosition(entityData, entity));

        return navigationService.isReachable(ourPos, theirPos, this);
    }

    /**
     * Whether we notice the enemy. DK II sees an enemy nearer than the sight
     * distance with no solid tile in between, and hears one nearer than the
     * hearing distance when the walk there is shorter than that too
     * (0x45B140, 0x45BAD0, 0x45B500). An enemy further away is left alone,
     * even one we could walk to.
     */
    private boolean isNoticed(EntityId entity) {
        Senses senses = entityData.getComponent(entityId, Senses.class);
        if (senses == null) {
            return true; // Only the position lookup limits what it notices
        }
        Vector3f ourPosition = getPosition();
        Vector3f theirPosition = getPosition(entityData, entity);
        if (ourPosition == null || theirPosition == null) {
            return false;
        }
        float distance = ourPosition.distance(theirPosition) / WorldUtils.TILE_WIDTH;
        if (isOfOtherAlignment(entity)) {
            distance *= OTHER_ALIGNMENT_DISTANCE_FACTOR;
        }
        if (distance < senses.distanceCanSee && entityPositionLookup.hasLineOfSight(ourPosition, theirPosition)) {
            return true;
        }
        if (distance >= senses.distanceCanHear) {
            return false;
        }

        // The walk is measured like DK II does it, a diagonal step counts one and a half
        Point ourPos = WorldUtils.vectorToPoint(ourPosition);
        Point theirPos = WorldUtils.vectorToPoint(theirPosition);
        GraphPath<IMapTileInformation> path = ourPos.equals(theirPos) ? null : navigationService.findPath(ourPos, theirPos, this);
        if (path == null) {
            return ourPos.equals(theirPos);
        }
        float walk = 0;
        Point previous = ourPos;
        for (IMapTileInformation tile : path) {
            int dx = Math.abs(tile.getX() - previous.x);
            int dy = Math.abs(tile.getY() - previous.y);
            walk += Math.max(dx, dy) + Math.min(dx, dy) / 2f;
            previous = tile.getLocation();
        }
        return walk < senses.distanceCanHear;
    }

    /**
     * Everything on the tiles within our sight or hearing distance. DK II goes
     * through every enemy creature and measures the straight distance
     * (0x45B140), so this is a square of tiles rather than the sensed area,
     * which only reaches that far in steps along the map axes and misses the
     * diagonals.
     */
    private Collection<EntityId> getEntitiesInNoticeRange() {
        Senses senses = entityData.getComponent(entityId, Senses.class);
        if (senses == null) {
            return entityPositionLookup.getSensedEntities(entityId);
        }
        IMapTileInformation ourTile = entityPositionLookup.getEntityLocation(entityId);
        if (ourTile == null) {
            return Collections.emptyList();
        }
        int range = (int) FastMath.ceil(Math.max(senses.distanceCanSee, senses.distanceCanHear) / OTHER_ALIGNMENT_DISTANCE_FACTOR);
        List<EntityId> entities = new ArrayList<>();
        for (int x = ourTile.getX() - range; x <= ourTile.getX() + range; x++) {
            for (int y = ourTile.getY() - range; y <= ourTile.getY() + range; y++) {
                IMapTileInformation tile = mapController.getMapData().getTile(x, y);
                if (tile != null) {
                    entities.addAll(entityPositionLookup.getEntitiesInLocation(tile));
                }
            }
        }
        entities.remove(entityId);

        return entities;
    }

    /**
     * Whether the other creature is of the alignment we fight. DK II checks
     * the evil flag of the enemy when we are good, otherwise its good flag
     * (0x45B140).
     */
    private boolean isOfOtherAlignment(EntityId entity) {
        CreatureComponent otherCreature = entityData.getComponent(entity, CreatureComponent.class);
        if (otherCreature == null) {
            return false;
        }
        Creature.CreatureFlag otherAlignment = creature.getFlags().contains(Creature.CreatureFlag.IS_GOOD)
                ? Creature.CreatureFlag.IS_EVIL : Creature.CreatureFlag.IS_GOOD;

        return levelInfo.getLevelData().getCreature(otherCreature.creatureId).getFlags().contains(otherAlignment);
    }

    private void setAttackTarget(EntityId entity) {
        if (entity == null) {
            entityData.removeComponent(entityId, AttackTarget.class);
        } else {
            entityData.setComponent(entityId, new AttackTarget(entity, gameTimer.getGameTime(), getCreatureCoordinates(), Double.NaN));
        }
    }

    @Override
    public boolean isWithinAttackDistance(EntityId attackTarget) {
        if (DungeonHeartTarget.isDungeonHeart(entityData, attackTarget)) {
            return DungeonHeartTarget.isInReach(WorldUtils.vector3fToVector2f(getPosition()), getHeartTile(attackTarget), getMeleeRange());
        }
        if (isAtMeleeDistance(attackTarget)) {
            return isInRange(getMeleeReach(attackTarget), attackTarget) && hasFreeLineTo(attackTarget);
        }
        float distanceNeeded = Math.max(getMeleeReach(attackTarget), Math.max(getPreferredAttackDistance(), getPossibleAttackDistance()));

        // With something in between, DK II's creature doesn't attack but walks on to its target until the line to it
        // is free (0x45E8F0, 0x470E30)
        // TODO: currently we move only with a tile precision, so accept attack if on the same tile already
        return isInRange(distanceNeeded, attackTarget) && hasFreeLineTo(attackTarget);
    }

    /**
     * Tells if the target is so near that it is fought in melee, whatever
     * spells are ready. In DK II's target pick a creature that isn't a support
     * fighter takes the melee mode when its enemy is closer than a tile
     * (0x45CB00)
     *
     * @param attackTarget the target
     * @return true if the target is a creature to fight in melee
     */
    private boolean isAtMeleeDistance(EntityId attackTarget) {
        return entityData.getComponent(attackTarget, CreatureComponent.class) != null
                && CombatRules.shouldMelee(true, false, getPlanarDistanceToCreature(attackTarget), creature.getFightStyle());
    }

    /**
     * Gets currently possible maximum attack distance for this creature,
     * includes the cooldowns
     *
     * @return maximum distance can attack at the moment
     */
    private float getPossibleAttackDistance() {
        float distanceNeeded = entityData.getComponent(entityId, CreatureMeleeAttack.class).range;
        for (CreatureSpell attack : getCreatureSpells()) {
            toniarts.openkeeper.tools.convert.map.CreatureSpell spell = levelInfo.getLevelData().getCreatureSpellById(attack.creatureSpellId);
            if (spell.getFlags().contains(CreatureSpellFlag.IS_ATTACKING) && isAttackRecharged(attack)) {
                distanceNeeded = Math.max(distanceNeeded, attack.range);
            }
        }

        return distanceNeeded;
    }

    /**
     * Gets the preferred attack distance from target for this creature's
     * figting style
     *
     * @return preferred attack distance
     */
    private float getPreferredAttackDistance() {
        float distanceNeeded = entityData.getComponent(entityId, CreatureMeleeAttack.class).range; // The melee range, the shortest range
        if (creature.getFightStyle() == Creature.FightStyle.SUPPORT) {

            // Get max distance we can cast all spells, and hopefully stay safe
            Optional<Float> shortestDistance = getShortestAttackSpellDistanceNeeded();
            if (shortestDistance.isPresent()) {
                distanceNeeded = shortestDistance.get();
            }
        }

        return distanceNeeded;
    }

    private Optional<Float> getShortestAttackSpellDistanceNeeded() {
        Float shortestDistance = null;
        for (CreatureSpell attack : getCreatureSpells()) {
            toniarts.openkeeper.tools.convert.map.CreatureSpell spell = levelInfo.getLevelData().getCreatureSpellById(attack.creatureSpellId);
            if (spell.getFlags().contains(CreatureSpellFlag.IS_ATTACKING)) {
                if (shortestDistance == null) {
                    shortestDistance = attack.range;
                } else {
                    shortestDistance = Math.min(shortestDistance, attack.range);
                }
            }
        }

        return Optional.ofNullable(shortestDistance);
    }

    private float getPlanarDistanceToCreature(EntityId target) {
        Position targetPosition = entityData.getComponent(target, Position.class);
        Vector3f ourPosition = getPosition();
        if (targetPosition == null || ourPosition == null) {
            return Float.MAX_VALUE;
        }
        return FastMath.sqrt(FastMath.sqr(ourPosition.x - targetPosition.position.x)
                + FastMath.sqr(ourPosition.z - targetPosition.position.z));
    }

    private boolean isInRange(float range, EntityId target) {
        return range >= getDistanceToCreature(target) || (isStopped() && isAtSameTile(target));
    }

    private List<CreatureSpell> getCreatureSpells() {
        CreatureSpells creatureSpells = entityData.getComponent(entityId, CreatureSpells.class);
        if (creatureSpells == null) {
            return Collections.emptyList();
        }

        List<CreatureSpell> spells = new ArrayList<>(creatureSpells.creatureSpells.size());
        for (EntityId entity : creatureSpells.creatureSpells) {
            spells.add(entityData.getComponent(entity, CreatureSpell.class));
        }

        return spells;
    }

    private boolean isAtSameTile(EntityId attackTarget) {
        return getCreatureCoordinates().equals(getCreatureCoordinates(entityData, attackTarget));
    }

    @Override
    public void stop() {
        // Note that this is the updatable stop, not the creature stop...
    }

    @Override
    public boolean turnToAttackTarget(EntityId attackTarget) {
        if (DungeonHeartTarget.isDungeonHeart(entityData, attackTarget)) {
            return true;
        }
        Position position = entityData.getComponent(entityId, Position.class);
        Vector3f targetPosition = getPosition(entityData, attackTarget);
        if (position == null || targetPosition == null) {
            return true;
        }

        // The original turns a creature by its turn speed every turn and starts an attack only once it faces the target
        // (0x45F030, 0x4B2AE0). The turning rate is in 2048ths of a full circle per second
        float turn = (float) Math.IEEEremainder(-position.rotation - SteeringUtils.calculateVectorToAngle(
                new Vector2(targetPosition.x - position.position.x, targetPosition.z - position.position.z)), FastMath.TWO_PI);
        float maxTurn = SteeringUtils.angularSpeed(creature.getTurningRate(), levelInfo.getLevelData().getGameLevel().getTicksPerSec())
                / levelInfo.getLevelData().getGameLevel().getTicksPerSec();
        if (turn != 0) {
            entityData.setComponent(entityId, new Position(position.rotation + FastMath.clamp(turn, -maxTurn, maxTurn),
                    position.position.clone()));
        }
        return Math.abs(turn) <= maxTurn;
    }

    @Override
    public void executeAttack(EntityId attackTarget) {

        // Like the original, turn to the target first and attack only when there is no turn left (0x45F030)
        if (!faceAttackTarget(attackTarget)) {
            return;
        }

        // TODO: how to apply the damage? Create a component for THIS creature that adds the damage to enemy after the countdown is finished?
        // Always prefer melee if in range
        CreatureMeleeAttack creatureMeleeAttack = entityData.getComponent(entityId, CreatureMeleeAttack.class);
        Optional<CreatureSpell> spellToCast = getPreferredAttackSpell(attackTarget);
        if ((DungeonHeartTarget.isDungeonHeart(entityData, attackTarget)
                ? isWithinAttackDistance(attackTarget) : isInRange(getMeleeReach(attackTarget), attackTarget))
                && CombatRules.shouldMelee(spellToCast.isPresent(), spellToCast.isPresent() && levelInfo.getLevelData().getCreatureSpellById(spellToCast.get().creatureSpellId).getFlags().contains(CreatureSpellFlag.CAST_ONLY_ON_CREATURES) && entityData.getComponent(attackTarget, CreatureComponent.class) == null, getPlanarDistanceToCreature(attackTarget), creature.getFightStyle())) {
            if (isAttackRecharged(creatureMeleeAttack)) {
                swingMelee(attackTarget, creatureMeleeAttack);
                turnOnUs(attackTarget);
            }
        } else {
            spellToCast.ifPresent(attack -> castAttackSpell(attack, attackTarget));
        }
    }

    /**
     * Swings the melee attack at a creature or a door. The hit lands the
     * creature's shot delay into the swing
     *
     * @param attackTarget the target to hit
     * @param creatureMeleeAttack our melee attack, recharged
     */
    private void swingMelee(EntityId attackTarget, CreatureMeleeAttack creatureMeleeAttack) {

        // Half of the swings play the second melee animation, if the first one is flagged for it (0x4B37D0)
        CreatureMeleeAttack swing = new CreatureMeleeAttack(creatureMeleeAttack, gameTimer.getGameTime());
        ArtResource melee = creature.getAnimation(Creature.AnimationType.MELEE_ATTACK);
        swing.swipe = melee != null && melee.getFlags().contains(ArtResource.ArtResourceFlag.RANDOM_SWIPE)
                && creature.getAnimation(Creature.AnimationType.SWIPE) != null && FastMath.rand.nextBoolean();
        entityData.setComponent(entityId, swing);
        stateMachine.changeState(CreatureState.MELEE_ATTACK);

        // The hit lands the creature's shot delay into the swing (0x498E30), counted in whole turns rounded
        // down (0x492320)
        int ticksPerSec = levelInfo.getLevelData().getGameLevel().getTicksPerSec();
        double hitDelay = (int) (creature.getShotDelay() * ticksPerSec) / (double) ticksPerSec;
        entityData.setComponent(entityId, new MeleeHit(attackTarget, gameTimer.getGameTime() + hitDelay));
        releaseMeleeHit();
    }

    /**
     * Casts an attack spell at the target, the spell then needs to recharge
     *
     * @param attack the spell
     * @param attackTarget the target
     */
    private void castAttackSpell(CreatureSpell attack, EntityId attackTarget) {
        CreatureSpells creatureSpells = entityData.getComponent(entityId, CreatureSpells.class);
        for (EntityId creatureSpellEntity : creatureSpells.creatureSpells) {
            CreatureSpell spell = entityData.getComponent(creatureSpellEntity, CreatureSpell.class);
            if (spell.creatureSpellId == attack.creatureSpellId) {
                entityData.setComponent(creatureSpellEntity, new CreatureSpell(attack, gameTimer.getGameTime()));
                break;
            }
        }
        stateMachine.changeState(CreatureState.CAST_SPELL);

        // The shot leaves during the cast, after the spell's shot delay (0x4984D0)
        entityData.setComponent(entityId, new CastShot(attack.creatureSpellId, attackTarget, attack.range,
                gameTimer.getGameTime() + getShotDelay(attack.creatureSpellId)));
        turnOnUs(attackTarget);
    }

    /**
     * The creature we start an attack on turns on us, when it is in a fight
     * and its own target isn't a creature, or is one that others attack too
     * (DK II 0x45AA20, called by 0x45F030 as the attack starts). So one that
     * hits a Dungeon Heart turns on a worker that swings at it. One that backs
     * off or won't fight stays as it is
     *
     * @param victim the target of the attack we start
     */
    private void turnOnUs(EntityId victim) {
        CreatureAi victimAi = entityData.getComponent(victim, CreatureAi.class);
        if (entityData.getComponent(victim, CreatureComponent.class) == null || victimAi == null
                || !FIGHT_STATES.contains(victimAi.getCreatureState()) || victimAi.getCreatureState() == CreatureState.BACK_OFF
                || entityData.getComponent(victim, Peaceful.class) != null) {
            return;
        }
        AttackTarget victimTarget = entityData.getComponent(victim, AttackTarget.class);
        if (victimTarget != null && entityData.getComponent(victimTarget.entityId, CreatureComponent.class) != null
                && (victimTarget.entityId.equals(entityId) || entityData.findEntities(
                        new FieldFilter<>(AttackTarget.class, "entityId", victimTarget.entityId), AttackTarget.class).size() <= 1)) {
            return;
        }
        entityData.setComponent(victim, new AttackTarget(entityId, gameTimer.getGameTime(),
                getCreatureCoordinates(entityData, victim), Double.NaN));
    }

    @Override
    public boolean castSupportSpell() {
        CreatureSpells creatureSpells = entityData.getComponent(entityId, CreatureSpells.class);
        if (creatureSpells == null) {
            return false;
        }

        // Of the spells for our own creatures, the last one that is ready gets its go
        EntityId spellEntity = null;
        for (EntityId creatureSpellEntity : creatureSpells.creatureSpells) {
            CreatureSpell spell = entityData.getComponent(creatureSpellEntity, CreatureSpell.class);
            if (isAttackRecharged(spell) && levelInfo.getLevelData().getCreatureSpellById(spell.creatureSpellId).getFlags().contains(CreatureSpellFlag.CREATURE)) {
                spellEntity = creatureSpellEntity;
            }
        }
        if (spellEntity == null) {
            return false;
        }

        CreatureSpell spell = entityData.getComponent(spellEntity, CreatureSpell.class);
        toniarts.openkeeper.tools.convert.map.CreatureSpell creatureSpell = levelInfo.getLevelData().getCreatureSpellById(spell.creatureSpellId);
        EntityId target = getSupportSpellTarget(spell, creatureSpell);
        if (target == null) {
            return false;
        }

        entityData.setComponent(spellEntity, new CreatureSpell(spell, gameTimer.getGameTime()));
        stateMachine.changeState(CreatureState.CAST_SPELL);

        // Cast like an attack spell, the shot leaves after the spell's shot delay (0x45F030, 0x498870)
        entityData.setComponent(entityId, new CastShot(spell.creatureSpellId, target, spell.range,
                gameTimer.getGameTime() + getShotDelay(spell.creatureSpellId)));

        return true;
    }

    /**
     * Gets the creature to cast a spell for our own creatures on. A spell for
     * the caster itself needs the caster to fight. The others go to the nearest
     * of our fighters in the spell's range that has less than a quarter of its
     * health left, and that can be the caster too
     *
     * @param spell the spell we have
     * @param creatureSpell the spell's data
     * @return the creature to cast on, or {@code null} if nobody needs it
     */
    private EntityId getSupportSpellTarget(CreatureSpell spell, toniarts.openkeeper.tools.convert.map.CreatureSpell creatureSpell) {
        if (creatureSpell.getFlags().contains(CreatureSpellFlag.CAST_ON_SELF)) {
            return isFighting(entityId) && isSupportSpellNeeded(entityId, creatureSpell) ? entityId : null;
        }
        if (isSupportSpellTarget(entityId, creatureSpell)) {
            return entityId;
        }

        EntityId nearestTarget = null;
        float nearestDistance = Float.MAX_VALUE;
        for (EntityId entity : entityPositionLookup.getSensedEntities(entityId)) {
            float distance = getDistanceToCreature(entity);
            if (distance < nearestDistance && distance <= spell.range && isSupportSpellTarget(entity, creatureSpell)) {
                nearestDistance = distance;
                nearestTarget = entity;
            }
        }

        return nearestTarget;
    }

    private boolean isSupportSpellTarget(EntityId entity, toniarts.openkeeper.tools.convert.map.CreatureSpell creatureSpell) {
        Health health = entityData.getComponent(entity, Health.class);
        Owner owner = entityData.getComponent(entity, Owner.class);

        return health != null && owner != null && owner.ownerId == getOwnerId() && health.health < health.maxHealth / 4
                && isFighting(entity) && !isIncapacitated(entity) && !isCaptive(entity) && isSupportSpellNeeded(entity, creatureSpell);
    }

    private boolean isFighting(EntityId entity) {
        CreatureAi creatureAi = entityData.getComponent(entity, CreatureAi.class);
        if (creatureAi == null) {
            return false;
        }
        CreatureState state = creatureAi.getCreatureState();

        return state == CreatureState.FIGHT || state == CreatureState.MELEE_ATTACK || state == CreatureState.CAST_SPELL;
    }

    private boolean isInvisible(EntityId entity) {
        return entityData.getComponent(entity, Invisible.class) != null;
    }

    /**
     * The spell's own condition on the creature it would be cast on
     *
     * @param entity the creature to cast on
     * @param creatureSpell the spell's data
     * @return true if the spell is of use to the creature
     */
    private boolean isSupportSpellNeeded(EntityId entity, toniarts.openkeeper.tools.convert.map.CreatureSpell creatureSpell) {
        Health health = entityData.getComponent(entity, Health.class);

        return switch (creatureSpell.getAlternativeShot()) {
            case HEAL ->
                health != null && health.health < health.maxHealth / 2;
            case ARMOUR ->
                isFighting(entity) && entityData.getComponent(entity, Armour.class) == null;
            case INVULNERABLE ->
                isFighting(entity) && entityData.getComponent(entity, Invulnerable.class) == null;
            case INVISIBLE ->
                isFighting(entity) && !isInvisible(entity);
            default ->
                false; // TODO: haste has no effect yet
        };
    }

    @Override
    public void releaseMeleeHit() {
        MeleeHit meleeHit = entityData.getComponent(entityId, MeleeHit.class);
        if (meleeHit == null || gameTimer.getGameTime() < meleeHit.hitTime) {
            return;
        }

        entityData.removeComponent(entityId, MeleeHit.class);

        // The hit lands even if the target has stepped away, as long as it is still on the map
        if (entityData.getComponent(meleeHit.target, Position.class) != null) {
            dealMeleeDamage(meleeHit.target, getMeleeDamageTaken(meleeHit.target, getCombatPitDamage(meleeHit.target,
                    entityData.getComponent(entityId, CreatureMeleeAttack.class).damage)));
        }
    }

    @Override
    public void releaseCastShot() {
        CastShot castShot = entityData.getComponent(entityId, CastShot.class);
        if (castShot == null || gameTimer.getGameTime() < castShot.releaseTime) {
            return;
        }

        entityData.removeComponent(entityId, CastShot.class);

        // TODO: What is the alternative shot all about?
        toniarts.openkeeper.tools.convert.map.CreatureSpell creatureSpell = levelInfo.getLevelData().getCreatureSpellById(castShot.creatureSpellId);

        // A shot that flies, cast on its own caster, hits it at once: it starts on the caster, the only thing such a
        // shot hits (0x451570). An instant shot, like Heal, is fired like any other
        boolean flyingOnCaster = entityId.equals(castShot.target)
                && levelInfo.getLevelData().getShotById(creatureSpell.getShotTypeId()).getSpeed() > 0;
        Vector3f shotPosition = flyingOnCaster ? getPosition() : getShotPosition(castShot.creatureSpellId, getPosition(entityData, castShot.target));
        if (flyingOnCaster || !shotsController.fireShot(creatureSpell.getShotTypeId(), creatureSpell.getShotData1(), creatureSpell.getShotData2(),
                getOwnerId(), shotPosition, castShot.target, entityId, castShot.range)) {
            shotPosition = getPosition();
            shotsController.createShot(creatureSpell.getShotTypeId(), creatureSpell.getShotData1(), creatureSpell.getShotData2(), getOwnerId(), shotPosition, castShot.target, entityId);

            // TODO: Of course not like that, the shot is created and it does what it does
            // Set the damage, a spell for our own creatures does them none, a shot that makes things has the thing in
            // its value
            if (!creatureSpell.getFlags().contains(CreatureSpellFlag.CREATURE)
                    && levelInfo.getLevelData().getShotById(creatureSpell.getShotTypeId()).getAttackCategory() != Shot.AttackCategory.GENERATION
                    && creatureSpell.getFlags().contains(CreatureSpellFlag.IS_ATTACKING)) {
                setDamage(castShot.target, creatureSpell.getShotData1());
            }
        }
        if (creatureSpell.getSoundEvent() > 0) {
            gameEventService.emit(GameEventType.SHOT_LAUNCH, ThingFlag.CREATURE_SPELL, castShot.creatureSpellId, shotPosition);
        }
    }

    @Override
    public boolean hasPendingMeleeHit() {
        return entityData.getComponent(entityId, MeleeHit.class) != null;
    }

    @Override
    public void cancelMeleeHit() {
        entityData.removeComponent(entityId, MeleeHit.class);
    }

    @Override
    public void cancelCastShot() {
        entityData.removeComponent(entityId, CastShot.class);
    }

    /**
     * How long into the cast the shot leaves. It leaves at the end of the cast
     * at the latest, so that a cast always fires. A possessed creature's shot
     * leaves at once (0x4984D0).
     *
     * @param creatureSpellId the spell cast
     * @return the time from the start of the cast
     */
    private double getShotDelay(short creatureSpellId) {
        if (entityData.getComponent(entityId, Possessed.class) != null) {
            return 0;
        }

        double castTime = getAnimationTime(creature, Creature.AnimationType.CAST_SPELL);
        for (Creature.Spell spell : creature.getSpells()) {
            if (spell.getCreatureSpellId() == creatureSpellId) {
                return Math.min(spell.getShotDelay(), castTime);
            }
        }

        return 0;
    }

    /**
     * Gets the damage our melee hit does to the target
     *
     * @param attackTarget the target we hit
     * @param damage the damage of our melee attack
     * @return the damage the target takes
     */
    private int getMeleeDamageTaken(EntityId attackTarget, int damage) {
        CreatureComponent targetCreature = entityData.getComponent(attackTarget, CreatureComponent.class);
        if (targetCreature != null && !CombatRules.canBeHurtBy(creature.getFlags(),
                levelInfo.getLevelData().getCreature(targetCreature.creatureId).getFlags())) {
            return 0;
        }

        // Only creatures take the bonus for a hit from behind, doors and objects are hit as they are (0x498E30)
        Position targetPosition = entityData.getComponent(attackTarget, Position.class);
        Vector3f ourPosition = getPosition();
        if (targetCreature != null && targetPosition != null && ourPosition != null) {
            damage = CombatRules.addRearAttackBonus(damage, ourPosition, targetPosition.position, targetPosition.rotation);
        }

        return damage;
    }

    /**
     * Hits the target with our melee attack, which then needs to recharge
     *
     * @param attackTarget the target we hit
     * @param creatureMeleeAttack our melee attack
     * @param damage the damage to deal
     */
    private void hitWithMelee(EntityId attackTarget, CreatureMeleeAttack creatureMeleeAttack, int damage) {
        entityData.setComponent(entityId, new CreatureMeleeAttack(creatureMeleeAttack, gameTimer.getGameTime()));
        dealMeleeDamage(attackTarget, damage);
    }

    /**
     * Deals the damage of a melee hit to the target
     *
     * @param attackTarget the target we hit
     * @param damage the damage to deal
     */
    private void dealMeleeDamage(EntityId attackTarget, int damage) {
        if (damage > 0) {
            setDamage(attackTarget, damage);
        }
        gameEventService.emitAt(GameEventType.MELEE_HIT, ThingFlag.CREATURE, creature.getCreatureId(), attackTarget, getPosition());
        showMeleeHit(attackTarget);
    }

    /**
     * Shows the effects of our melee hit at our strike point, or on the target when our model has no strike point
     * (0x498E30). Every blade, blunt, body and scythe hit makes the physical hit effect, and a blade or scythe on
     * metal also makes sparks (0x4998A0, with its table at 0x69DA38). The other attack types show nothing. Blood
     * drips from the Horned Reaper's scythe tip after each hit on a creature: DK II has the point and the effect in
     * its data but never starts it.
     *
     * @param attackTarget the target we hit
     */
    private void showMeleeHit(EntityId attackTarget) {
        Creature.AttackType attackType = creature.getMeleeAttackType();
        boolean blade = attackType == Creature.AttackType.MELEE_BLADE || attackType == Creature.AttackType.MELEE_SCYTHE;
        Vector3f targetPosition = getPosition(entityData, attackTarget);
        if (targetPosition == null || !blade && attackType != Creature.AttackType.MELEE_BLUNT
                && attackType != Creature.AttackType.MELEE_BODY) {
            return;
        }

        float yaw = entityData.getComponent(entityId, Position.class).rotation;
        gameEventService.emitEffect(PHYSICAL_HIT_EFFECT_ID, entityId, STRIKE_POINT, targetPosition, yaw);
        Material material = getMaterial(attackTarget);
        if (blade && (material == Material.METAL1 || material == Material.METAL2)) {
            gameEventService.emitEffect(SPARK_SHOWER_EFFECT_ID, entityId, STRIKE_POINT, targetPosition, yaw);
        }
        if (creature.getFlags().contains(Creature.CreatureFlag.IS_HORNY)
                && entityData.getComponent(attackTarget, CreatureComponent.class) != null) {
            gameEventService.emitEffect(BLOOD_DRIP_EFFECT_ID, entityId, ControlPointType.SCYTHE_TIP.getFirstId(),
                    targetPosition, yaw);
        }
    }

    private Material getMaterial(EntityId entity) {
        var kwdFile = levelInfo.getLevelData();
        CreatureComponent creatureComponent = entityData.getComponent(entity, CreatureComponent.class);
        if (creatureComponent != null) {
            return kwdFile.getCreature(creatureComponent.creatureId).getMaterial();
        }
        DoorComponent door = entityData.getComponent(entity, DoorComponent.class);
        if (door != null) {
            return kwdFile.getDoorById(door.doorId).getMaterial();
        }
        TrapComponent trap = entityData.getComponent(entity, TrapComponent.class);
        if (trap != null) {
            return kwdFile.getTrapById(trap.trapId).getMaterial();
        }
        ObjectComponent object = entityData.getComponent(entity, ObjectComponent.class);
        return object != null ? kwdFile.getObject(object.objectId).getMaterial() : Material.NONE;
    }

    private float getFirstPersonRechargeModifyPercentage() {
        Variable.MiscVariable modify = gameSettings.get(Variable.MiscVariable.MiscType.FIRST_PERSON_RECHARGE_MODIFY_PERCENTAGE);
        return modify != null ? modify.getValue() : 100;
    }

    /**
     * Gets what a stat is in first person, as a percentage of the normal
     *
     * @param statType the stat
     * @return 100 plus the stat increase, 100 if there is none
     */
    private int getFirstPersonPercentage(Variable.CreatureStats.StatType statType) {
        Variable.CreatureFirstPerson stat = levelInfo.getLevelData().getCreatureFirstPersonStats().get(statType);
        return 100 + (stat != null ? stat.getValue() : 0);
    }

    /**
     * Where the creature's shot starts. The spell's shot offset is in front of
     * the creature and above its feet (0x4984D0), the creature faces the
     * target when it fires.
     *
     * @param creatureSpellId the spell fired
     * @param targetPosition where the shot is aimed at
     * @return the start of the shot
     */
    private Vector3f getShotPosition(short creatureSpellId, Vector3f targetPosition) {
        Vector3f position = getPosition();
        Vector3f result = new Vector3f(position);
        for (Creature.Spell spell : creature.getSpells()) {
            if (spell.getCreatureSpellId() != creatureSpellId) {
                continue;
            }

            Vector3f forward = targetPosition != null ? targetPosition.subtract(position).setY(0) : Vector3f.ZERO;
            if (forward.lengthSquared() > 0) {
                result.addLocal(forward.normalizeLocal().multLocal(-spell.getShotOffset().y));
            }
            result.y += spell.getShotOffset().z;
            break;
        }

        return result;
    }

    /**
     * Gets preferred attack creature spell that is available to cast to the
     * target
     *
     * @param attackTarget target to attack
     * @return creature spell to cast on the unsuspecting victim
     */
    private Optional<CreatureSpell> getPreferredAttackSpell(EntityId attackTarget) {
        List<CreatureSpell> creatureSpells = getCreatureSpells();
        if (creatureSpells.isEmpty()) {
            return Optional.empty();
        }

        // Of the attack spells that are ready, the one that was ready first
        return creatureSpells
                .stream()
                .filter(creatureSpell -> isAttackRecharged(creatureSpell) && isInRange(creatureSpell.range, attackTarget) && levelInfo.getLevelData().getCreatureSpellById(creatureSpell.creatureSpellId).getFlags().contains(CreatureSpellFlag.IS_ATTACKING))
                .min(READY_FIRST);
    }

    /**
     * Fighters in the Combat Pit hit by the melee damage modifier percentage
     * (normal damage at 100) and take only a part of the damage
     *
     * @param attackTarget the target we hit
     * @param damage the damage of our hit
     * @return the damage the target takes
     */
    private int getCombatPitDamage(EntityId attackTarget, int damage) {
        if (isCombatPitFighter()) {
            damage = damage * (int) gameSettings.get(Variable.MiscVariable.MiscType.COMBAT_PIT_MELEE_DAMAGE_MODIFIER_PERCENTAGE).getValue() / 100;
        }
        if (entityData.getComponent(attackTarget, CombatPitFighter.class) != null) {
            damage = damage * (int) gameSettings.get(Variable.MiscVariable.MiscType.PIT_PERCENTAGE_DAMAGE_TAKEN_OF_NORMAL_COMBAT).getValue() / 100;
        }

        return damage;
    }

    @Override
    public boolean hasRangedAttackReady() {
        return getCreatureSpells().stream().anyMatch(creatureSpell -> isAttackRecharged(creatureSpell)
                && levelInfo.getLevelData().getCreatureSpellById(creatureSpell.creatureSpellId).getFlags().contains(CreatureSpellFlag.IS_ATTACKING));
    }

    @Override
    public boolean hasTrainingBlowLanded() {
        TrainingBlow blow = entityData.getComponent(entityId, TrainingBlow.class);
        return blow != null && blow.nextBlowTime == TrainingBlow.LANDED;
    }

    @Override
    public void castTrainingShot(EntityId target) {
        CreatureSpells creatureSpells = entityData.getComponent(entityId, CreatureSpells.class);
        if (creatureSpells == null) {
            return;
        }
        for (EntityId creatureSpellEntity : creatureSpells.creatureSpells) {
            CreatureSpell spell = entityData.getComponent(creatureSpellEntity, CreatureSpell.class);
            toniarts.openkeeper.tools.convert.map.CreatureSpell creatureSpell = levelInfo.getLevelData().getCreatureSpellById(spell.creatureSpellId);
            if (isAttackRecharged(spell) && creatureSpell.getFlags().contains(CreatureSpellFlag.IS_ATTACKING)) {
                entityData.setComponent(creatureSpellEntity, new CreatureSpell(spell, gameTimer.getGameTime()));
                shotsController.createShot(creatureSpell.getShotTypeId(), creatureSpell.getShotData1(), creatureSpell.getShotData2(), getOwnerId(), getPosition(), target, entityId);
                return;
            }
        }
    }

    private boolean isAttackRecharged(Attack attack) {

        // The recharge is divided by the creature's work modifier, which is 0.8 for every creature, and the attack is
        // ready only once that much time has fully passed (0x48C9B0 melee, 0x48C800 spells)
        return attack.attactStartTime == null || attack.attactStartTime + attack.rechargeTime / ATTACK_WORK_MODIFIER < gameTimer.getGameTime();
    }

    @Override
    public void navigateToAttackTarget(EntityId attackTarget) {
        if (DungeonHeartTarget.isDungeonHeart(entityData, attackTarget)) {
            navigateToHeart(attackTarget);
            return;
        }
        Vector3f targetPosition = getPosition(entityData, attackTarget);
        if (targetPosition != null) {

            // Check if we are already going there
            Point destination = WorldUtils.vectorToPoint(targetPosition);
            Navigation currentNavigation = entityData.getComponent(entityId, Navigation.class);
            if (currentNavigation != null && currentNavigation.target.equals(destination)) {
                return;
            }

            // The original's chase walks to the spot the target stands on, also on our own tile (0x471D10)
            createNavigation(getCreatureCoordinates(), destination, null, new Vector2f(targetPosition.x, targetPosition.z));
        }
    }

    /**
     * Turns the creature on the spot to face the target it attacks, for a heart
     * the pillar it hits, the nearest one, as the original does (0x45CB00,
     * 0x4B2AE0). Like the original, it faces from where it stands to where the
     * target stands. Facing is steered through a navigation that only has the
     * tile to face from, and it is only made when the creature isn't already
     * facing the target.
     *
     * @param attackTarget the target being attacked
     * @return true if the creature already faces the target
     */
    private boolean faceAttackTarget(EntityId attackTarget) {
        Position position = entityData.getComponent(entityId, Position.class);
        Vector3f targetPosition = getPosition(entityData, attackTarget);
        if (targetPosition == null) {
            return true;
        }
        Vector2f standing = WorldUtils.vector3fToVector2f(position.position);
        Vector2f toTarget = (DungeonHeartTarget.isDungeonHeart(entityData, attackTarget)
                ? DungeonHeartTarget.getNearestPillar(standing, getHeartTile(attackTarget))
                : WorldUtils.vector3fToVector2f(targetPosition)).subtractLocal(standing);
        if (toTarget.lengthSquared() < FastMath.ZERO_TOLERANCE) {
            return true; // Right on top of it, there is no way to turn to
        }
        double turn = Math.IEEEremainder(-position.rotation - SteeringUtils.calculateVectorToAngle(
                new Vector2(toTarget.x, toTarget.y)), 2 * Math.PI);
        if (Math.abs(turn) <= FACING_TOLERANCE) {
            return true;
        }

        // The steering faces from the centre of a tile to the centre of another, the creature is often on the
        // target's own tile. A tile far along the way to the target gives that way to within a degree or so.
        Point tile = getCreatureCoordinates();
        toTarget.normalizeLocal().multLocal(FACE_DISTANCE);
        entityData.setComponent(entityId, new Navigation(tile,
                new Point(tile.x + Math.round(toTarget.x), tile.y + Math.round(toTarget.y)), new ArrayList<>()));
        return false;
    }

    private void navigateToHeart(EntityId heart) {
        Point heartTile = getHeartTile(heart);
        Navigation currentNavigation = entityData.getComponent(entityId, Navigation.class);
        if (currentNavigation != null
                && DungeonHeartTarget.isInReach(WorldUtils.pointToVector2f(currentNavigation.target), heartTile, getMeleeRange())) {
            return;
        }

        Point attackTile = getHeartAttackTile(heart);
        if (attackTile == null) {

            // Walled off, pick something else to do
            setAttackTarget(null);
        } else {

            // The original walks at the pillar itself until it is in reach (0x471D10, 0x470E30)
            createNavigation(getCreatureCoordinates(), attackTile, heartTile,
                    DungeonHeartTarget.getNearestPillar(WorldUtils.pointToVector2f(attackTile), heartTile));
        }
    }

    @Override
    public ICreatureController getFollowTarget() {
        FollowTarget followTarget = entityData.getComponent(entityId, FollowTarget.class);
        if (followTarget != null && entityData.getComponent(followTarget.entityId, Position.class) != null) {
            return creaturesController.createController(followTarget.entityId);
        }
        return null;
    }

    @Override
    public boolean shouldNavigateToFollowTarget() {
        return (isStopped() && getDistanceToCreature(getFollowTarget().getEntityId()) > 1.5f) || (getDistanceToCreature(getFollowTarget().getEntityId()) > 2.5f);
    }

    @Override
    public boolean answerCallToArms(EntityId banner) {
        Position bannerPosition = entityData.getComponent(banner, Position.class);
        if (bannerPosition == null) {
            return false;
        }
        Point destination = getCallToArmsTile(WorldUtils.vectorToPoint(bannerPosition.position));
        GraphPath<IMapTileInformation> path = navigationService.findPath(getCreatureCoordinates(), destination, this);
        if (path == null) {
            return false;
        }

        stateMachine.changeState(CreatureState.CALL_TO_ARMS);
        setFollowTarget(banner);
        entityData.setComponent(entityId, new Navigation(destination, null, SteeringUtils.pathToList(path)));
        return true;
    }

    @Override
    public boolean answerHeartCall(Vector2f enemyPosition) {
        Health health = entityData.getComponent(entityId, Health.class);
        if (entityData.getComponent(entityId, CreatureAi.class) == null
                || !(stateMachine.isInState(CreatureState.IDLE) || stateMachine.isInState(CreatureState.WORK)
                || stateMachine.isInState(CreatureState.EATING))
                || isIncapacitated()
                || creature.getFlags().contains(Creature.CreatureFlag.IS_HORNY)
                || entityData.getComponent(entityId, Peaceful.class) != null
                || health.health <= health.maxHealth / 4
                || CreatureMoodSystem.isHeldByCallToArms(entityData, entityId)) {
            return false;
        }
        Point enemyTile = WorldUtils.vectorToPoint(enemyPosition);
        if (navigationService.findPath(getCreatureCoordinates(), enemyTile, this) == null) {
            return false;
        }

        stateMachine.changeState(CreatureState.HEART_CALL);
        entityData.setComponent(entityId, new GuardCall(getOwnerId(), enemyTile, null, 0));
        createNavigation(getCreatureCoordinates(), enemyTile, null, enemyPosition);
        return true;
    }

    @Override
    public boolean heedCallToArms() {
        FollowTarget followTarget = entityData.getComponent(entityId, FollowTarget.class);
        if (followTarget == null || entityData.getComponent(followTarget.entityId, CallToArms.class) == null) {
            return false;
        }

        // Wait while the keeper carries the banner
        Position bannerPosition = entityData.getComponent(followTarget.entityId, Position.class);
        if (bannerPosition == null || shouldFleeOrAttack()) {
            return true;
        }
        if (!isStopped()) {
            return true;
        }

        // Go to the banner, or mill about it when there
        Point banner = WorldUtils.vectorToPoint(bannerPosition.position);
        Point ourPosition = getCreatureCoordinates();
        if (Math.max(Math.abs(ourPosition.x - banner.x), Math.abs(ourPosition.y - banner.y)) > 2) {
            if (createNavigation(ourPosition, getCallToArmsTile(banner), null)) {
                gameEventService.emitToPlayer(GameEventType.CALL_TO_ARMS_UNREACHABLE, getOwnerId());
                return false;
            }
        } else {
            navigateToRandomPointAroundTarget(followTarget.entityId, 2);
        }
        return true;
    }

    /**
     * The tile to make for at a Call to Arms banner: its own, or the nearest
     * tile of its room a creature can stand on. In DK II the middle of the
     * Dungeon Heart, where the computer player puts its flag, can be walked
     * on
     */
    private Point getCallToArmsTile(Point banner) {
        IRoomController room = mapController.getRoomControllerByCoordinates(banner);
        Point tile = room != null ? room.getAccessibleTile(banner) : null;
        return tile != null ? tile : banner;
    }

    /**
     * While its keeper has a Call to Arms banner up, a creature only starts a
     * fight near the banner
     *
     * @return true if we may start a fight here
     */
    private boolean isNearCallToArms() {
        Vector3f ourPosition = getPosition();
        if (ourPosition == null) {
            return true;
        }
        // Not filtered by the owner field: that would go through the owner of every entity, map tiles included
        short ownerId = getOwnerId();
        for (EntityId banner : entityData.findEntities(null, CallToArms.class)) {
            CallToArms callToArms = entityData.getComponent(banner, CallToArms.class);
            Position bannerPosition = entityData.getComponent(banner, Position.class);
            Owner owner = entityData.getComponent(banner, Owner.class);
            if (callToArms != null && callToArms.isUp() && bannerPosition != null && owner != null && owner.ownerId == ownerId
                    && bannerPosition.position.distance(ourPosition) > gameSettings.get(Variable.MiscVariable.MiscType.CALL_TO_ARMS_FIGHT_DISTANCE_TILES).getValue() * WorldUtils.TILE_WIDTH) {
                return false;
            }
        }
        return true;
    }

    @Override
    public Task getAssignedTask() {
        TaskComponent taskComponent = entityData.getComponent(entityId, TaskComponent.class);
        if (taskComponent != null) {
            return taskManager.getTaskById(taskComponent.taskId);
        }
        return null;
    }

    @Override
    public float getDistanceToCreature(EntityId target) {

        // FIXME: now just direct distance, should be perhaps real distance that the creature needs to traverse to reach the target
        Position targetPosition = entityData.getComponent(target, Position.class);
        Vector3f ourPosition = getPosition();
        if (targetPosition == null || ourPosition == null) {
            return Float.MAX_VALUE;
        }
        return ourPosition.distance(targetPosition.position);
    }

    @Override
    public void navigateToRandomPointAroundTarget(EntityId target, int radius) {
        Position targetPosition = entityData.getComponent(target, Position.class);
        if (targetPosition != null) {

            // To keep up with the target, see if it has a target it is navigating to
            Point destination;
            Navigation targetNavigation = entityData.getComponent(target, Navigation.class);
            if (targetNavigation != null) {
                destination = targetNavigation.target;
            } else {
                destination = WorldUtils.vectorToPoint(targetPosition.position);
            }

            Point p = navigationService.findRandomAccessibleTile(destination, radius, this);
            Point ourPosition = getCreatureCoordinates();
            if (p != null && p != ourPosition) {
                createNavigation(ourPosition, p, null);
            }
        }
    }

    @Override
    public void setFollowTarget(EntityId target) {
        entityData.setComponent(entityId, new FollowTarget(target));
    }

    @Override
    public void resetFollowTarget() {
        entityData.removeComponent(entityId, FollowTarget.class);
    }

    @Override
    public boolean reportThreat() {
        AttackTarget attackTarget = entityData.getComponent(entityId, AttackTarget.class);
        return attackTarget != null && tryReportingThreat(attackTarget.entityId);
    }

    // Before withdrawing, a scout can take word of the attack to a Guard Room (DK II 0x460975, 0x4752B0).
    private boolean tryReportingThreat(EntityId attacker) {
        Variable.MiscVariable range = gameSettings.get(Variable.MiscVariable.MiscType.GUARD_ROOM_REPORTING_DISTANCE_TILES);
        if (range == null || creature.getJobClass() != Creature.JobClass.SCOUT
                || CreatureMoodSystem.isHeldByCallToArms(entityData, entityId)
                || entityData.getComponent(attacker, CreatureComponent.class) == null
                || !isThreat(attacker) || levelInfo.getPlayer(getOwnerId()).isDestroyed()) {
            return false;
        }
        Vector3f position = getPosition(entityData, attacker);
        if (position == null) {
            return false;
        }
        Point threat = WorldUtils.vectorToPoint(position);
        IRoomController nearest = null;
        double distance = Double.MAX_VALUE;
        for (IRoomController room : mapController.getRoomsByFunction(AbstractRoomController.ObjectType.GUARD, getOwnerId())) {
            if (room.isDestroyed() || room.getRoomInstance().getCoordinates().stream().noneMatch(tile ->
                    Math.abs(tile.x - threat.x) < range.getValue() && Math.abs(tile.y - threat.y) < range.getValue())) {
                continue;
            }
            double candidate = room.getRoomInstance().getReferenceTile().distance(threat);
            if (candidate < distance) {
                nearest = room;
                distance = candidate;
            }
        }
        if (nearest == null || nearest.getRoomInstance().hasCoordinate(getCreatureCoordinates())) {
            return false;
        }
        for (EntityId other : entityData.findEntities(null, GuardCall.class, Navigation.class)) {
            GuardCall call = entityData.getComponent(other, GuardCall.class);
            if (call.ownerId == getOwnerId() && call.threat.distance(threat) < 5) {
                return false;
            }
        }
        int strength = reinforcementStrength(entityData.getComponent(attacker, Owner.class).ownerId);
        return strength >= 0 && goOnGuardCall(nearest.getRoomInstance().getReferenceTile(),
                new GuardCall(getOwnerId(), threat, nearest.getEntityId(), strength));
    }

    // Count both sides within five tiles of the scout (0x4FAC40). Negative means we need no help.
    private int reinforcementStrength(short enemy) {
        Point center = getCreatureCoordinates();
        int ours = 0;
        int theirs = 0;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -4; dy <= 4; dy++) {
                if (dx * dx + dy * dy >= 25) {
                    continue;
                }
                for (EntityId id : entityPositionLookup.getEntitiesInLocation(center.x + dx, center.y + dy)) {
                    Owner owner = entityData.getComponent(id, Owner.class);
                    if (owner == null || entityData.getComponent(id, CreatureComponent.class) == null || !isThreat(id)) {
                        continue;
                    }
                    if (owner.ownerId == enemy) {
                        theirs += getThreat(id);
                    } else if (owner.ownerId == getOwnerId()) {
                        ours += getThreat(id);
                    }
                }
            }
        }
        return theirs == 0 ? -1 : (theirs - 3 * ours / 4) * 3 / 2;
    }

    @Override
    public boolean goOnGuardCall(Point destination, GuardCall call) {
        if (navigationService.findPath(getCreatureCoordinates(), destination, this) == null) {
            return false;
        }

        stateMachine.changeState(CreatureState.GUARD_CALL);
        setMovementSpeed(true);
        entityData.setComponent(entityId, call);
        createNavigation(getCreatureCoordinates(), destination, null);
        return true;
    }

    @Override
    public void clearGuardCall() {
        entityData.removeComponent(entityId, GuardCall.class);
        stopCreature();
        setMovementSpeed(false);
    }

    @Override
    public void updateGuardCall() {
        GuardCall call = entityData.getComponent(entityId, GuardCall.class);
        if (call == null || call.ownerId != getOwnerId() || isIncapacitated()
                || entityData.getComponent(entityId, Possessed.class) != null || levelInfo.getPlayer(call.ownerId).isDestroyed()) {
            stateMachine.changeState(CreatureState.IDLE);
            return;
        }
        if (call.room == null) {
            // A responding guard can engage an enemy before reaching the reported tile.
            if (!shouldFleeOrAttack() && isStopped()) {
                stateMachine.changeState(CreatureState.IDLE);
            }
            return;
        }

        IRoomController room = mapController.getRoomController(call.room);
        if (room != null && !room.isDestroyed() && room.getOwnerId() == call.ownerId
                && room.hasObjectControl(AbstractRoomController.ObjectType.GUARD)) {
            if (!isStopped()) {
                return;
            }
            if (room.getRoomInstance().hasCoordinate(getCreatureCoordinates())) {
                dispatchGuards(call);
                // DK II plays 762 here even when there were no guards to send (0x475927).
                fireEvent(GameEventType.CREATURE_REPORTED_THREAT, getCreatureCoordinates());
                if (creature.getCreatureId() == levelInfo.getLevelData().getImp().getCreatureId()) {
                    stateMachine.changeState(CreatureState.BLOWING_HORN);
                    return;
                }
            }
        }
        stateMachine.changeState(CreatureState.IDLE);
    }

    private void dispatchGuards(GuardCall call) {
        int needed = call.strength;
        for (EntityId id : entityData.findEntities(new FieldFilter<>(Stored.class, "room", call.room),
                Stored.class, CreatureComponent.class, CreatureAi.class, Health.class, Position.class, Owner.class)) {
            if (needed <= 0) {
                break;
            }
            Health health = entityData.getComponent(id, Health.class);
            CreatureMood mood = entityData.getComponent(id, CreatureMood.class);
            if (entityData.getComponent(id, Stored.class).objectType != AbstractRoomController.ObjectType.GUARD
                    || entityData.getComponent(id, Owner.class).ownerId != call.ownerId || !isThreat(id)
                    || health.health <= health.maxHealth / 4 || (mood != null && mood.getMaximum() > 32767)
                    || isFighting(id) || entityData.getComponent(id, Possessed.class) != null) {
                continue;
            }
            ICreatureController guard = creaturesController.createController(id);
            if (!guard.isWorker() && guard.getCreature().getFightStyle() != Creature.FightStyle.NON_FIGHTER
                    && !guard.getCreature().getFlags().contains(Creature.CreatureFlag.IS_HORNY)
                    && guard.goOnGuardCall(call.threat, new GuardCall(call.ownerId, call.threat, null, 0))) {
                needed -= getThreat(id);
            }
        }
    }

    @Override
    public boolean flee() {
        return flee(isWorker() ? targetingEnemyFighter() : null);
    }

    private boolean flee(EntityId attacker) {
        // A keeper's creature withdraws from a fight to its home (DK II 0x4611D0). Finding nowhere to go, it doesn't
        // withdraw at all, and the fight or work it was in goes on, as it does when 0x4611D0 returns 0
        if (getOwnerId() >= Player.KEEPER1_ID) {
            if (attacker != null && !stateMachine.isInState(CreatureState.FLEE) && tryReportingThreat(attacker)) {
                return true;
            }
            Point home = findWithdrawalTile();
            if (home == null) {
                return false;
            }
            changeToFlee();
            createNavigation(getCreatureCoordinates(), home, null);
            rememberWhereWeWithdrewFrom();
            return true;
        }

        changeToFlee();
        Point threat = findThreatLocation();
        if (threat != null) {
            fleeFrom(threat);
            return true;
        }

        // Nothing to run from, just go to the dungeon heart or random tiles
        Keeper keeper = levelInfo.getPlayer(getOwnerId());
        if (keeper != null && keeper.getDungeonHeartLocation() != null) {
            Point p = keeper.getDungeonHeartLocation();
            createNavigation(getCreatureCoordinates(), new Point(p.x - 2, p.y - 2), null);
        } else {
            navigateToRandomPoint();
        }
        return true;
    }

    /**
     * Remembers the tile we withdraw from and when, to go back there once we
     * are well again. DK II does it for every creature but the Imp (0x4611D0).
     * DK II stores the tile as (x, x), a bug; we keep the intended (x, y)
     */
    private void rememberWhereWeWithdrewFrom() {
        if (creature.getId() != levelInfo.getLevelData().getImp().getId()) {
            entityData.setComponent(entityId, new WithdrawnFrom(getCreatureCoordinates(), gameTimer.getGameTime()));
        }
    }

    @Override
    public boolean goBackToWhereWeFought() {
        WithdrawnFrom withdrawnFrom = entityData.getComponent(entityId, WithdrawnFrom.class);
        if (withdrawnFrom == null) {
            return false;
        }

        // Within 500 turns of the withdraw, once we have over three quarters of our health (DK II 0x4773D0)
        if (gameTimer.getGameTime() >= withdrawnFrom.time + RETURN_TO_FIGHT_TICKS / (double) levelInfo.getLevelData().getGameLevel().getTicksPerSec()) {
            entityData.removeComponent(entityId, WithdrawnFrom.class);
            return false;
        }
        Health health = entityData.getComponent(entityId, Health.class);
        if (health == null || health.health <= health.maxHealth * 3 / 4
                || createNavigation(getCreatureCoordinates(), withdrawnFrom.tile, null)) {
            return false;
        }
        entityData.removeComponent(entityId, WithdrawnFrom.class);
        return true;
    }

    private void changeToFlee() {
        if (!stateMachine.isInState(CreatureState.FLEE)) {
            stateMachine.changeState(CreatureState.FLEE);
        }

        // A withdraw is run, not walked (DK II 0x4611D0 ends with movement mode 1, the run speed: 0x4887D0)
        setMovementSpeed(true);
    }

    /**
     * Where a keeper's creature withdraws to from a fight, as DK II does
     * (0x4611D0): its lair and nowhere else, when it has one. Without a lair a
     * corner of its keeper's Dungeon Heart, two tiles off the heart's
     * reference tile (CRoom+0x27) on both axes, the sides picked at random,
     * else one of three tries at a random room of its keeper, the bridges left
     * out (0x4C63D0). When all three rooms are out of reach, a nearby tile
     * away from the creature it fights (5 tries, then 2 next to it), or one
     * next to it (5 tries) when it fights nobody. Only tiles it can walk to
     * count. An imp has no lair, so it goes back to the heart however far it
     * is
     *
     * @return the tile to withdraw to, null if there is none
     */
    private Point findWithdrawalTile() {
        Point ourLocation = getCreatureCoordinates();

        // DK II doesn't look for a route to the lair first, but walking there fails without one (0x4611D0 then
        // returns 0, it doesn't try the heart)
        Point lair = getLairLocation();
        if (lair != null) {
            return navigationService.findPath(ourLocation, lair, this) != null ? lair : null;
        }

        List<IRoomController> rooms = new ArrayList<>();
        IRoomController heart = null;
        for (IRoomController room : mapController.getRoomControllers()) {
            if (room.getRoomInstance().getOwnerId() == getOwnerId() && !room.getRoomInstance().isDestroyed()
                    && !BRIDGE_ROOM_IDS.contains(room.getRoomInstance().getRoom().getRoomId())) {
                rooms.add(room);

                // Not the ruin of an enemy's heart that we have claimed
                if (room.isDungeonHeart() && !room.isDestroyed()) {
                    heart = room;
                }
            }
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (heart != null) {
            Point reference = heart.getRoomInstance().getReferenceTile();
            Point corner = getReachableWithdrawalTile(new Point(reference.x + (random.nextBoolean() ? -2 : 2), reference.y + (random.nextBoolean() ? -2 : 2)), heart);
            if (corner != null) {
                return corner;
            }
        }
        if (rooms.isEmpty()) {
            return null;
        }
        for (int i = 0; i < WITHDRAW_ROOM_TRIES; i++) {
            Point reference = getReachableWithdrawalTile(rooms.get(random.nextInt(rooms.size())).getRoomInstance().getReferenceTile(), heart);
            if (reference != null) {
                return reference;
            }
        }

        // DK II drops a tile found away from the enemy for the 2 tries next to the creature, which looks like a slip,
        // so we keep the one away from it
        FleeDestinationFinder finder = createFleeDestinationFinder(ourLocation);
        AttackTarget target = entityData.getComponent(entityId, AttackTarget.class);
        Position targetPosition = target != null ? entityData.getComponent(target.entityId, Position.class) : null;
        Optional<Point> destination = targetPosition != null
                ? finder.findRunningFrom(ourLocation, WorldUtils.vectorToPoint(targetPosition.position), 5)
                        .or(() -> finder.findAround(ourLocation, 1, 2))
                : finder.findAround(ourLocation, 1, 5);
        return destination.orElse(null);
    }

    /**
     * The tile a withdraw to a room's tile ends on. DK II's creatures stand on
     * the corners of the middle of their Dungeon Heart, and its withdraw sends
     * them there. Ours can't walk on the heart's middle, so a withdraw to one
     * of those corners ends on the heart's corner tile next to it
     *
     * @param tile the tile DK II withdraws to
     * @param heart our Dungeon Heart, null if we have none
     * @return the tile to withdraw to, null if we can't walk there
     */
    private Point getReachableWithdrawalTile(Point tile, IRoomController heart) {
        Point ourLocation = getCreatureCoordinates();
        if (navigationService.findPath(ourLocation, tile, this) != null) {
            return tile;
        }
        if (heart == null) {
            return null;
        }

        // The heart's reference tile is a tile down and right of its centre
        Point reference = heart.getRoomInstance().getReferenceTile();
        int dx = tile.x - reference.x + 1;
        int dy = tile.y - reference.y + 1;
        if (Math.abs(dx) != 1 || Math.abs(dy) != 1) {
            return null;
        }
        Point corner = new Point(tile.x + dx, tile.y + dy);
        return navigationService.findPath(ourLocation, corner, this) != null ? corner : null;
    }

    /**
     * Finds what we are running from, the nearest enemy we sense that
     * threatens us. A trap is one after it has fired, see {@link Threat}.
     *
     * @return the tile of the threat, null if there is none
     */
    private Point findThreatLocation() {
        Point ourLocation = getCreatureCoordinates();
        Point nearest = null;
        for (EntityId entity : entityPositionLookup.getSensedEntities(entityId)) {
            IMapTileInformation tile = isEnemy(entity) && isThreat(entity) && getThreat(entity) > 0
                    && ThreatSource.isThreateningUs(entityData, entity, entityId)
                    ? entityPositionLookup.getEntityLocation(entity) : null;
            if (tile != null && (nearest == null || tile.getLocation().distance(ourLocation) < nearest.distance(ourLocation))) {
                nearest = tile.getLocation();
            }
        }
        return nearest;
    }

    /**
     * Runs away from the threat the way DKII.EXE does, see
     * {@link FleeDestinationFinder}
     */
    private void fleeFrom(Point threat) {
        Point ourLocation = getCreatureCoordinates();
        FleeDestinationFinder finder = createFleeDestinationFinder(ourLocation);
        finder.findAwayFrom(ourLocation, threat, FLEE_DISTANCE)
                .or(() -> finder.findAround(ourLocation))
                .ifPresent(destination -> createNavigation(ourLocation, destination, null));
    }

    private FleeDestinationFinder createFleeDestinationFinder(Point ourLocation) {
        return new FleeDestinationFinder(mapController.getMapData().getWidth(),
                mapController.getMapData().getHeight(),
                (x, y) -> navigationService.isReachable(ourLocation, new Point(x, y), this),
                (x, y) -> mapController.getMapData().getTile(x, y).getOwnerId() == getOwnerId() && !mapController.isSolid(new Point(x, y)),
                ThreadLocalRandom.current());
    }

    @Override
    public boolean isAttacked() {
        // TODO:
        return false;
    }

    @Override
    public boolean isEnoughSleep() {
        CreatureSleep creatureSleep = entityData.getComponent(entityId, CreatureSleep.class);
        return creatureSleep.sleepNeed == 0 && isFullHealth();
    }

    @Override
    public boolean isCombatPitFighter() {
        return entityData.getComponent(entityId, CombatPitFighter.class) != null;
    }

    @Override
    public boolean isIncapacitated() {
        return isIncapacitated(entityData, entityId);
    }

    private boolean isIncapacitated(EntityId entityId) {
        return isIncapacitated(entityData, entityId);
    }

    private static boolean isIncapacitated(EntityData entityData, EntityId entityId) {
        Health health = entityData.getComponent(entityId, Health.class);
        if (health == null || entityData.getComponent(entityId, Unconscious.class) != null) {
            return true;
        }

        CreatureRecuperating recuperating = entityData.getComponent(entityId, CreatureRecuperating.class);
        if (recuperating != null) {
            return true;
        }

        CreatureFall creatureFall = entityData.getComponent(entityId, CreatureFall.class);
        if (creatureFall != null) {
            return true;
        }

        InHand inHand = entityData.getComponent(entityId, InHand.class);
        if (inHand != null) {
            return true;
        }

        return false;
    }

    private void initState() {
        stateMachine.changeState(entityData.getComponent(entityId, CreatureAi.class).getCreatureState());
    }

    @Override
    public boolean canFly() {
        Mobile mobile = entityData.getComponent(entityId, Mobile.class);
        return mobile.canFly;
    }

    @Override
    public boolean canWalkOnWater() {
        Mobile mobile = entityData.getComponent(entityId, Mobile.class);
        if (!mobile.canWalkOnWater) {

            // We need anyway to get out from water if we are tossed in such
            Vector3f pos = getPosition();
            if (pos != null) {
                return mapController.isWater(WorldUtils.vectorToPoint(pos));
            }
        }
        return mobile.canWalkOnWater;
    }

    @Override
    public boolean canWalkOnLava() {
        Mobile mobile = entityData.getComponent(entityId, Mobile.class);
        if (!mobile.canWalkOnLava) {

            // We need anyway to get out from lava if we are tossed in such
            Vector3f pos = getPosition();
            if (pos != null) {
                return mapController.isLava(WorldUtils.vectorToPoint(pos));
            }
        }
        return mobile.canWalkOnLava;
    }

    @Override
    public boolean canMoveDiagonally() {
        return true;
    }

    @Override
    public void start() {

    }

    @Override
    public void processTick(float tpf) {
        Armour armour = entityData.getComponent(entityId, Armour.class);
        if (armour != null && armour.endTime <= gameTimer.getGameTime()) {
            entityData.removeComponent(entityId, Armour.class);
        }
        Invulnerable invulnerable = entityData.getComponent(entityId, Invulnerable.class);
        if (invulnerable != null && invulnerable.endTime <= gameTimer.getGameTime()) {
            entityData.removeComponent(entityId, Invulnerable.class);
        }
        Invisible invisible = entityData.getComponent(entityId, Invisible.class);
        if (invisible != null && invisible.endTime <= gameTimer.getGameTime()) {
            entityData.removeComponent(entityId, Invisible.class);
        }

        // A manual drop can already carry its target in AI, but no state may
        // enter or advance until the fall system has finished landing.
        if (entityData.getComponent(entityId, CreatureFall.class) != null) {
            return;
        }

        /**
         * Hmm, I'm not sure how to do this, this is not ideal either, how to
         * control the state machine outside the controller. Should it be
         * allowed and should we just check that the current state matches the
         * state in the entity component
         */
        //CreatureAi creatureAi = entityData.getComponent(entityId, CreatureAi.class);
        if (stateMachine.getCurrentState() == null) {
            initState();
        }

        /**
         * The creatures have these time motionless stuff in different states,
         * they seem to equal to kind of re-evaluate what to do. We should
         * figure out a proper way to utilize these. We could also use the
         * delayed telegram stuff. The hard part is just to kind of figure out
         * the motionless part and not re-send messages always etc. We could
         * probably go with pretty much event driven AI.
         */
        if (isStopped()) {
            motionless += tpf;
        } else {
            motionless = 0;
        }

        destroyRoomOnTheWay();

        // Task timer
        TaskComponent taskComponent = entityData.getComponent(entityId, TaskComponent.class);
        if (taskComponent != null && taskComponent.taskStarted) {
            entityData.setComponent(entityId, new TaskComponent(taskComponent.taskId, taskComponent.targetEntity, taskComponent.targetLocation, taskComponent.taskType, taskComponent.taskDuration + tpf, taskComponent.taskStarted));
        }

        // A slap interrupts the work, once per slap
        Slapped slapped = entityData.getComponent(entityId, Slapped.class);
        if (slapped != null && !slapped.reacted) {
            entityData.setComponent(entityId, new Slapped(slapped.startTime, true));
            interruptWork();
        }

        pickUpLooseGold();

        // A state given to us since the last tick starts now, or it would be timed from the start of the old one
        updateCreatureAi();
        stateMachine.update();
        updateCreatureAi();
    }

    /**
     * Also change our state component, a new state starts now
     */
    private void updateCreatureAi() {
        CreatureAi creatureAi = entityData.getComponent(entityId, CreatureAi.class);
        if (creatureAi == null || stateMachine.getCurrentState() != creatureAi.getCreatureState()) {
            entityData.setComponent(entityId, new CreatureAi(gameTimer.getGameTime(), stateMachine.getCurrentState(), creature.getId(),
                    creatureAi == null ? null : creatureAi.getTargetState()));
        }
    }

    /**
     * A hero with the DESTROY_ROOMS flag wrecks the keeper's room tiles it
     * steps on, on its way to wherever it is going (DKII.EXE 0x488930). It
     * looks once per tile, and only while it is free to take on work
     */
    private void destroyRoomOnTheWay() {
        RoomDestroyer roomDestroyer = entityData.getComponent(entityId, RoomDestroyer.class);
        if (roomDestroyer == null) {
            return;
        }
        Position position = entityData.getComponent(entityId, Position.class);
        Point tile = position != null ? WorldUtils.vectorToPoint(position.position) : null;
        if (Objects.equals(tile, roomDestroyer.lastTile)) {
            return;
        }
        entityData.setComponent(entityId, new RoomDestroyer(tile));

        // Being placed on a tile is not stepping on it
        if (tile == null || roomDestroyer.lastTile == null || getOwnerId() != Player.GOOD_PLAYER_ID
                || !stateMachine.isInState(CreatureState.IDLE) && !stateMachine.isInState(CreatureState.WORK) && !stateMachine.isInState(CreatureState.FOLLOW)
                || entityData.getComponent(entityId, Possessed.class) != null
                || !taskManager.assignDestroyRoomTask(this, tile)) {
            return;
        }

        // Stop on the tile and swing at it
        if (stateMachine.isInState(CreatureState.WORK)) {
            stopCreature();
            navigateToAssignedTask();
        } else {
            stateMachine.changeState(CreatureState.WORK);
        }
    }

    /**
     * Picks up the loose gold where we stand, up to what we can carry, as DK
     * II's creatures do on every tick (0x488930). A keeper's worker takes it
     * anywhere, so the gold a full digger leaves at its feet goes with the
     * next worker there. DK II's worker reaches a third of a tile round its
     * feet, here the gold dropped on a tile joins the one pile of the tile.
     * Other creatures, and a possessed worker, leave the gold in a Treasury
     * or a Casino alone, and the Casino's big winner leaves all gold alone.
     */
    private void pickUpLooseGold() {
        Gold gold = entityData.getComponent(entityId, Gold.class);
        Position position = entityData.getComponent(entityId, Position.class);
        if (gold == null || position == null || gold.gold >= gold.maxGold) {
            return;
        }
        Point tile = WorldUtils.vectorToPoint(position.position);
        if (!isWorker() || getOwnerId() < Player.KEEPER1_ID || entityData.getComponent(entityId, Possessed.class) != null) {
            IRoomController room = mapController.getRoomControllerByCoordinates(tile);
            if (entityData.getComponent(entityId, CasinoBigWinner.class) != null || room != null
                    && (room.hasObjectControl(AbstractRoomController.ObjectType.GOLD) && !room.isDungeonHeart()
                    || room.hasObjectControl(AbstractRoomController.ObjectType.GAMBLER))) {
                return;
            }
        } else if (gold.gold >= getFullGold()) {

            // A keeper's worker that counts as full picks up no more (0x488930)
            return;
        }
        EntityId pile = GameWorldController.findLooseGoldPile(entityData, entityPositionLookup, tile);
        if (pile != null) {
            giveObject(objectsController.createController(pile));
        }
    }

    @Override
    public boolean isTimeToReEvaluate() {

        // See that we have been motionless for enough time, per state
        // TODO: now just 5 seconds, it is the default for imps
        // DK II's pit fighter waits four seconds' worth of ticks on each spot (0x457CF0)
        if (getOwnerId() == Player.GOOD_PLAYER_ID && stateMachine.getCurrentState() == CreatureState.IDLE) {
            return motionless >= HERO_IDLE_TICKS / (float) levelInfo.getLevelData().getGameLevel().getTicksPerSec();
        }
        return motionless >= (stateMachine.getCurrentState() == CreatureState.COMBAT_PIT ? 4f : 5f);
    }

    @Override
    public void resetReEvaluationTimer() {
        motionless = 0;
    }

    @Override
    public void addGold(int amount) {
        Gold gold = entityData.getComponent(entityId, Gold.class);

        // Drop excess gold, we can only carry so much
        int maxGoldCanAdd = gold.maxGold - gold.gold;
        int goldToAdd = Math.min(amount, maxGoldCanAdd);
        int looseGold = amount - goldToAdd;

        if (goldToAdd > 0) {
            entityData.setComponent(entityId, new Gold(gold.gold + goldToAdd, gold.maxGold));
        }

        if (looseGold > 0) {
            Point coordinates = getCreatureCoordinates();

            // Like in DKII (0x4510C0), the gold goes to the pile at our feet if there is one
            EntityId goldPile = GameWorldController.findLooseGoldPile(entityData, entityPositionLookup, coordinates);
            if (goldPile != null) {
                Gold pile = entityData.getComponent(goldPile, Gold.class);
                entityData.setComponent(goldPile, new Gold(pile.gold + looseGold, pile.maxGold));
                return;
            }
            objectsController.addLooseGold(coordinates.x, coordinates.y, looseGold, (int) gameSettings.get(Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY).getValue());
        }
    }

    @Override
    public void takePay(int amount) {
        Gold gold = entityData.getComponent(entityId, Gold.class);
        entityData.setComponent(entityId, new Gold(Math.min(gold.gold + amount / 2, gold.maxGold), gold.maxGold));

        // Whatever the amount, the creature is owed nothing more and is no longer angry about its pay
        CreaturePay pay = entityData.getComponent(entityId, CreaturePay.class);
        if (pay != null && pay.unpaid > 0) {
            entityData.removeComponent(entityId, CreaturePay.class);
        }
        CreatureMood mood = entityData.getComponent(entityId, CreatureMood.class);
        if (mood != null) {
            entityData.setComponent(entityId, mood.clear(CreatureMood.REASON_NO_PAY));
        }
    }

    @Override
    public int getGold() {
        return entityData.getComponent(entityId, Gold.class).gold;
    }

    @Override
    public int getMaxGold() {
        return entityData.getComponent(entityId, Gold.class).maxGold;
    }

    @Override
    public void substractGold(int amount) {
        Gold gold = entityData.getComponent(entityId, Gold.class);
        entityData.setComponent(entityId, new Gold(gold.gold - amount, gold.maxGold));
    }

    @Override
    public void removeFromMap() {
        entityData.removeComponent(entityId, Gold.class); // Carried gold vanishes with the creature
        remove();
    }

    @Override
    public Point getLairLocation() {
        CreatureSleep creatureSleep = entityData.getComponent(entityId, CreatureSleep.class);
        if (creatureSleep != null && creatureSleep.lairObjectId != null) {
            Position position = entityData.getComponent(creatureSleep.lairObjectId, Position.class);
            if (position != null) {
                return WorldUtils.vectorToPoint(position.position);
            }
        }
        return null;
    }

    @Override
    public boolean isUnconscious() {
        return entityData.getComponent(entityId, Unconscious.class) != null;
    }

    @Override
    public void wakeUp() {
        if (regainConsciousness()) {
            stateMachine.changeState(CreatureState.IDLE);
        }
    }

    /**
     * In DK II the health of a knocked out creature is its dying time in ticks,
     * one is lost every tick (DKII.EXE 0x4B2CE0, 0x4599D0). It comes round with
     * what is left, in its lair too (0x468420)
     *
     * @return false if the creature isn't knocked out
     */
    private boolean regainConsciousness() {
        Unconscious unconscious = entityData.getComponent(entityId, Unconscious.class);
        Health health = entityData.getComponent(entityId, Health.class);
        if (unconscious == null || health == null) {
            return false;
        }

        double timeLeft = gameSettings.get(Variable.MiscVariable.MiscType.CREATURE_DYING_STATE_DURATION_SECONDS).getValue()
                - (gameTimer.getGameTime() - unconscious.startTime);
        int healthLeft = (int) (timeLeft * levelInfo.getLevelData().getGameLevel().getTicksPerSec());
        entityData.setComponent(entityId, new Health(Math.clamp(healthLeft, 1, health.maxHealth), health.maxHealth));
        entityData.removeComponent(entityId, Unconscious.class);
        return true;
    }

    @Override
    public Point getCreatureCoordinates() {
        return getCreatureCoordinates(entityData, entityId);
    }

    private static Point getCreatureCoordinates(EntityData entityData, EntityId entity) {
        return WorldUtils.vectorToPoint(getPosition(entityData, entity));
    }

    @Override
    public void setAssignedTask(Task task) {

        // Unassign previous task
        unassingCurrentTask();

        //workNavigationRequired = true;
        entityData.setComponent(entityId, new TaskComponent(task.getId(), task.getTaskTarget(), task.getTaskLocation(), task.getTaskType(), 0.0f, false));
    }

    @Override
    public Creature getCreature() {
        return creature;
    }

    @Override
    public void fireEvent(GameEventType type, Point location) {
        gameEventService.emit(type, ThingFlag.CREATURE, creature.getCreatureId(), location);
    }

    @Override
    public void stopCreature() {
        entityData.removeComponent(entityId, Navigation.class);
    }

    @Override
    public int getObjectiveTargetActionPointId() {
        Objective creatureObjective = entityData.getComponent(entityId, Objective.class);
        if (creatureObjective != null) {
            return creatureObjective.actionPointId;
        }
        return 0;
    }

    @Override
    public void setObjectiveTargetActionPointId(int actionPointId) {
        Objective creatureObjective = entityData.getComponent(entityId, Objective.class);
        entityData.setComponent(entityId, new Objective((creatureObjective != null ? creatureObjective.objective : null), (creatureObjective != null ? creatureObjective.objectiveTargetPlayerId : 0), actionPointId));
    }

    @Override
    public Thing.HeroParty.Objective getObjective() {
        Objective creatureObjective = entityData.getComponent(entityId, Objective.class);
        if (creatureObjective != null) {
            return creatureObjective.objective;
        }
        return null;
    }

    @Override
    public void setObjective(Thing.HeroParty.Objective objective) {
        Objective creatureObjective = entityData.getComponent(entityId, Objective.class);
        entityData.setComponent(entityId, new Objective(objective, (creatureObjective != null ? creatureObjective.objectiveTargetPlayerId : 0), (creatureObjective != null ? creatureObjective.actionPointId : 0)));
    }

    @Override
    public boolean isDead() {
        Health health = entityData.getComponent(entityId, Health.class);
        return health == null;
    }

    @Override
    public boolean isImprisoned() {
        return isImprisoned(entityData, entityId);
    }

    @Override
    public boolean isTortured() {
        return isTortured(entityData, entityId);
    }

    private static boolean isImprisoned(EntityData entityData, EntityId entity) {
        CreatureImprisoned imprisoned = entityData.getComponent(entity, CreatureImprisoned.class);
        return imprisoned != null;
    }

    private static boolean isTortured(EntityData entityData, EntityId entity) {
        CreatureTortured tortured = entityData.getComponent(entity, CreatureTortured.class);
        return tortured != null;
    }

    @Override
    public boolean isStunned() {
        return stateMachine.isInState(CreatureState.STUNNED);
    }

    @Override
    public int getLevel() {
        CreatureExperience creatureExperience = entityData.getComponent(entityId, CreatureExperience.class);
        return creatureExperience.level;
    }

    @Override
    public boolean isSlapped() {
        Slapped creatureSlapped = entityData.getComponent(entityId, Slapped.class);
        return creatureSlapped != null;
    }

    /**
     * A slapped worker drops whatever it is working on and looks for work
     * anew
     */
    private void interruptWork() {
        if (!isWorker() || stateMachine.getCurrentState() != CreatureState.WORK) {
            return;
        }

        stateMachine.changeState(CreatureState.IDLE);
    }

    @Override
    public boolean isPortalGemInPosession() {
        PortalGem portalGem = entityData.getComponent(entityId, PortalGem.class);
        return portalGem != null;
    }
    @Override
    public void attachPortalGem() {
        entityData.setComponent(entityId, new PortalGem());
    }

    @Override
    public void setObjectiveTargetPlayerId(short playerId) {
        Objective creatureObjective = entityData.getComponent(entityId, Objective.class);
        entityData.setComponent(entityId, new Objective((creatureObjective != null ? creatureObjective.objective : null), playerId, (creatureObjective != null ? creatureObjective.actionPointId : 0)));
    }

    @Override
    public short getObjectiveTargetPlayerId() {
        Objective creatureObjective = entityData.getComponent(entityId, Objective.class);
        if (creatureObjective != null) {
            return creatureObjective.objectiveTargetPlayerId;
        }

        return -1;
    }

    @Override
    public void setPlayerObjective(ObjectiveType objective) {
        if (objective == null) {
            entityData.removeComponent(entityId, PlayerObjective.class);
        } else {
            entityData.setComponent(entityId, new PlayerObjective(objective));
        }
    }

    @Override
    public void setCreatureLair(EntityId lairId) {
        CreatureSleep creatureSleep = entityData.getComponent(entityId, CreatureSleep.class);
        CreatureSleep updated = new CreatureSleep(creatureSleep);
        updated.lairObjectId = lairId;
        entityData.setComponent(entityId, updated);
    }

    @Override
    public void sleep() {
        regainConsciousness();
        double gameTime = gameTimer.getGameTime();
        // Native lair recovery uses global second boundaries, not a full second after entry.
        double recoveryTime = Math.floor(gameTime);
        entityData.setComponent(entityId, new CreatureRecuperating(gameTime, recoveryTime, recoveryTime));
        CreatureSleep creatureSleep = entityData.getComponent(entityId, CreatureSleep.class);
        CreatureSleep updated = new CreatureSleep(creatureSleep);
        updated.lastSleepTime = gameTime;
        updated.sleepStartTime = gameTime;
        entityData.setComponent(entityId, updated);

        // DK II lays the creature exactly on its bed, facing the way the bed faces (0x46F910)
        Position bed = updated.lairObjectId != null ? entityData.getComponent(updated.lairObjectId, Position.class) : null;
        Position position = entityData.getComponent(entityId, Position.class);
        if (bed != null && position != null) {
            entityData.setComponent(entityId, new Position(bed.rotation,
                    new Vector3f(bed.position.x, position.position.y, bed.position.z)));
        }
        setLairVisible(false);
        stateMachine.changeState(CreatureState.SLEEPING);
    }

    /**
     * The sleep animation has the bed in it, so DK II hides the bed object
     * while its owner sleeps and shows it again when it gets up, except the
     * Hero bed (0x46FA60)
     *
     * @param visible whether the bed is drawn
     */
    private void setLairVisible(boolean visible) {
        CreatureSleep creatureSleep = entityData.getComponent(entityId, CreatureSleep.class);
        if (creatureSleep == null || creatureSleep.lairObjectId == null) {
            return;
        }
        ObjectViewState viewState = entityData.getComponent(creatureSleep.lairObjectId, ObjectViewState.class);
        if (viewState != null && viewState.visible != visible && viewState.objectId != ObjectsController.OBJECT_HERO_BED_ID) {
            entityData.setComponent(creatureSleep.lairObjectId, new ObjectViewState(viewState.objectId, viewState.state,
                    viewState.animState, visible, viewState.lairCreatureTypeId));
        }
    }

    @Override
    public void knockDown() {

        // Without the AI component the creature is in hand, falling or possessed, nothing for us to knock down
        if (entityData.getComponent(entityId, CreatureAi.class) == null || isIncapacitated()) {
            return;
        }

        unassingCurrentTask();
        stopCreature();
        stateMachine.changeState(CreatureState.FALLEN);

        // Written here and not at the end of the tick, so that the state time restarts also when the creature
        // was down already. That keeps a creature that is struck over and over down
        entityData.setComponent(entityId, new CreatureAi(gameTimer.getGameTime(), CreatureState.FALLEN, creature.getId(),
                entityData.getComponent(entityId, CreatureAi.class).getTargetState()));
    }

    @Override
    public void leaveCaptivity() {
        if (!isImprisoned() && !isTortured()) {
            return;
        }

        // Its captor keeps its hold on it until it is idle again
        removeFromRoomStrorage();
        entityData.removeComponent(entityId, CreatureImprisoned.class);
        entityData.removeComponent(entityId, PrisonEscape.class);
        entityData.removeComponent(entityId, FoodHunt.class);
        entityData.removeComponent(entityId, CreatureTortured.class);

        // Written here and not at the end of the tick. The Torture Chamber lets a victim that is still in the tortured
        // state without a device go idle, and a frozen one would be up before it thaws
        CreatureAi creatureAi = entityData.getComponent(entityId, CreatureAi.class);
        entityData.setComponent(entityId, new CreatureAi(gameTimer.getGameTime(), stateMachine.getCurrentState(), creature.getId(),
                creatureAi != null ? creatureAi.getTargetState() : null));
    }

    @Override
    public void returnToOwner() {
        Owner owner = entityData.getComponent(entityId, Owner.class);
        if (owner != null && owner.controlId != owner.ownerId && !isCaptive(entityId)) {
            entityData.setComponent(entityId, new Owner(owner.ownerId, owner.ownerId));
        }
    }

    private boolean isAlly(EntityId entity) {
        Owner otherOwner = entityData.getComponent(entity, Owner.class);
        if (otherOwner != null) {
            Keeper keeper = levelInfo.getPlayer(getSideId(entityId, getOwnerId()));
            if (keeper != null) {
                return keeper.isAlly(getSideId(entity, otherOwner.ownerId));
            }
        }

        return false;
    }

    /**
     * Gets the player whose side the creature fights on. It is the owner,
     * unless the creature is under the Turncoat spell
     *
     * @param entity the creature
     * @param ownerId the creature's owner
     * @return the player the creature fights for
     */
    private short getSideId(EntityId entity, short ownerId) {
        Turncoat turncoat = entityData.getComponent(entity, Turncoat.class);
        if (turncoat != null) {
            return turncoat.playerId;
        }

        return ownerId;
    }

    private Creature.FightStyle getEntityFightingStyle(EntityId entity) {
        CreatureComponent otherCreature = entityData.getComponent(entity, CreatureComponent.class);
        if (otherCreature != null) {
            return levelInfo.getLevelData().getCreature(otherCreature.creatureId).getFightStyle();
        }

        return null;
    }

    private boolean isEnemy(EntityId entity) {
        Owner otherOwner = entityData.getComponent(entity, Owner.class);
        if (otherOwner != null) {
            Keeper keeper = levelInfo.getPlayer(getSideId(entityId, getOwnerId()));
            if (keeper != null) {
                return keeper.isEnemy(getSideId(entity, otherOwner.ownerId));
            }
        }

        return false;
    }

    @Override
    public boolean isEnemyAtOurGuardRoom() {
        AttackTarget attackTarget = entityData.getComponent(entityId, AttackTarget.class);
        return attackTarget != null && isAtOurGuardRoom(attackTarget.entityId);
    }

    private boolean isAtOurGuardRoom(EntityId enemy) {
        short ownerId = getOwnerId();
        if (ownerId == Player.NEUTRAL_PLAYER_ID || ownerId == Player.GOOD_PLAYER_ID
                || entityData.getComponent(enemy, CreatureComponent.class) == null) {
            return false;
        }
        Vector3f targetPosition = getPosition(entityData, enemy);
        if (targetPosition == null) {
            return false;
        }

        Point target = WorldUtils.vectorToPoint(targetPosition);
        int distance = (int) gameSettings.get(Variable.MiscVariable.MiscType.GUARD_ROOM_REPORTING_DISTANCE_TILES).getValue();
        for (IRoomController guardRoom : mapController.getRoomsByFunction(AbstractRoomController.ObjectType.GUARD, ownerId)) {
            int minX = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int minY = Integer.MAX_VALUE;
            int maxY = Integer.MIN_VALUE;
            for (Point tile : guardRoom.getRoomInstance().getCoordinates()) {
                minX = Math.min(minX, tile.x);
                maxX = Math.max(maxX, tile.x);
                minY = Math.min(minY, tile.y);
                maxY = Math.max(maxY, tile.y);
            }
            if (minX - distance < target.x && target.x < maxX + distance && minY - distance < target.y && target.y < maxY + distance) {
                return true;
            }
        }

        return false;
    }

    @Override
    public void dropOutOfFight() {
        entityData.setComponent(entityId, new BackOff(entityData.getComponent(entityId, BackOff.class),
                gameTimer.getGameTime(), getCreatureCoordinates()));
        setMovementSpeed(false);
        stateMachine.changeState(CreatureState.IDLE);
    }

    @Override
    public boolean isCornered() {
        Point location = getCreatureCoordinates();
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                Point tile = new Point(location.x + x, location.y + y);
                if ((x != 0 || y != 0) && navigationService.findPath(location, tile, this) != null && !isHeldAgainstUs(tile)) {
                    return false;
                }
            }
        }

        return true;
    }

    /**
     * Whether an enemy that fights us stands on the tile
     */
    private boolean isHeldAgainstUs(Point tile) {
        for (EntityId entity : entityPositionLookup.getEntitiesInLocation(tile)) {
            AttackTarget target = entityData.getComponent(entity, AttackTarget.class);
            if (target != null && entityId.equals(target.entityId) && isEnemy(entity)) {
                return true;
            }
        }

        return false;
    }

    private int getThreat(EntityId entity) {
        Threat threat = entityData.getComponent(entity, Threat.class);
        if (threat != null) {
            return threat.threat;
        }

        return 0;
    }

    @Override
    public boolean isScared() {

        // It takes three fight turns in a row with the threat over our fear (DK II 0x45EC80), a non-fighter is
        // scared at once when an enemy fighter turns on it (0x45EC10)
        BackOff backOff = entityData.getComponent(entityId, BackOff.class);
        int overThreatChecks = 0;
        if (!isFearless() && !isCombatPitFighter()) {
            if (creature.getFightStyle() == Creature.FightStyle.NON_FIGHTER && targetingEnemyFighter() != null) {
                overThreatChecks = SCARED_OVER_THREAT_CHECKS;
            } else if (getFightThreat() > entityData.getComponent(entityId, CreatureComponent.class).fear) {
                overThreatChecks = Math.min(backOff != null ? backOff.overThreatChecks + 1 : 1, SCARED_OVER_THREAT_CHECKS);
            }
        }
        if (backOff == null || backOff.overThreatChecks != overThreatChecks) {
            entityData.setComponent(entityId, new BackOff(overThreatChecks, backOff != null ? backOff.endTime : 0));
        }

        return overThreatChecks >= SCARED_OVER_THREAT_CHECKS;
    }

    /**
     * Gets the threat of the enemies we fight. An enemy shares its threat
     * evenly between its target and the creatures attacking it. Near our own
     * Dungeon Heart we take it more lightly (DK II 0x45E4F0)
     *
     * @return the threat to us
     */
    private int getFightThreat() {
        AttackTarget ourTarget = entityData.getComponent(entityId, AttackTarget.class);
        int threat = 0;

        // The enemies we fight count however far away they are, not only the ones we sense, so a spell caster
        // fighting from a distance feels their threat too
        Set<EntityId> enemies = new HashSet<>(entityData.findEntities(new FieldFilter<>(AttackTarget.class, "entityId", entityId), AttackTarget.class));
        if (ourTarget != null) {
            enemies.add(ourTarget.entityId);
        }
        for (EntityId enemy : enemies) {
            AttackTarget enemyTarget = entityData.getComponent(enemy, AttackTarget.class);
            int shares = (enemyTarget != null && entityId.equals(enemyTarget.entityId) ? 1 : 0)
                    + (ourTarget != null && enemy.equals(ourTarget.entityId) ? 1 : 0);
            if (shares > 0 && isEnemy(enemy) && isThreat(enemy) && !isFleeing(enemy)) {

                // A creature that walked away has left the fight, it takes no share (DK II 0x4602E0)
                int opponents = (int) entityData.findEntities(new FieldFilter<>(AttackTarget.class, "entityId", enemy), AttackTarget.class)
                        .stream().filter(attacker -> !isFleeing(attacker)).count()
                        + (enemyTarget != null ? 1 : 0);
                threat += shares * (getThreat(enemy) / opponents);
            }
        }

        Keeper keeper = levelInfo.getPlayer(getOwnerId());
        if (keeper != null && keeper.getDungeonHeartLocation() != null) {
            Point heart = keeper.getDungeonHeartLocation();
            Point tile = getCreatureCoordinates();
            int distance = Math.max(Math.abs(tile.x - heart.x), Math.abs(tile.y - heart.y));
            threat = threat * Math.min(distance, HEART_THREAT_DISTANCE) / HEART_THREAT_DISTANCE;
        }

        return threat;
    }

    @Override
    public void startBackOff() {
        BackOff backOff = entityData.getComponent(entityId, BackOff.class);
        entityData.setComponent(entityId, new BackOff(backOff != null ? backOff.overThreatChecks : 0,
                gameTimer.getGameTime() + getBackOffTurns() / (double) levelInfo.getLevelData().getGameLevel().getTicksPerSec()));
    }

    @Override
    public boolean canStepBack() {
        return getBackOffTurns() > 0;
    }

    /**
     * Gets how many turns we step back from our target before we walk away.
     * The more we are scared, the sooner we walk away. We don't step back from
     * one that would catch us (DK II 0x45F030)
     *
     * @return the turns, the durations are in turns despite their names
     */
    private int getBackOffTurns() {
        int fear = entityData.getComponent(entityId, CreatureComponent.class).fear;
        AttackTarget attackTarget = entityData.getComponent(entityId, AttackTarget.class);
        CreatureComponent targetCreature = attackTarget != null ? entityData.getComponent(attackTarget.entityId, CreatureComponent.class) : null;
        if (fear > 0 && attackTarget != null && creature.getFightStyle() != Creature.FightStyle.NON_FIGHTER
                && (targetCreature == null || targetCreature.runSpeed <= entityData.getComponent(entityId, CreatureComponent.class).runSpeed)) {
            int minimum = (int) gameSettings.get(Variable.MiscVariable.MiscType.BACK_OFF_MINIMUM_DURATION_SECONDS).getValue();
            int maximum = (int) gameSettings.get(Variable.MiscVariable.MiscType.BACK_OFF_MAXIMUM_DURATION_SECONDS).getValue();
            return minimum + (maximum - minimum) * (4 - Math.min(getFightThreat() / fear, 4));
        }

        return 0;
    }

    @Override
    public boolean isBackOffOver() {
        BackOff backOff = entityData.getComponent(entityId, BackOff.class);
        return backOff == null || backOff.endTime <= gameTimer.getGameTime();
    }

    @Override
    public boolean backOff() {
        AttackTarget attackTarget = entityData.getComponent(entityId, AttackTarget.class);
        Vector3f targetPosition = attackTarget != null ? getPosition(entityData, attackTarget.entityId) : null;
        Vector3f position = getPosition();
        if (targetPosition == null || position == null) {
            return false;
        }

        // Far enough from the target's reach, we just stand (DK II 0x4602E0)
        CreatureMeleeAttack targetMeleeAttack = entityData.getComponent(attackTarget.entityId, CreatureMeleeAttack.class);
        float range = Math.max(BACK_OFF_RANGE, targetMeleeAttack != null ? targetMeleeAttack.range : 0);
        float dx = position.x - targetPosition.x;
        float dz = position.z - targetPosition.z;
        if (dx * dx + dz * dz > range * range * 5 / 4) {
            stopCreature();
            return true;
        }
        if (!isStopped()) {
            return true;
        }

        // Step back a tile and face the target again. Straight away from it, or else along the wall behind us.
        // DK II backs off a little at a time, so it gets stuck only against a wall right behind it
        Point tile = getCreatureCoordinates();
        int direction = Math.round(FastMath.atan2(dz, dx) / FastMath.QUARTER_PI);
        for (int turn : new int[]{0, 1, -1, 2, -2}) {
            float angle = (direction + turn) * FastMath.QUARTER_PI;
            Point step = new Point(tile.x + Math.round(FastMath.cos(angle)), tile.y + Math.round(FastMath.sin(angle)));
            GraphPath<IMapTileInformation> path = navigationService.findPath(tile, step, this);
            if (path != null) {
                entityData.setComponent(entityId, new Navigation(step, WorldUtils.vectorToPoint(targetPosition), SteeringUtils.pathToList(path)));
                return true;
            }
        }

        return false;
    }

    @Override
    public boolean withdrawToHeroLair() {
        if (getOwnerId() != Player.GOOD_PLAYER_ID || entityData.getComponent(entityId, ReturnToHeroLair.class) == null
                || !isBelowSixthOfHealth()) {
            return false;
        }

        // To the first hero lair action point we can get to, else we fight on (DK II 0x4611D0)
        for (ActionPoint actionPoint : levelInfo.getActionPoints()) {
            if (actionPoint.getFlags().contains(Thing.ActionPoint.ActionPointFlag.HERO_LAIR) && !createNavigation(getCreatureCoordinates(), actionPoint.getStart(), null)) {
                rememberWhereWeWithdrewFrom();
                return true;
            }
        }

        return false;
    }

    @Override
    public boolean shouldWithdrawToHeart() {

        // More than 5 tiles from our heart, along either axis (DK II 0x45EDA0, the heroes' check is the lair one)
        Keeper keeper = levelInfo.getPlayer(getOwnerId());
        Point heart = keeper != null ? keeper.getDungeonHeartLocation() : null;
        if (getOwnerId() == Player.GOOD_PLAYER_ID || heart == null || !isBelowSixthOfHealth()) {
            return false;
        }
        Point tile = getCreatureCoordinates();

        // At its lair there is nowhere left to withdraw to: the withdraw is over and it fights back (state 0xCA, 0x45F030)
        return Math.max(Math.abs(tile.x - heart.x), Math.abs(tile.y - heart.y)) > BADLY_HURT_HEART_DISTANCE
                && !tile.equals(getLairLocation());
    }

    @Override
    public boolean isBadlyHurt() {
        return shouldWithdrawToHeart();
    }

    /**
     * Fearless by nature, or by the gambling it has done in the Casino (DK II
     * 0x45EDA0)
     */
    private boolean isFearless() {
        GamblingFearless gambling = entityData.getComponent(entityId, GamblingFearless.class);
        return entityData.getComponent(entityId, Fearless.class) != null
                || gambling != null && gambling.isFearless(gameTimer.getGameTime());
    }

    /**
     * Below a sixth of its health, unless it is fearless or fighting in the
     * Combat Pit (DK II 0x45EDA0, 0x48F250)
     */
    private boolean isBelowSixthOfHealth() {
        Health health = entityData.getComponent(entityId, Health.class);
        return !isFearless() && !isCombatPitFighter()
                && health != null && health.health < health.maxHealth / 6;
    }

    @Override
    public void wanderOnOwnLand() {

        // A tile of our own on the square 10 tiles round us. DK II goes round the square from a random start
        // to its end only, so it may find nothing this time (0x461BB0)
        Point tile = getCreatureCoordinates();
        int side = OWN_LAND_WANDER_DISTANCE * 2;
        for (int i = ThreadLocalRandom.current().nextInt(side * 4); i < side * 4; i++) {
            int offset = i % side - OWN_LAND_WANDER_DISTANCE;
            Point destination = switch (i / side) {
                case 0 -> new Point(tile.x + offset, tile.y - OWN_LAND_WANDER_DISTANCE);
                case 1 -> new Point(tile.x + OWN_LAND_WANDER_DISTANCE, tile.y + offset);
                case 2 -> new Point(tile.x + offset, tile.y + OWN_LAND_WANDER_DISTANCE);
                default -> new Point(tile.x - OWN_LAND_WANDER_DISTANCE, tile.y + offset);
            };
            IMapTileInformation mapTile = mapController.getMapData().getTile(destination);
            if (mapTile != null && mapTile.getOwnerId() == getOwnerId() && !mapController.isSolid(destination)) {
                createNavigation(tile, destination, null);
                return;
            }
        }
    }

    @Override
    public boolean startJailBreak() {

        // DK II checks this on the creature's own tick (0x4E8660 from 0x488930), and never for a worker
        if (entityData.getComponent(entityId, JailBreaker.class) != null && !isWorker()
                && mapController.getRoomControllerByCoordinates(getCreatureCoordinates()) instanceof PrisonController prison
                && prison.getDoor() != null && isEnemy(prison.getEntityId())
                && prison.<RoomPrisonerControl>getObjectControl(AbstractRoomController.ObjectType.PRISONER).getItems().stream()
                        .anyMatch(prisoner -> isImprisoned(entityData, prisoner)
                        && entityData.getComponent(prisoner, PrisonEscape.class) == null && isAlly(prisoner))) {
            stateMachine.changeState(CreatureState.JAIL_BREAK);
            return true;
        }
        return false;
    }

    @Override
    public void freePrisoners() {

        // Only from a tile of a Prison that has a door, and the break is done from the door (DK II 0x473C60)
        Point tile = getCreatureCoordinates();
        if (!(mapController.getRoomControllerByCoordinates(tile) instanceof PrisonController prison)
                || prison.getDoor() == null) {
            stateMachine.changeState(CreatureState.IDLE);
            return;
        }
        if (!tile.equals(prison.getDoor())) {
            if (isStopped() && createNavigation(tile, prison.getDoor(), prison.getRoomInstance().getCenter())) {
                stateMachine.changeState(CreatureState.IDLE);
            }
            return;
        }

        // The friends still held inside set off for the door, all on the same tick (0x4E2E70)
        prison.<RoomPrisonerControl>getObjectControl(AbstractRoomController.ObjectType.PRISONER).breakOut(this::isAlly);
        stateMachine.changeState(CreatureState.IDLE);
    }

    @Override
    public boolean escapePrison() {
        if (entityData.getComponent(entityId, PrisonEscape.class) == null) {
            return false;
        }

        // To the tile of the cage below the door, from there onto the door, and free once on it (DK II 0x4739E0).
        // Each cage of a Prison has a door of its own
        Point tile = getCreatureCoordinates();
        if (!(mapController.getRoomControllerByCoordinates(tile) instanceof PrisonController prison)) {
            return false;
        }
        Point door = prison.getDoor(tile);
        if (door == null) {
            prison.<RoomPrisonerControl>getObjectControl(AbstractRoomController.ObjectType.PRISONER).free(entityId);
            stateMachine.changeState(CreatureState.IDLE);
        } else if (isStopped()) {
            Point belowDoor = new Point(door.x, door.y + 1);
            createNavigation(tile, tile.equals(belowDoor) ? door : belowDoor, null);
        }
        return true;
    }

    @Override
    public boolean isEscapingPrison() {
        return entityData.getComponent(entityId, PrisonEscape.class) != null;
    }

    private boolean isFleeing(EntityId entity) {

        // A scout on its way to a Guard Room runs away too (DK II 0x45F000)
        GuardCall guardCall = entityData.getComponent(entity, GuardCall.class);
        if (guardCall != null && guardCall.room != null) {
            return true;
        }
        CreatureAi creatureAi = entityData.getComponent(entity, CreatureAi.class);
        if (creatureAi != null) {
            return creatureAi.getCreatureState() == CreatureState.FLEE;
        }

        return false;
    }

    @Override
    public void imprison(short playerId, EntityId roomId) {
        Health health = entityData.getComponent(entityId, Health.class);
        if (health == null) {
            logger.log(Level.INFO, "Tried to imprison me but I don't have any health left!");
            return;
        }

        // In DK II the health of a knocked out creature is its dying time in ticks
        // (DKII.EXE 0x4B2CE0, 0x4599D0). The Prison takes it in with a tenth of its
        // maximum health on top (0x4E2C70)
        int healthLeft = health.health;
        Unconscious unconscious = entityData.getComponent(entityId, Unconscious.class);
        if (unconscious != null) {
            double timeLeft = gameSettings.get(Variable.MiscVariable.MiscType.CREATURE_DYING_STATE_DURATION_SECONDS).getValue()
                    - (gameTimer.getGameTime() - unconscious.startTime);
            healthLeft = (int) (timeLeft * levelInfo.getLevelData().getGameLevel().getTicksPerSec());
        }
        entityData.setComponent(entityId, new Health(Math.clamp(healthLeft + health.maxHealth / 10, 1, health.maxHealth), health.maxHealth));
        entityData.removeComponent(entityId, Unconscious.class);
        entityData.setComponent(entityId, new CreatureImprisoned(gameTimer.getGameTime(), gameTimer.getGameTime()));
        entityData.setComponent(entityId, new Stored(roomId, AbstractRoomController.ObjectType.PRISONER));

        // Switch the control to the imprisoning player
        Owner owner = entityData.getComponent(entityId, Owner.class);
        entityData.setComponent(entityId, new Owner(owner.ownerId, playerId));

        stateMachine.changeState(CreatureState.IMPRISONED);
    }

    @Override
    public boolean isStateTimeExceeded() {
        double timeSpent = gameTimer.getGameTime() - entityData.getComponent(entityId, CreatureAi.class).stateStartTime;
        double stateTargetTime;

        switch (stateMachine.getCurrentState()) {
            case STUNNED -> {

                // A frozen creature stands stunned until it thaws. Otherwise the creature lies there for its stun
                // time, an Imp has none, and then gets up, cutting its stunned animation short (DKII.EXE 0x481020,
                // 0x4810E0: the stunned instance 0x34 can be interrupted)
                if (entityData.getComponent(entityId, Frozen.class) != null) {
                    return false;
                }
                stateTargetTime = entityData.getComponent(entityId, CreatureComponent.class).stunDuration;
            }
            case FALLEN -> {

                // Never shorter than the fall itself, imps for example have no stun duration at all
                stateTargetTime = Math.max(entityData.getComponent(entityId, CreatureComponent.class).stunDuration,
                        getAnimationTime(creature, Creature.AnimationType.FALLBACK));
            }
            case GETTING_UP -> {
                stateTargetTime = getAnimationTime(creature, Creature.AnimationType.GET_UP);
            }
            case ENTERING_DUNGEON -> {
                stateTargetTime = getAnimationTime(creature, Creature.AnimationType.ENTRANCE);
            }
            case BLOWING_HORN -> {
                // The three converted IMP_Horn clips run for 3, 7.3 and 1 2/3 seconds.
                stateTargetTime = 3 + 7.3 + 5.0 / 3;
            }
            case TELLING_OFF -> {
                stateTargetTime = getAnimationTime(creature, Creature.AnimationType.MELEE_ATTACK);
            }
            case MELEE_ATTACK -> {

                // The swing plays its start part, the swing and its end part one after another at the animation's
                // frame rate, a part carrying the time left over from the one before it into the next (0x4B3C10,
                // 0x4B41E0). The swing ends on the turn after the turn its last frame is reached (0x496AA0). A
                // Knight's 9 + 30 + 11 frames at 18 fps take 11.1 turns at 4 turns a second, so it swings every 13
                // turns
                ArtResource swing = creature.getAnimation(entityData.getComponent(entityId, CreatureMeleeAttack.class).swipe
                        ? Creature.AnimationType.SWIPE : Creature.AnimationType.MELEE_ATTACK);
                stateTargetTime = 0;
                if (swing != null) {
                    int ticksPerSec = levelInfo.getLevelData().getGameLevel().getTicksPerSec();
                    int fps = swing.<Number>getData(ArtResource.KEY_FPS).intValue();
                    int frames = swing.<Number>getData(ArtResource.KEY_FRAMES).intValue();
                    if (swing.getFlags().contains(ArtResource.ArtResourceFlag.HAS_START_ANIMATION)) {
                        frames += swing.<Number>getData(ArtResource.KEY_START_AF).intValue();
                    }
                    if (swing.getFlags().contains(ArtResource.ArtResourceFlag.HAS_END_ANIMATION)) {
                        frames += swing.<Number>getData(ArtResource.KEY_END_AF).intValue();
                    }
                    int turns = (frames * ticksPerSec + fps - 1) / fps + 1;

                    // The state ends on the turn after this time, and the FIGHT turn after it is the last turn of the
                    // swing, where the next swing can start
                    stateTargetTime = (turns - 2) / (double) ticksPerSec;
                }
            }
            case CAST_SPELL -> {
                stateTargetTime = getAnimationTime(creature, Creature.AnimationType.CAST_SPELL);
            }
            case EATING -> {
                stateTargetTime = getAnimationTime(creature, Creature.AnimationType.EATING);
            }
            case CELEBRATING -> {
                stateTargetTime = BIG_WINNER_CELEBRATION_SECONDS;
            }
            case CHICKEN -> {
                stateTargetTime = entityData.getComponent(entityId, CreatureAi.class).stateDuration;
            }
            case FLEE -> {
                // I couldn't find a variable for this, so lets use this for now
                stateTargetTime = gameSettings.get(Variable.MiscVariable.MiscType.IMP_IDLE_DELAY_BEFORE_REEVALUATION_SECONDS).getValue();
            }
            default -> {
                stateTargetTime = Double.MAX_VALUE;
            }
        }

        return stateTargetTime < timeSpent;
    }

    /**
     * How long one round of a creature's animation takes
     *
     * @param creature the creature
     * @param animation the animation
     * @return the time in seconds, 0 if the creature doesn't have the animation
     */
    public static double getAnimationTime(Creature creature, Creature.AnimationType animation) {
        // TODO: we could cache and calculate these for all centrally, also include the starting and ending animation
        ArtResource animationResource = creature.getAnimation(animation);
        if (animationResource == null) {
            return 0;
        }

        int frames = animationResource.getData("frames");
        int fps = animationResource.getData("fps");

        return frames / (double) fps;
    }

    @Override
    public boolean isClaimed() {
        return Player.NEUTRAL_PLAYER_ID != getOwnerId();
    }

    @Override
    public boolean isHungry() {
        CreatureHunger creatureHunger = entityData.getComponent(entityId, CreatureHunger.class);
        if (creatureHunger == null) {
            return false;
        }

        // Every hunger rate seconds without a meal adds another meal to the need, and the clock starts again
        float hungerRate = creature.getAttributes().getHungerRate();
        int mealsMissed = hungerRate > 0 ? (int) ((gameTimer.getGameTime() - creatureHunger.lastEatTime) / hungerRate) : 0;
        TaskComponent task = entityData.getComponent(entityId, TaskComponent.class);
        if (mealsMissed > 0 && task != null && task.taskType == TaskType.GAMBLE && task.taskStarted) {

            // No hunger builds up while gambling: DK II's Casino states have flag 8 in the state table (0x47BBE0),
            // and 0x477C20 adds no meal while it is set. Its clock runs on, so we hold it at one meal due, which
            // the creature owes as soon as it stops
            CreatureHunger held = new CreatureHunger(gameTimer.getGameTime() - hungerRate, creatureHunger.amountNeeded);
            held.lastEatAttemptTime = creatureHunger.lastEatAttemptTime;
            entityData.setComponent(entityId, held);

            return creatureHunger.amountNeeded > 0;
        }
        if (mealsMissed > 0) {
            CreatureComponent creatureComponent = entityData.getComponent(entityId, CreatureComponent.class);
            CreatureHunger updated = new CreatureHunger(creatureHunger.lastEatTime + mealsMissed * hungerRate,
                    creatureHunger.amountNeeded + mealsMissed * creatureComponent.hungerFill);
            updated.lastEatAttemptTime = creatureHunger.lastEatAttemptTime;
            entityData.setComponent(entityId, updated);

            return true;
        }

        return creatureHunger.amountNeeded > 0;
    }

    @Override
    public boolean goToEat() {
        return startEatAttempt() && taskManager.assignEatTask(this);
    }

    private boolean startEatAttempt() {
        double gameTime = gameTimer.getGameTime();
        CreatureHunger hunger = entityData.getComponent(entityId, CreatureHunger.class);
        if (hunger == null || gameTime - hunger.lastEatAttemptTime
                < EAT_ATTEMPT_INTERVAL_TICKS / (double) levelInfo.getLevelData().getGameLevel().getTicksPerSec()) {
            return false;
        }
        // Native attempts are throttled to one per four ticks
        CreatureHunger updated = new CreatureHunger(hunger.lastEatTime, hunger.amountNeeded);
        updated.lastEatAttemptTime = gameTime;
        entityData.setComponent(entityId, updated);
        return true;
    }

    @Override
    public boolean goGambling() {

        // As in the original, the wish only depends on the gold held, the stake is the money mode one.
        // The big winner has stopped gambling (the Gamble task is not valid for it), so it doesn't wish for it
        return !isWorker() && getOwnerId() >= Player.KEEPER1_ID
                && entityData.getComponent(entityId, CasinoBigWinner.class) == null && getGold() > Math.abs(
                gameSettings.get(Variable.MiscVariable.MiscType.GAMBLING_MODIFY_CREATURE_MONEY_MONEY_PER_SECOND).getValue())
                && taskManager.assignTask(this, Creature.JobType.DRINK);
    }

    @Override
    public boolean goGamblingAfterPay() {
        if (entityData.getComponent(entityId, GamblingAfterPay.class) == null) {
            return false;
        }
        entityData.removeComponent(entityId, GamblingAfterPay.class);

        // Only the duties that fatigue interrupts too, not what the creature has to see through
        Task task = getAssignedTask();
        return task != null && (task.getTaskType() == TaskType.TRAIN || task.getTaskType() == TaskType.RESEARCH
                || task.getTaskType() == TaskType.COLLECT_PAY)
                && goGambling();
    }

    @Override
    public boolean goToCollectPay() {
        CreaturePay pay = entityData.getComponent(entityId, CreaturePay.class);
        double gameTime = gameTimer.getGameTime();
        if (pay == null || pay.unpaid <= 0 || pay.attempts >= CreaturePay.MAX_COLLECTION_ATTEMPTS || gameTime < pay.nextAttemptTime) {
            return false;
        }
        if (taskManager.assignCollectPayTask(this)) {
            return true;
        }

        // No gold room with gold in it that we can reach, that is a try that got nothing
        entityData.setComponent(entityId, new CreaturePay(pay.unpaid, pay.attempts + 1, gameTime
                + gameSettings.get(Variable.MiscVariable.MiscType.DELAY_BEFORE_PAY_REEVALUATION_SECONDS).getValue(), false));
        return false;
    }

    @Override
    public void eat(IEntityController target) {

        // Ok, first we destroy the entity we are eating so that nobody else gets it
        Health health = entityData.getComponent(target.getEntityId(), Health.class);
        if (health != null) {
            target.remove();

            if (EAT_INTERRUPTIBLE_STATES.contains(stateMachine.getCurrentState())) {
                stateMachine.changeState(CreatureState.EATING);
            } else if (!isIncapacitated()) {
                sate();
            }
        }
    }

    @Override
    public void sate() {

        // Like in DK II, a creature that isn't hungry gets nothing from a chicken
        if (!isHungry()) {
            return;
        }
        CreatureHunger creatureHunger = entityData.getComponent(entityId, CreatureHunger.class);
        if (creatureHunger.amountNeeded > 0) {

            // Every chicken starts the hunger clock again
            entityData.setComponent(entityId, new CreatureHunger(gameTimer.getGameTime(), creatureHunger.amountNeeded - 1));
        }

        // Every chicken eaten clears the no-food anger
        CreatureMood mood = entityData.getComponent(entityId, CreatureMood.class);
        if (mood != null && mood.noFood != 0) {
            entityData.setComponent(entityId, mood.clear(CreatureMood.REASON_NO_FOOD));
        }

        // Increase health
        setDamage(-creature.getAttributes().getHpFromChicken());
    }

    @Override
    public boolean collectWinnings() {
        return entityData.getComponent(entityId, CasinoBigWinner.class) != null && taskManager.assignCollectWinningsTask(this);
    }

    @Override
    public boolean goToDisco() {
        if (isWorker() || getOwnerId() < Player.KEEPER1_ID || creature.getAnimation(Creature.AnimationType.DANCE) == null) {
            return false;
        }

        // Dance where we stand if we are in the disco already
        if (isAtDisco()) {
            return true;
        }
        for (EntityId casino : entityData.findEntities(new FieldFilter<>(Owner.class, "ownerId", getOwnerId()), CasinoDisco.class, Owner.class)) {
            IRoomController room = mapController.getRoomController(casino);
            if (room != null) {
                List<Point> coordinates = new ArrayList<>(room.getRoomInstance().getCoordinates());
                coordinates.removeIf(p -> !room.isTileAccessible(null, p));
                Point destination = Utils.getRandomItem(coordinates);
                return destination != null && !createNavigation(getCreatureCoordinates(), destination, null);
            }
        }

        return false;
    }

    @Override
    public boolean isAtDisco() {
        IRoomController room = mapController.getRoomControllerByCoordinates(getCreatureCoordinates());
        return room != null && room.getOwnerId() == getOwnerId()
                && entityData.getComponent(room.getEntityId(), CasinoDisco.class) != null;
    }

    @Override
    public void makeHungry() {
        CreatureHunger creatureHunger = entityData.getComponent(entityId, CreatureHunger.class);
        makeHungry(creatureHunger);
    }

    private void makeHungry(CreatureHunger creatureHunger) {
        CreatureComponent creatureComponent = entityData.getComponent(entityId, CreatureComponent.class);
        entityData.setComponent(entityId, new CreatureHunger(creatureHunger.lastEatTime, creatureComponent.hungerFill));
    }

    @Override
    public void setWillFight(boolean willFight) {
        if (willFight) {
            entityData.removeComponent(entityId, Peaceful.class);
        } else {
            entityData.setComponent(entityId, new Peaceful());
        }
    }

    @Override
    public int getResearchPerTick() {
        CreatureComponent creatureComponent = entityData.getComponent(entityId, CreatureComponent.class);
        int pointsPerTick = creatureComponent.researchPerTick;

        // A slapped creature researches faster, DK II adds the bonus on the
        // first tick of every second (DKII.EXE 0x4C2DC0)
        int ticksPerSecond = levelInfo.getLevelData().getGameLevel().getTicksPerSec();
        if (isSlapped() && Math.round(gameTimer.getGameTime() * ticksPerSecond) % ticksPerSecond == 0) {
            int bonusPercentage = (int) gameSettings.get(Variable.MiscVariable.MiscType.INCREASED_WORK_RATE_PECENTAGE_FROM_SLAPPING).getValue();
            pointsPerTick += ticksPerSecond * ticksPerSecond * bonusPercentage * pointsPerTick / 100;
        }
        return pointsPerTick;
    }

    @Override
    public int getManufacturePerTick() {
        CreatureComponent creatureComponent = entityData.getComponent(entityId, CreatureComponent.class);
        return creatureComponent.manufacturePerTick;
    }

    @Override
    public void giveObject(IObjectController object) {
        if (object.getType() == AbstractRoomController.ObjectType.GOLD) {

            // Take only what we can carry, the rest stays in the pile
            Gold pile = entityData.getComponent(object.getEntityId(), Gold.class);
            int amount = Math.min(pile.gold, getMaxGold() - getGold());
            addGold(amount);
            if (amount < pile.gold) {
                entityData.setComponent(object.getEntityId(), new Gold(pile.gold - amount, pile.maxGold));
            } else {
                entityData.removeComponent(object.getEntityId(), Gold.class);
                object.remove();
            }
        } else {
            logger.log(Level.WARNING, "Object {0} receiving not specified!", object.getType());
        }
    }

    @Override
    public void stopRecuperating() {
        entityData.removeComponent(entityId, CreatureRecuperating.class);
        setLairVisible(true);
    }

    @Override
    public boolean isRecuperating() {
        return entityData.getComponent(entityId, CreatureRecuperating.class) != null;
    }

    @Override
    public void playAnimation(Creature.AnimationType animation) {
        entityData.setComponent(entityId, new CreatureViewState(creature.getCreatureId(), gameTimer.getGameTime(), animation));
    }

    @Override
    public void turnIntoChicken(double duration) {
        if (creature.getFlags().contains(Creature.CreatureFlag.IS_IMMUNE_TO_CHICKEN)) {
            return;
        }

        // Drop whatever we were doing, unless we are not in control of ourselves
        if (entityData.getComponent(entityId, Possessed.class) == null
                && CHICKEN_INTERRUPTIBLE_STATES.contains(stateMachine.getCurrentState())) {
            stateMachine.changeState(CreatureState.CHICKEN);
            entityData.setComponent(entityId, new CreatureAi(gameTimer.getGameTime(), CreatureState.CHICKEN,
                    creature.getId(), null, duration));
        }
    }

    private boolean isChicken(EntityId entity) {
        CreatureAi creatureAi = entityData.getComponent(entity, CreatureAi.class);
        return creatureAi != null && creatureAi.getCreatureState() == CreatureState.CHICKEN;
    }

    @Override
    public void setPossession(boolean possessed) {
        if (possessed) {
            startPossession();
        } else {
            endPossession();
        }
    }

    @Override
    public void setMovementSpeed(boolean running) {
        Mobile mobile = entityData.getComponent(entityId, Mobile.class);
        CreatureComponent attributes = entityData.getComponent(entityId, CreatureComponent.class);
        if (mobile == null || attributes == null) {
            return;
        }
        entityData.setComponent(entityId, new Mobile(mobile.canFly, mobile.canWalkOnWater,
                mobile.canWalkOnLava, running ? attributes.runSpeed : attributes.speed, running));
    }

    @Override
    public void setPossessedMovement(Vector2f direction, float rotation, float pitch, byte speedMode) {
        // Use the level scaled speeds, same as the AI movement does
        Creature.Attributes attributes = creature.getAttributes();
        CreatureComponent creatureComponent = entityData.getComponent(entityId, CreatureComponent.class);
        float walkSpeed = creatureComponent != null ? creatureComponent.speed : attributes.getSpeed();
        float runSpeed = creatureComponent != null ? creatureComponent.runSpeed : attributes.getRunSpeed();
        float speed = switch (speedMode) {
            case PossessedMovement.SPEED_RUN -> runSpeed;
            case PossessedMovement.SPEED_CREEP -> attributes.getShuffleSpeed();
            default -> walkSpeed;
        };
        Vector2f normalizedDirection = direction.lengthSquared() > 0 ? direction.normalize() : new Vector2f();
        if (normalizedDirection.lengthSquared() > 0) {

            // Backing up and strafing are slower than walking forward, relative to the facing
            Vector2f facing = new Vector2f(FastMath.sin(rotation), FastMath.cos(rotation));
            float forward = normalizedDirection.dot(facing);
            float sideways = normalizedDirection.x * facing.y - normalizedDirection.y * facing.x;
            speed *= new Vector2f(forward * (forward < 0 ? POSSESSED_BACKWARD_SPEED_FACTOR : 1f),
                    sideways * POSSESSED_STRAFE_SPEED_FACTOR).length();
        }
        speed *= getFirstPersonPercentage(Variable.CreatureStats.StatType.SPEED_TILES_PER_SECOND) / 100f;
        entityData.setComponent(entityId, new PossessedMovement(normalizedDirection, rotation, pitch, speed));
    }

    @Override
    public void setPossessedAttack(boolean attacking, int spell) {
        Possessed possessed = entityData.getComponent(entityId, Possessed.class);
        if (possessed == null) {
            return;
        }

        // A frozen creature takes no attack input, what was pending is dropped too
        if (entityData.getComponent(entityId, Frozen.class) != null) {
            if (possessed.isAttackPending()) {
                entityData.setComponent(entityId, new Possessed(possessed.manaDrain, possessed.manaCheckTime, false, Double.NaN));
            }
            return;
        }
        if (attacking) {
            entityData.setComponent(entityId, new Possessed(possessed.manaDrain, possessed.manaCheckTime, true, gameTimer.getGameTime(), spell));
        } else if (possessed.isAttackPending()) {

            // A click shorter than a logic tick still gets its one swing
            double pressTime = hasSwungSince(possessed) ? Double.NaN : possessed.attackPressTime;
            entityData.setComponent(entityId, new Possessed(possessed.manaDrain, possessed.manaCheckTime, false, pressTime, possessed.attackSpell));
        }
    }

    private boolean hasSwungSince(Possessed possessed) {
        Attack attack;
        if (possessed.attackSpell > 0) {
            EntityId spellEntity = getPossessedSpell(possessed.attackSpell);
            attack = spellEntity != null ? entityData.getComponent(spellEntity, CreatureSpell.class) : null;
        } else {
            attack = entityData.getComponent(entityId, CreatureMeleeAttack.class);
        }
        return attack == null || (attack.attactStartTime != null && attack.attactStartTime >= possessed.attackPressTime);
    }

    @Override
    public void executePossessedAttack() {
        Possessed possessed = entityData.getComponent(entityId, Possessed.class);
        if (possessed != null && possessed.attackSpell > 0) {
            castPossessedSpell(possessed.attackSpell);
            return;
        }

        CreatureMeleeAttack meleeAttack = entityData.getComponent(entityId, CreatureMeleeAttack.class);
        Position position = entityData.getComponent(entityId, Position.class);
        if (meleeAttack == null || position == null) {
            return;
        }

        // A frozen creature can neither hit nor dig, and the recharge timestamp is left as it was
        if (entityData.getComponent(entityId, Frozen.class) != null) {
            return;
        }

        // The creature fights differently in first person, see the first person stats
        CreatureMeleeAttack firstPersonAttack = new CreatureMeleeAttack(meleeAttack);
        firstPersonAttack.damage = firstPersonAttack.damage * getFirstPersonPercentage(Variable.CreatureStats.StatType.MELEE_DAMAGE) / 100;
        firstPersonAttack.rechargeTime = firstPersonAttack.rechargeTime * getFirstPersonPercentage(Variable.CreatureStats.StatType.MELEE_RECHARGE_TIME_SECONDS) / 100
                * getFirstPersonRechargeModifyPercentage() / 100;
        if (!isAttackRecharged(firstPersonAttack)) {
            return;
        }

        // Nothing to hit, a worker digs but others don't swing at all
        EntityId target = getPossessedAttackTarget(position);
        if (target != null) {
            hitWithMelee(target, meleeAttack, firstPersonAttack.damage);
        } else if (isWorker() && digTileInFront(position)) {
            entityData.setComponent(entityId, new CreatureMeleeAttack(meleeAttack, gameTimer.getGameTime()));
        } else {
            return;
        }

        // The dig is an action of its own, with its own sound (0x514830)
        entityData.setComponent(entityId, new CreatureViewState(creature.getCreatureId(), gameTimer.getGameTime(),
                target != null ? Creature.AnimationType.MELEE_ATTACK : Creature.AnimationType.DIG));
    }

    /**
     * Casts a spell of the possessed creature, if it has recharged
     * (0x514830). It is aimed at the creature closest to where the possessed
     * creature looks, or straight ahead if there is none.
     *
     * @param spell 1 to 3, the creature's spell in the order the creature has
     * them
     */
    private void castPossessedSpell(int spell) {
        EntityId spellEntity = getPossessedSpell(spell);
        Position position = entityData.getComponent(entityId, Position.class);
        if (spellEntity == null || position == null) {
            return;
        }

        // In first person the recharge time is scaled as the melee attack's is (0x4F7AB0)
        CreatureSpell attack = entityData.getComponent(spellEntity, CreatureSpell.class);
        CreatureSpell firstPersonAttack = new CreatureSpell(attack.creatureSpellId, entityId, attack.rechargeTime
                * getFirstPersonPercentage(Variable.CreatureStats.StatType.MELEE_RECHARGE_TIME_SECONDS) / 100
                * getFirstPersonRechargeModifyPercentage() / 100, attack.range);
        firstPersonAttack.attactStartTime = attack.attactStartTime;
        toniarts.openkeeper.tools.convert.map.CreatureSpell creatureSpell = levelInfo.getLevelData().getCreatureSpellById(attack.creatureSpellId);
        Set<CreatureSpellFlag> flags = creatureSpell.getFlags();
        if (!isAttackRecharged(firstPersonAttack) || flags.contains(CreatureSpellFlag.IMP_HASTE)) {
            return;
        }

        // The Imp's teleport is no cast, and it recharges even with no heart to go to
        if (flags.contains(CreatureSpellFlag.IMP_TELEPORT)) {
            teleportToDungeonHeart(position);
            entityData.setComponent(spellEntity, new CreatureSpell(attack, gameTimer.getGameTime()));
            return;
        }

        EntityId target = flags.contains(CreatureSpellFlag.CAST_ON_SELF) ? entityId
                : getPossessedSpellTarget(position, flags.contains(CreatureSpellFlag.CREATURE));
        if (target != null) {
            entityData.setComponent(entityId, new CastShot(attack.creatureSpellId, target, attack.range,
                    gameTimer.getGameTime() + getShotDelay(attack.creatureSpellId)));
            releaseCastShot();
        } else {
            PossessedMovement movement = entityData.getComponent(entityId, PossessedMovement.class);
            float pitch = movement != null ? movement.pitch : 0;
            Vector3f ahead = getViewDirection(position.rotation, pitch).multLocal(attack.range);
            Vector3f start = getShotPosition(attack.creatureSpellId, position.position.add(ahead));
            if (!shotsController.fireShot(creatureSpell.getShotTypeId(), creatureSpell.getShotData1(), creatureSpell.getShotData2(),
                    getOwnerId(), start, start.add(ahead), entityId, attack.range)) {
                return;
            }
        }
        entityData.setComponent(spellEntity, new CreatureSpell(attack, gameTimer.getGameTime()));
        entityData.setComponent(entityId, new CreatureViewState(creature.getCreatureId(), gameTimer.getGameTime(), Creature.AnimationType.CAST_SPELL));
    }

    /**
     * Teleports the possessed Imp to the first tile of its keeper's dungeon
     * heart, its top left corner, which can always be walked on. In DK II it's
     * the heart closest to it (0x514830, 0x4C61C0). Where it looks doesn't
     * matter.
     *
     * @param position the position of the Imp
     */
    private void teleportToDungeonHeart(Position position) {
        Keeper keeper = levelInfo.getPlayer(getOwnerId());
        Point heart = keeper != null ? keeper.getDungeonHeartLocation() : null;
        if (heart != null) {
            Point corner = mapController.getRoomControllerByCoordinates(heart).getRoomInstance().getCoordinates().getFirst();
            Vector3f destination = WorldUtils.pointToVector3f(corner).setY(WorldUtils.FLOOR_HEIGHT);
            gameEventService.emitEffect(IMP_TELEPORT_OUT_EFFECT, position.position, 0);
            gameEventService.emitEffect(IMP_TELEPORT_IN_EFFECT, destination, 0);
            entityData.setComponent(entityId, new Position(position.rotation, destination));
        }
    }

    /**
     * The direction a possessed creature looks in
     *
     * @param rotation the facing of the creature
     * @param pitch the pitch of the view, positive looking up, in radians
     * @return the unit vector of the view
     */
    private static Vector3f getViewDirection(float rotation, float pitch) {
        return new Vector3f(FastMath.sin(rotation) * FastMath.cos(pitch), FastMath.sin(pitch),
                FastMath.cos(rotation) * FastMath.cos(pitch));
    }

    /**
     * Finds the possessed creature's spell, the creature only has the spells
     * of its level
     *
     * @param spell 1 to 3, the creature's spell in the order the creature has
     * them
     * @return the creature spell entity, {@code null} if the creature doesn't
     * have the spell
     */
    private EntityId getPossessedSpell(int spell) {
        if (spell < 1 || spell > creature.getSpells().size()) {
            return null;
        }

        short creatureSpellId = creature.getSpells().get(spell - 1).getCreatureSpellId();
        CreatureSpells creatureSpells = entityData.getComponent(entityId, CreatureSpells.class);
        if (creatureSpells == null) {
            return null;
        }
        for (EntityId spellEntity : creatureSpells.creatureSpells) {
            if (entityData.getComponent(spellEntity, CreatureSpell.class).creatureSpellId == creatureSpellId) {
                return spellEntity;
            }
        }

        return null;
    }

    /**
     * Finds what a possessed creature's spell aims at (0x515520): the creature
     * closest to where the possessed creature looks. It has to be within the
     * first person accuracy, which DK II compares to one minus the cosine of
     * the angle off the view as FIRST_PERSON_ACCURACY_ANGLE_DEGREES / 720. So
     * the 45 of the levels lets through about 20 degrees. The view includes
     * its pitch, and DK II also wants a line of sight to the creature
     * (0x4512F0), here that is no solid tile in between. Doors are not
     * checked.
     *
     * @param position the position of the possessed creature
     * @param ownCreatures whether the spell is for our own creatures rather
     * than the enemy's
     * @return the target, {@code null} if there is nothing to aim at
     */
    private EntityId getPossessedSpellTarget(Position position, boolean ownCreatures) {
        Variable.MiscVariable accuracy = gameSettings.get(Variable.MiscVariable.MiscType.FIRST_PERSON_ACCURACY_ANGLE_DEGREES);
        float bestOffView = (accuracy != null ? accuracy.getValue() : 45) / 720f;
        EntityId bestTarget = null;
        PossessedMovement movement = entityData.getComponent(entityId, PossessedMovement.class);
        Vector3f view = getViewDirection(position.rotation, movement != null ? movement.pitch : 0);
        Point center = WorldUtils.vectorToPoint(position.position);
        int reach = (int) FastMath.ceil(FastMath.sqrt(POSSESSED_SPELL_REACH_SQUARED));
        for (int x = center.x - reach; x <= center.x + reach; x++) {
            for (int y = center.y - reach; y <= center.y + reach; y++) {
                IMapTileInformation tile = mapController.getMapData().getTile(x, y);
                if (tile == null) {
                    continue;
                }

                for (EntityId entity : entityPositionLookup.getEntitiesInLocation(tile)) {
                    Owner owner = entityData.getComponent(entity, Owner.class);
                    Vector3f targetPosition = getPosition(entityData, entity);
                    if (owner == null || targetPosition == null || entityId.equals(entity) || !creaturesController.isValidEntity(entity)
                            || isIncapacitated(entity) || (owner.ownerId == getOwnerId()) != ownCreatures) {
                        continue;
                    }

                    float dx = targetPosition.x - position.position.x;
                    float dz = targetPosition.z - position.position.z;
                    float distanceSquared = dx * dx + dz * dz;
                    if (distanceSquared >= POSSESSED_SPELL_REACH_SQUARED || distanceSquared == 0) {
                        continue;
                    }

                    float dy = targetPosition.y - position.position.y;
                    float offView = 1 - (view.x * dx + view.y * dy + view.z * dz) / FastMath.sqrt(distanceSquared + dy * dy);
                    if (offView < bestOffView && hasLineOfSight(position.position, targetPosition)) {
                        bestOffView = offView;
                        bestTarget = entity;
                    }
                }
            }
        }

        return bestTarget;
    }

    /**
     * Whether there are no solid tiles between two points on the map. The
     * tiles the points are on don't count.
     */
    private boolean hasLineOfSight(Vector3f from, Vector3f to) {
        Point startTile = WorldUtils.vectorToPoint(from);
        Point endTile = WorldUtils.vectorToPoint(to);
        float dx = to.x - from.x;
        float dz = to.z - from.z;
        int steps = (int) FastMath.ceil(Math.max(Math.abs(dx), Math.abs(dz)) / 0.25f);
        for (int i = 1; i < steps; i++) {
            Point tile = WorldUtils.vectorToPoint(from.x + dx * i / steps, from.z + dz * i / steps);
            if (!tile.equals(startTile) && !tile.equals(endTile) && mapController.isSolid(tile)) {
                return false;
            }
        }

        return true;
    }

    /**
     * Finds what the possessed creature hits: the nearest target on the tiles
     * around it that is within the cone in front of it. The melee range of the
     * creature doesn't matter here.
     *
     * @param position the position of the possessed creature
     * @return the target to hit, or {@code null} if there is nothing to hit
     */
    private EntityId getPossessedAttackTarget(Position position) {
        EntityId nearestTarget = null;
        float nearestDistance = Float.MAX_VALUE;
        for (Point tile : WorldUtils.getSurroundingTiles(mapController.getMapData(), WorldUtils.vectorToPoint(position.position), true)) {
            for (EntityId entity : entityPositionLookup.getEntitiesInLocation(tile)) {
                float distance = getDistanceToCreature(entity);
                if (distance < nearestDistance && isPossessedAttackTarget(entity) && isInFront(position, entity)) {
                    nearestDistance = distance;
                    nearestTarget = entity;
                }
            }
        }

        return nearestTarget;
    }

    /**
     * Can the possessed creature hit the entity with its melee attack. Any
     * creature but our own, also neutral and allied ones. Doors, traps and the
     * Dungeon Heart can be added here.
     *
     * @param entity the entity in reach
     * @return true if the entity is something to hit
     */
    private boolean isPossessedAttackTarget(EntityId entity) {
        Owner owner = entityData.getComponent(entity, Owner.class);
        return !entityId.equals(entity) && creaturesController.isValidEntity(entity)
                && owner != null && owner.ownerId != getOwnerId() && !isIncapacitated(entity);
    }

    private boolean isInFront(Position position, EntityId entity) {
        Vector3f targetPosition = getPosition(entityData, entity);
        float dx = targetPosition.x - position.position.x;
        float dz = targetPosition.z - position.position.z;
        float length = FastMath.sqrt(dx * dx + dz * dz);
        if (length == 0) {
            return true;
        }

        float facing = (FastMath.sin(position.rotation) * dx + FastMath.cos(position.rotation) * dz) / length;
        return facing >= POSSESSED_ATTACK_MIN_FACING;
    }

    /**
     * A possessed worker digs the tile next to it in the direction it is
     * facing. Dirt, gold, gems and walls can be dug, also our own walls.
     *
     * @param position the position of the possessed worker
     * @return true if there was something to dig
     */
    private boolean digTileInFront(Position position) {
        float x = FastMath.sin(position.rotation);
        float z = FastMath.cos(position.rotation);
        Point tile = WorldUtils.vectorToPoint(position.position);
        if (Math.abs(x) >= Math.abs(z)) {
            tile = new Point(tile.x + (x > 0 ? 1 : -1), tile.y);
        } else {
            tile = new Point(tile.x, tile.y + (z > 0 ? 1 : -1));
        }

        IMapTileInformation mapTile = mapController.getMapData().getTile(tile);
        if (mapTile == null) {
            return false;
        }
        Set<Terrain.TerrainFlag> flags = mapController.getTerrain(mapTile).getFlags();
        if (!flags.contains(Terrain.TerrainFlag.SOLID)) {
            return false;
        }
        if (flags.contains(Terrain.TerrainFlag.IMPENETRABLE) && mapTile.getGold() <= 0) {
            gameEventService.emit(GameEventType.POSSESSED_DIG_BLOCKED, entityId, position.position);
            return false;
        }

        addGold(mapController.damageTile(tile, getOwnerId(), this));
        return true;
    }

    private void startPossession() {
        if (entityData.getComponent(entityId, Possessed.class) != null) {
            return;
        }

        CreatureComponent creatureComponent = entityData.getComponent(entityId, CreatureComponent.class);
        int manaDrain = creatureComponent != null ? creatureComponent.posessionManaCost : 0;
        if (isPossessionUpgraded()) {
            manaDrain = manaDrain * (int) gameSettings.get(Variable.MiscVariable.MiscType.UPGRADED_POSSESSION_COST_PERCENTAGE).getValue() / 100;
        }
        Mana mana = entityData.getComponent(entityId, Mana.class);
        entityData.setComponent(entityId, new Mana(mana != null ? mana.manaGeneration - manaDrain : -manaDrain));
        entityData.setComponent(entityId, new Possessed(manaDrain, gameTimer.getGameTime()));
        entityData.removeComponent(entityId, CreatureAi.class);
        entityData.removeComponent(entityId, Navigation.class);
        unassingCurrentTask();
    }

    /**
     * DK II charges less for possessing once the keeper has upgraded the
     * Possession spell (DKII.EXE 0x4C17A0 and 0x4C10E0)
     *
     * @return whether the owner has upgraded the Possession spell
     */
    private boolean isPossessionUpgraded() {
        Keeper keeper = levelInfo.getPlayer(getOwnerId());
        return keeper != null && keeper.getAvailableSpells().stream()
                .anyMatch(spell -> spell.isUpgraded()
                && levelInfo.getLevelData().getKeeperSpellById(spell.getId()).getTargetRule() == KeeperSpell.TargetRule.POSESSION);
    }

    private void endPossession() {
        Possessed possessed = entityData.getComponent(entityId, Possessed.class);
        if (possessed == null) {
            return;
        }

        // Return the mana flow
        Mana mana = entityData.getComponent(entityId, Mana.class);
        int manaGeneration = (mana != null ? mana.manaGeneration : 0) + possessed.manaDrain;
        if (manaGeneration == 0) {
            entityData.removeComponent(entityId, Mana.class);
        } else {
            entityData.setComponent(entityId, new Mana(manaGeneration));
        }

        entityData.removeComponent(entityId, PossessedMovement.class);
        entityData.removeComponent(entityId, Possessed.class);
        entityData.setComponent(entityId, new CreatureAi(gameTimer.getGameTime(), CreatureState.IDLE, getCreature().getCreatureId()));
    }

    @Override
    public void convertCreature(short playerId) {
        removeFromRoomStrorage();

        // Remove our lair from the last player
        removeLair();

        // Set new owner
        changeOwner(entityId, playerId);

        // Remove good player stuff. It leaves its hero party too (DKII.EXE 0x48D050)
        entityData.removeComponent(entityId, Objective.class);
        Party party = entityData.getComponent(entityId, Party.class);
        if (party != null) {
            entityData.setComponent(entityId, new Party(party.partyId, false));
        }

        // Reset AI
        getStateMachine().changeState(CreatureState.IDLE);
    }

    @Override
    public void turncoat(short playerId, double duration) {
        if (creature.getFlags().contains(Creature.CreatureFlag.IS_IMMUNE_TO_TURNCOAT)) {
            return;
        }

        entityData.setComponent(entityId, new Turncoat(playerId, gameTimer.getGameTime() + duration));
    }

    @Override
    public void rebel() {
        short keeperId = getOwnerId();
        removeFromRoomStrorage();
        removeLair();
        changeOwner(entityId, Player.GOOD_PLAYER_ID);
        entityData.setComponent(entityId, new Objective(Thing.HeroParty.Objective.KILL_PLAYER, keeperId, 0));

        // The mentor tells the keeper, like DK II (0x4750B0, message 0x13)
        gameEventService.emitToPlayer(GameEventType.CREATURE_REBELLED, keeperId);

        // Start on the objective
        getStateMachine().changeState(CreatureState.IDLE);
    }

    private void changeOwner(EntityId entity, short playerId) {
        PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_REMOVED, entityData, entity);
        entityData.setComponent(entity, new Owner(playerId, playerId));
        PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_ADDED, entityData, entity);
    }

    @Override
    public boolean equals(Object obj) {
        if (!(obj instanceof CreatureController that)) {
            return false;
        }

        return Objects.equals(entityId, that.entityId);
    }

    @Override
    public int hashCode() {
        return 31 * super.hashCode() + Objects.hashCode(entityId);
    }
}
