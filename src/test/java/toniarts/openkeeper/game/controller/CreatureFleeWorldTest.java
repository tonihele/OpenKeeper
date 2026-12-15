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

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.WithdrawnFrom;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.HERO;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_TERRAIN;

/**
 * Creatures run from a fight to where they feel safe
 */
class CreatureFleeWorldTest {

    private static final short KNIGHT = 22;

    private WorldHarness w;
    private GameWorldController world;

    private void start(boolean treasury, boolean paths) {
        w = new WorldHarness();
        w.addCreature(KNIGHT);
        if (treasury) {
            w.fill(1, 1, 2, 1, TREASURY_TERRAIN, KEEPER);
        }
        w.navigation = WorldHarness.proxy(INavigationService.class, (method, args) -> switch (method.getName()) {
            case "isReachable", "isAccessible" -> paths;
            case "findPath" -> paths ? new DefaultGraphPath<IMapTileInformation>() : null;
            default -> WorldHarness.NOTHING;
        });
        world = w.start();
    }

    private ICreatureController knight(short owner) {
        EntityId id = world.getCreaturesController().spawnCreature(KNIGHT, owner, 1, new Vector2f(6, 6),
                ICreaturesController.SpawnType.ENTRANCE);
        w.positioned.add(id);
        return world.getCreaturesController().createController(id);
    }

    @Test
    void keepersCreatureWithdrawsToARoomOfItsKeeperAndRemembersWhereItFought() {
        start(true, true);
        ICreatureController creature = knight(KEEPER);

        assertTrue(creature.flee());

        assertEquals(CreatureState.FLEE, creature.getStateMachine().getCurrentState());
        WithdrawnFrom withdrawn = w.entityData.getComponent(creature.getEntityId(), WithdrawnFrom.class);
        assertNotNull(withdrawn);
        assertEquals(new Point(6, 6), withdrawn.tile);
    }

    @Test
    void creatureWithoutAnyRoomHasNowhereToWithdraw() {
        start(false, true);
        ICreatureController creature = knight(KEEPER);

        assertFalse(creature.flee());
    }

    @Test
    void creatureThatFindsNowhereToGoDoesNotWithdraw() {
        start(true, false);
        ICreatureController creature = knight(KEEPER);

        assertFalse(creature.flee());

        assertNull(w.entityData.getComponent(creature.getEntityId(), WithdrawnFrom.class));
    }

    @Test
    void heroesWithNothingToRunFromWanderOff() {
        start(false, true);
        ICreatureController hero = knight(HERO);

        assertTrue(hero.flee());

        assertEquals(CreatureState.FLEE, hero.getStateMachine().getCurrentState());
    }

    @Test
    void withdrawnCreatureGoesBackToTheFightOnceItIsWellAgain() {
        start(true, true);
        ICreatureController creature = knight(KEEPER);
        assertFalse(creature.goBackToWhereWeFought(), "Never withdrew");
        creature.flee();
        Health health = w.entityData.getComponent(creature.getEntityId(), Health.class);

        w.entityData.setComponent(creature.getEntityId(), new Health(health.maxHealth / 2, health.maxHealth));
        assertFalse(creature.goBackToWhereWeFought(), "Still hurt");

        w.entityData.setComponent(creature.getEntityId(), new Health(health.maxHealth, health.maxHealth));
        assertTrue(creature.goBackToWhereWeFought());
        assertNull(w.entityData.getComponent(creature.getEntityId(), WithdrawnFrom.class));
    }

    @Test
    void withdrawnCreatureForgetsTheFightAfterAWhile() {
        start(true, true);
        ICreatureController creature = knight(KEEPER);
        creature.flee();

        w.time[0] = 1000;

        assertFalse(creature.goBackToWhereWeFought());
        assertNull(w.entityData.getComponent(creature.getEntityId(), WithdrawnFrom.class));
    }

    @Test
    void badlyHurtCreaturesFarFromHomeWithdrawToTheHeartAndHeroesToTheirLair() {
        start(true, true);
        w.keepers.get(KEEPER).setDungeonHeartLocation(new Point(1, 1));
        ICreatureController creature = knight(KEEPER);
        w.entityData.setComponent(creature.getEntityId(), new toniarts.openkeeper.game.component.Position(0, new com.jme3.math.Vector3f(7, 1, 7)));
        assertFalse(creature.shouldWithdrawToHeart(), "Healthy");

        Health health = w.entityData.getComponent(creature.getEntityId(), Health.class);
        w.entityData.setComponent(creature.getEntityId(), new Health(1, health.maxHealth));

        assertTrue(creature.shouldWithdrawToHeart());
        assertFalse(creature.withdrawToHeroLair(), "Not a hero");
        assertNotNull(creature.getCreatureCoordinates());
        assertNull(w.entityData.getComponent(creature.getEntityId(), Navigation.class));
    }

    @Test
    void heroRunsAwayFromTheEnemyThatFightsIt() {
        start(false, true);
        ICreatureController hero = knight(HERO);
        ICreatureController enemy = knight(KEEPER);
        w.entityData.setComponent(enemy.getEntityId(), new toniarts.openkeeper.game.component.Threat(50));
        w.entityData.setComponent(enemy.getEntityId(), new toniarts.openkeeper.game.component.AttackTarget(hero.getEntityId()));
        w.sensed.put(hero.getEntityId(), java.util.Set.of(enemy.getEntityId()));

        assertTrue(hero.flee());

        assertEquals(CreatureState.FLEE, hero.getStateMachine().getCurrentState());
        assertNotNull(w.entityData.getComponent(hero.getEntityId(), Navigation.class));
    }

    @Test
    void heroIgnoresAnEnemyThatFightsSomeoneElse() {
        start(false, true);
        ICreatureController hero = knight(HERO);
        ICreatureController enemy = knight(KEEPER);
        w.entityData.setComponent(enemy.getEntityId(), new toniarts.openkeeper.game.component.Threat(50));
        w.sensed.put(hero.getEntityId(), java.util.Set.of(enemy.getEntityId()));

        assertTrue(hero.flee());

        // Nothing threatens it, so it only wanders off
        assertEquals(CreatureState.FLEE, hero.getStateMachine().getCurrentState());
    }
}
