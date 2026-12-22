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
package toniarts.openkeeper.game.controller;

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.PlayerObjective;
import toniarts.openkeeper.game.component.PortalGem;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Slapped;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.data.ObjectiveType;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * A real creature in the synthetic level: its state, objectives, gold and conditions
 */
class CreatureControllerWorldTest {

    private static final short KNIGHT = 22;

    private WorldHarness w;
    private ICreatureController knight;
    private EntityId entity;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addCreature(KNIGHT);
        GameWorldController world = w.start();
        entity = world.getCreaturesController().spawnCreature(KNIGHT, KEEPER, 3, new Vector2f(4, 4),
                ICreaturesController.SpawnType.ENTRANCE);
        knight = world.getCreaturesController().createController(entity);
    }

    @Test
    void creatureKnowsItsLevelAndThatItIsAlive() {
        assertEquals(3, knight.getLevel());
        assertFalse(knight.isDead());
        assertFalse(knight.isUnconscious());
        assertFalse(knight.isImprisoned());
        assertFalse(knight.isTortured());
        assertFalse(knight.isStunned());
        assertFalse(knight.isSlapped());

        w.entityData.removeComponent(entity, Health.class);
        assertTrue(knight.isDead());
    }

    @Test
    void conditionsFollowTheComponents() {
        w.entityData.setComponent(entity, new Slapped(1.0));
        w.entityData.setComponent(entity, new CreatureImprisoned(0, 0));
        w.entityData.setComponent(entity, new CreatureTortured(0, 0, 0, entity));
        w.entityData.setComponent(entity, new Unconscious(1.0));

        assertTrue(knight.isSlapped());
        assertTrue(knight.isImprisoned());
        assertTrue(knight.isTortured());
        assertTrue(knight.isUnconscious());
    }

    @Test
    void objectivesCanBeSetStepByStep() {
        assertNull(knight.getObjective());
        assertEquals(0, knight.getObjectiveTargetActionPointId());
        assertEquals(-1, knight.getObjectiveTargetPlayerId());

        knight.setObjective(Thing.HeroParty.Objective.KILL_PLAYER);
        knight.setObjectiveTargetPlayerId(KEEPER);
        knight.setObjectiveTargetActionPointId(9);

        assertEquals(Thing.HeroParty.Objective.KILL_PLAYER, knight.getObjective());
        assertEquals(KEEPER, knight.getObjectiveTargetPlayerId());
        assertEquals(9, knight.getObjectiveTargetActionPointId());
    }

    @Test
    void playerObjectiveCanBeSetAndCleared() {
        knight.setPlayerObjective(ObjectiveType.KILL);
        assertEquals(ObjectiveType.KILL, w.entityData.getComponent(entity, PlayerObjective.class).objective);

        knight.setPlayerObjective(null);
        assertNull(w.entityData.getComponent(entity, PlayerObjective.class));
    }

    @Test
    void portalGemCanBeAttached() {
        assertFalse(knight.isPortalGemInPosession());

        knight.attachPortalGem();

        assertTrue(knight.isPortalGemInPosession());
        assertNotNull(w.entityData.getComponent(entity, PortalGem.class));
    }

    @Test
    void goldCarriedCanBeAddedAndSpent() {
        int start = w.entityData.getComponent(entity, Gold.class).gold;

        knight.substractGold(30);

        assertEquals(start - 30, w.entityData.getComponent(entity, Gold.class).gold);
    }

    @Test
    void stoppingRemovesTheNavigation() {
        w.entityData.setComponent(entity, new Navigation());
        knight.stopCreature();
        assertNull(w.entityData.getComponent(entity, Navigation.class));
    }

    @Test
    void knockingDownMakesTheCreatureFallAndRestartsTheStateTime() {
        knight.knockDown();

        assertEquals(CreatureState.FALLEN, knight.getStateMachine().getCurrentState());
        assertEquals(CreatureState.FALLEN, w.entityData.getComponent(entity, CreatureAi.class).getCreatureState());
    }

    @Test
    void creatureWithoutAiIsNotKnockedDown() {
        w.entityData.removeComponent(entity, CreatureAi.class);

        knight.knockDown();

        assertNull(w.entityData.getComponent(entity, CreatureAi.class));
    }

    @Test
    void movementAbilitiesComeFromTheCreatureAndThePlaceItStandsOn() {
        assertFalse(knight.canFly());
        assertFalse(knight.canWalkOnWater());
        assertFalse(knight.canWalkOnLava());
        assertTrue(knight.canMoveDiagonally());
        assertEquals(new Point(4, 4), knight.getPosition() == null ? null : toniarts.openkeeper.utils.WorldUtils.vectorToPoint(knight.getPosition()));

        // A creature tossed to water or lava can leave it
        w.entityData.setComponent(entity, new Position(0, toniarts.openkeeper.utils.WorldUtils.pointToVector3f(4, 4)));
    }

    @Test
    void creatureWithoutALairHasNoLairLocation() {
        assertNull(knight.getLairLocation());
    }

    @Test
    void creatureFiresEventsOfItsType() {
        knight.fireEvent(toniarts.openkeeper.game.event.GameEventType.CREATURE_LAND, new Point(2, 3));

        assertTrue(w.events.stream().anyMatch(e -> e.length > 3 && e[1] == toniarts.openkeeper.game.event.GameEventType.CREATURE_LAND
                && new Point(2, 3).equals(e[4])));
    }

    @Test
    void possessionTakesTheAiAndDrainsManaUntilItEnds() {
        knight.setPossession(true);

        assertNotNull(w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Possessed.class));
        assertNull(w.entityData.getComponent(entity, CreatureAi.class));
        int drain = w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Possessed.class).manaDrain;
        assertEquals(-drain, w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Mana.class).manaGeneration);

        // Possessing twice changes nothing
        knight.setPossession(true);
        assertEquals(-drain, w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Mana.class).manaGeneration);

        knight.setPossession(false);

        assertNull(w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Possessed.class));
        assertNull(w.entityData.getComponent(entity, toniarts.openkeeper.game.component.PossessedMovement.class));
        assertNull(w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Mana.class), "The mana flow is back to zero");
        assertEquals(CreatureState.IDLE, w.entityData.getComponent(entity, CreatureAi.class).getCreatureState());

        // Ending what isn't going on does nothing
        knight.setPossession(false);
    }

    @Test
    void possessedMovementIsSlowerBackwardsAndSideways() {
        knight.setPossession(true);
        float walk = 2f * 2f; // the creature speed times the multiplier

        knight.setPossessedMovement(new Vector2f(0, 1), 0f, 0f, toniarts.openkeeper.game.component.PossessedMovement.SPEED_WALK);
        assertEquals(walk, speed(), 0.001f);

        knight.setPossessedMovement(new Vector2f(0, 1), 0f, 0f, toniarts.openkeeper.game.component.PossessedMovement.SPEED_RUN);
        assertEquals(4f * 2f, speed(), 0.001f);

        knight.setPossessedMovement(new Vector2f(0, 1), 0f, 0f, toniarts.openkeeper.game.component.PossessedMovement.SPEED_CREEP);
        assertEquals(1f * 2f, speed(), 0.001f);

        knight.setPossessedMovement(new Vector2f(0, -1), 0f, 0f, toniarts.openkeeper.game.component.PossessedMovement.SPEED_WALK);
        assertEquals(walk * 0.5f, speed(), 0.001f, "Backwards");

        knight.setPossessedMovement(new Vector2f(1, 0), 0f, 0f, toniarts.openkeeper.game.component.PossessedMovement.SPEED_WALK);
        assertEquals(walk * 0.667f, speed(), 0.001f, "Strafing");

        knight.setPossessedMovement(Vector2f.ZERO, 1f, 0f, toniarts.openkeeper.game.component.PossessedMovement.SPEED_WALK);
        assertEquals(Vector2f.ZERO, w.entityData.getComponent(entity, toniarts.openkeeper.game.component.PossessedMovement.class).direction);
    }

    private float speed() {
        return w.entityData.getComponent(entity, toniarts.openkeeper.game.component.PossessedMovement.class).speed;
    }

    @Test
    void possessedAttackIsHeldUntilItIsReleased() {
        knight.setPossessedAttack(true, 0);
        assertNull(w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Possessed.class), "Not possessed, nothing happens");

        knight.setPossession(true);
        knight.setPossessedAttack(true, 0);
        toniarts.openkeeper.game.component.Possessed pressed = w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Possessed.class);
        assertTrue(pressed.attackHeld);
        assertTrue(pressed.isAttackPending());

        knight.setPossessedAttack(false, 0);
        assertFalse(w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Possessed.class).attackHeld);
    }

    @Test
    void convertedCreatureChangesSideAndStartsOver() {
        w.entityData.setComponent(entity, new toniarts.openkeeper.game.component.Objective(Thing.HeroParty.Objective.KILL_PLAYER, KEEPER, 0));

        knight.convertCreature(WorldHarness.RIVAL);

        assertEquals(WorldHarness.RIVAL, w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Owner.class).ownerId);
        assertNull(w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Objective.class));
        assertEquals(CreatureState.IDLE, knight.getStateMachine().getCurrentState());
    }

    @Test
    void rebellingCreatureTurnsToTheGoodSideAgainstItsKeeper() {
        knight.rebel();

        assertEquals(WorldHarness.HERO, w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Owner.class).ownerId);
        toniarts.openkeeper.game.component.Objective objective = w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Objective.class);
        assertEquals(Thing.HeroParty.Objective.KILL_PLAYER, objective.objective);
        assertEquals(KEEPER, objective.objectiveTargetPlayerId);
        assertTrue(w.events.stream().anyMatch(e -> e.length > 1 && e[1] == toniarts.openkeeper.game.event.GameEventType.CREATURE_REBELLED));
    }

    @Test
    void turncoatNeedsACreatureThatIsNotImmune() {
        knight.turncoat(WorldHarness.RIVAL, 10);

        toniarts.openkeeper.game.component.Turncoat turncoat = w.entityData.getComponent(entity, toniarts.openkeeper.game.component.Turncoat.class);
        assertEquals(WorldHarness.RIVAL, turncoat.playerId);
    }

    private ICreatureController newKnight(float x, float z) {
        EntityId id = w.world.getCreaturesController().spawnCreature(KNIGHT, KEEPER, 1, new Vector2f(x, z),
                ICreaturesController.SpawnType.ENTRANCE);
        w.positioned.add(id);
        return w.world.getCreaturesController().createController(id);
    }

    private void walkablePaths() {
        w.navigation = WorldHarness.proxy(toniarts.openkeeper.game.navigation.INavigationService.class, (method, args) -> switch (method.getName()) {
            case "isReachable", "isAccessible" -> true;
            case "findPath" -> new com.badlogic.gdx.ai.pfa.DefaultGraphPath<toniarts.openkeeper.game.map.IMapTileInformation>();
            default -> WorldHarness.NOTHING;
        });
    }

    @Test
    void creatureBacksOffFromAnAttackerOnlyWhenItIsCloseEnough() {
        walkablePaths();
        ICreatureController backer = newKnight(4, 4);
        ICreatureController attacker = newKnight(4.5f, 4);
        w.entityData.setComponent(backer.getEntityId(), new toniarts.openkeeper.game.component.AttackTarget(attacker.getEntityId()));

        // Close, it steps away from the attacker
        assertTrue(backer.backOff());
        toniarts.openkeeper.game.component.Navigation navigation = w.entityData.getComponent(backer.getEntityId(), toniarts.openkeeper.game.component.Navigation.class);
        assertNotNull(navigation);
        assertTrue(navigation.target.x < 4, "Away from the attacker, was " + navigation.target);

        // Already on the move, it carries on
        assertTrue(backer.backOff());

        // Far from the reach, it just stops
        w.entityData.setComponent(attacker.getEntityId(), new toniarts.openkeeper.game.component.Position(0, new com.jme3.math.Vector3f(7, 1, 4)));
        assertTrue(backer.backOff());
        assertNull(w.entityData.getComponent(backer.getEntityId(), toniarts.openkeeper.game.component.Navigation.class));
    }

    @Test
    void creatureWithoutATargetDoesNotBackOff() {
        assertFalse(knight.backOff());
        assertTrue(knight.isBackOffOver());
    }

    @Test
    void creatureCanNotBackOffWhenThereIsNowhereToStep() {
        ICreatureController backer = newKnight(4, 4);
        ICreatureController attacker = newKnight(4.5f, 4);
        w.entityData.setComponent(backer.getEntityId(), new toniarts.openkeeper.game.component.AttackTarget(attacker.getEntityId()));

        // The navigation finds no path
        assertFalse(backer.backOff());
    }

    @Test
    void creatureHeedsTheCallToArmsOfItsKeeperOnlyWhileTheBannerIsUp() {
        walkablePaths();
        ICreatureController soldier = newKnight(2, 2);
        assertFalse(soldier.heedCallToArms(), "No banner");

        EntityId banner = w.entityData.createEntity();
        w.entityData.setComponent(banner, new toniarts.openkeeper.game.component.CallToArms(0, 0, 0, 0, toniarts.openkeeper.game.component.CallToArms.UP));
        w.entityData.setComponent(banner, new toniarts.openkeeper.game.component.Position(0, new com.jme3.math.Vector3f(6, 1, 6)));
        w.entityData.setComponent(banner, new toniarts.openkeeper.game.component.Owner(KEEPER, KEEPER));
        w.entityData.setComponent(soldier.getEntityId(), new toniarts.openkeeper.game.component.FollowTarget(banner));

        assertTrue(soldier.heedCallToArms());
        assertNotNull(w.entityData.getComponent(soldier.getEntityId(), toniarts.openkeeper.game.component.Navigation.class), "Heads for the banner");

        // A banner carried in the hand has no position: wait
        w.entityData.removeComponent(banner, toniarts.openkeeper.game.component.Position.class);
        assertTrue(soldier.heedCallToArms());
    }
}
