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

import com.badlogic.gdx.ai.fsm.StateMachine;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.CreatureFall;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureMeleeAttack;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.Disguised;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Fearless;
import toniarts.openkeeper.game.component.FollowTarget;
import toniarts.openkeeper.game.component.Frightened;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Hypnotised;
import toniarts.openkeeper.game.component.Mana;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.PossessedMovement;
import toniarts.openkeeper.game.component.PossessedAbility;
import toniarts.openkeeper.game.component.Senses;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.player.PlayerCreatureControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.HaulingSystem;
import toniarts.openkeeper.game.logic.HealthSystem;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.PossessionFixtures;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A possessed creature uses its first person abilities as its keeper presses
 * their keys
 *
 * @author OpenKeeper
 */
class PossessedAbilityTest {

    private static final short KEEPER = Player.KEEPER1_ID;
    private static final short HERO = Player.GOOD_PLAYER_ID;
    private static final short RIVAL = Player.KEEPER2_ID;

    private EntityData entityData;
    private Creature creature;
    private Set<EntityId> workers;
    private Set<Point> solidTiles;
    private Map<Point, Short> tileOwners;
    private Map<Short, Creature> creatures;
    private Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings;
    private Map<EntityId, CreatureState> states;
    private Map<EntityId, EntityId> followTargets;
    private double gameTime;
    private EntityId us;

    @BeforeEach
    void setUp() {
        entityData = new DefaultEntityData();
        gameTime = 10;
        workers = new HashSet<>();
        solidTiles = new HashSet<>();
        tileOwners = new HashMap<>();
        gameSettings = new HashMap<>();
        states = new HashMap<>();
        followTargets = new HashMap<>();

        // A Knight can be hypnotised, King Reginald can't and Prince Felix is immune to turncoat
        creatures = new HashMap<>();
        creatures.put((short) 13, ShotFixtures.creature((short) 13, EnumSet.of(Creature.CreatureFlag.CAN_BE_HYPNOTIZED),
                EnumSet.noneOf(Creature.CreatureFlag3.class)));
        creatures.put((short) 21, ShotFixtures.creature((short) 21, EnumSet.noneOf(Creature.CreatureFlag.class),
                EnumSet.noneOf(Creature.CreatureFlag3.class)));
        creatures.put((short) 26, ShotFixtures.creature((short) 26, EnumSet.of(Creature.CreatureFlag.CAN_BE_HYPNOTIZED,
                Creature.CreatureFlag.IS_IMMUNE_TO_TURNCOAT), EnumSet.noneOf(Creature.CreatureFlag3.class)));

        // A Vampire, it doesn't fly on its own
        creature = ShotFixtures.creature((short) 8, EnumSet.noneOf(Creature.CreatureFlag.class), EnumSet.noneOf(Creature.CreatureFlag3.class));
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.TURN_TO_BAT, Creature.SpecialAbility.HYPNOTISE);
        us = createCreature(KEEPER, new Vector3f(10, 0, 2));
        entityData.setComponents(us, new Possessed(0, 0), new Mobile(false, false, false, 1));
    }

    @Test
    void vampireTurnsIntoABatThatFliesAndBack() {
        CreatureController controller = createController();

        controller.usePossessedAbility(1);

        assertEquals(Creature.SpecialAbility.TURN_TO_BAT, entityData.getComponent(us, PossessedAbility.class).ability);
        assertTrue(entityData.getComponent(us, Mobile.class).canFly);

        controller.usePossessedAbility(1);

        assertNull(entityData.getComponent(us, PossessedAbility.class));
        assertFalse(entityData.getComponent(us, Mobile.class).canFly);
    }

    /**
     * A creature like the Dark Elf: a sniper zoom of 4 and a spell from level
     * 1, without the first person ability
     */
    private void makeSniper(int zoom, int spellLevel) {
        PossessionFixtures.setSniperZoom(creature, zoom);
        PossessionFixtures.setSpells(creature, List.of(PossessionFixtures.spell((short) 12, spellLevel, 0)));
        entityData.setComponent(us, new CreatureExperience(1, 0, 0, 0, 0));
    }

    @Test
    void sniperTurnsSniperModeOnAndOffWithItsOwnKey() {
        makeSniper(4, 1);
        CreatureController controller = createController();

        controller.usePossessedAbility(ICreatureController.POSSESSED_SNIPER_MODE_KEY);

        assertEquals(Creature.SpecialAbility.SNIPER_MODE, entityData.getComponent(us, PossessedAbility.class).ability);
        assertFalse(entityData.getComponent(us, Mobile.class).canFly);

        controller.usePossessedAbility(ICreatureController.POSSESSED_SNIPER_MODE_KEY);

        assertNull(entityData.getComponent(us, PossessedAbility.class));
    }

    @Test
    void creatureWithoutSniperZoomIgnoresTheKey() {
        makeSniper(1, 1);
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.SNIPER_MODE, Creature.SpecialAbility.NONE);

        createController().usePossessedAbility(ICreatureController.POSSESSED_SNIPER_MODE_KEY);

        assertNull(entityData.getComponent(us, PossessedAbility.class));
    }

    @Test
    void creatureWithoutASpellAtItsLevelIgnoresTheKey() {
        makeSniper(4, 2);

        createController().usePossessedAbility(ICreatureController.POSSESSED_SNIPER_MODE_KEY);

        assertNull(entityData.getComponent(us, PossessedAbility.class));
    }

    @Test
    void sniperModeEndsWithThePossession() {
        makeSniper(6, 1);
        CreatureController controller = createController();
        controller.usePossessedAbility(ICreatureController.POSSESSED_SNIPER_MODE_KEY);

        controller.setPossession(false);

        assertNull(entityData.getComponent(us, PossessedAbility.class));
    }

    @Test
    void secondAbilityDoesNotTurnIntoABat() {
        createController().usePossessedAbility(2);

        assertNull(entityData.getComponent(us, PossessedAbility.class));
    }

    @Test
    void batTurnsBackWhenThePossessionEnds() {
        CreatureController controller = createController();
        controller.usePossessedAbility(1);

        controller.setPossession(false);

        assertNull(entityData.getComponent(us, PossessedAbility.class));
        assertFalse(entityData.getComponent(us, Mobile.class).canFly);
    }

    @Test
    void monkPraysInPlaceAndStops() {
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.PRAY, Creature.SpecialAbility.NONE);
        CreatureController controller = createController();

        controller.usePossessedAbility(1);
        controller.setPossessedMovement(new Vector2f(0, 1), 1, 0, PossessedMovement.SPEED_WALK);

        assertEquals(Creature.SpecialAbility.PRAY, entityData.getComponent(us, PossessedAbility.class).ability);
        assertEquals(Vector2f.ZERO, entityData.getComponent(us, PossessedMovement.class).direction);
        assertEquals(1, entityData.getComponent(us, PossessedMovement.class).rotation);

        controller.usePossessedAbility(1);
        controller.setPossessedMovement(new Vector2f(0, 1), 1, 0, PossessedMovement.SPEED_WALK);

        assertNull(entityData.getComponent(us, PossessedAbility.class));
        assertEquals(new Vector2f(0, 1), entityData.getComponent(us, PossessedMovement.class).direction);
    }

    @Test
    void prayingHealsOnceASecondByTheTicksShare() {
        Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings = new HashMap<>();
        for (Variable.MiscVariable.MiscType type : List.of(Variable.MiscVariable.MiscType.CREATURE_DYING_STATE_DURATION_SECONDS,
                Variable.MiscVariable.MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND,
                Variable.MiscVariable.MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND)) {
            gameSettings.put(type, PossessionFixtures.miscVariable(type, 0));
        }
        gameSettings.put(Variable.MiscVariable.MiscType.MODIFY_CREATURE_HEALTH_WHILE_PRAYING_PER_SECOND,
                PossessionFixtures.miscVariable(Variable.MiscVariable.MiscType.MODIFY_CREATURE_HEALTH_WHILE_PRAYING_PER_SECOND, 33));
        entityData.setComponents(us, new Health(100, 1000), new PossessedAbility(Creature.SpecialAbility.PRAY, 0));
        IKwdFile kwdFile = stub(IKwdFile.class, (name, args) -> "getGameLevel".equals(name) ? ShotFixtures.gameLevel(4) : null);
        ILevelInfo levelInfo = stub(ILevelInfo.class, (name, args) -> "getLevelData".equals(name) ? kwdFile : null);
        double[] time = {0};
        HealthSystem healthSystem = new HealthSystem(entityData, stub(IEntityPositionLookup.class, (name, args) -> null), gameSettings, null, levelInfo,
                List.of(), null, () -> time[0], null);

        time[0] += 0.5;
        healthSystem.processTick(0.5f);
        assertEquals(100, entityData.getComponent(us, Health.class).health);

        time[0] += 0.5;
        healthSystem.processTick(0.5f);
        time[0] += 0.5;
        healthSystem.processTick(0.5f);
        assertEquals(132, entityData.getComponent(us, Health.class).health);
    }

    @Test
    void bileDemonPicksUpTheNearestOwnWorkerInFrontAndHoldsIt() {
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.PICK_UP_WORKERS, Creature.SpecialAbility.NONE);
        ShotFixtures.setSize(creature, 1, 0.65f);
        PossessionFixtures.setEyeHeight(creature, 0.37f);
        EntityId worker = createWorker(KEEPER, new Vector3f(10, 0, 2.6f));
        createWorker(HERO, new Vector3f(10, 0, 2.4f));
        createCreature(KEEPER, new Vector3f(10, 0, 2.3f));
        createWorker(KEEPER, new Vector3f(10, 0, 1.5f));
        createWorker(KEEPER, new Vector3f(10, 0, 3.2f));
        createWorker(KEEPER, new Vector3f(10.7f, 0, 2.2f));

        createController().usePossessedAbility(1);

        assertEquals(worker, entityData.getComponent(us, PossessedAbility.class).entity);
        assertNull(entityData.getComponent(worker, CreatureAi.class));
        assertEquals(Creature.AnimationType.IN_HAND, entityData.getComponent(worker, CreatureViewState.class).state);

        // It is held half a tile in front, at the eye height of the Bile Demon, on the game logic tick (0x4831D0)
        HaulingSystem haulingSystem = new HaulingSystem(entityData, createMapController(), createCreaturesController());
        haulingSystem.processTick(0.25f);
        assertEquals(new Vector3f(10, 0.37f, 2.5f), entityData.getComponent(worker, Position.class).position);
    }

    @Test
    void bileDemonThrowsTheWorkerForwardAndUp() {
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.PICK_UP_WORKERS, Creature.SpecialAbility.NONE);
        ShotFixtures.setSize(creature, 1, 0.65f);
        PossessionFixtures.setEyeHeight(creature, 0.37f);
        EntityId worker = createWorker(KEEPER, new Vector3f(10, 0, 2.6f));
        CreatureController controller = createController();
        HaulingSystem haulingSystem = new HaulingSystem(entityData, createMapController(), createCreaturesController());
        controller.usePossessedAbility(1);
        haulingSystem.processTick(0.25f);

        // The keeper's throw only marks the worker thrown (0x516EC0), it flies on the game logic tick (0x4831D0)
        controller.usePossessedAbility(1);
        assertNull(entityData.getComponent(worker, CreatureFall.class));
        haulingSystem.processTick(0.25f);

        assertNull(entityData.getComponent(us, PossessedAbility.class));
        assertEquals(new Vector3f(10, 0.37f, 2.5f), entityData.getComponent(worker, Position.class).position);
        CreatureFall fall = entityData.getComponent(worker, CreatureFall.class);
        assertEquals(new Vector3f(0, 0.25f, 2), fall.velocity);
        assertEquals(50, fall.damage);
        assertNull(entityData.getComponent(worker, Damage.class));
    }

    @Test
    void workerIsLetGoShortOfAWallWeStandAt() {
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.PICK_UP_WORKERS, Creature.SpecialAbility.NONE);
        entityData.setComponent(us, new Position(0, new Vector3f(10, 0, 2.3f)));
        EntityId worker = createWorker(KEEPER, new Vector3f(10, 0, 2.4f));
        solidTiles.add(new Point(10, 3));
        CreatureController controller = createController();
        HaulingSystem haulingSystem = new HaulingSystem(entityData, createMapController(), createCreaturesController());
        controller.usePossessedAbility(1);
        haulingSystem.processTick(0.25f);

        controller.usePossessedAbility(1);
        haulingSystem.processTick(0.25f);

        assertEquals(new Point(10, 2), WorldUtils.vectorToPoint(entityData.getComponent(worker, Position.class).position));
        assertNotNull(entityData.getComponent(worker, CreatureFall.class));
    }

    @Test
    void carriedWorkerFallsWhenThePossessionEnds() {
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.PICK_UP_WORKERS, Creature.SpecialAbility.NONE);
        EntityId worker = createWorker(KEEPER, new Vector3f(10, 0, 2.6f));
        CreatureController controller = createController();
        HaulingSystem haulingSystem = new HaulingSystem(entityData, createMapController(), createCreaturesController());
        controller.usePossessedAbility(1);
        haulingSystem.processTick(0.25f);

        // It falls at once: a carrier that died frozen is gone by the next game logic tick
        controller.setPossession(false);

        assertNull(entityData.getComponent(us, PossessedAbility.class));
        assertEquals(2.5f, entityData.getComponent(worker, Position.class).position.z);
        CreatureFall fall = entityData.getComponent(worker, CreatureFall.class);
        assertEquals(Vector3f.ZERO, fall.velocity);
        assertEquals(50, fall.damage);
    }

    @Test
    void vampireHypnotisesTheNearestEnemyInFrontAndInSight() {
        EntityId knight = createCreature(HERO, (short) 13, new Vector3f(10, 0, 6));
        createCreature(KEEPER, (short) 13, new Vector3f(10, 0, 3));
        createCreature(HERO, (short) 21, new Vector3f(10, 0, 3.5f));
        createCreature(HERO, (short) 13, new Vector3f(10, 0, 1));
        createCreature(HERO, (short) 13, new Vector3f(12, 0, 3));
        createCreature(HERO, (short) 13, new Vector3f(12, 0, 5));
        solidTiles.add(new Point(11, 4));

        createController().usePossessedAbility(2);

        assertEquals(us, entityData.getComponent(knight, Hypnotised.class).entity);
        assertEquals(HERO, entityData.getComponent(knight, Hypnotised.class).ownerId);
        assertEquals(KEEPER, entityData.getComponent(knight, Owner.class).ownerId);

        // The creature's own tick starts the following
        assertEquals(us, entityData.getComponent(knight, FollowTarget.class).entityId);
        assertNull(states.get(knight));
        assertEquals(1, entityData.getEntities(Hypnotised.class).size());
    }

    @Test
    void creaturesHeldCaptiveAreNotHypnotised() {
        EntityId imprisoned = createCreature(HERO, (short) 13, new Vector3f(10, 0, 3));
        entityData.setComponent(imprisoned, new CreatureImprisoned(0, 0));
        EntityId tortured = createCreature(HERO, (short) 13, new Vector3f(10, 0, 3.5f));
        entityData.setComponent(tortured, new CreatureTortured(0, 0, 0));
        EntityId knight = createCreature(HERO, (short) 13, new Vector3f(10, 0, 4));

        createController().usePossessedAbility(2);

        assertEquals(Set.of(knight), entityData.findEntities(null, Hypnotised.class));
        assertEquals(HERO, entityData.getComponent(imprisoned, Owner.class).ownerId);
        assertEquals(HERO, entityData.getComponent(tortured, Owner.class).ownerId);
    }

    @Test
    void hypnotisedCreatureIsInTheListOfTheKeeperItIsWith() {
        EntityId knight = createCreature(HERO, (short) 13, new Vector3f(10, 0, 4));
        Creature knightType = creatures.get((short) 13);
        entityData.getComponent(us, CreatureComponent.class).creatureId = creature.getCreatureId();
        PlayerCreatureControl ours = new PlayerCreatureControl(new Keeper(false, KEEPER), null, List.of(creature, knightType));
        PlayerCreatureControl theirs = new PlayerCreatureControl(new Keeper(false, HERO), null, List.of(creature, knightType));
        ours.start(entityData);
        theirs.start(entityData);
        try {
            CreatureController controller = createController();
            controller.usePossessedAbility(2);

            assertEquals(Set.of(knight), ours.getAllCreatures().get(knightType));
            assertEquals(Set.of(), theirs.getAllCreatures().get(knightType));

            controller.usePossessedAbility(2);

            assertEquals(Set.of(), ours.getAllCreatures().get(knightType));
            assertEquals(Set.of(knight), theirs.getAllCreatures().get(knightType));
        } finally {
            ours.stop();
            theirs.stop();
        }
    }

    @Test
    void nearestCreatureImmuneToTurncoatIsNotHypnotised() {
        EntityId prince = createCreature(HERO, (short) 26, new Vector3f(10, 0, 3));
        EntityId knight = createCreature(HERO, (short) 13, new Vector3f(10, 0, 4));

        createController().usePossessedAbility(2);

        assertNull(entityData.getComponent(prince, Hypnotised.class));
        assertNull(entityData.getComponent(knight, Hypnotised.class));
        assertEquals(HERO, entityData.getComponent(knight, Owner.class).ownerId);
    }

    @Test
    void keeperPaysTheManaDrainWhileTheCreatureIsHypnotised() {
        gameSettings.put(Variable.MiscVariable.MiscType.HYPNOTISM_MANA_DRAIN_PER_SECOND,
                PossessionFixtures.miscVariable(Variable.MiscVariable.MiscType.HYPNOTISM_MANA_DRAIN_PER_SECOND, 5));
        EntityId knight = createCreature(HERO, (short) 13, new Vector3f(10, 0, 4));
        CreatureController controller = createController();

        controller.usePossessedAbility(2);

        assertEquals(-5, entityData.getComponent(knight, Mana.class).manaGeneration);

        controller.usePossessedAbility(2);

        assertNull(entityData.getComponent(knight, Mana.class));
    }

    @Test
    void usingItAgainLetsTheCreatureGo() {
        EntityId knight = createCreature(HERO, (short) 13, new Vector3f(10, 0, 4));
        CreatureController controller = createController();
        controller.usePossessedAbility(2);

        controller.usePossessedAbility(2);

        assertNull(entityData.getComponent(knight, Hypnotised.class));
        assertEquals(HERO, entityData.getComponent(knight, Owner.class).ownerId);
        assertNull(entityData.getComponent(knight, FollowTarget.class));
        assertNull(states.get(knight));
    }

    @Test
    void creatureIsLetGoWhenThePossessionEnds() {
        EntityId knight = createCreature(HERO, (short) 13, new Vector3f(10, 0, 4));
        CreatureController controller = createController();
        controller.usePossessedAbility(2);

        controller.setPossession(false);

        assertNull(entityData.getComponent(knight, Hypnotised.class));
        assertEquals(HERO, entityData.getComponent(knight, Owner.class).ownerId);
        assertNull(entityData.getComponent(knight, FollowTarget.class));
        assertNull(states.get(knight));
    }

    @Test
    void deadCreatureIsNoLongerHypnotisedAndAnotherCanBe() {
        gameSettings.put(Variable.MiscVariable.MiscType.HYPNOTISM_MANA_DRAIN_PER_SECOND,
                PossessionFixtures.miscVariable(Variable.MiscVariable.MiscType.HYPNOTISM_MANA_DRAIN_PER_SECOND, 5));
        for (Variable.MiscVariable.MiscType type : List.of(Variable.MiscVariable.MiscType.CREATURE_DYING_STATE_DURATION_SECONDS,
                Variable.MiscVariable.MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND,
                Variable.MiscVariable.MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND)) {
            gameSettings.put(type, PossessionFixtures.miscVariable(type, 0));
        }
        EntityId knight = createCreature(HERO, (short) 13, new Vector3f(10, 0, 4));
        CreatureController controller = createController();
        controller.usePossessedAbility(2);

        entityData.setComponent(knight, new Unconscious(0));
        new HealthSystem(entityData, stub(IEntityPositionLookup.class, (name, args) -> null), gameSettings, null, null, List.of(), null, () -> gameTime,
                stub(GameEventService.class, (name, args) -> null)).processTick(0.25f);

        assertNull(entityData.getComponent(knight, Hypnotised.class));
        assertNull(entityData.getComponent(knight, Mana.class));

        EntityId otherKnight = createCreature(HERO, (short) 13, new Vector3f(10, 0, 5));
        controller.usePossessedAbility(2);

        assertEquals(us, entityData.getComponent(otherKnight, Hypnotised.class).entity);
    }

    @Test
    void hypnotisedCreatureAttacksWhatWeHit() {
        EntityId knight = createCreature(HERO, (short) 13, new Vector3f(10, 0, 4));
        EntityId king = createCreature(HERO, (short) 21, new Vector3f(10, 0, 2.8f));
        CreatureController controller = createController();
        controller.usePossessedAbility(2);

        controller.executePossessedAttack();

        assertNotNull(entityData.getComponent(king, Damage.class));
        assertEquals(king, entityData.getComponent(knight, AttackTarget.class).entityId);
    }

    @Test
    void rogueDisguisesAsTheKeeperWhoseLandItIsOnAndDropsIt() {
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.DISGUISE_N_STEAL, Creature.SpecialAbility.PICK_LOCKS);
        tileOwners.put(new Point(10, 2), RIVAL);
        CreatureController controller = createController();

        controller.usePossessedAbility(1);

        assertEquals(RIVAL, entityData.getComponent(us, Disguised.class).ownerId);

        controller.usePossessedAbility(1);

        assertNull(entityData.getComponent(us, Disguised.class));
    }

    @Test
    void rogueCannotDisguiseOnItsOwnOrNeutralLand() {
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.DISGUISE_N_STEAL, Creature.SpecialAbility.PICK_LOCKS);
        CreatureController controller = createController();

        controller.usePossessedAbility(1);

        assertNull(entityData.getComponent(us, Disguised.class));

        tileOwners.put(new Point(10, 2), KEEPER);
        controller.usePossessedAbility(1);

        assertNull(entityData.getComponent(us, Disguised.class));
    }

    @Test
    void rogueCannotDisguiseWhileACreatureOfThatKeeperSeesIt() {
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.DISGUISE_N_STEAL, Creature.SpecialAbility.PICK_LOCKS);
        tileOwners.put(new Point(10, 2), RIVAL);
        entityData.setComponent(createCreature(RIVAL, new Vector3f(13, 0, 2)), new Senses(4, 4));

        createController().usePossessedAbility(1);

        assertNull(entityData.getComponent(us, Disguised.class));
    }

    @Test
    void creaturesOutOfSightOrOfOtherKeepersDoNotStopTheDisguise() {
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.DISGUISE_N_STEAL, Creature.SpecialAbility.PICK_LOCKS);
        tileOwners.put(new Point(10, 2), RIVAL);
        entityData.setComponent(createCreature(RIVAL, new Vector3f(15, 0, 2)), new Senses(4, 4));
        entityData.setComponent(createCreature(RIVAL, new Vector3f(10, 0, 5)), new Senses(4, 4));
        entityData.setComponent(createCreature(HERO, new Vector3f(11, 0, 2)), new Senses(4, 4));
        solidTiles.add(new Point(10, 4));

        createController().usePossessedAbility(1);

        assertEquals(RIVAL, entityData.getComponent(us, Disguised.class).ownerId);
    }

    @Test
    void creaturesOfTheKeeperItLooksLikeDoNotTargetIt() {
        EntityId rival = createCreature(RIVAL, new Vector3f(10, 0, 2.2f));
        entityData.setComponent(us, new Disguised(RIVAL));
        CreatureController rivalController = createController(rival);

        rivalController.getAttackTarget();

        assertNull(entityData.getComponent(rival, AttackTarget.class));

        entityData.removeComponent(us, Disguised.class);
        rivalController.getAttackTarget();

        assertEquals(us, entityData.getComponent(rival, AttackTarget.class).entityId);
    }

    @Test
    void hittingACreatureOfTheKeeperItLooksLikeDropsTheDisguise() {
        EntityId rival = createCreature(RIVAL, new Vector3f(10, 0, 2.8f));
        entityData.setComponent(us, new Disguised(RIVAL));

        createController().executePossessedAttack();

        assertNotNull(entityData.getComponent(rival, Damage.class));
        assertNull(entityData.getComponent(us, Disguised.class));
    }

    @Test
    void hittingACreatureOfAnotherKeeperKeepsTheDisguise() {
        EntityId knight = createCreature(HERO, new Vector3f(10, 0, 2.8f));
        entityData.setComponent(us, new Disguised(RIVAL));

        createController().executePossessedAttack();

        assertNotNull(entityData.getComponent(knight, Damage.class));
        assertEquals(RIVAL, entityData.getComponent(us, Disguised.class).ownerId);
    }

    @Test
    void disguiseDropsWhenThePossessionEnds() {
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.DISGUISE_N_STEAL, Creature.SpecialAbility.PICK_LOCKS);
        tileOwners.put(new Point(10, 2), RIVAL);
        CreatureController controller = createController();
        controller.usePossessedAbility(1);

        controller.setPossession(false);

        assertNull(entityData.getComponent(us, Disguised.class));
    }

    @Test
    void maidenFrightensWhatSheWouldHitFor20Ticks() {
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.FEAR_ATTACK, Creature.SpecialAbility.NONE);
        EntityId knight = createCreature(HERO, new Vector3f(10, 0, 2.8f));
        EntityId behind = createCreature(HERO, new Vector3f(10, 0, 1.4f));
        EntityId ours = createCreature(KEEPER, new Vector3f(10.2f, 0, 2.6f));

        createController().usePossessedAbility(1);

        Frightened frightened = entityData.getComponent(knight, Frightened.class);
        assertEquals(us, frightened.entity);
        assertEquals(2000, frightened.severity);
        assertEquals(15, frightened.endTime);
        assertNull(entityData.getComponent(behind, Frightened.class));
        assertNull(entityData.getComponent(ours, Frightened.class));
    }

    @Test
    void usingTheFearAttackAgainStartsTheTimeOver() {
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.FEAR_ATTACK, Creature.SpecialAbility.NONE);
        EntityId knight = createCreature(HERO, new Vector3f(10, 0, 2.8f));
        CreatureController controller = createController();
        controller.usePossessedAbility(1);

        gameTime = 12;
        controller.usePossessedAbility(1);

        assertEquals(17, entityData.getComponent(knight, Frightened.class).endTime);
    }

    @Test
    void fearPassesOverADoorToTheCreatureBehindIt() {
        PossessionFixtures.setAbilities(creature, Creature.SpecialAbility.FEAR_ATTACK, Creature.SpecialAbility.NONE);
        EntityId door = entityData.createEntity();
        entityData.setComponents(door, new DoorComponent((short) 1, false, false), new Owner(HERO, HERO),
                new Health(1000, 1000), new Position(0, new Vector3f(10, 0, 2.4f)));
        EntityId knight = createCreature(HERO, new Vector3f(10, 0, 2.8f));

        createController().usePossessedAbility(1);

        assertNull(entityData.getComponent(door, Frightened.class));
        assertNotNull(entityData.getComponent(knight, Frightened.class));
    }

    @Test
    void onlyTheFearAttackFrightens() {
        EntityId knight = createCreature(HERO, new Vector3f(10, 0, 2.8f));

        createController().usePossessedAbility(1);

        assertNull(entityData.getComponent(knight, Frightened.class));
    }

    @Test
    void frightenedCreatureFleesUntilTheFearIsOver() {
        EntityId knight = createFrightenedKnight();
        CreatureController knightController = createController(knight);

        assertTrue(knightController.shouldFleeOrAttack());
        assertTrue(knightController.getStateMachine().isInState(CreatureState.FLEE));

        gameTime = 15;

        assertFalse(knightController.shouldFleeOrAttack());
        assertNull(entityData.getComponent(knight, Frightened.class));
    }

    @Test
    void frightenedCreatureFleesFromTheCreatureThatFrightenedItEvenWhenNoOneFightsIt() {
        EntityId knight = createFrightenedKnight(new Vector3f(20, 0, 20));
        entityData.setComponent(us, new Position(0, new Vector3f(24, 0, 20)));

        createController(knight).flee();

        Point destination = entityData.getComponent(knight, Navigation.class).target;
        assertTrue(destination.x < 20, "Ran to " + destination);
    }

    @Test
    void fearlessCreatureIsNotFrightened() {
        EntityId knight = createFrightenedKnight();
        entityData.setComponent(knight, new Fearless(null));

        assertFalse(createController(knight).shouldFleeOrAttack());
    }

    @Test
    void creatureThatCanTakeTheFearIsNotFrightened() {
        EntityId knight = createFrightenedKnight();
        entityData.getComponent(knight, CreatureComponent.class).fear = 30000;

        assertFalse(createController(knight).shouldFleeOrAttack());
    }

    private EntityId createFrightenedKnight() {
        // The Maiden has gone, there is no one to fight
        EntityId knight = createFrightenedKnight(new Vector3f(10, 0, 2.8f));
        entityData.removeEntity(us);
        return knight;
    }

    private EntityId createFrightenedKnight(Vector3f position) {
        gameSettings.put(Variable.MiscVariable.MiscType.CREATURE_CRITICAL_HEALTH_PERCENTAGE_OF_MAX,
                PossessionFixtures.miscVariable(Variable.MiscVariable.MiscType.CREATURE_CRITICAL_HEALTH_PERCENTAGE_OF_MAX, 0));
        EntityId knight = createCreature(HERO, position);
        entityData.getComponent(knight, CreatureComponent.class).fear = 533;
        entityData.setComponent(knight, new Frightened(us, 2000, 15));
        return knight;
    }

    private EntityId createCreature(short ownerId, short creatureId, Vector3f position) {
        EntityId entity = createCreature(ownerId, position);
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = creatureId;
        entityData.setComponent(entity, creatureComponent);
        return entity;
    }

    private EntityId createWorker(short ownerId, Vector3f position) {
        EntityId entity = createCreature(ownerId, position);
        entityData.setComponents(entity, new CreatureAi(0, CreatureState.WORK, (short) 1),
                new CreatureViewState((short) 1, 0, Creature.AnimationType.WALK));
        workers.add(entity);
        return entity;
    }

    private EntityId createCreature(short ownerId, Vector3f position) {
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, new CreatureComponent(), new Owner(ownerId, ownerId), new Health(1000, 1000),
                new Position(0, position), new CreatureMeleeAttack(0, 10, 1, 0.5f));
        return entity;
    }

    private CreatureController createController() {
        return createController(us);
    }

    private CreatureController createController(EntityId entity) {
        IGameTimer gameTimer = stub(IGameTimer.class, (name, args) -> "getGameTime".equals(name) ? gameTime : null);
        IKwdFile kwdFile = stub(IKwdFile.class, (name, args) -> switch (name) {
            case "getCreatureFirstPersonStats" -> new HashMap<>();
            case "getCreature" -> creatures.getOrDefault((Short) args[0], creature);
            case "getGameLevel" -> ShotFixtures.gameLevel(4);
            default -> null;
        });
        ILevelInfo levelInfo = stub(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" -> kwdFile;
            case "getPlayer" -> new Keeper(false, (Short) args[0]);
            default -> null;
        });

        return new CreatureController(entity, entityData, creature, createNavigationService(), null, gameTimer, gameSettings, createCreaturesController(),
                createPositionLookup(), createMapController(), levelInfo, null, null,
                stub(GameEventService.class, (name, args) -> null));
    }

    private INavigationService createNavigationService() {
        return stub(INavigationService.class, (name, args) -> {
            if ("isReachable".equals(name)) {
                return true;
            }
            if (!"findPath".equals(name)) {
                return null;
            }
            DefaultGraphPath<IMapTileInformation> path = new DefaultGraphPath<>();
            for (Point tile : List.of((Point) args[0], (Point) args[1])) {
                path.add(stub(IMapTileInformation.class, (tileName, tileArgs) -> "getLocation".equals(tileName) ? tile : null));
            }
            return path;
        });
    }

    private ICreaturesController createCreaturesController() {
        return stub(ICreaturesController.class, (name, args) -> switch (name) {
            case "isValidEntity" -> entityData.getComponent((EntityId) args[0], CreatureComponent.class) != null;
            case "createController" -> stub(ICreatureController.class, (controllerName, controllerArgs) -> switch (controllerName) {
                case "isWorker" -> workers.contains((EntityId) args[0]);
                case "getCreature" -> creature;
                case "getStateMachine" -> stub(StateMachine.class, (stateName, stateArgs) -> "changeState".equals(stateName)
                        ? states.put((EntityId) args[0], (CreatureState) stateArgs[0]) : null);
                case "setFollowTarget" -> followTargets.put((EntityId) args[0], (EntityId) controllerArgs[0]);
                default -> null;
            });
            default -> null;
        });
    }

    private IEntityPositionLookup createPositionLookup() {
        return stub(IEntityPositionLookup.class, (name, args) -> {
            if ("getSensedEntities".equals(name)) {
                Set<EntityId> entities = new HashSet<>(entityData.findEntities(null, Position.class));
                entities.remove((EntityId) args[0]);
                return entities;
            }
            if ("getEntityLocation".equals(name)) {
                Position position = entityData.getComponent((EntityId) args[0], Position.class);
                if (position == null) {
                    return null;
                }
                Point tile = WorldUtils.vectorToPoint(position.position);
                return stub(IMapTileInformation.class, (tileName, tileArgs) -> "getLocation".equals(tileName) ? tile : null);
            }
            if (!"getEntitiesInLocation".equals(name)) {
                return null;
            }
            List<EntityId> entities = new ArrayList<>();
            for (Entity entity : entityData.getEntities(Position.class)) {
                if (WorldUtils.vectorToPoint(entity.get(Position.class).position).equals(args[0])) {
                    entities.add(entity.getId());
                }
            }
            return entities;
        });
    }

    private IMapController createMapController() {
        IMapDataInformation<?> mapData = stub(IMapDataInformation.class, (name, args) -> {
            if ("getWidth".equals(name) || "getHeight".equals(name)) {
                return 50;
            }
            if (!"getTile".equals(name)) {
                return null;
            }
            Point tile = args.length == 1 ? (Point) args[0] : new Point((Integer) args[0], (Integer) args[1]);
            return stub(IMapTileController.class, (tileName, tileArgs) -> switch (tileName) {
                case "getLocation" -> tile;
                case "getOwnerId" -> tileOwners.getOrDefault(tile, Player.NEUTRAL_PLAYER_ID);
                default -> null;
            });
        });
        return stub(IMapController.class, (name, args) -> switch (name) {
            case "getMapData" -> mapData;
            case "isSolid" -> solidTiles.contains((Point) args[0]);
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
