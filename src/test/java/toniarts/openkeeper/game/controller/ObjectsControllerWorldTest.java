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
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Food;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Placeable;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Spellbook;
import toniarts.openkeeper.game.component.Trigger;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.data.ResearchableType;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * Loading the objects of a level and creating objects during the game
 */
class ObjectsControllerWorldTest {

    private static final short FOOD = 61;
    private static final short CRATE = 62;
    private static final short SPECIAL = 63;
    private static final short BOOK = 64;

    private WorldHarness w;
    private ObjectsController objects;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addObject(FOOD, GameObject.ObjectFlag.OBJECT_TYPE_FOOD, GameObject.ObjectFlag.CAN_BE_PICKED_UP, GameObject.ObjectFlag.CAN_BE_SLAPPED,
                GameObject.ObjectFlag.PLACEABLE, GameObject.ObjectFlag.HIGHLIGHTABLE, GameObject.ObjectFlag.CAN_BE_DROPPED_ON_ANY_LAND,
                GameObject.ObjectFlag.DIE_WHEN_SLAPPED);
        w.addObject(CRATE, GameObject.ObjectFlag.OBJECT_TYPE_CRATE);
        w.addObject(SPECIAL, GameObject.ObjectFlag.OBJECT_TYPE_SPECIAL);
        w.addObject(BOOK, GameObject.ObjectFlag.OBJECT_TYPE_SPELL_BOOK);
        w.addObject(65);
        w.addObject(ObjectsController.OBJECT_SPELL_BOOK_ID, GameObject.ObjectFlag.OBJECT_TYPE_SPELL_BOOK);
        w.things.put(Thing.Object.class, List.of(
                WorldFixtures.objectThing((short) 3, KEEPER, 4, 4, 750, 0, 0),
                WorldFixtures.objectThing(BOOK, KEEPER, 5, 4, 0, 6, 33),
                WorldFixtures.objectThing(FOOD, KEEPER, 6, 4, 0, 0, 0),
                WorldFixtures.objectThing(SPECIAL, WorldHarness.RIVAL, 4, 5, 0, 0, 0),
                WorldFixtures.objectThing((short) 65, (short) 90, 4, 6, 0, 0, 0),
                WorldFixtures.objectThing((short) 99, KEEPER, 4, 7, 0, 0, 0)));
        objects = (ObjectsController) w.start().getObjectsController();
    }

    private List<EntityId> all() {
        return List.copyOf(w.entityData.findEntities(null, ObjectComponent.class));
    }

    private EntityId at(int x, int y) {
        return all().stream().filter(id -> {
            Position position = w.entityData.getComponent(id, Position.class);
            return position != null && (int) Math.round(position.position.x) == x && (int) Math.round(position.position.z) == y;
        }).findFirst().orElse(null);
    }

    @Test
    void objectsOfTheLevelAreLoadedForTheExistingPlayersOnly() {
        // The one of the unknown player and the one of an unknown object type were left out
        assertEquals(4, all().size());
        assertNull(at(4, 6));
        assertNull(at(4, 7));
    }

    @Test
    void goldAndBooksOfTheLevelCarryTheirContent() {
        EntityId gold = at(4, 4);
        assertEquals(750, w.entityData.getComponent(gold, Gold.class).gold);
        assertEquals(ObjectType.GOLD, w.entityData.getComponent(gold, ObjectComponent.class).objectType);

        EntityId book = at(5, 4);
        Spellbook spellbook = w.entityData.getComponent(book, Spellbook.class);
        assertEquals(ResearchableType.SPELL, spellbook.type);
        assertEquals(6, spellbook.typeId);
        assertEquals(ObjectType.SPELL_BOOK, w.entityData.getComponent(book, ObjectComponent.class).objectType);
        assertEquals(33, w.entityData.getComponent(book, Trigger.class).triggerId);
    }

    @Test
    void objectComponentsFollowTheFlagsOfTheObjectDefinition() {
        EntityId food = at(6, 4);
        assertNotNull(w.entityData.getComponent(food, Food.class));
        assertNotNull(w.entityData.getComponent(food, Placeable.class));
        Interaction interaction = w.entityData.getComponent(food, Interaction.class);
        assertTrue(interaction.interactable);
        assertTrue(interaction.slappable);
        assertTrue(interaction.pickUppable);
        assertTrue(interaction.canBeDroppedOnAnyLand);
        assertTrue(interaction.dieWhenSlapped);
        assertEquals(ObjectType.FOOD, w.entityData.getComponent(food, ObjectComponent.class).objectType);
        assertNotNull(w.entityData.getComponent(food, ObjectViewState.class));

        EntityId special = at(4, 5);
        assertEquals(ObjectType.SPECIAL, w.entityData.getComponent(special, ObjectComponent.class).objectType);
        assertEquals(WorldHarness.RIVAL, w.entityData.getComponent(special, Owner.class).ownerId);
        assertNull(w.entityData.getComponent(special, Interaction.class));
    }

    @Test
    void objectsCanBeCreatedAtTilesAndAtPositions() {
        EntityId a = objects.loadObject((short) 65, KEEPER, 2, 2);
        EntityId b = objects.loadObject((short) 65, KEEPER, 3, 2, 1.5f);
        EntityId c = objects.loadObject((short) 65, KEEPER, new Vector3f(2.5f, 0, 3.5f), 0.5f);
        EntityId d = objects.loadObject((short) 65, KEEPER, new Vector2f(3.5f, 3.5f), 0f);

        assertEquals(1.5f, w.entityData.getComponent(b, Position.class).rotation);
        assertEquals(0.5f, w.entityData.getComponent(c, Position.class).rotation);
        assertEquals(WorldUtilsFloor(), w.entityData.getComponent(a, Position.class).position.y);
        assertEquals(3.5f, w.entityData.getComponent(d, Position.class).position.z);
        assertTrue(objects.isValidEntity(a));
        assertFalse(objects.isValidEntity(w.entityData.createEntity()));
    }

    private float WorldUtilsFloor() {
        return toniarts.openkeeper.utils.WorldUtils.FLOOR_HEIGHT;
    }

    @Test
    void spellBooksAndCratesAreCreatedForTheRooms() {
        ResearchableEntity researchable = new ResearchableEntity((short) 6, ResearchableType.SPELL);

        EntityId book = objects.addRoomSpellBook(KEEPER, 2, 2, researchable);
        EntityId crate = objects.addRoomCrate(CRATE, KEEPER, 3, 3, ResearchableType.TRAP, (short) 5);

        assertEquals(6, w.entityData.getComponent(book, Spellbook.class).typeId);
        assertEquals(ResearchableType.TRAP, w.entityData.getComponent(crate, toniarts.openkeeper.game.component.Crate.class).type);
        assertEquals(ObjectType.CRATE, w.entityData.getComponent(crate, ObjectComponent.class).objectType);
    }

    @Test
    void controllersExistOnlyForObjects() {
        EntityId book = at(5, 4);

        assertNotNull(objects.createController(book));
        assertThrows(RuntimeException.class, () -> objects.createController(w.entityData.createEntity()));
    }

    @Test
    void objectsControllerCanBeCreatedForSerialization() {
        assertNotNull(new ObjectsController());
    }
}
