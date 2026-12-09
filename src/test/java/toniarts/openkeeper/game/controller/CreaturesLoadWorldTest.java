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

import com.simsilica.es.EntityId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Peaceful;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.ReturnToHeroLair;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * The creatures the level places are there when the game starts
 */
class CreaturesLoadWorldTest {

    private static final short KNIGHT = 22;
    private static final short DWARF = 14;

    private WorldHarness w;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addCreature(KNIGHT);
        w.addCreature(DWARF);
    }

    private List<EntityId> creatures() {
        return List.copyOf(w.entityData.findEntities(null, CreatureComponent.class));
    }

    private EntityId at(int x, int y) {
        return creatures().stream().filter(id -> {
            Position position = w.entityData.getComponent(id, Position.class);
            return position != null && Math.round(position.position.x) == x && Math.round(position.position.z) == y;
        }).findFirst().orElse(null);
    }

    @Test
    void placedCreaturesGetTheirOwnersFromTheirKind() {
        w.things.put(Thing.GoodCreature.class, List.of(WorldFixtures.placedHero(KNIGHT, 2, 2, 100, Thing.Creature.CreatureFlag.WILL_FIGHT),
                WorldFixtures.tool(WorldFixtures.placedHero(DWARF, 3, 2, 100, Thing.Creature.CreatureFlag.WILL_FIGHT))));
        w.things.put(Thing.NeutralCreature.class, List.of(WorldFixtures.placedNeutral(KNIGHT, 4, 2)));
        w.things.put(Thing.KeeperCreature.class, List.of(WorldFixtures.placedKeeperCreature(KNIGHT, KEEPER, 5, 2, 120),
                WorldFixtures.placedKeeperCreature(KNIGHT, (short) 90, 6, 2, 0)));
        w.start();

        assertEquals(4, creatures().size(), "The creature of a player who isn't playing is left out");
        assertEquals(Player.GOOD_PLAYER_ID, w.entityData.getComponent(at(2, 2), Owner.class).ownerId);
        assertFalse(w.entityData.getComponent(at(2, 2), CreatureComponent.class).tool);
        assertTrue(w.entityData.getComponent(at(3, 2), CreatureComponent.class).tool, "A Hero Toolbox creature");
        assertEquals(Player.NEUTRAL_PLAYER_ID, w.entityData.getComponent(at(4, 2), Owner.class).ownerId);
        assertEquals(KEEPER, w.entityData.getComponent(at(5, 2), Owner.class).ownerId);
        assertEquals(3, w.entityData.getComponent(at(5, 2), toniarts.openkeeper.game.component.CreatureExperience.class).level);
        assertNull(w.entityData.getComponent(at(5, 2), Peaceful.class));
    }

    @Test
    void creaturesThatWillNotFightArePeacefulAndHeroesMayWithdrawToTheirLair() {
        w.things.put(Thing.GoodCreature.class, List.of(
                WorldFixtures.placedHero(KNIGHT, 2, 2, 100, Thing.Creature.CreatureFlag.WILL_BE_ATTACKED),
                WorldFixtures.placedHero(DWARF, 3, 2, 100, Thing.Creature.CreatureFlag.WILL_FIGHT, Thing.Creature.CreatureFlag.RETURN_TO_HERO_LAIR)));
        w.start();

        assertNotNull(w.entityData.getComponent(at(2, 2), Peaceful.class));
        assertNull(w.entityData.getComponent(at(3, 2), Peaceful.class));
        assertNotNull(w.entityData.getComponent(at(3, 2), ReturnToHeroLair.class));
        assertNull(w.entityData.getComponent(at(2, 2), ReturnToHeroLair.class));
    }

    @Test
    void creaturesPlacedAsDyingStartKnockedOutOrDeadWhenTheyDieInstantly() {
        Thing.GoodCreature dying = WorldFixtures.placedHero(KNIGHT, 2, 2, 100, Thing.Creature.CreatureFlag.START_AS_DYING, Thing.Creature.CreatureFlag.WILL_FIGHT);
        Thing.GoodCreature dead = WorldFixtures.placedHero(DWARF, 3, 2, 100, Thing.Creature.CreatureFlag.START_AS_DYING, Thing.Creature.CreatureFlag.WILL_FIGHT);
        WorldFixtures.diesInstantly(dead);
        w.things.put(Thing.GoodCreature.class, List.of(dying, dead));
        w.settings.put(toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType.CREATURE_DYING_STATE_DURATION_SECONDS,
                toniarts.openkeeper.tools.convert.map.VariableFixtures.miscVariable(
                        toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, 30));
        w.start();

        Health health = w.entityData.getComponent(at(2, 2), Health.class);
        assertNotNull(health);
        assertTrue(health.health <= health.maxHealth / 6, "Only a sixth is left");
        assertNull(w.entityData.getComponent(at(3, 2), Health.class));
        assertNotNull(w.entityData.getComponent(at(3, 2), Death.class));
    }

    @Test
    void deadBodiesOfTheLevelAreLaidDown() {
        w.things.put(Thing.DeadBody.class, List.of(WorldFixtures.deadBody(KNIGHT, KEEPER, 4, 4), WorldFixtures.deadBody(KNIGHT, (short) 90, 5, 5)));
        w.start();

        assertEquals(1, creatures().size());
        assertNotNull(w.entityData.getComponent(at(4, 4), Death.class));
    }
}
