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
package toniarts.openkeeper.view.control;

import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.LevelIndicator;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.game.state.HeadlessSound;
import toniarts.openkeeper.gui.CursorFactory;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.text.ObjectTextParser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An object in the world: its sounds, where it may be picked up, its cursors
 * and tooltip, the spin and the level indicator of My Pet Dungeon
 */
class ObjectViewControlTest {

    private static final short KEEPER = Player.KEEPER1_ID;
    private static final String SOUNDS = "OBJECT_TEST";

    /**
     * Object 109, the prison door, plays no animation when it is created
     */
    private static final short NO_START_ANIMATION = 109;

    private HeadlessApp headless;
    private HeadlessSound sound;
    private final DefaultEntityData entityData = new DefaultEntityData();

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        headless = new HeadlessApp();
        sound = new HeadlessSound().category(SOUNDS, ThingSounds.OBJECT_LOOP, ThingSounds.OBJECT_CREATE);
        // The test sounds are only heard on the tile of the listener
        SoundManager.getEngine().setListener(WorldUtils.vectorToPoint(new Vector3f(1, 0, 1)));
    }

    @AfterEach
    void tearDown() throws ReflectiveOperationException {
        sound.close();
        headless.close();
        entityData.close();
    }

    private static GameObject object(short objectId, GameObject.ObjectFlag... flags) throws ReflectiveOperationException {
        GameObject object = GameObjectFixtures.gameObject("Test object", objectId, 0, flags);
        HeadlessApp.set(object, "soundCategory", SOUNDS);
        HeadlessApp.set(object, "slapEffectId", 17);
        HeadlessApp.set(object, "startState", GameObject.State.DO_NOTHING);
        return object;
    }

    private EntityId entity(Vector3f position) {
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, new Owner(KEEPER, KEEPER), new Interaction(true, true, true, false, false));
        if (position != null) {
            entityData.setComponent(entity, new Position(0.5f, position));
        }
        return entity;
    }

    private static ObjectViewState state(short objectId, GameObject.State state, ObjectViewState.GameObjectAnimState animState) {
        return new ObjectViewState(objectId, state, animState, true);
    }

    private static Node attach(ObjectViewControl control) {
        Node node = new Node("object");
        node.addControl(control);
        return node;
    }

    @Test
    void anObjectInSightStartsItsLoopAndStopsItWhenItGoes() {
        GameObject object = objectOrFail(NO_START_ANIMATION);
        ObjectViewControl control = new ObjectViewControl(entity(new Vector3f(1, 0, 1)), entityData, object,
                state(NO_START_ANIMATION, GameObject.State.DO_NOTHING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE), null, null);
        attach(control);

        assertEquals(2, SoundManager.getEngine().getActiveVoiceCount(), "the loop and the sound of its creation");
        assertNotEquals(SoundEngine.NO_HANDLE, (int) get(control, "loopHandle"));

        control.cleanup();
        assertEquals(SoundEngine.NO_HANDLE, (int) get(control, "loopHandle"));
        control.cleanup();
    }

    @Test
    void aHiddenObjectOrOneWithoutAPlaceIsQuiet() {
        GameObject object = objectOrFail(NO_START_ANIMATION);
        ObjectViewControl hidden = new ObjectViewControl(entity(new Vector3f(1, 0, 1)), entityData, object,
                state(NO_START_ANIMATION, GameObject.State.DO_NOTHING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE), null, null);
        Node node = new Node("hidden");
        node.setCullHint(Spatial.CullHint.Always);
        node.addControl(hidden);

        ObjectViewControl nowhere = new ObjectViewControl(entity(null), entityData, object,
                state(NO_START_ANIMATION, GameObject.State.DO_NOTHING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE), null, null);
        attach(nowhere);

        assertEquals(0, SoundManager.getEngine().getActiveVoiceCount());
        assertEquals(SoundEngine.NO_HANDLE, (int) get(hidden, "loopHandle"));
    }

    @Test
    void goldAndSpecialsCanOnlyBePickedUpFromTheKeepersOwnLand() {
        FakeMapData map = new FakeMapData(3, 3);
        map.getTile(1, 1).ownerId = KEEPER;
        GameObject gold = objectOrFail(ObjectsController.OBJECT_GOLD_ID, GameObject.ObjectFlag.OBJECT_TYPE_GOLD);

        EntityId own = entity(new Vector3f(1, 0, 1));
        entityData.setComponents(own, new ObjectComponent(ObjectsController.OBJECT_GOLD_ID, ObjectType.GOLD),
                new Owner(Player.NEUTRAL_PLAYER_ID, Player.NEUTRAL_PLAYER_ID));
        ObjectViewControl onOwnLand = new ObjectViewControl(own, entityData, gold,
                state(ObjectsController.OBJECT_GOLD_ID, GameObject.State.DO_NOTHING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE),
                null, new ObjectTextParser(), map);

        EntityId other = entity(new Vector3f(2, 0, 2));
        entityData.setComponents(other, new ObjectComponent(ObjectsController.OBJECT_GOLD_ID, ObjectType.GOLD),
                new Owner(Player.NEUTRAL_PLAYER_ID, Player.NEUTRAL_PLAYER_ID));
        ObjectViewControl elsewhere = new ObjectViewControl(other, entityData, gold,
                state(ObjectsController.OBJECT_GOLD_ID, GameObject.State.DO_NOTHING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE),
                null, null, map);

        assertTrue(onOwnLand.isPickable(KEEPER));
        assertFalse(elsewhere.isPickable(KEEPER));

        // The cursors of gold
        assertEquals(CursorFactory.CursorType.HOLD_GOLD, onOwnLand.getInHandCursor());
        assertEquals(CursorFactory.CursorType.DROP_GOLD, onOwnLand.getDropCursor());
        assertEquals("2544", ObjectViewControl.getTooltipKey(gold));
        assertNotNull(onOwnLand.getTooltip(KEEPER));
    }

    @Test
    void anObjectWithoutATooltipOfItsOwnHasNone() {
        GameObject object = objectOrFail(NO_START_ANIMATION);
        ObjectViewControl control = new ObjectViewControl(entity(null), entityData, object,
                state(NO_START_ANIMATION, GameObject.State.DO_NOTHING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE), null,
                new ObjectTextParser());

        assertNull(control.getTooltip(KEEPER));
        assertEquals(17, control.getSlapEffectId(KEEPER));
        assertEquals(CursorFactory.CursorType.HOLD_THING, control.getInHandCursor());
        assertNotEquals(CursorFactory.CursorType.DROP_GOLD, control.getDropCursor());
        assertTrue(control.isHoldLastFrame(), "without a model of its own");
    }

    @Test
    void objectsAreTheSameByTheirEntity() {
        GameObject object = objectOrFail(NO_START_ANIMATION);
        EntityId id = entity(null);
        ObjectViewState state = state(NO_START_ANIMATION, GameObject.State.DO_NOTHING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE);
        ObjectViewControl control = new ObjectViewControl(id, entityData, object, state, null, null);
        ObjectViewControl same = new ObjectViewControl(id, entityData, object, state, null, null);
        ObjectViewControl other = new ObjectViewControl(entity(null), entityData, object, state, null, null);

        assertTrue(control.equals(control)); // skipcq: JAVA-E1012 equals must be reflexive
        assertTrue(control.equals(same));
        assertEquals(control.hashCode(), same.hashCode());
        assertFalse(control.equals(other));
        assertFalse(control.equals(null));
        assertFalse(control.equals("object"));
    }

    @Test
    void aSpinTurnsTheObjectAndSlowsDownToAStop() {
        GameObject object = objectOrFail(NO_START_ANIMATION);
        ObjectViewControl control = new ObjectViewControl(entity(new Vector3f(1, 0, 1)), entityData, object,
                state(NO_START_ANIMATION, GameObject.State.DO_NOTHING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE), null, null,
                null, false, 4);
        Node node = attach(control);
        Quaternion standing = node.getLocalRotation().clone();

        control.setTargetState(state(NO_START_ANIMATION, GameObject.State.SPINNING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE));
        control.controlUpdate(0.25f);
        assertNotEquals(standing, node.getLocalRotation(), "it turns");
        assertTrue((float) get(control, "spinTicks") > 0);

        // The spin is over after 21 ticks
        for (int i = 0; i < 40; i++) {
            control.controlUpdate(0.25f);
        }
        assertEquals(-1f, (float) get(control, "spinTicks"));
        Quaternion stopped = node.getLocalRotation().clone();
        control.controlUpdate(0.25f);
        assertEquals(stopped, node.getLocalRotation(), "and stays where it stopped");

        // Every spin starts over
        control.setTargetState(state(NO_START_ANIMATION, GameObject.State.SPINNING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE));
        assertEquals(0f, (float) get(control, "spinTicks"));
    }

    @Test
    void anObjectThatDoesNotSpinIgnoresTheSpinningState() {
        GameObject object = objectOrFail(NO_START_ANIMATION);
        ObjectViewControl control = new ObjectViewControl(entity(new Vector3f(1, 0, 1)), entityData, object,
                state(NO_START_ANIMATION, GameObject.State.DO_NOTHING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE), null, null);
        attach(control);

        control.setTargetState(state(NO_START_ANIMATION, GameObject.State.SPINNING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE));

        assertEquals(-1f, (float) get(control, "spinTicks"));
    }

    @Test
    void theLevelIndicatorOfMyPetDungeonShowsTheLevelAndHoldsItsFrame() throws ReflectiveOperationException {
        GameObject object = objectOrFail((short) 140);
        HeadlessApp.set(object, "startState", GameObject.State.MY_PET_DUNGEON_LEVEL_INDICATOR);
        HeadlessApp.set(object, "meshResource", new ArtResource("Indicator", ArtResource.ArtResourceType.ALPHA));
        EntityId id = entity(new Vector3f(1, 0, 1));
        entityData.setComponent(id, new LevelIndicator(3));
        ObjectViewControl control = new ObjectViewControl(id, entityData, object,
                state((short) 140, GameObject.State.MY_PET_DUNGEON_LEVEL_INDICATOR, ObjectViewState.GameObjectAnimState.MESH_RESOURCE),
                null, null, null, true, 0);
        Node node = attach(control);

        control.onAnimationCycleDone();
        entityData.removeComponent(id, LevelIndicator.class);
        control.onAnimationCycleDone();

        assertTrue(control.isHoldLastFrame());
        assertSame(node, control.getSpatial());
    }

    @Test
    void theAnimationsComeFromTheAdditionalResources() {
        ArtResource mesh = new ArtResource("Mesh", ArtResource.ArtResourceType.MESH);
        ArtResource[] extra = {
            new ArtResource("One", ArtResource.ArtResourceType.MESH),
            new ArtResource("Two", ArtResource.ArtResourceType.MESH),
            new ArtResource("Three", ArtResource.ArtResourceType.MESH),
            new ArtResource("Four", ArtResource.ArtResourceType.MESH)
        };
        GameObject object = GameObjectFixtures.gameObject(NO_START_ANIMATION, mesh, extra);
        ObjectViewControl control = new ObjectViewControl(entity(null), entityData, object,
                state(NO_START_ANIMATION, GameObject.State.DO_NOTHING, ObjectViewState.GameObjectAnimState.MESH_RESOURCE), null, null);

        ObjectViewState.GameObjectAnimState[] states = {
            ObjectViewState.GameObjectAnimState.ADDITIONAL_RESOURCE_1,
            ObjectViewState.GameObjectAnimState.ADDITIONAL_RESOURCE_2,
            ObjectViewState.GameObjectAnimState.ADDITIONAL_RESOURCE_3,
            ObjectViewState.GameObjectAnimState.ADDITIONAL_RESOURCE_4
        };
        for (int i = 0; i < states.length; i++) {
            assertSame(extra[i], control.getAnimationData(state(NO_START_ANIMATION, GameObject.State.DO_NOTHING, states[i])));
        }
        assertSame(mesh, control.getAnimationData(state(NO_START_ANIMATION, GameObject.State.DO_NOTHING,
                ObjectViewState.GameObjectAnimState.MESH_RESOURCE)));
        assertFalse(control.isHoldLastFrame());
        assertNull(control.getInHandIcon());
        assertNull(control.getInHandMesh());
    }

    private static GameObject objectOrFail(short objectId, GameObject.ObjectFlag... flags) {
        try {
            return object(objectId, flags);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static Object get(ObjectViewControl control, String field) {
        try {
            return HeadlessApp.get(control, field);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
