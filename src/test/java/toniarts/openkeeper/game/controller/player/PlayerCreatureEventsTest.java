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
package toniarts.openkeeper.game.controller.player;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Array;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.controller.CreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.PlayerCreature;
import toniarts.openkeeper.game.event.ServerEvents;
import toniarts.openkeeper.tools.convert.map.CombatExperienceFixtures;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The players' records of their creatures are read from the entities once and
 * then kept by the creature events alone. They must say the same as the
 * entities do after every change
 */
class PlayerCreatureEventsTest {

    private static final short GOOD = 1;
    private static final short KEEPER = 3;
    private static final short ENEMY = 4;
    private static final short[] OWNERS = {GOOD, KEEPER, ENEMY};

    private final EntityData entityData = new DefaultEntityData();
    private final Creature imp = CombatExperienceFixtures.creature((short) 1, Creature.CreatureFlag.IS_WORKER);
    private final Creature goblin = CombatExperienceFixtures.creature((short) 2);
    private final Creature warlock = CombatExperienceFixtures.creature((short) 3);
    private final List<Creature> creatures = List.of(imp, goblin, warlock);
    private final Map<Short, PlayerCreatureControl> records = new HashMap<>();
    private CreaturesController creaturesController;

    @BeforeEach
    void setUp() {
        for (short playerId : new short[]{KEEPER, ENEMY}) {
            records.put(playerId, new PlayerCreatureControl(new Keeper(false, playerId), imp, creatures));
        }
        IKwdFile kwdFile = stub(IKwdFile.class, Map.of("getCreature", args -> creatures.get((Short) args[0] - 1)));
        IPlayerController[] players = new IPlayerController[ENEMY + 1];
        records.forEach((playerId, record) -> players[playerId] = stub(IPlayerController.class, Map.of("getCreatureControl", args -> record)));
        IGameController gameController = stub(IGameController.class, Map.of("getPlayerController", args -> players[(Short) args[0]]));
        creaturesController = new CreaturesController(kwdFile, entityData, Map.of(), stub(IGameTimer.class, Map.of()),
                gameController, stub(IMapController.class, Map.of()), null, null);
    }

    @AfterEach
    void tearDown() {
        records.values().forEach(PlayerCreatureControl::stop);
        entityData.close();
    }

    @Test
    void recordsFollowTheEvents() {
        start();

        EntityId first = spawn(goblin, KEEPER);
        EntityId second = spawn(goblin, KEEPER);
        spawn(imp, KEEPER);
        spawn(warlock, ENEMY);
        assertEquals(2, records.get(KEEPER).getTypeCount(), "the imp is not counted with the creatures");
        assertEquals(2, records.get(KEEPER).getTypeCount(goblin));
        assertEquals(1, records.get(KEEPER).getImpCount());
        assertEquals(1, records.get(ENEMY).getTypeCount());
        assertInStep();

        die(first);
        assertEquals(1, records.get(KEEPER).getTypeCount(goblin), "a corpse is no longer the player's creature");
        assertInStep();

        changeOwner(second, ENEMY);
        assertEquals(0, records.get(KEEPER).getTypeCount());
        assertEquals(Set.of(second), records.get(ENEMY).getTypes().get(goblin));
        assertEquals(2, records.get(ENEMY).getTypeCount());
        assertInStep();

        remove(second);
        assertEquals(1, records.get(ENEMY).getTypeCount());
        assertInStep();
    }

    @Test
    void recordsAreReadFromTheEntitiesAtStartAndTheSameAfterALoad() {

        // The level's creatures are there before anybody listens
        EntityId early = spawn(goblin, KEEPER);
        spawn(imp, KEEPER);
        spawn(warlock, ENEMY);
        assertEquals(0, records.get(KEEPER).getTypeCount());

        start();
        assertEquals(1, records.get(KEEPER).getTypeCount());
        assertEquals(1, records.get(KEEPER).getImpCount());
        assertInStep();

        // A creature announced again is still there only once
        PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_ADDED, entityData, early);
        assertEquals(1, records.get(KEEPER).getTypeCount());

        spawn(warlock, KEEPER);
        die(early);
        assertEquals(1, records.get(KEEPER).getTypeCount());
        assertInStep();

        // A loaded game has the entities only: new records read from them say the same
        for (Map.Entry<Short, PlayerCreatureControl> entry : records.entrySet()) {
            PlayerCreatureControl loaded = new PlayerCreatureControl(new Keeper(false, entry.getKey()), imp, creatures);
            loaded.seed(entityData);
            assertEquals(living(entry.getValue()), living(loaded));
            assertEquals(entry.getValue().getTypeCount(), loaded.getTypeCount());
            assertEquals(entry.getValue().getImpCount(), loaded.getImpCount());
        }

        // Starting again doesn't count anything twice either
        start();
        assertInStep();
    }

    @Test
    void recordsStayInStepWithTheEntitiesThroughALongGame() {
        Random random = new Random(569);
        List<EntityId> alive = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            alive.add(spawn(creatures.get(random.nextInt(creatures.size())), OWNERS[random.nextInt(OWNERS.length)]));
        }
        start();
        assertInStep();

        for (int step = 0; step < 3000; step++) {
            int action = alive.isEmpty() ? 0 : random.nextInt(10);
            if (action < 4) {
                EntityId creature = spawn(creatures.get(random.nextInt(creatures.size())), OWNERS[random.nextInt(OWNERS.length)]);
                entityData.setComponent(creature, new CreatureMood(random.nextBoolean() ? 32768 : 0, 0, 0, 0, 0, 0));
                alive.add(creature);
            } else if (action < 6) {
                die(alive.remove(random.nextInt(alive.size())));
            } else if (action < 8) {
                changeOwner(alive.get(random.nextInt(alive.size())), OWNERS[random.nextInt(OWNERS.length)]);
            } else if (action < 9) {
                remove(alive.remove(random.nextInt(alive.size())));
            } else {
                creaturesController.leaveDungeon(alive.remove(random.nextInt(alive.size())));
            }
            if (step == 1500) {
                start();
            }
            assertInStep();
        }
    }

    private void start() {
        records.values().forEach(record -> record.start(entityData));
    }

    /**
     * The game's ways of changing a player's creatures, each announcing it
     * the way the game code does: after the components make it the player's
     * creature, or before they stop doing so
     */
    private EntityId spawn(Creature creature, short ownerId) {
        EntityId entityId = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = creature.getCreatureId();
        entityData.setComponents(entityId, creatureComponent, new Health(100, 100), new Owner(ownerId, ownerId));
        PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_ADDED, entityData, entityId);
        return entityId;
    }

    private void die(EntityId entityId) {
        PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_REMOVED, entityData, entityId);
        entityData.removeComponent(entityId, Health.class);
    }

    private void changeOwner(EntityId entityId, short ownerId) {
        PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_REMOVED, entityData, entityId);
        entityData.setComponent(entityId, new Owner(ownerId, ownerId));
        PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_ADDED, entityData, entityId);
    }

    private void remove(EntityId entityId) {
        PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_REMOVED, entityData, entityId);
        entityData.removeEntity(entityId);
    }

    /**
     * Compares every record, and what is read from it, with a fresh search
     * of the entities for the same thing
     */
    private void assertInStep() {
        for (Map.Entry<Short, PlayerCreatureControl> entry : records.entrySet()) {
            short playerId = entry.getKey();
            Map<Creature, Set<EntityId>> expected = new HashMap<>();
            int creatureCount = 0;
            int[] angry = new int[creatures.size() + 1];
            for (EntityId entityId : entityData.findEntities(null, CreatureComponent.class, Health.class, Owner.class)) {
                if (entityData.getComponent(entityId, Owner.class).ownerId != playerId) {
                    continue;
                }
                Creature creature = creatures.get(entityData.getComponent(entityId, CreatureComponent.class).creatureId - 1);
                expected.computeIfAbsent(creature, key -> new HashSet<>()).add(entityId);
                if (creature != imp) {
                    creatureCount++;

                    // What the PLAYER_ANGRY_CREATURES condition counted when it searched the entities itself
                    CreatureMood mood = entityData.getComponent(entityId, CreatureMood.class);
                    if (mood != null && mood.getState(CreatureMood.toRuntimeThreshold(creature.getAttributes().getUnhappyThreshold())) == 2) {
                        angry[0]++;
                        angry[creature.getCreatureId()]++;
                    }
                }
            }

            PlayerCreatureControl record = entry.getValue();
            assertEquals(expected, living(record));
            assertEquals(creatureCount, record.getTypeCount());
            assertEquals(expected.getOrDefault(imp, Set.of()).size(), record.getImpCount());
            for (short creatureId = 0; creatureId < angry.length; creatureId++) {
                assertEquals(angry[creatureId], creaturesController.getAngryCreatureCount(playerId, creatureId));
            }
        }
    }

    private static <T> T stub(Class<T> type, Map<String, Function<Object[], Object>> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Class<?> returnType = method.getReturnType();
            if (answers.containsKey(method.getName())) {
                return answers.get(method.getName()).apply(args);
            }
            if (returnType == List.class) {
                return List.of();
            }
            if (returnType.isInterface()) {
                return stub(returnType, Map.of());
            }
            return returnType.isPrimitive() && returnType != void.class ? Array.get(Array.newInstance(returnType, 1), 0) : null;
        }));
    }

    private static Map<Creature, Set<EntityId>> living(PlayerCreatureControl record) {
        Map<Creature, Set<EntityId>> living = new HashMap<>(record.getTypes());
        living.values().removeIf(Set::isEmpty);
        return living;
    }
}
