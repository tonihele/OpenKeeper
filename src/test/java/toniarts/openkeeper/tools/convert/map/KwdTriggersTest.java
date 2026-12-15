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
package toniarts.openkeeper.tools.convert.map;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Every generic trigger and action type is read from the same eight data bytes
 */
class KwdTriggersTest {

    // Comparison, three small values and the value word
    private static final byte[] DATA = {5, 1, 2, 3, 100, 0, 0, 0};

    private static IKwdFile world(Path base, byte[] triggers) throws IOException {
        Path level = KwdFixtureWorld.writeFiles(base, true);
        KwdFixtureWorld.writeFile(base, "Data/editor/maps/TestLevelTriggers.kld", triggers);
        return KwdFile.load(base.toString(), level);
    }

    @Test
    void allGenericAndActionTypesAreParsed(@TempDir Path base) throws IOException {
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        int id = 1;
        for (TriggerGeneric.TargetType type : TriggerGeneric.TargetType.values()) {
            payload.writeBytes(KwdItems.triggerGeneric(type.getValue(), 9, DATA, id, id + 1000, id + 2000));
            id++;
        }
        int generics = id - 1;
        for (TriggerAction.ActionType type : TriggerAction.ActionType.values()) {
            payload.writeBytes(KwdItems.triggerAction(type.getValue(), 7, DATA, id, 0, 0));
            id++;
        }
        IKwdFile kwd = world(base, KwdBytes.triggersBlock(generics, id - 1 - generics, payload.toByteArray()));

        assertEquals(id - 1, kwd.getTriggers().size());
        id = 1;
        Set<String> keys = new HashSet<>();
        for (TriggerGeneric.TargetType type : TriggerGeneric.TargetType.values()) {
            TriggerGeneric trigger = (TriggerGeneric) kwd.getTrigger(id);
            assertEquals(type, trigger.getType());
            assertEquals(9, trigger.getRepeatTimes());
            assertEquals(id + 1000, trigger.getIdNext());
            assertEquals(id + 2000, trigger.getIdChild());
            assertTrue(trigger.hasNext());
            assertTrue(trigger.hasChildren());
            keys.addAll(trigger.getUserDataKeys());
            id++;
        }
        for (TriggerAction.ActionType type : TriggerAction.ActionType.values()) {
            TriggerAction trigger = (TriggerAction) kwd.getTrigger(id);
            assertEquals(type, trigger.getType());
            assertEquals(7, trigger.getRepeatTimes());
            assertFalse(trigger.hasNext());
            assertFalse(trigger.hasChildren());
            keys.addAll(trigger.getUserDataKeys());
            id++;
        }
        assertTrue(keys.containsAll(Arrays.asList("playerId", "value", "creatureId", "posX", "posY", "actionPointId", "flag")));

        // Spot checks of the field layout
        TriggerGeneric gold = (TriggerGeneric) kwd.getTrigger(TriggerGeneric.TargetType.PLAYER_GOLD.ordinal() + 1);
        assertEquals(TriggerGeneric.ComparisonType.GREATER_OR_EQUAL_TO, gold.getTargetValueComparison());
        assertEquals(100, gold.getUserData("value").intValue());
        assertEquals(2, gold.getUserData("flag").intValue());
        assertEquals(3, gold.getUserData("playerId").intValue());
        TriggerAction create = (TriggerAction) kwd.getTrigger(generics + TriggerAction.ActionType.CREATE_CREATURE.ordinal() + 1);
        assertEquals(5, create.getUserData("creatureId").intValue());
        assertEquals(1, create.getUserData("playerId").intValue());
        assertEquals(2, create.getUserData("level").intValue());
        assertEquals(3, create.getUserData("flag").intValue());
        assertEquals(100, create.getUserData("posX").intValue());
    }

    @Test
    void toStringDescribesTheTriggers(@TempDir Path base) throws IOException {
        byte[] data = {3, 0, 1, 1, 100, 0, 0, 0};
        IKwdFile kwd = world(base, KwdBytes.triggersBlock(1, 1, concat(
                KwdItems.triggerGeneric(TriggerGeneric.TargetType.PLAYER_GOLD.getValue(), 1, data, 1, 2, 0),
                KwdItems.triggerAction(TriggerAction.ActionType.WIN_GAME.getValue(), 1, data, 2, 0, 0))));
        assertNotNull(kwd.getTrigger(1).toString());
        assertNotNull(kwd.getTrigger(2).toString());
        assertEquals(kwd.getTrigger(1), kwd.getTrigger(1));
        assertNotEquals(kwd.getTrigger(1), kwd.getTrigger(2));
    }

    private static byte[] concat(byte[]... parts) {
        return KwdFixtureWorld.concat(parts);
    }
}
