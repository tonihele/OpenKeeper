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
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.player.PlayerHandControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.listener.SpecialListener;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.CLAIMED;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.NEUTRAL;
import static toniarts.openkeeper.game.controller.WorldHarness.RIVAL;
import static toniarts.openkeeper.game.controller.WorldHarness.ROCK;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_TERRAIN;
import static toniarts.openkeeper.game.controller.WorldHarness.WALL;

/**
 * Picking things into the keeper's hand, and the specials that act instead of being picked up
 */
class GameWorldSpecialsTest {

    private WorldHarness w;
    private GameWorldController world;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.fill(1, 1, 2, 1, TREASURY_TERRAIN, KEEPER);
        w.keepers.get(KEEPER).setDungeonHeartLocation(new Point(1, 1));
        w.playersById.put(KEEPER, WorldFixtures.player(KEEPER, 500));
        w.settings.put(MiscType.SPECIAL_INCREASE_GOLD_AMOUNT, VariableFixtures.miscVariable(MiscType.SPECIAL_INCREASE_GOLD_AMOUNT, 300));
        w.settings.put(MiscType.SPECIAL_INCREASE_MANA_AMOUNT, VariableFixtures.miscVariable(MiscType.SPECIAL_INCREASE_MANA_AMOUNT, 700));
        w.settings.put(MiscType.MAXIMUM_MANA_THRESHOLD, VariableFixtures.miscVariable(MiscType.MAXIMUM_MANA_THRESHOLD, 5000));
        for (int id = 117; id <= 129; id++) {
            w.addObject(id, GameObject.ObjectFlag.OBJECT_TYPE_SPECIAL);
        }
        w.addObject(140, GameObject.ObjectFlag.OBJECT_TYPE_SPECIAL);
        w.addObject(50);
        world = w.start();
    }

    private boolean exists(EntityId entity) {
        return w.entityData.getComponent(entity, ObjectComponent.class) != null;
    }

    private EntityId special(int objectId, int x, int y) {
        return w.objectEntity(objectId, ObjectType.SPECIAL, KEEPER, x, y);
    }

    @Test
    void goldSpecialOnOwnLandAddsGoldAndIsConsumed() {
        EntityId special = special(ObjectsController.OBJECT_SPECIAL_INCREASE_GOLD_ID, 4, 4);

        world.pickUp(special, KEEPER);

        assertEquals(800, w.keepers.get(KEEPER).getGold());
        assertFalse(exists(special));
        assertTrue(w.events.stream().anyMatch(e -> e.length > 1 && e[1] == GameEventType.SPECIAL_ACTIVATED));
        assertTrue(w.playerControllers.get(KEEPER).getHandControl().isEmpty());
    }

    @Test
    void manaSpecialFillsTheMana() {
        EntityId special = special(ObjectsController.OBJECT_SPECIAL_MANA_BOOST_ID, 4, 4);

        world.pickUp(special, KEEPER);

        assertEquals(700, w.keepers.get(KEEPER).getMana());
        assertFalse(exists(special));
    }

    @Test
    void locateHiddenLandTellsTheListeners() {
        List<String> told = new ArrayList<>();
        SpecialListener listener = new SpecialListener() {
            @Override
            public void onSpecialActivated(short playerId, short objectId) {
                told.add(playerId + ":" + objectId);
            }
        };
        world.addSpecialListener(listener);
        EntityId special = special(ObjectsController.OBJECT_SPECIAL_LOCATE_HIDDEN_LAND_ID, 3, 3);

        world.pickUp(special, KEEPER);

        assertEquals(List.of(KEEPER + ":" + ObjectsController.OBJECT_SPECIAL_LOCATE_HIDDEN_LAND_ID), told);
        assertFalse(exists(special));

        // Nobody is told once the listener is gone
        world.removeSpecialListener(listener);
        world.pickUp(special(ObjectsController.OBJECT_SPECIAL_LOCATE_HIDDEN_LAND_ID, 3, 4), KEEPER);
        assertEquals(1, told.size());
    }

    @Test
    void makeSafeClaimsTheWallsNextToOurLand() {
        EntityId special = special(ObjectsController.OBJECT_SPECIAL_MAKE_SAFE_ID, 4, 4);

        world.pickUp(special, KEEPER);

        assertEquals(WALL, w.tile(0, 4).getTerrainId());
        assertEquals(KEEPER, w.tile(0, 4).getOwnerId());
        assertFalse(exists(special));
    }

    @Test
    void destroyWallsUnclaimsTheWallsOfOthers() {
        w.tile(0, 5).setTerrainId(WALL);
        w.tile(0, 5).setOwnerId(RIVAL);
        w.tile(0, 6).setTerrainId(WALL);
        w.tile(0, 6).setOwnerId(KEEPER);
        EntityId special = special(ObjectsController.OBJECT_SPECIAL_DESTROY_WALLS_ID, 4, 4);

        world.pickUp(special, KEEPER);

        assertEquals(ROCK, w.tile(0, 5).getTerrainId());
        assertEquals(NEUTRAL, w.tile(0, 5).getOwnerId());
        assertEquals(WALL, w.tile(0, 6).getTerrainId(), "Our own walls stay");
        assertFalse(exists(special));
    }

    @Test
    void specialOnForeignLandIsPickedIntoTheHandInstead() {
        EntityId special = w.objectEntity(ObjectsController.OBJECT_SPECIAL_INCREASE_GOLD_ID, ObjectType.SPECIAL, KEEPER, 0, 4);
        w.tile(0, 4).setOwnerId(RIVAL);

        world.pickUp(special, KEEPER);

        // Specials can only be picked from our own land
        assertTrue(exists(special));
        assertEquals(500, w.keepers.get(KEEPER).getGold());
        assertTrue(w.playerControllers.get(KEEPER).getHandControl().isEmpty());
    }

    @Test
    void unknownSpecialGoesToTheHand() {
        EntityId special = special(140, 4, 4);

        world.pickUp(special, KEEPER);

        PlayerHandControl hand = w.playerControllers.get(KEEPER).getHandControl();
        assertEquals(special, hand.peek());
        assertNotNull(w.entityData.getComponent(special, InHand.class));
        assertNull(w.entityData.getComponent(special, Position.class), "Leaves the world while in the hand");
        assertTrue(w.events.stream().anyMatch(e -> e.length > 1 && e[1] == GameEventType.PICKED_UP));
    }

    @Test
    void ordinaryObjectsAreHandledByOwnerAndInteractionRules() {
        EntityId mine = w.objectEntity(50, ObjectType.LAIR, KEEPER, 4, 4);
        EntityId theirs = w.objectEntity(50, ObjectType.LAIR, RIVAL, 4, 5);
        EntityId fixed = w.objectEntity(50, ObjectType.LAIR, KEEPER, 5, 5);
        w.entityData.setComponent(fixed, new toniarts.openkeeper.game.component.Interaction(true, false, false, false, false));

        world.pickUp(theirs, KEEPER);
        world.pickUp(fixed, KEEPER);
        assertTrue(w.playerControllers.get(KEEPER).getHandControl().isEmpty());

        world.pickUp(mine, KEEPER);
        assertEquals(mine, w.playerControllers.get(KEEPER).getHandControl().peek());

        // Already in the hand
        world.pickUp(mine, KEEPER);
        assertEquals(1, w.playerControllers.get(KEEPER).getHandControl().getCount());
    }

    @Test
    void slappingAnObjectMarksItSlapped() {
        EntityId slappable = w.objectEntity(50, ObjectType.LAIR, KEEPER, 4, 4);
        w.entityData.setComponent(slappable, new toniarts.openkeeper.game.component.Interaction(true, true, true, false, false));

        world.interact(slappable, KEEPER);

        assertNotNull(w.entityData.getComponent(slappable, toniarts.openkeeper.game.component.Slapped.class));
    }

    private EntityId creature(short type, short owner, int level) {
        EntityId entity = world.getCreaturesController().spawnCreature(type, owner, level, new com.jme3.math.Vector2f(5, 5),
                ICreaturesController.SpawnType.ENTRANCE);
        w.positioned.add(entity);
        return entity;
    }

    @Test
    void stunSpecialKnocksOutTheImpsOfTheOtherPlayers() {
        EntityId rivalImp = creature((short) 1, RIVAL, 1);
        EntityId ownImp = creature((short) 1, KEEPER, 1);

        world.pickUp(special(ObjectsController.OBJECT_SPECIAL_STUN_IMPS_ID, 4, 4), KEEPER);

        assertEquals(toniarts.openkeeper.game.controller.creature.CreatureState.STUNNED,
                world.getCreaturesController().createController(rivalImp).getStateMachine().getCurrentState());
        assertFalse(world.getCreaturesController().createController(ownImp).isStunned());
    }

    @Test
    void receiveImpsSpecialConjuresImpsOfLevelFiveOnTheSpot() {
        w.settings.put(MiscType.SPECIAL_RECEIVE_IMPS_AMOUNT, VariableFixtures.miscVariable(MiscType.SPECIAL_RECEIVE_IMPS_AMOUNT, 3));

        world.pickUp(special(ObjectsController.OBJECT_SPECIAL_RECEIVE_IMPS_ID, 4, 4), KEEPER);

        long imps = w.entityData.findEntities(null, toniarts.openkeeper.game.component.CreatureComponent.class,
                toniarts.openkeeper.game.component.CreatureExperience.class).stream()
                .filter(id -> w.entityData.getComponent(id, toniarts.openkeeper.game.component.CreatureExperience.class).level == 5)
                .count();
        assertEquals(3, imps);
    }

    @Test
    void creatureSpecialsLevelHealAndCalmDownTheCreaturesOfTheKeeper() {
        EntityId knight = creature((short) 1, KEEPER, 2);
        w.entityData.setComponent(knight, new Health(10, 100));

        world.pickUp(special(ObjectsController.OBJECT_SPECIAL_INCREASE_LEVEL_ID, 4, 4), KEEPER);
        assertEquals(3, w.entityData.getComponent(knight, toniarts.openkeeper.game.component.CreatureExperience.class).level);

        world.pickUp(special(ObjectsController.OBJECT_SPECIAL_HEAL_ALL_ID, 4, 5), KEEPER);
        assertEquals(w.entityData.getComponent(knight, Health.class).maxHealth, w.entityData.getComponent(knight, Health.class).health);

        EntityId rival = creature((short) 1, RIVAL, 1);
        world.pickUp(special(ObjectsController.OBJECT_SPECIAL_MAKE_UNHAPPY_ID, 5, 4), KEEPER);
        assertEquals(toniarts.openkeeper.game.component.CreatureMood.MAX_ANGER,
                w.entityData.getComponent(rival, toniarts.openkeeper.game.component.CreatureMood.class).get(toniarts.openkeeper.game.component.CreatureMood.REASON_GENERAL));

        world.pickUp(special(ObjectsController.OBJECT_SPECIAL_MAKE_HAPPY_ID, 5, 5), KEEPER);
        assertEquals(0, w.entityData.getComponent(knight, toniarts.openkeeper.game.component.CreatureMood.class).get(toniarts.openkeeper.game.component.CreatureMood.REASON_GENERAL));
    }

    @Test
    void revealMapSpecialLiftsTheFogOfWar() {
        List<String> told = new ArrayList<>();
        world.getMapController().addListener(WorldHarness.proxy(toniarts.openkeeper.game.listener.MapListener.class, (m, a) -> {
            told.add(m.getName());
            return WorldHarness.NOTHING;
        }));

        world.pickUp(special(ObjectsController.OBJECT_SPECIAL_REVEAL_MAP_ID, 4, 4), KEEPER);

        assertEquals(List.of("onFogOfWarDisabled"), told);
    }
}
