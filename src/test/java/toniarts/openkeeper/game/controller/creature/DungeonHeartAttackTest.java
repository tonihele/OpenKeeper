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
package toniarts.openkeeper.game.controller.creature;

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CallToArms;
import toniarts.openkeeper.game.component.ChaseBackOff;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureMeleeAttack;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.GuardCall;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Senses;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.logic.PositionSystem;
import toniarts.openkeeper.game.map.IMapData;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.DoorFixtures;
import toniarts.openkeeper.tools.convert.map.HeartAttackFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DungeonHeartAttackTest {

    private static final short FIGHTER = 1;
    private static final short IMP = 2;
    private static final short HERO = Player.GOOD_PLAYER_ID;
    private static final short KEEPER = Player.KEEPER1_ID;
    private static final Point HEART_TILE = new Point(10, 10);
    private static final short WOODEN_DOOR = 1;
    private static final short BARRICADE = 2;

    private EntityData entityData;
    private Map<Short, Creature> creatures;
    private Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> settings;
    private Map<EntityId, Set<EntityId>> sensed;
    private Set<Point> solidTiles;
    private int pathSearches;
    private boolean walledOff;
    private boolean cornersWalkable;

    @BeforeEach
    void setUp() {
        entityData = new DefaultEntityData();
        creatures = new HashMap<>();
        creatures.put(FIGHTER, HeartAttackFixtures.creature(FIGHTER, Creature.FightStyle.BLOCKER));
        creatures.put(IMP, HeartAttackFixtures.creature(IMP, Creature.FightStyle.NON_FIGHTER));
        settings = Map.of(
                Variable.MiscVariable.MiscType.GOOD_CREATURES_CHASE_ENEMY_DURATION_SECONDS,
                CreatureSleepFixtures.variable(Variable.MiscVariable.MiscType.GOOD_CREATURES_CHASE_ENEMY_DURATION_SECONDS, 3),
                Variable.MiscVariable.MiscType.EVIL_CREATURES_CHASE_ENEMY_DURATION_SECONDS,
                CreatureSleepFixtures.variable(Variable.MiscVariable.MiscType.EVIL_CREATURES_CHASE_ENEMY_DURATION_SECONDS, 7),
                Variable.MiscVariable.MiscType.CALL_TO_ARMS_FIGHT_DISTANCE_TILES,
                CreatureSleepFixtures.variable(Variable.MiscVariable.MiscType.CALL_TO_ARMS_FIGHT_DISTANCE_TILES, 5));
        sensed = new HashMap<>();
        solidTiles = new HashSet<>();
        pathSearches = 0;
        walledOff = false;
        cornersWalkable = false;
    }

    @Test
    void creatureGoesForTheEnemyHeartWhenThereIsNoOneToFight() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 14));
        EntityId heart = createHeart(KEEPER);
        sensed.put(hero, Set.of(heart));

        assertEquals(heart, createController(hero).getAttackTarget().getEntityId());
    }

    @Test
    void creatureSeesTheHeartInAStraightLineUpToItsSightDistance() {
        EntityId heart = createHeart(KEEPER);

        // 3.6 tiles straight, 5 in steps along the map axes
        assertEquals(heart, getTargetInSight(new Point(12, 13)));
        // DK II still sees it at exactly the sight distance (0x45CB00)
        assertEquals(heart, getTargetInSight(new Point(10, 14)));
        assertNull(getTargetInSight(new Point(13, 13)));
    }

    @Test
    void creatureDoesNotSeeTheHeartBehindAWall() {
        createHeart(KEEPER);
        solidTiles.add(new Point(12, 12));

        assertNull(getTargetInSight(new Point(12, 13)));
    }

    @Test
    void creatureSeesTheHeartOverABarricadeButNotPastADoor() {
        EntityId heart = createHeart(KEEPER);
        EntityId door = entityData.createEntity();
        entityData.setComponents(door, new DoorComponent(BARRICADE, false, false), new Owner(KEEPER, KEEPER),
                new Position(0, new Vector3f(12, 0, 12)));
        assertEquals(heart, getTargetInSight(new Point(12, 13)));

        entityData.setComponent(door, new DoorComponent(WOODEN_DOOR, false, false));
        assertNull(getTargetInSight(new Point(12, 13)));
    }

    private EntityId getTargetInSight(Point tile) {
        EntityId hero = createCreature(HERO, FIGHTER, tile);
        entityData.setComponent(hero, new Senses(4, 4));
        var target = createController(hero).getAttackTarget();
        return target != null ? target.getEntityId() : null;
    }

    @Test
    void creatureLeavesItsOwnHeartAlone() {
        EntityId keeperCreature = createCreature(KEEPER, FIGHTER, new Point(10, 14));
        EntityId heart = createHeart(KEEPER);
        sensed.put(keeperCreature, Set.of(heart));

        assertNull(createController(keeperCreature).getAttackTarget());
    }

    @Test
    void nonFighterLeavesTheHeartAlone() {
        EntityId imp = createCreature(HERO, IMP, new Point(10, 14));
        EntityId heart = createHeart(KEEPER);
        sensed.put(imp, Set.of(heart));

        assertNull(createController(imp).getAttackTarget());
    }

    @Test
    void enemyCreatureComesBeforeTheHeart() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 13));
        EntityId heart = createHeart(KEEPER);
        EntityId defender = createCreature(KEEPER, FIGHTER, new Point(10, 15));
        sensed.put(hero, Set.of(heart, defender));

        assertEquals(defender, createController(hero).getAttackTarget().getEntityId());
    }

    @Test
    void creatureStaysOnTheHeartWithNoFighterInSight() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 12));
        EntityId heart = createHeart(KEEPER);
        EntityId worker = createCreature(KEEPER, IMP, new Point(10, 15));
        sensed.put(hero, Set.of(heart, worker));
        entityData.setComponent(hero, new AttackTarget(heart));

        assertEquals(heart, createController(hero).getAttackTarget().getEntityId());
    }

    @Test
    void creatureKeepsTheHeartItAttacksFarFromItsKeepersCallToArmsBanner() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 12));
        EntityId heart = createHeart(KEEPER);
        EntityId defender = createCreature(KEEPER, FIGHTER, new Point(10, 14));
        sensed.put(hero, Set.of(heart));
        entityData.setComponents(entityData.createEntity(), new CallToArms(0, 0, 0, 0, CallToArms.UP), new Owner(HERO, HERO),
                new Position(0, new Vector3f(10, 0, 20)));

        entityData.setComponent(hero, new AttackTarget(heart));
        assertEquals(heart, createController(hero).getAttackTarget().getEntityId());

        // A creature it is after it drops there
        sensed.put(hero, Set.of(heart, defender));
        entityData.setComponent(hero, new AttackTarget(defender));
        assertNull(createController(hero).getAttackTarget());
    }

    @Test
    void creatureNextToTheHeartStaysOnItEvenForAWorkerAttackingIt() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 8));
        EntityId heart = createHeart(KEEPER);
        EntityId worker = createCreature(KEEPER, IMP, new Point(11, 8));
        sensed.put(hero, Set.of(heart, worker));
        entityData.setComponent(hero, new AttackTarget(heart));

        assertEquals(heart, createController(hero).getAttackTarget().getEntityId());

        entityData.setComponent(hero, new AttackTarget(heart));
        entityData.setComponent(worker, new AttackTarget(hero));
        assertEquals(heart, createController(hero).getAttackTarget().getEntityId());
    }

    @Test
    void creatureHittingTheHeartTurnsOnAWorkerThatSwingsAtIt() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 8));
        EntityId heart = createHeart(KEEPER);
        // Facing the hero, it only swings at a target it faces (0x45F030)
        EntityId worker = createCreature(KEEPER, IMP, new Vector3f(10, 0, 7.6f));
        sensed.put(hero, Set.of(heart, worker));
        entityData.setComponent(hero, new AttackTarget(heart));
        entityData.setComponent(hero, new CreatureAi(0, CreatureState.MELEE_ATTACK, FIGHTER));

        createController(worker).executeAttack(hero);

        assertEquals(worker, entityData.getComponent(hero, AttackTarget.class).entityId);
        CreatureController controller = createController(hero);
        controller.getStateMachine().changeState(CreatureState.FIGHT);
        assertEquals(worker, controller.getAttackTarget().getEntityId());
    }

    @Test
    void creatureKeepsACreatureNobodyElseAttacksWhenAnotherSwingsAtIt() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 20));
        EntityId target = createCreature(KEEPER, FIGHTER, new Vector3f(10.4f, 0, 20));
        EntityId worker = createCreature(KEEPER, IMP, new Vector3f(10, 0, 19.6f));
        entityData.setComponent(hero, new AttackTarget(target));
        entityData.setComponent(hero, new CreatureAi(0, CreatureState.FIGHT, FIGHTER));

        createController(worker).executeAttack(hero);
        assertEquals(target, entityData.getComponent(hero, AttackTarget.class).entityId);

        // With another one on its target, it turns on the one that swings at it
        entityData.setComponent(createCreature(HERO, FIGHTER, new Point(11, 20)), new AttackTarget(target));
        entityData.setComponent(worker, new CreatureMeleeAttack(0, 100, 1, 0.5f));
        createController(worker).executeAttack(hero);
        assertEquals(worker, entityData.getComponent(hero, AttackTarget.class).entityId);

        // Not one that backs off, or isn't in a fight
        for (CreatureState state : new CreatureState[]{CreatureState.BACK_OFF, CreatureState.WORK}) {
            entityData.setComponent(hero, new AttackTarget(target));
            entityData.setComponent(hero, new CreatureAi(0, state, FIGHTER));
            entityData.setComponent(worker, new CreatureMeleeAttack(0, 100, 1, 0.5f));
            createController(worker).executeAttack(hero);
            assertEquals(target, entityData.getComponent(hero, AttackTarget.class).entityId);
        }
    }

    @Test
    void creatureOnItsWayLeavesTheHeartForAWorkerNearerThanThePillar() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 13));
        EntityId heart = createHeart(KEEPER);
        EntityId worker = createCreature(KEEPER, IMP, new Point(10, 14));
        sensed.put(hero, Set.of(heart, worker));
        entityData.setComponent(hero, new AttackTarget(heart));

        assertEquals(worker, createController(hero).getAttackTarget().getEntityId());
    }

    @Test
    void creatureHittingTheHeartPicksItsTargetAgainEveryTenTurns() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 12));
        EntityId heart = createHeart(KEEPER);
        EntityId defender = createCreature(KEEPER, FIGHTER, new Point(10, 16));
        sensed.put(hero, Set.of(heart, defender));

        // Ten turns at four turns a second, the game time is 10.0
        entityData.setComponent(hero, new AttackTarget(heart, 7.6, new Point(10, 12), Double.NaN));
        assertEquals(heart, createController(hero).getAttackTarget().getEntityId());

        entityData.setComponent(hero, new AttackTarget(heart, 7.5, new Point(10, 12), Double.NaN));
        assertEquals(defender, createController(hero).getAttackTarget().getEntityId());
    }

    @Test
    void creatureInReachPicksItsTargetAgainOnAnotherTileOrAfterTenTurns() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 20));
        EntityId target = createCreature(KEEPER, FIGHTER, new Vector3f(10.4f, 0, 20));
        EntityId nearer = createCreature(KEEPER, FIGHTER, new Vector3f(10.1f, 0, 20));
        sensed.put(hero, Set.of(target, nearer));

        entityData.setComponent(hero, new AttackTarget(target, 7.6, new Point(10, 20), Double.NaN));
        assertEquals(target, createController(hero).getAttackTarget().getEntityId());

        entityData.setComponent(hero, new AttackTarget(target, 7.6, new Point(10, 19), Double.NaN));
        assertEquals(nearer, createController(hero).getAttackTarget().getEntityId());

        entityData.setComponent(hero, new AttackTarget(target, 7.5, new Point(10, 20), Double.NaN));
        assertEquals(nearer, createController(hero).getAttackTarget().getEntityId());
    }

    @Test
    void fighterKeepsTheCreatureInReachItFightsWhenAnotherIsNearer() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 20));
        EntityId target = createCreature(KEEPER, FIGHTER, new Vector3f(10.4f, 0, 20));
        EntityId nearer = createCreature(KEEPER, FIGHTER, new Vector3f(10.1f, 0, 20));
        sensed.put(hero, Set.of(target, nearer));
        entityData.setComponent(hero, new AttackTarget(target, 7.5, new Point(10, 19), Double.NaN));

        CreatureController controller = createController(hero);
        controller.getStateMachine().changeState(CreatureState.FIGHT);
        assertEquals(target, controller.getAttackTarget().getEntityId());

        controller.getStateMachine().changeState(CreatureState.MELEE_ATTACK);
        assertEquals(target, controller.getAttackTarget().getEntityId());

        // Knocked out, it goes for the next one
        entityData.setComponent(target, new Unconscious(9));
        assertEquals(nearer, controller.getAttackTarget().getEntityId());
    }

    @Test
    void impPicksItsTargetAgainEveryFourTurns() {
        EntityId imp = createCreature(KEEPER, IMP, new Point(10, 20));
        EntityId target = createCreature(HERO, FIGHTER, new Vector3f(10.4f, 0, 20));
        EntityId nearer = createCreature(HERO, FIGHTER, new Vector3f(10.1f, 0, 20));
        sensed.put(imp, Set.of(target, nearer));

        entityData.setComponent(imp, new AttackTarget(target, 9.1, new Point(10, 20), Double.NaN));
        assertEquals(target, createController(imp).getAttackTarget().getEntityId());

        entityData.setComponent(imp, new AttackTarget(target, 9.0, new Point(10, 20), Double.NaN));
        assertEquals(nearer, createController(imp).getAttackTarget().getEntityId());
    }

    @Test
    void creatureChasingPicksAgainEveryTurnAndStopsWhenItPicksAnother() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 20));
        EntityId target = createCreature(KEEPER, FIGHTER, new Point(10, 23));
        EntityId nearer = createCreature(KEEPER, FIGHTER, new Point(10, 22));
        sensed.put(hero, Set.of(target, nearer));

        entityData.setComponent(hero, new AttackTarget(target, 9.9, new Point(10, 20), Double.NaN));
        assertEquals(nearer, createController(hero).getAttackTarget().getEntityId());

        // Out of sight it is not picked again, so the chase ends
        sensed.put(hero, Set.of());
        entityData.setComponent(hero, new AttackTarget(target, 9.9, new Point(10, 20), Double.NaN));
        assertNull(createController(hero).getAttackTarget());
    }

    @Test
    void creatureChasesAWorkerThatRunsAway() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 20));
        EntityId worker = createCreature(KEEPER, IMP, new Point(10, 23));
        entityData.setComponent(worker, new CreatureAi(5, CreatureState.FLEE, IMP));
        sensed.put(hero, Set.of(worker));

        assertEquals(worker, createController(hero).getAttackTarget().getEntityId());
        assertEquals(10.0, entityData.getComponent(hero, AttackTarget.class).chaseStartTime);

        // One that takes word of the attack to a Guard Room runs away too, a guard on its way to the enemy doesn't
        entityData.setComponents(worker, new CreatureAi(5, CreatureState.GUARD_CALL, IMP), new GuardCall(KEEPER, new Point(10, 20), entityData.createEntity(), 100));
        entityData.removeComponent(hero, AttackTarget.class);
        assertEquals(worker, createController(hero).getAttackTarget().getEntityId());
        assertEquals(10.0, entityData.getComponent(hero, AttackTarget.class).chaseStartTime);

        entityData.setComponent(worker, new GuardCall(KEEPER, new Point(10, 20), null, 0));
        entityData.removeComponent(hero, AttackTarget.class);
        assertEquals(worker, createController(hero).getAttackTarget().getEntityId());
        assertEquals(Double.NaN, entityData.getComponent(hero, AttackTarget.class).chaseStartTime);
    }

    @Test
    void goodCreatureGivesUpTheChaseAfterThreeSecondsAndBacksOff() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 20));
        EntityId worker = createCreature(KEEPER, IMP, new Point(10, 23));
        entityData.setComponent(worker, new CreatureAi(5, CreatureState.FLEE, IMP));
        sensed.put(hero, Set.of(worker));

        entityData.setComponent(hero, new AttackTarget(worker, 9.9, new Point(10, 20), 7.1));
        assertEquals(worker, createController(hero).getAttackTarget().getEntityId());
        assertEquals(7.1, entityData.getComponent(hero, AttackTarget.class).chaseStartTime);
        assertNull(entityData.getComponent(hero, ChaseBackOff.class));

        entityData.setComponent(hero, new AttackTarget(worker, 9.9, new Point(10, 20), 7.0));
        assertNull(createController(hero).getAttackTarget());
        assertNull(entityData.getComponent(hero, AttackTarget.class));
        assertEquals(10.0, entityData.getComponent(hero, ChaseBackOff.class).time);
    }

    @Test
    void evilCreatureChasesForSevenSeconds() {
        EntityId keeperCreature = createCreature(KEEPER, FIGHTER, new Point(10, 20));
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 23));
        entityData.setComponent(hero, new CreatureAi(0, CreatureState.FLEE, FIGHTER));
        sensed.put(keeperCreature, Set.of(hero));

        entityData.setComponent(keeperCreature, new AttackTarget(hero, 9.9, new Point(10, 20), 3.1));
        assertEquals(hero, createController(keeperCreature).getAttackTarget().getEntityId());

        entityData.setComponent(keeperCreature, new AttackTarget(hero, 9.9, new Point(10, 20), 3.0));
        assertNull(createController(keeperCreature).getAttackTarget());
    }

    @Test
    void creatureBackingOffLeavesThoseThatRunAwayAloneForSixtyTurns() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 20));
        EntityId worker = createCreature(KEEPER, IMP, new Point(10, 23));
        entityData.setComponent(worker, new CreatureAi(5, CreatureState.FLEE, IMP));
        sensed.put(hero, Set.of(worker));

        // Sixty turns at four turns a second, the game time is 10.0
        entityData.setComponent(hero, new ChaseBackOff(-4.9));
        assertNull(createController(hero).getAttackTarget());

        entityData.setComponent(hero, new ChaseBackOff(-5.0));
        assertEquals(worker, createController(hero).getAttackTarget().getEntityId());

        // One in reach is still hit
        entityData.removeComponent(hero, AttackTarget.class);
        entityData.setComponent(hero, new ChaseBackOff(9.0));
        entityData.setComponent(worker, new Position(0, new Vector3f(10.3f, 0, 20)));
        assertNotNull(createController(hero).getAttackTarget());
    }

    @Test
    void creatureLeavesTheHeartForAFighterAndDoesNotGoBack() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 12));
        EntityId heart = createHeart(KEEPER);
        EntityId defender = createCreature(KEEPER, FIGHTER, new Point(10, 16));
        sensed.put(hero, Set.of(heart, defender));
        entityData.setComponent(hero, new AttackTarget(heart));

        assertEquals(defender, createController(hero).getAttackTarget().getEntityId());
        assertEquals(defender, createController(hero).getAttackTarget().getEntityId());
    }

    @Test
    void workerComesBeforeTheHeartWhenAFighterIsInSightToo() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 13));
        EntityId heart = createHeart(KEEPER);
        EntityId worker = createCreature(KEEPER, IMP, new Point(10, 14));
        EntityId defender = createCreature(KEEPER, FIGHTER, new Point(10, 18));
        sensed.put(hero, Set.of(heart, worker, defender));

        assertEquals(worker, createController(hero).getAttackTarget().getEntityId());
    }

    @Test
    void walledInTilesAreSkippedWithoutAPathSearch() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 15));
        EntityId heart = createHeart(KEEPER);
        for (int x = 8; x <= 12; x++) {
            for (int y = 8; y <= 12; y++) {
                if (Math.max(Math.abs(x - HEART_TILE.x), Math.abs(y - HEART_TILE.y)) == 2 && !(x == 10 && y == 8)) {
                    solidTiles.add(new Point(x, y));
                }
            }
        }

        createController(hero).navigateToAttackTarget(heart);

        assertEquals(new Point(10, 8), entityData.getComponent(hero, Navigation.class).target);
        // One search for each of the two corners of the centre that reach a pillar, which can't be walked on here, one
        // to pick the tile, one to build the route
        assertEquals(4, pathSearches);
    }

    @Test
    void heartWithNoWayToItIsDroppedAsTheTarget() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 15));
        EntityId heart = createHeart(KEEPER);
        entityData.setComponent(hero, new AttackTarget(heart));
        walledOff = true;

        createController(hero).navigateToAttackTarget(heart);

        assertNull(entityData.getComponent(hero, AttackTarget.class));
        assertNull(entityData.getComponent(hero, Navigation.class));
    }

    @Test
    void creatureTurnsToItsTargetAtItsTurnSpeed() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 20));
        EntityId target = createCreature(KEEPER, FIGHTER, new Point(11, 20));
        CreatureController controller = createController(hero);

        // A quarter of a turn, at an eighth of a turn every game turn
        assertFalse(controller.turnToAttackTarget(target));
        assertEquals(FastMath.QUARTER_PI, entityData.getComponent(hero, Position.class).rotation, 0.0001f);
        assertTrue(controller.turnToAttackTarget(target));
        assertEquals(FastMath.HALF_PI, entityData.getComponent(hero, Position.class).rotation, 0.0001f);
        assertTrue(controller.turnToAttackTarget(target));
    }

    @Test
    void heartIsHitWithinMeleeRangeAndHalfATileOfAPillar() {
        EntityId heart = createHeart(KEEPER);

        // The pillars stand at (10, 8.8), (8.9, 10.6) and (11.1, 10.6), the melee range is 0.5
        assertTrue(isWithinAttackDistance(10, 7.9f, heart));
        assertTrue(isWithinAttackDistance(8.4f, 10.8f, heart));
        assertTrue(isWithinAttackDistance(11.9f, 11, heart));

        // On a tile next to the heart but not yet close enough to a pillar
        assertFalse(isWithinAttackDistance(10, 7.7f, heart));
        assertFalse(isWithinAttackDistance(9, 8, heart));
        assertFalse(isWithinAttackDistance(10, 12, heart));
    }

    @Test
    void hitOnTheHeartDamagesIt() {
        EntityId heart = createHeart(KEEPER);

        createController(createCreature(HERO, FIGHTER, new Point(10, 8))).executeAttack(heart);

        assertEquals(100, entityData.getComponent(heart, Damage.class).damage);
    }

    @Test
    void creatureHittingTheHeartTurnsToFaceThePillarItHits() {
        EntityId heart = createHeart(KEEPER);
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 15));
        Vector3f inReach = new Vector3f(10, 0, 7.9f);

        // Arrived in reach of the north pillar facing away, with no navigation to turn it
        entityData.setComponent(hero, new Position((float) Math.PI, inReach));
        createController(hero).executeAttack(heart);

        // It turns before it swings (0x45F030)
        assertNull(entityData.getComponent(heart, Damage.class));
        Navigation navigation = entityData.getComponent(hero, Navigation.class);
        assertEquals(WorldUtils.vectorToPoint(inReach), navigation.target);
        assertTurnsToFace(navigation, inReach, 10, 8.8f);

        // Already facing it, nothing to steer
        entityData.removeComponent(hero, Navigation.class);
        entityData.setComponent(hero, new Position(0, inReach));
        createController(hero).executeAttack(heart);

        assertNull(entityData.getComponent(hero, Navigation.class));

        // DK II faces the pillar it targets, the nearest one, not the centre of the heart (0x45CB00, 0x4B2AE0)
        Vector3f bySouthWestPillar = new Vector3f(8.5f, 0, 10.1f);
        entityData.setComponent(hero, new Position((float) Math.atan2(HEART_TILE.x - 8.5f, HEART_TILE.y - 10.1f), bySouthWestPillar));
        createController(hero).executeAttack(heart);

        assertTurnsToFace(entityData.getComponent(hero, Navigation.class), bySouthWestPillar, 8.9f, 10.6f);

        entityData.removeComponent(hero, Navigation.class);
        entityData.setComponent(hero, new Position((float) Math.atan2(8.9f - 8.5f, 10.6f - 10.1f), bySouthWestPillar));
        createController(hero).executeAttack(heart);

        assertNull(entityData.getComponent(hero, Navigation.class));
    }

    @Test
    void creatureOnThePillarsTileTurnsFromWhereItStandsToThePillar() {
        EntityId heart = createHeart(KEEPER);
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 15));

        // Beside the north pillar on its own tile, facing away. DK II turns from where the creature stands to where
        // the pillar stands (0x4B2AE0), from tile to tile there is no way to turn here
        Vector3f onPillarTile = new Vector3f(10.45f, 0, 8.55f);
        entityData.setComponent(hero, new Position((float) Math.PI, onPillarTile));
        createController(hero).executeAttack(heart);

        assertTurnsToFace(entityData.getComponent(hero, Navigation.class), onPillarTile, 10, 8.8f);

        // Facing the pillar itself, not the centre of its tile, is facing it
        entityData.removeComponent(hero, Navigation.class);
        entityData.setComponent(hero, new Position((float) Math.atan2(10 - 10.45f, 8.8f - 8.55f), onPillarTile));
        createController(hero).executeAttack(heart);

        assertNull(entityData.getComponent(hero, Navigation.class));
    }

    /**
     * The steering turns the creature to face from the centre of the
     * navigation's tile to the centre of its face target tile, and that has to
     * be the way from the creature to the pillar
     */
    private static void assertTurnsToFace(Navigation navigation, Vector3f from, float pillarX, float pillarZ) {
        double steered = Math.atan2(navigation.faceTarget.x - navigation.target.x, navigation.faceTarget.y - navigation.target.y);
        double wanted = Math.atan2(pillarX - from.x, pillarZ - from.z);
        assertFalse(navigation.faceTarget.equals(navigation.target), "no way to turn from a tile to itself");
        assertTrue(Math.abs(Math.IEEEremainder(steered - wanted, 2 * Math.PI)) < 0.05,
                "turns to " + Math.toDegrees(steered) + " degrees, the pillar is at " + Math.toDegrees(wanted));
    }

    @Test
    void creatureWalksToTheNearestTileNextToTheHeartThatReachesAPillar() {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 15));
        EntityId heart = createHeart(KEEPER);

        createController(hero).navigateToAttackTarget(heart);

        // It walks at the pillar there, at (8.9, 10.6)
        Navigation navigation = entityData.getComponent(hero, Navigation.class);
        assertEquals(new Point(8, 11), navigation.target);
        assertEquals(8.9f, navigation.navigationPath.getLast().x, 0.001f);
        assertEquals(10.6f, navigation.navigationPath.getLast().y, 0.001f);
    }

    @Test
    void creatureChasesToWhereItsTargetStandsOnItsOwnTileToo() {
        EntityId hero = createCreature(HERO, FIGHTER, new Vector3f(10.2f, 0, 20.3f));
        EntityId target = createCreature(KEEPER, FIGHTER, new Vector3f(10.4f, 0, 19.7f));

        createController(hero).navigateToAttackTarget(target);

        Navigation navigation = entityData.getComponent(hero, Navigation.class);
        assertEquals(10.4f, navigation.navigationPath.getLast().x);
        assertEquals(19.7f, navigation.navigationPath.getLast().y);
    }

    @Test
    void creatureHitsTheHeartFromACornerOfItsCentreWhenItCanWalkThere() {
        cornersWalkable = true;
        EntityId hero = createCreature(HERO, FIGHTER, new Point(10, 15));
        EntityId heart = createHeart(KEEPER);

        createController(hero).navigateToAttackTarget(heart);

        // 0.4 tiles from the south-west pillar and nearer than (8, 11)
        assertEquals(new Point(9, 11), entityData.getComponent(hero, Navigation.class).target);
    }

    private boolean isWithinAttackDistance(float x, float y, EntityId heart) {
        EntityId hero = createCreature(HERO, FIGHTER, new Point(0, 0));
        entityData.setComponent(hero, new Position(0, new Vector3f(x, 0, y)));
        return createController(hero).isWithinAttackDistance(heart);
    }

    private EntityId createHeart(short ownerId) {
        EntityId heart = entityData.createEntity();
        entityData.setComponents(heart, new ObjectComponent(FiveByFiveRotatedController.OBJECT_HEART_ID, null),
                new Owner(ownerId, ownerId), new Health(100000, 100000),
                new Position(0, new Vector3f(HEART_TILE.x, 0, HEART_TILE.y)));
        return heart;
    }

    private EntityId createCreature(short ownerId, short creatureId, Point tile) {
        return createCreature(ownerId, creatureId, new Vector3f(tile.x, 0, tile.y));
    }

    private EntityId createCreature(short ownerId, short creatureId, Vector3f position) {
        EntityId entity = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = creatureId;
        creatureComponent.worker = creatureId == IMP;
        entityData.setComponents(entity, creatureComponent, new Owner(ownerId, ownerId), new Health(1000, 1000),
                new Position(0, position), new CreatureMeleeAttack(0, 100, 1, 0.5f));
        return entity;
    }

    private CreatureController createController(EntityId entity) {
        Map<Short, Keeper> keepers = Map.of(KEEPER, new Keeper(false, KEEPER), HERO, new Keeper(false, HERO));
        IKwdFile kwdFile = stub(IKwdFile.class, (name, args) -> switch (name) {
            case "getCreature" -> creatures.get((Short) args[0]);
            case "getGameLevel" -> CreatureSleepFixtures.level(4);
            case "getDoorById" -> (Integer) args[0] == BARRICADE
                    ? DoorFixtures.door(BARRICADE, 0, Door.DoorFlag.IS_BARRICADE) : DoorFixtures.door(WOODEN_DOOR, 0);
            default -> null;
        });
        ILevelInfo levelInfo = stub(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" -> kwdFile;
            case "getPlayer" -> keepers.get((Short) args[0]);
            default -> null;
        });
        IGameTimer gameTimer = stub(IGameTimer.class, (name, args) -> "getGameTime".equals(name) ? 10.0 : null);
        ICreaturesController creaturesController = stub(ICreaturesController.class, (name, args) -> switch (name) {
            case "isValidEntity" -> entityData.getComponent((EntityId) args[0], CreatureComponent.class) != null;
            case "createController" -> createController((EntityId) args[0]);
            default -> null;
        });
        IObjectsController objectsController = stub(IObjectsController.class, (name, args) -> switch (name) {
            case "isValidEntity" -> entityData.getComponent((EntityId) args[0], ObjectComponent.class) != null;
            case "createController" -> stub(IObjectController.class, (method, params) -> "getEntityId".equals(method) ? args[0] : null);
            default -> null;
        });

        // The centre 3x3 of the heart can't be walked on, or only its corners
        INavigationService navigationService = stub(INavigationService.class, (name, args) -> {
            if (!"findPath".equals(name) && !"isReachable".equals(name)) {
                return null;
            }
            pathSearches++;
            Point to = (Point) args[1];
            int dx = Math.abs(to.x - HEART_TILE.x);
            int dy = Math.abs(to.y - HEART_TILE.y);
            boolean onHeart = dx <= 1 && dy <= 1 && !(cornersWalkable && dx + dy == 2);
            boolean reachable = !onHeart && !walledOff;
            if ("isReachable".equals(name)) {
                return reachable;
            }
            return reachable ? new DefaultGraphPath<>() : null;
        });
        IMapData mapData = stub(IMapData.class, (name, args) -> switch (name) {
            case "getWidth", "getHeight" -> 30;
            case "getTile" -> tile(args.length == 1 ? (Point) args[0] : new Point((int) args[0], (int) args[1]));
            default -> null;
        });
        IMapController mapController = stub(IMapController.class, (name, args) -> switch (name) {
            case "getMapData" -> mapData;
            case "getTerrain" -> TerrainFixtures.terrain((short) 1, solidTiles.contains(((IMapTileController) args[0]).getLocation())
                    ? TerrainFixtures.flags(Terrain.TerrainFlag.SOLID) : TerrainFixtures.flags(), 0, 0, 0, (short) 0);
            default -> null;
        });
        // The ones with senses look around on the real map
        IEntityPositionLookup positionLookup = entityData.getComponent(entity, Senses.class) != null
                ? new PositionSystem(mapController, entityData, null, null, null) : stub(IEntityPositionLookup.class,
                (name, args) -> "getSensedEntities".equals(name) ? sensed.getOrDefault((EntityId) args[0], Set.of()) : "hasLineOfSight".equals(name) ? true : null);
        CreatureComponent creatureComponent = entityData.getComponent(entity, CreatureComponent.class);

        return new CreatureController(entity, entityData, creatures.get(creatureComponent.creatureId), navigationService,
                null, gameTimer, settings, creaturesController, positionLookup, mapController, levelInfo, objectsController, null,
                stub(GameEventService.class, (name, args) -> null));
    }

    private static IMapTileController tile(Point point) {
        return stub(IMapTileController.class, (name, args) -> switch (name) {
            case "getX" -> point.x;
            case "getY" -> point.y;
            case "getLocation" -> point;
            case "hashCode" -> point.hashCode();
            case "equals" -> args[0] instanceof IMapTileController other && point.equals(other.getLocation());
            default -> null;
        });
    }

    @FunctionalInterface
    private interface Answer {

        Object answer(String name, Object[] args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Object result = answer.answer(method.getName(), args);
            if (result == null && method.getReturnType() == boolean.class) {
                return false;
            }
            return result;
        });
    }

}
