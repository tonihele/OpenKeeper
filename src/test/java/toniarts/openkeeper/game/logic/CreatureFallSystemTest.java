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
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureFall;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * A creature dropped from the hand lands stunned, a conjured one lands ready to
 * go and one dropped on the middle of its keeper's portal falls through the
 * floor and leaves the dungeon
 */
class CreatureFallSystemTest {

    /**
     * A tile per turn per turn
     */
    private static final float GRAVITY_CONSTANT = 256;
    private static final int TICKS_PER_SECOND = 4;
    private static final float TURN = 1f / TICKS_PER_SECOND;

    private final Set<Point> solidTiles = new HashSet<>();
    private final DefaultEntityData entityData = new DefaultEntityData();
    private final List<EntityId> left = new ArrayList<>();
    private final List<GameEventType> events = new ArrayList<>();
    private final List<Integer> effects = new ArrayList<>();
    private final CreatureFallSystem fallSystem = new CreatureFallSystem(entityData);
    private final CreatureLandingSystem landingSystem = new CreatureLandingSystem(entityData, mapInformation(),
            GRAVITY_CONSTANT, () -> 0,
            proxy(GameEventService.class, args -> {
                if (args[0] instanceof Integer effectId) {
                    effects.add(effectId);
                } else {
                    events.add((GameEventType) args[0]);
                }
            }),
            proxy(ICreaturesController.class, args -> left.add((EntityId) args[0])));

    @Test
    void droppedCreatureLandsStunned() {
        EntityId creature = fall(new CreatureFall(), 3f);

        assertEquals(CreatureState.FALLEN, entityData.getComponent(creature, CreatureAi.class).getCreatureState());
        assertNull(entityData.getComponent(creature, CreatureFall.class));
        assertEquals(WorldUtils.FLOOR_HEIGHT, entityData.getComponent(creature, Position.class).position.y);
        assertTrue(left.isEmpty(), "it stays");
    }

    @Test
    void conjuredCreatureIsNotStunned() {
        EntityId creature = fall(new CreatureFall(CreatureFall.FallType.CONJURED), 3f);

        assertEquals(CreatureState.IDLE, entityData.getComponent(creature, CreatureAi.class).getCreatureState());
    }

    @Test
    void droppedCreatureWithoutStunDurationIsNotStunned() {
        EntityId creature = fall(new CreatureFall(), 0f);

        assertEquals(CreatureState.IDLE, entityData.getComponent(creature, CreatureAi.class).getCreatureState());
    }

    @Test
    void knockedOutCreatureStaysDownWhenItLands() {
        EntityId creature = drop(new CreatureFall(), 3f);
        entityData.setComponent(creature, new Unconscious(0));

        fallSystem.processTick(10f);
        landingSystem.processTick(TURN);

        assertEquals(CreatureState.UNCONSCIOUS, entityData.getComponent(creature, CreatureAi.class).getCreatureState());
    }

    @Test
    void creatureDroppedOnThePortalLeavesWhenItLands() {
        EntityId creature = drop(new CreatureFall(CreatureFall.FallType.PORTAL_DROP), 3f);

        // Still falling
        tick(0.1f);
        assertTrue(left.isEmpty());

        tick(10f);
        assertEquals(List.of(GameEventType.CREATURE_LAND), events);
        assertEquals(WorldUtils.UNDERFLOOR_HEIGHT, entityData.getComponent(creature, Position.class).position.y,
                "it falls through the floor");
        assertNull(entityData.getComponent(creature, CreatureAi.class), "it doesn't get up");
        assertEquals(List.of(creature), left);
    }

    @Test
    void thrownCreatureLandsWhereItsVelocityTakesIt() {
        EntityId creature = createThrownCreature(new Vector3f(0, 1, 1));

        tick(TURN);

        assertPosition(new Vector3f(2, WorldUtils.FLOOR_HEIGHT + 1, 3), creature);
        assertEquals(new Vector3f(0, 0, 1), entityData.getComponent(creature, CreatureFall.class).velocity);
        assertNull(entityData.getComponent(creature, Damage.class));

        tick(TURN);

        assertPosition(new Vector3f(2, WorldUtils.FLOOR_HEIGHT, 4), creature);
        assertNull(entityData.getComponent(creature, CreatureFall.class));
        assertNotNull(entityData.getComponent(creature, CreatureAi.class));
    }

    private void assertPosition(Vector3f expected, EntityId creature) {
        Vector3f position = entityData.getComponent(creature, Position.class).position;
        assertTrue(expected.isSimilar(position, 0.001f), "it's at " + position);
    }

    @Test
    void thrownCreatureBouncesOffAWall() {
        solidTiles.add(new Point(2, 4));
        EntityId creature = createThrownCreature(new Vector3f(0, 1, 2));

        // It gets to 3.33 and goes back with half its speed for the rest of the turn
        tick(TURN);
        assertEquals(2.33f, entityData.getComponent(creature, Position.class).position.z, 0.01f);

        tick(TURN);
        assertEquals(1.33f, entityData.getComponent(creature, Position.class).position.z, 0.01f);
        assertEquals(WorldUtils.FLOOR_HEIGHT, entityData.getComponent(creature, Position.class).position.y);
    }

    @Test
    void thrownCreatureDoesNotPassThroughAWallOneTileThick() {
        solidTiles.add(new Point(2, 3));
        EntityId creature = createThrownCreature(new Vector3f(0, 1, 2));

        tick(TURN);

        assertTrue(entityData.getComponent(creature, Position.class).position.z < 2.5f);
    }

    @Test
    void thrownCreatureTakesTheDamageAndRaisesDustAsItLands() {
        EntityId creature = createThrownCreature(new Vector3f(0, 0, 0));

        tick(TURN);

        assertEquals(50, entityData.getComponent(creature, Damage.class).damage);
        assertEquals(List.of(117), effects);
    }

    private EntityId createThrownCreature(Vector3f velocity) {
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, new CreatureComponent(), new Position(0, new Vector3f(2, WorldUtils.FLOOR_HEIGHT + 1, 2)),
                new CreatureFall(velocity, 50));
        return entity;
    }

    private IMapInformation<?> mapInformation() {
        FakeMapData mapData = new FakeMapData(10, 10);
        return (IMapInformation<?>) Proxy.newProxyInstance(IMapInformation.class.getClassLoader(),
                new Class<?>[]{IMapInformation.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getMapData" -> mapData;
            case "isSolid" -> solidTiles.contains((Point) args[0]);
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private void tick(float tpf) {
        fallSystem.processTick(tpf);
        landingSystem.processTick(tpf);
    }

    private EntityId fall(CreatureFall creatureFall, float stunDuration) {
        EntityId creature = drop(creatureFall, stunDuration);
        tick(10f);

        return creature;
    }

    private EntityId drop(CreatureFall creatureFall, float stunDuration) {
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.stunDuration = stunDuration;

        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, creatureComponent, creatureFall,
                new Position(0, new Vector3f(1, WorldUtils.DROP_HEIGHT, 1)));

        return creature;
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Consumer<Object[]> call) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            call.accept(args);
            return null;
        });
    }

}
