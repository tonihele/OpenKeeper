/*
 * Copyright (C) 2026 OpenKeeper
 *
 * OpenKeeper is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * OpenKeeper is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with OpenKeeper. If not, see <http://www.gnu.org/licenses/>.
 */
package toniarts.openkeeper.tools.convert.map;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.CreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.player.PlayerCreatureControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.PlayerCreature;
import toniarts.openkeeper.game.event.ServerEvents;
import toniarts.openkeeper.game.trigger.TriggerControl;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.ComparisonType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LevelCreaturesTriggerTest {

    @TempDir
    Path directory;

    @ParameterizedTest
    @CsvSource({
        "LESS_THAN,1,false", "LESS_THAN,2,false", "LESS_THAN,3,true",
        "LESS_OR_EQUAL_TO,1,false", "LESS_OR_EQUAL_TO,2,true", "LESS_OR_EQUAL_TO,3,true",
        "EQUAL_TO,1,false", "EQUAL_TO,2,true", "EQUAL_TO,3,false",
        "GREATER_THAN,1,true", "GREATER_THAN,2,false", "GREATER_THAN,3,false",
        "GREATER_OR_EQUAL_TO,1,true", "GREATER_OR_EQUAL_TO,2,true", "GREATER_OR_EQUAL_TO,3,false",
        "NOT_EQUAL_TO,1,true", "NOT_EQUAL_TO,2,false", "NOT_EQUAL_TO,3,true",
        "NONE,2,false"
    })
    void comparesLiveCountThroughParsedScriptsAndChildActions(ComparisonType comparison, int threshold,
            boolean expected) throws IOException {
        try (Fixture f = new Fixture(comparison, threshold, (short) 0)) {
            f.creature((short) 7, (short) 1);
            f.creature((short) 14, (short) 3);
            assertEquals(expected, f.fires());
        }
    }

    @Test
    void preservesTheParsedCreatureSelectorAndCountsAllOwners() throws IOException {
        try (Fixture f = new Fixture(ComparisonType.EQUAL_TO, 3, (short) 7)) {
            assertEquals((short) 7, f.kwd.getTrigger(1).<Short>getUserData("creatureId").shortValue());
            f.creature((short) 7, Player.NEUTRAL_PLAYER_ID);
            f.creature((short) 7, (short) 1);
            f.creature((short) 7, (short) 3);
            f.creature((short) 14, (short) 3);
            assertEquals(4, f.creatures.getCreatureCount((short) 0));
            assertTrue(f.fires());
        }
    }

    @Test
    void includesUnconsciousAndImprisonedCreaturesButExcludesCorpsesAndNoncreatures() throws IOException {
        try (Fixture f = new Fixture(ComparisonType.EQUAL_TO, 2, (short) 0)) {
            EntityId unconscious = f.creature((short) 7, (short) 1);
            f.data.setComponents(unconscious, new Health(0, 100), new Unconscious(0));
            EntityId inmate = f.creature((short) 14, (short) 1);
            f.data.setComponent(inmate, new CreatureImprisoned(0, 0));
            EntityId corpse = f.creature((short) 7, (short) 3);
            PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_REMOVED, f.data, corpse);
            f.data.removeComponent(corpse, Health.class);
            f.data.setComponent(f.data.createEntity(), new Health(100, 100));
            assertTrue(f.fires());
        }
    }

    @Test
    void reflectsCreatureCreationDeathRemovalAndTypeChanges() throws IOException {
        try (Fixture f = new Fixture(ComparisonType.EQUAL_TO, 1, (short) 7)) {
            assertFalse(f.fires());
            EntityId first = f.creature((short) 7, (short) 3);
            assertTrue(f.fires());
            EntityId second = f.creature((short) 7, (short) 1);
            assertFalse(f.fires());
            PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_REMOVED, f.data, first);
            f.data.removeComponent(first, Health.class);
            assertTrue(f.fires());
            CreatureComponent changed = new CreatureComponent();
            changed.creatureId = 14;
            PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_REMOVED, f.data, second);
            f.data.setComponent(second, changed);
            PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_ADDED, f.data, second);
            assertEquals(1, f.creatures.getCreatureCount((short) 14));
            assertFalse(f.fires());
            EntityId third = f.creature((short) 7, Player.NEUTRAL_PLAYER_ID);
            assertTrue(f.fires());
            PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_REMOVED, f.data, third);
            f.data.removeEntity(third);
            assertFalse(f.fires());
        }
    }

    @Test
    void readsTheCreatureSelectorAsUnsigned() throws IOException {
        try (Fixture f = new Fixture(ComparisonType.EQUAL_TO, 1, (short) 255)) {
            f.creature((short) 255, (short) 1);
            f.creature((short) 7, (short) 1);
            assertTrue(f.fires());
        }
    }

    @Test
    void usesPlayerRecordsWithoutRescanningEntities() throws IOException {
        try (Fixture f = new Fixture(ComparisonType.EQUAL_TO, 0, (short) 0)) {
            EntityId id = f.creature((short) 7, (short) 1);
            assertFalse(f.fires());
            // The removal event updates the record before the components are taken away.
            PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_REMOVED, f.data, id);
            assertTrue(f.fires());
            assertEquals(0, f.creatures.getCreatureCount((short) 7));
        }
    }

    @Test
    void anEmptyLevelCanSatisfyAZeroCount() throws IOException {
        try (Fixture f = new Fixture(ComparisonType.EQUAL_TO, 0, (short) 0)) {
            assertTrue(f.fires());
        }
    }

    private final class Fixture implements AutoCloseable {
        final EntityData data = new DefaultEntityData();
        final Map<Short, PlayerCreatureControl> records = new HashMap<>();
        final AtomicInteger flag = new AtomicInteger();
        final IKwdFile kwd;
        final ILevelInfo level;
        final CreaturesController creatures;

        Fixture(ComparisonType comparison, int threshold, short selector) throws IOException {
            IKwdFile parsed = script(comparison, threshold, selector);
            Map<Short, Creature> definitions = new HashMap<>();
            for (short type : new short[]{7, 14, 255}) {
                Creature creature = new Creature();
                creature.setCreatureId(type);
                definitions.put(type, creature);
            }
            kwd = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(),
                    new Class<?>[]{IKwdFile.class}, (p, m, a) -> m.getName().equals("getCreature")
                            ? definitions.get(a[0]) : m.invoke(parsed, a));
            level = (ILevelInfo) Proxy.newProxyInstance(ILevelInfo.class.getClassLoader(),
                    new Class<?>[]{ILevelInfo.class}, (p, m, a) -> switch (m.getName()) {
                        case "getLevelData" -> kwd;
                        case "getFlag" -> flag.get();
                        case "setFlag" -> { flag.set((int) a[1]); yield null; }
                        default -> throw new UnsupportedOperationException(m.getName());
                    });
            Map<Short, IPlayerController> players = new HashMap<>();
            for (short owner : new short[]{Player.NEUTRAL_PLAYER_ID, Player.GOOD_PLAYER_ID, Player.KEEPER1_ID}) {
                // Use type 7 as the imp to exercise both the filtered and unfiltered counts.
                var record = new PlayerCreatureControl(new Keeper(false, owner), definitions.get((short) 7), definitions.values());
                records.put(owner, record);
                players.put(owner, (IPlayerController) Proxy.newProxyInstance(IPlayerController.class.getClassLoader(),
                        new Class<?>[]{IPlayerController.class}, (p, m, a) -> record));
            }
            IGameController game = (IGameController) Proxy.newProxyInstance(IGameController.class.getClassLoader(),
                    new Class<?>[]{IGameController.class}, (p, m, a) -> players);
            creatures = new CreaturesController(kwd, data, Map.of(), null, game, null, level, null);
            records.values().forEach(record -> record.start(data));
        }

        EntityId creature(short type, short owner) {
            EntityId id = data.createEntity();
            CreatureComponent creature = new CreatureComponent();
            creature.creatureId = type;
            data.setComponents(id, creature, new Health(100, 100), new Owner(owner, owner));
            PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_ADDED, data, id);
            return id;
        }

        boolean fires() {
            flag.set(0);
            var control = new TriggerControl(null, level, null, null, creatures, null, 1);
            control.update(.25f);
            control.update(.25f);
            return flag.get() == 1;
        }

        @Override
        public void close() {
            records.values().forEach(PlayerCreatureControl::stop);
            data.close();
        }
    }

    /** Build a minimal level and trigger catalog entirely from synthetic data. */
    private IKwdFile script(ComparisonType comparison, int threshold, short selector) throws IOException {
        int levelInfoSize = 25603;
        ByteBuffer level = bytes(56 + levelInfoSize + 8 + 4 * 72);
        header(level, 220, 28);
        level.putShort((short) 4).putShort((short) 0).putInt(0);
        level.position(48);
        level.putInt(223).putInt(levelInfoSize);
        level.position(56 + levelInfoSize);
        level.putInt(222).putInt(4 * 72);
        path(level, 0, "Globals.kld");
        path(level, 100, "Map.kld");
        path(level, 190, "Things.kld");
        path(level, 210, "Triggers.kld");
        Files.write(directory.resolve("Level.kwd"), level.array());
        Files.write(directory.resolve("Globals.kld"), new byte[0]);

        ByteBuffer map = bytes(40);
        header(map, 100, 8);
        map.putInt(1).putInt(1).putInt(102).putInt(4);
        Files.write(directory.resolve("Map.kld"), map.array());

        ByteBuffer things = bytes(56);
        header(things, 190, 28);
        things.putInt(0).putInt(1);
        things.position(48);
        things.putInt(192).putInt(0);
        Files.write(directory.resolve("Things.kld"), things.array());

        ByteBuffer triggers = bytes(108);
        header(triggers, 210, 32);
        triggers.putInt(1).putInt(1).putInt(1);
        triggers.position(52);
        triggers.putInt(212).putInt(16);
        triggers.putInt(213).putInt(16);
        triggers.put((byte) comparison.getValue()).put((byte) selector).putShort((short) 0).putInt(threshold);
        triggers.putShort((short) 1).putShort((short) 0).putShort((short) -1);
        triggers.put((byte) TriggerGeneric.TargetType.LEVEL_CREATURES.getValue()).put((byte) 1);
        triggers.putInt(214).putInt(16);
        triggers.put((byte) 0).put((byte) 10).putShort((short) 0).putInt(1);
        triggers.putShort((short) -1).putShort((short) 0).putShort((short) 0);
        triggers.put((byte) TriggerAction.ActionType.FLAG.getValue()).put((byte) 1);
        Files.write(directory.resolve("Triggers.kld"), triggers.array());
        return KwdFile.load(directory.toString(), directory.resolve("Level.kwd"));
    }

    private static ByteBuffer bytes(int size) {
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static void header(ByteBuffer buffer, int type, int extraSize) {
        buffer.putInt(type).putInt(4).putInt(buffer.capacity()).putInt(type + 1).putInt(extraSize);
    }

    private static void path(ByteBuffer buffer, int type, String name) {
        buffer.putInt(type).putInt(0);
        int end = buffer.position() + 64;
        buffer.put(name.getBytes(StandardCharsets.US_ASCII));
        buffer.position(end);
    }
}
