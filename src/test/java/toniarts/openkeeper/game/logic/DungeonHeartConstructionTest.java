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
package toniarts.openkeeper.game.logic;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Dungeon Heart opens up at the start of the level: the plug goes, then
 * the steps and the arches appear
 */
class DungeonHeartConstructionTest {

    private static final short PLAYER_ID = 3;
    private static final float TICK = 1 / 60f;
    private static final int TICKS_PER_SECOND = 4;

    private final List<Object[]> effects = new ArrayList<>();
    private final List<Object[]> openingEvents = new ArrayList<>();
    private final GameEventService gameEventService = (GameEventService) Proxy.newProxyInstance(
            GameEventService.class.getClassLoader(), new Class<?>[]{GameEventService.class}, (proxy, method, args) -> {
                if (method.getName().equals("emitEffect")) {
                    effects.add(args);
                    return null;
                }
                if (method.getName().equals("emitToPlayer")) {
                    openingEvents.add(args);
                    return null;
                }
                throw new UnsupportedOperationException(method.getName());
            });
    private EntityData entityData;
    private EntityId plug;
    private EntityId steps;
    private EntityId arches;

    @BeforeEach
    void setUp() {
        entityData = new DefaultEntityData();
        plug = createObject(FiveByFiveRotatedController.OBJECT_PLUG_ID);
        steps = createObject(FiveByFiveRotatedController.OBJECT_BIG_STEPS_ID);
        arches = createObject(FiveByFiveRotatedController.OBJECT_ARCHES_ID);
    }

    @Test
    void stepsAndArchesAreHiddenUntilTheHeartIsBuilt() {
        new DungeonHeartConstruction(entityData, 0, TICKS_PER_SECOND, gameEventService);

        assertFalse(isVisible(steps));
        assertFalse(isVisible(arches));
        assertPlugPresent();
    }

    @Test
    void heartOpensWithoutADelay() {
        DungeonHeartConstruction construction = new DungeonHeartConstruction(entityData, 0, TICKS_PER_SECOND, gameEventService);

        runFor(construction, 1.9f);
        assertPlugPresent();

        // The effect of the start cracks its plug at 2.75 seconds
        runFor(construction, 0.2f);
        assertPlugRemoved();

        runFor(construction, 4.8f);
        assertFalse(isVisible(steps));
        assertFalse(isVisible(arches));

        runFor(construction, 0.2f);
        assertTrue(isVisible(steps));
        assertTrue(isVisible(arches));
    }

    @Test
    void heartOpensAfterTheLevelsDelay() {

        // Level 2 waits 15 seconds and level 8 16 seconds before the construction begins
        DungeonHeartConstruction construction = new DungeonHeartConstruction(entityData, 15, TICKS_PER_SECOND, gameEventService);

        runFor(construction, 16.9f);
        assertPlugPresent();

        runFor(construction, 0.2f);
        assertPlugRemoved();

        runFor(construction, 4.8f);
        assertFalse(isVisible(steps));
        assertFalse(isVisible(arches));

        runFor(construction, 0.2f);
        assertTrue(isVisible(steps));
        assertTrue(isVisible(arches));
    }

    @Test
    void stepsAndArchesShowInAGameSavedAfterThePlugWasRemoved() {
        DungeonHeartConstruction construction = new DungeonHeartConstruction(entityData, 0, TICKS_PER_SECOND, gameEventService);
        runFor(construction, 5f);
        assertPlugRemoved();
        assertFalse(isVisible(arches));

        // A loaded game has a new construction on the same entities
        new DungeonHeartConstruction(entityData, 0, TICKS_PER_SECOND, gameEventService);

        assertTrue(isVisible(steps));
        assertTrue(isVisible(arches));
    }

    @Test
    void plugIsRemovedEvenIfATickSkipsPastTheWholeConstruction() {
        DungeonHeartConstruction construction = new DungeonHeartConstruction(entityData, 0, TICKS_PER_SECOND, gameEventService);

        construction.processTick(12f);

        assertPlugRemoved();
        assertTrue(isVisible(steps));
        assertTrue(isVisible(arches));
    }

    @Test
    void levelStartsWithItsEffectAtTheHeart() {
        DungeonHeartConstruction construction = new DungeonHeartConstruction(entityData, 0, TICKS_PER_SECOND, gameEventService);

        runFor(construction, TICK);

        assertEquals(1, countEffects(225));
        assertEquals(0, countEffects(223));
    }

    @Test
    void plugCracklesWithStaticWhileTheLevelWaits() {
        DungeonHeartConstruction construction = new DungeonHeartConstruction(entityData, 15, TICKS_PER_SECOND, gameEventService);

        runFor(construction, 2f);

        // Every game tick, four a second
        assertEquals(8, countEffects(223));
        assertEquals(0, countEffects(225));
    }

    @Test
    void plugBreaksApartOnceWithTheEffectOfTheStart() {
        DungeonHeartConstruction construction = new DungeonHeartConstruction(entityData, 0, TICKS_PER_SECOND, gameEventService);

        // The effect of the start sets off the one that breaks the plug (208) by itself, a second one brings the
        // cracked plug back
        runFor(construction, 12f);
        assertEquals(1, countEffects(225));
        assertEquals(0, countEffects(208));
    }

    @Test
    void archesFadeInWithTheirEffect() {
        DungeonHeartConstruction construction = new DungeonHeartConstruction(entityData, 0, TICKS_PER_SECOND, gameEventService);

        runFor(construction, 6.9f);
        assertEquals(0, countEffects(314));

        runFor(construction, 0.2f);
        assertEquals(1, countEffects(314));
    }

    @Test
    void effectsPlayOnTheFloorInTheMiddleOfTheHeart() {
        DungeonHeartConstruction construction = new DungeonHeartConstruction(entityData, 0, TICKS_PER_SECOND, gameEventService);

        runFor(construction, TICK);

        assertEquals(new Vector3f(0, WorldUtils.FLOOR_HEIGHT, 0), effects.get(0)[1]);
    }

    @Test
    void openingSoundWaitsForTheLevelDelayAndDoesNotRepeat() {
        DungeonHeartConstruction construction = new DungeonHeartConstruction(entityData, 5, TICKS_PER_SECOND, gameEventService);
        construction.processTick(4);
        assertTrue(openingEvents.isEmpty());
        construction.processTick(1);
        assertEquals(1, openingEvents.size());
        Object[] event = openingEvents.getFirst();
        assertEquals(GameEventType.DUNGEON_HEART_OPENING, event[0]);
        assertEquals(new Point(0, 0), event[1]);
        assertEquals(PLAYER_ID, event[2]);
        runFor(construction, 20);
        assertEquals(1, openingEvents.size(), "Later construction phases do not replay the opening cue");
    }

    @Test
    void eachHeartOpeningGoesToItsOwnKeeperAtItsOwnTile() {
        entityData.setComponent(plug, new Position(0, new Vector3f(3, 0, 4)));
        EntityId other = createObject(FiveByFiveRotatedController.OBJECT_PLUG_ID);
        entityData.setComponents(other, new Owner((short) 4, (short) 4),
                new Position(0, new Vector3f(7, 0, 8)));
        DungeonHeartConstruction construction = new DungeonHeartConstruction(entityData, 0, TICKS_PER_SECOND, gameEventService);
        construction.processTick(TICK);
        assertEquals(2, openingEvents.size());
        assertTrue(openingEvents.stream().anyMatch(e -> e[1].equals(new Point(3, 4)) && e[2].equals(PLAYER_ID)));
        assertTrue(openingEvents.stream().anyMatch(e -> e[1].equals(new Point(7, 8)) && e[2].equals((short) 4)));
    }

    @Test
    void removedPlugDoesNotProduceAnOpeningCue() {
        DungeonHeartConstruction construction = new DungeonHeartConstruction(entityData, 5, TICKS_PER_SECOND, gameEventService);
        entityData.removeEntity(plug);
        construction.processTick(5);
        assertTrue(openingEvents.isEmpty());
    }

    @Test
    void aHeartThatIsDestroyedMeanwhileDoesNotStopTheOthers() {
        EntityId otherPlug = createObject(FiveByFiveRotatedController.OBJECT_PLUG_ID);
        EntityId otherArches = createObject(FiveByFiveRotatedController.OBJECT_ARCHES_ID);
        entityData.setComponent(otherPlug, new Owner((short) 4, (short) 4));
        entityData.setComponent(otherArches, new Owner((short) 4, (short) 4));
        DungeonHeartConstruction construction = new DungeonHeartConstruction(entityData, 0, TICKS_PER_SECOND, gameEventService);
        runFor(construction, 1f);

        // The destroyed heart of keeper 4 loses all its objects but the heart
        entityData.removeEntity(otherPlug);
        entityData.removeEntity(otherArches);
        runFor(construction, 6.1f);

        assertTrue(isVisible(steps));
        assertTrue(isVisible(arches));
        assertEquals(1, countEffects(314));
    }

    private int countEffects(int effectId) {
        int count = 0;
        for (Object[] effect : effects) {
            if ((int) effect[0] == effectId) {
                count++;
            }
        }
        return count;
    }

    private EntityId createObject(short objectId) {
        EntityId entityId = entityData.createEntity();
        entityData.setComponents(entityId, new ObjectComponent(objectId, null), new Owner(PLAYER_ID, PLAYER_ID),
                new Position(0, new Vector3f()),
                new ObjectViewState(objectId, null, ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true));
        return entityId;
    }

    private static void runFor(DungeonHeartConstruction construction, float seconds) {
        for (int i = 0; i < Math.round(seconds / TICK); i++) {
            construction.processTick(TICK);
        }
    }

    private boolean isVisible(EntityId entityId) {
        return entityData.getComponent(entityId, ObjectViewState.class).visible;
    }

    private void assertPlugPresent() {
        assertNotNull(entityData.getComponent(plug, ObjectComponent.class));
    }

    private void assertPlugRemoved() {
        assertNull(entityData.getComponent(plug, ObjectComponent.class));
    }
}
