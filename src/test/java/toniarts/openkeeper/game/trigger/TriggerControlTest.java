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
package toniarts.openkeeper.game.trigger;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.player.PlayerCreatureControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.player.PlayerSpellControl;
import toniarts.openkeeper.game.data.ActionPoint;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.ActionPointFixtures;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.TriggerAction.ActionType;
import toniarts.openkeeper.tools.convert.map.TriggerFixtures;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.ComparisonType;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.TargetType;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The level script conditions and actions every script has: flags, timers, level time and the level wide
 * actions, plus how a script tree is walked tick by tick.
 */
class TriggerControlTest {

    private static final int FLAG_ID = 2;

    private ScriptKit kit;
    private TriggerControl control;

    @BeforeEach
    void setUp() {
        kit = new ScriptKit();
        kit.add(TriggerFixtures.condition(1, TargetType.FLAG, ComparisonType.NONE, 0, 0, 0));
        control = new TriggerControl(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController, 1);
    }

    static TriggerGenericData condition(TargetType type, ComparisonType comparison, Object... userData) {
        TriggerGenericData condition = new TriggerGenericData(10);
        condition.setType(type);
        condition.setComparison(comparison);
        for (int i = 0; i < userData.length; i += 2) {
            condition.setUserData((String) userData[i], (Number) userData[i + 1]);
        }
        return condition;
    }

    static TriggerActionData action(ActionType type, Object... userData) {
        TriggerActionData action = new TriggerActionData(-10, null, type);
        for (int i = 0; i < userData.length; i += 2) {
            action.setUserData((String) userData[i], (Number) userData[i + 1]);
        }
        return action;
    }

    @Test
    void aScriptMustExist() {
        assertThrows(IllegalArgumentException.class,
                () -> new TriggerControl(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController, 0));
    }

    @Test
    void flagIsComparedToAValueOrToAnotherFlag() {
        kit.flags.put(1, 5);
        kit.flags.put(3, 5);
        assertTrue(control.isActive(condition(TargetType.FLAG, ComparisonType.EQUAL_TO,
                "targetId", (short) 1, "flag", (short) 1, "value", 5)));
        assertFalse(control.isActive(condition(TargetType.FLAG, ComparisonType.GREATER_THAN,
                "targetId", (short) 1, "flag", (short) 1, "value", 5)));
        assertTrue(control.isActive(condition(TargetType.FLAG, ComparisonType.EQUAL_TO,
                "targetId", (short) 1, "flag", (short) 0, "flagId", (short) 3)));
        kit.flags.put(3, 6);
        assertTrue(control.isActive(condition(TargetType.FLAG, ComparisonType.LESS_THAN,
                "targetId", (short) 1, "flag", (short) 0, "flagId", (short) 3)));
    }

    @Test
    void flag128IsTheLevelScore() {
        kit.levelScore = 900;
        kit.flags.put(128, 1);
        assertTrue(control.isActive(condition(TargetType.FLAG, ComparisonType.GREATER_OR_EQUAL_TO,
                "targetId", (short) 128, "flag", (short) 1, "value", 900)));
        kit.levelScore = 899;
        assertFalse(control.isActive(condition(TargetType.FLAG, ComparisonType.GREATER_OR_EQUAL_TO,
                "targetId", (short) 128, "flag", (short) 1, "value", 900)));
    }

    @Test
    void timer16IsTheLevelTimeLimit() {
        TriggerGenericData limitOver60 = condition(TargetType.TIMER, ComparisonType.GREATER_THAN,
                "targetId", (short) 16, "flag", (short) 1, "value", 60);

        // No limit counts as zero
        assertFalse(control.isActive(limitOver60));
        kit.timeLimit = 61.9f;
        assertTrue(control.isActive(limitOver60));
    }

    @Test
    void timersAreComparedToAValueOrToAnotherTimer() {
        control.levelInfo.getTimer(3).initialize();
        control.levelInfo.getTimer(3).update(42.5f);
        assertTrue(control.isActive(condition(TargetType.TIMER, ComparisonType.EQUAL_TO,
                "targetId", (short) 3, "flag", (short) 1, "value", 42)));

        control.levelInfo.getTimer(4).initialize();
        control.levelInfo.getTimer(4).update(10.9f);
        assertTrue(control.isActive(condition(TargetType.TIMER, ComparisonType.GREATER_THAN,
                "targetId", (short) 3, "flag", (short) 0, "timerId", (short) 4)));
        assertFalse(control.isActive(condition(TargetType.TIMER, ComparisonType.LESS_THAN,
                "targetId", (short) 3, "flag", (short) 0, "timerId", (short) 4)));
    }

    @Test
    void levelTimeIsTheGameTimeInWholeSeconds() {
        kit.gameTime = 30.99;
        assertTrue(control.isActive(condition(TargetType.LEVEL_TIME, ComparisonType.EQUAL_TO, "value", 30)));
        assertFalse(control.isActive(condition(TargetType.LEVEL_TIME, ComparisonType.GREATER_THAN, "value", 30)));
    }

    @ParameterizedTest
    @EnumSource(value = TargetType.class, names = {"LEVEL_PAY_DAY", "PLAYER_GOLD", "CREATURE_KILLED"})
    void otherConditionsThisScriptCannotAnswerAreNeverMet(TargetType type) {
        assertFalse(control.isActive(condition(type, ComparisonType.EQUAL_TO, "value", 0)));
    }

    @Test
    void conditionWithoutComparisonIsNeverMet() {
        kit.gameTime = 5;
        assertFalse(control.isActive(condition(TargetType.LEVEL_TIME, null, "value", 5)));
        assertFalse(control.isActive(condition(TargetType.LEVEL_TIME, ComparisonType.NONE, "value", 5)));
    }

    @ParameterizedTest
    @CsvSource({
        "EQUAL_TO,2,2,true", "EQUAL_TO,2,3,false",
        "GREATER_OR_EQUAL_TO,2,2,true", "GREATER_OR_EQUAL_TO,1,2,false",
        "GREATER_THAN,3,2,true", "GREATER_THAN,2,2,false",
        "LESS_OR_EQUAL_TO,2,2,true", "LESS_OR_EQUAL_TO,3,2,false",
        "LESS_THAN,1,2,true", "LESS_THAN,2,2,false",
        "NOT_EQUAL_TO,1,2,true", "NOT_EQUAL_TO,2,2,false",
        "NONE,2,2,false"})
    void comparisons(ComparisonType comparison, float target, float value, boolean expected) {
        assertEquals(expected, control.compare(target, comparison, value));
    }

    @Test
    void flagActionSetsAddsOrSubtracts() {
        kit.flags.put(FLAG_ID, 10);

        // VALUE (0x02) with EQUAL (0x08), PLUS (0x10), MINUS (0x20)
        control.doAction(action(ActionType.FLAG, "flagId", (short) FLAG_ID, "flag", (short) 0x12, "value", 5));
        assertEquals(15, kit.flag(FLAG_ID));
        control.doAction(action(ActionType.FLAG, "flagId", (short) FLAG_ID, "flag", (short) 0x22, "value", 3));
        assertEquals(12, kit.flag(FLAG_ID));
        control.doAction(action(ActionType.FLAG, "flagId", (short) FLAG_ID, "flag", (short) 0x0A, "value", 7));
        assertEquals(7, kit.flag(FLAG_ID));
    }

    @Test
    void flagActionCanTakeItsValueFromAnotherFlag() {
        kit.flags.put(5, 40);

        // TARGET (0x04) with EQUAL: the value names the flag to copy
        control.doAction(action(ActionType.FLAG, "flagId", (short) FLAG_ID, "flag", (short) 0x0C, "value", 5));

        assertEquals(40, kit.flag(FLAG_ID));
    }

    @Test
    void flagActionOn128ChangesTheLevelScore() {
        kit.levelScore = 100;
        control.doAction(action(ActionType.FLAG, "flagId", (short) 128, "flag", (short) 0x12, "value", 25));
        assertEquals(125, kit.levelScore);
    }

    @Test
    void flagActionWithoutAnOperationClearsTheFlag() {
        kit.flags.put(FLAG_ID, 10);
        control.doAction(action(ActionType.FLAG, "flagId", (short) FLAG_ID, "flag", (short) 0x02, "value", 5));
        assertEquals(0, kit.flag(FLAG_ID));
    }

    @Test
    void timerActions() {
        control.doAction(action(ActionType.INITIALIZE_TIMER, "timerId", (short) 16, "value", 300));
        assertEquals(300f, kit.timeLimit);

        control.levelInfo.getTimer(3).update(9);
        control.doAction(action(ActionType.INITIALIZE_TIMER, "timerId", (short) 3, "value", 0));
        assertTrue(kit.timers.get(3).isActive());
        assertEquals(0f, kit.timers.get(3).getTime());

        control.doAction(action(ActionType.SET_TIME_LIMIT, "timerId", (short) 16, "value", 120));
        assertEquals(120f, kit.timeLimit);
        control.doAction(action(ActionType.SET_TIME_LIMIT, "timerId", (short) 4, "value", 60));
        assertEquals(120f, kit.timeLimit, "only the level time limit can be set");
        assertFalse(kit.timers.containsKey(4));
    }

    @Test
    void createCreaturePlacesItWhereTheScriptSays() {
        control.doAction(action(ActionType.CREATE_CREATURE, "creatureId", (short) 7, "playerId", (short) 3,
                "level", (short) 4, "flag", (short) 0, "posX", 5, "posY", 6));

        List<String> calls = kit.calls("spawnCreature");
        assertEquals(1, calls.size());
        assertTrue(calls.get(0).startsWith("spawnCreature [7, 3, 4, "), calls.get(0));
        assertTrue(calls.get(0).endsWith(", PLACE]"), calls.get(0));
    }

    @Test
    void createHeroPartyAtAnActionPoint() {
        kit.actionPoints.put(4, new ActionPoint(ActionPointFixtures.actionPoint(4, 2, 2, 4, 4)));

        control.doAction(action(ActionType.CREATE_HERO_PARTY, "actionPointId", (short) 4, "partyId", (short) 9, "type", (short) 1));

        List<String> calls = kit.calls("spawnHeroParty");
        assertEquals(1, calls.size());
        assertTrue(calls.get(0).startsWith("spawnHeroParty [9, INVASION_PARTY, "), calls.get(0));
    }

    @Test
    void alliancesAreMadeAndBroken() {
        control.doAction(action(ActionType.SET_ALLIANCE, "playerOneId", (short) 3, "playerTwoId", (short) 4, "available", (short) 0));
        control.doAction(action(ActionType.SET_ALLIANCE, "playerOneId", (short) 3, "playerTwoId", (short) 5, "available", (short) 1));

        assertEquals(List.of("createAlliance [3, 4]"), kit.calls("createAlliance"));
        assertEquals(List.of("breakAlliance [3, 5]"), kit.calls("breakAlliance"));
    }

    @Test
    void mapActionsUseZeroBasedTiles() {
        control.doAction(action(ActionType.ALTER_TERRAIN_TYPE, "posX", 3, "posY", 4, "terrainId", (short) 6, "playerId", (short) 2));
        control.doAction(action(ActionType.CHANGE_ROOM_OWNER, "posX", 7, "posY", 8, "playerId", (short) 4));

        assertEquals(List.of("alterTerrain [(2,3), 6, 2]"), kit.calls("alterTerrain"));
        assertEquals(List.of("changeRoomOwner [(6,7), 4]"), kit.calls("changeRoomOwner"));
    }

    @Test
    void effectGeneratorsAreSwitched() {
        control.doAction(action(ActionType.TOGGLE_EFFECT_GENERATOR, "generatorId", (short) 2, "available", (short) 1));
        control.doAction(action(ActionType.TOGGLE_EFFECT_GENERATOR, "generatorId", (short) 3, "available", (short) 0));

        assertEquals(List.of("setEffectGeneratorEnabled [2, true]", "setEffectGeneratorEnabled [3, false]"),
                kit.calls("setEffectGeneratorEnabled"));
    }

    @ParameterizedTest
    @EnumSource(value = ActionType.class, names = {"COLLAPSE_HERO_GATE", "SET_MUSIC_LEVEL",
        "SET_SYSTEM_MESSAGES", "SET_TIMER_SPEECH", "WIN_GAME", "PLAY_SPEECH"})
    void otherActionsWithoutAnEffectYetDoNothing(ActionType type) {
        control.doAction(action(type, "posX", 1, "posY", 1, "available", (short) 1, "value", 1));

        assertEquals(List.of(), kit.calls);
        assertEquals(java.util.Map.of(), kit.flags);
    }

    @Test
    void makeActionsChangeWhatTheKeeperCanUse() {
        Keeper keeper = kit.keeper(Player.KEEPER1_ID, 0);
        Creature troll = WorldFixtures.creature((short) 5);
        Room library = WorldFixtures.room((short) 3, "Library", (short) 9, 100, 50, Room.TileConstruction.NORMAL,
                Room.RoomFlag.BUILDABLE);
        KeeperSpell lightning = WorldFixtures.researchableSpell((short) 4, 100);
        kit.creatures.put((short) 5, troll);
        kit.rooms.put((short) 3, library);
        kit.spells.put((short) 4, lightning);
        PlayerCreatureControl creatures = new PlayerCreatureControl(keeper, null, List.of(troll));
        PlayerRoomControl rooms = new PlayerRoomControl(keeper, List.of(library));
        PlayerSpellControl spells = new PlayerSpellControl(keeper, List.of(lightning));
        kit.playerControllers.put(Player.KEEPER1_ID, ScriptKit.stub(IPlayerController.class, (m, a) -> switch (m.getName()) {
            case "getCreatureControl" -> creatures;
            case "getRoomControl" -> rooms;
            case "getSpellControl" -> spells;
            default -> ScriptKit.NOTHING;
        }));

        // Player 0 is the current player, keeper 1. Type: 2 creature, 1 room, 5 spell, 3 door, 4 trap
        control.doAction(action(ActionType.MAKE, "type", (short) 2, "available", (short) 1, "playerId", (short) 0, "targetId", (short) 5));
        control.doAction(action(ActionType.MAKE, "type", (short) 1, "available", (short) 1, "playerId", (short) 3, "targetId", (short) 3));
        control.doAction(action(ActionType.MAKE, "type", (short) 5, "available", (short) 1, "playerId", (short) 3, "targetId", (short) 4));
        control.doAction(action(ActionType.MAKE, "type", (short) 3, "available", (short) 1, "playerId", (short) 3, "targetId", (short) 1));
        control.doAction(action(ActionType.MAKE, "type", (short) 4, "available", (short) 1, "playerId", (short) 3, "targetId", (short) 1));

        assertEquals(List.of(troll), creatures.getTypesAvailable());
        assertEquals(List.of(library), rooms.getTypesAvailable());
        assertTrue(spells.isAvailable(lightning));

        control.doAction(action(ActionType.MAKE, "type", (short) 2, "available", (short) 0, "playerId", (short) 3, "targetId", (short) 5));
        assertEquals(List.of(), creatures.getTypesAvailable());
    }

    @Test
    void playerZeroIsTheFirstKeeper() {
        Keeper keeper = kit.keeper(Player.KEEPER1_ID, 0);
        Keeper rival = kit.keeper(Player.KEEPER2_ID, 0);

        assertSame(keeper, control.getPlayer((short) 0));
        assertSame(rival, control.getPlayer(Player.KEEPER2_ID));
        assertNull(control.getPlayerController((short) 0));
    }

    @Test
    void aScriptIsWalkedOneLevelPerTick() {
        // Root: [condition flag1 == 1 -> (set flag 2 = 1)] then (add 1 to flag 3)
        kit.records.clear();
        kit.add(TriggerFixtures.condition(1, TargetType.FLAG, ComparisonType.EQUAL_TO, -1, -2, 255,
                "targetId", (short) 1, "flag", (short) 1, "value", 1),
                TriggerFixtures.action(-1, ActionType.FLAG, 0, "flagId", (short) 2, "flag", (short) 0x0A, "value", 1),
                TriggerFixtures.action(-2, ActionType.FLAG, 0, "flagId", (short) 3, "flag", (short) 0x12, "value", 1));
        TriggerControl script = new TriggerControl(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController, 1);

        script.update(0.1f);
        assertEquals(1, kit.flag(3), "root actions run on the first tick");
        assertEquals(0, kit.flag(2));
        script.update(0.1f);
        assertEquals(1, kit.flag(3), "the root is not repeatable, its action ran once");

        kit.flags.put(1, 1);
        script.update(0.1f); // Enters the condition
        assertEquals(0, kit.flag(2));
        script.update(0.1f); // Runs its action and returns to the root
        assertEquals(1, kit.flag(2));

        script.setEnabled(false);
        kit.flags.put(2, 0);
        script.update(0.1f);
        script.update(0.1f);
        assertEquals(0, kit.flag(2), "a disabled script does nothing");
    }

    @Test
    void aConditionThatRanOutIsRemoved() {
        // Root: condition (repeat once) flag1 == 1 -> (add 1 to flag 2)
        kit.records.clear();
        kit.add(TriggerFixtures.condition(1, TargetType.FLAG, ComparisonType.EQUAL_TO, -1, 0, 1,
                "targetId", (short) 1, "flag", (short) 1, "value", 1),
                TriggerFixtures.action(-1, ActionType.FLAG, 0, "flagId", (short) 2, "flag", (short) 0x12, "value", 1));
        TriggerControl script = new TriggerControl(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController, 1);
        kit.flags.put(1, 1);

        for (int i = 0; i < 10; i++) {
            script.update(0.1f);
        }

        assertEquals(1, kit.flag(2));
        assertEquals(0, script.root.getQuantity(), "the used up condition is gone");
    }
}
