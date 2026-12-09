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

import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.creature.IPartyController;
import toniarts.openkeeper.game.controller.door.IDoorController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.ObjectiveType;
import toniarts.openkeeper.game.trigger.creature.CreatureTriggerControl;
import toniarts.openkeeper.game.trigger.door.DoorTriggerControl;
import toniarts.openkeeper.game.trigger.object.ObjectTriggerControl;
import toniarts.openkeeper.game.trigger.party.PartyTriggerControl;
import toniarts.openkeeper.tools.convert.ConversionUtils;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.TriggerAction.ActionType;
import toniarts.openkeeper.tools.convert.map.TriggerFixtures;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.ComparisonType;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.TargetType;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.trigger.TriggerControlTest.action;
import static toniarts.openkeeper.game.trigger.TriggerControlTest.condition;

/**
 * The scripts attached to a creature, a hero party, a door or an object of the level: the conditions about
 * that thing and the actions done to it.
 */
class ThingTriggerControlTest {

    private static final short HERO = Player.GOOD_PLAYER_ID;
    private static final EntityId ENTITY = new EntityId(77);

    private ScriptKit kit;
    private Keeper keeper;
    private final Map<String, Object> creatureState = new HashMap<>();
    private final List<String> creatureCalls = new ArrayList<>();
    private CreatureTriggerControl creatureThing;
    /** The same script seen as a script, the conditions and actions are reached through it */
    private TriggerControl creatureScript;

    @BeforeEach
    void setUp() {
        kit = new ScriptKit();
        kit.add(TriggerFixtures.condition(1, TargetType.FLAG, ComparisonType.NONE, 0, 0, 0));
        keeper = kit.keeper(HERO, 0);
        creatureThing = new CreatureTriggerControl(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController, 1,
                HERO, kit.playerService);
        creatureScript = creatureThing;
    }

    private ICreatureController creature() {
        return creature(creatureState, creatureCalls);
    }

    static ICreatureController creature(Map<String, Object> state, List<String> calls) {
        return ScriptKit.stub(ICreatureController.class, (m, a) -> {
            if (m.getReturnType() == void.class) {
                calls.add(m.getName() + " " + (a == null ? "[]" : java.util.Arrays.toString(a)));
                return ScriptKit.NOTHING;
            }
            if (m.getName().equals("getEntityId")) {
                return ENTITY;
            }
            return state.getOrDefault(m.getName(), ScriptKit.NOTHING);
        });
    }

    private boolean creatureActive(TargetType type, Object... userData) {
        return creatureScript.isActive(condition(type, ComparisonType.GREATER_OR_EQUAL_TO, userData));
    }

    @Test
    void creatureCreatedOnceItsThingExists() {
        assertFalse(creatureActive(TargetType.CREATURE_CREATED));
        creatureThing.setThing(creature());
        assertTrue(creatureActive(TargetType.CREATURE_CREATED));
    }

    @ParameterizedTest
    @CsvSource({
        "CREATURE_KILLED,isDead",
        "CREATURE_SLAPPED,isSlapped",
        "CREATURE_ATTACKED,isAttacked",
        "CREATURE_IMPRISONED,isImprisoned",
        "CREATURE_TORTURED,isTortured",
        "CREATURE_CLAIMED,isClaimed",
        "CREATURE_STUNNED,isStunned",
        "CREATURE_DYING,isUnconscious",
        "CREATURE_PICKS_UP_PORTAL_GEM,isPortalGemInPosession",
        "CREATURE_PICKED_UP,isPickedUp"})
    void creatureStatesAreAskedFromTheCreature(TargetType type, String state) {
        assertFalse(creatureActive(type), "no creature yet");

        creatureThing.setThing(creature());
        assertFalse(creatureActive(type));
        creatureState.put(state, true);
        assertTrue(creatureActive(type));
    }

    @ParameterizedTest
    @EnumSource(value = TargetType.class, names = {"CREATURE_ANGRY", "CREATURE_AFRAID", "CREATURE_STEALS",
        "CREATURE_LEAVES", "CREATURE_SACKED", "OBJECT_CLAIMED"})
    void creatureStatesNotFollowedYetAreNeverMet(TargetType type) {
        creatureThing.setThing(creature());
        creatureState.put("isClaimed", true);
        assertFalse(creatureActive(type));
    }

    @Test
    void creatureHealthIsAPercentage() {
        assertFalse(creatureActive(TargetType.CREATURE_HEALTH, "value", 0));
        creatureThing.setThing(creature());
        creatureState.put("getHealth", 30);
        creatureState.put("getMaxHealth", 60);

        assertTrue(creatureActive(TargetType.CREATURE_HEALTH, "value", 50));
        assertFalse(creatureActive(TargetType.CREATURE_HEALTH, "value", 51));
    }

    @Test
    void creatureGoldAndLevel() {
        assertFalse(creatureActive(TargetType.CREATURE_GOLD_HELD, "value", 0));
        assertFalse(creatureActive(TargetType.CREATURE_EXPERIENCE_LEVEL, "value", 0));
        creatureThing.setThing(creature());
        creatureState.put("getGold", 250);
        creatureState.put("getLevel", 4);

        assertTrue(creatureActive(TargetType.CREATURE_GOLD_HELD, "value", 250));
        assertFalse(creatureActive(TargetType.CREATURE_GOLD_HELD, "value", 251));
        assertTrue(creatureActive(TargetType.CREATURE_EXPERIENCE_LEVEL, "value", 4));
        assertFalse(creatureActive(TargetType.CREATURE_EXPERIENCE_LEVEL, "value", 5));
        assertFalse(creatureScript.isActive(condition(TargetType.CREATURE_GOLD_HELD, ComparisonType.NONE, "value", 0)));
    }

    @Test
    void creatureHungerSated() {
        creatureThing.setThing(creature());
        creatureState.put("isHungry", true);
        assertFalse(creatureActive(TargetType.CREATURE_HUNGER_SATED));
        creatureState.put("isHungry", false);
        assertTrue(creatureActive(TargetType.CREATURE_HUNGER_SATED));
    }

    @Test
    void creatureScriptFallsBackToThePlayerAndLevelConditions() {
        kit.flags.put(1, 3);
        assertTrue(creatureActive(TargetType.FLAG, "targetId", (short) 1, "flag", (short) 1, "value", 3));
    }

    @Test
    void creatureActionsWithoutTheCreatureAreSkipped() {
        for (ActionType type : new ActionType[]{ActionType.ATTACH_PORTAL_GEM, ActionType.SHOW_HEALTH_FLOWER,
            ActionType.SET_FIGHT_FLAG, ActionType.ZOOM_TO, ActionType.SET_OBJECTIVE, ActionType.MAKE_OBJECTIVE,
            ActionType.ALTER_SPEED, ActionType.REMOVE_FROM_MAP}) {
            creatureScript.doAction(action(type, "value", 5, "available", (short) 1, "playerId", (short) 3,
                    "type", (short) 1, "actionPointId", 2, "targetId", (short) 1));
        }

        assertEquals(List.of(), kit.calls);
    }

    @Test
    void healthFlowerAndZoomGoToTheScriptOwner() {
        creatureThing.setThing(creature());

        creatureScript.doAction(action(ActionType.SHOW_HEALTH_FLOWER, "value", 8));
        creatureScript.doAction(action(ActionType.ZOOM_TO));
        keeper.setPossession(true);
        creatureScript.doAction(action(ActionType.ZOOM_TO));

        assertEquals(List.of("showUnitFlower [EntityId[77], 8, " + HERO + "]"), kit.calls("showUnitFlower"));
        assertEquals(List.of("zoomViewToEntity [EntityId[77], " + HERO + "]"), kit.calls("zoomViewToEntity"),
                "no zoom while possessing");
    }

    @Test
    void heroObjectiveIsGivenToTheCreature() {
        creatureThing.setThing(creature());

        // Objective 1 with an action point, then one without
        creatureScript.doAction(action(ActionType.SET_OBJECTIVE, "playerId", (short) 3, "type", (short) 1, "actionPointId", 6));
        creatureScript.doAction(action(ActionType.SET_OBJECTIVE, "playerId", (short) 4, "type", (short) 2, "actionPointId", 0));

        assertEquals(List.of(
                "setObjectiveTargetActionPointId [6]",
                "setObjectiveTargetPlayerId [3]",
                "setObjective [" + ConversionUtils.parseEnum((short) 1, Thing.HeroParty.Objective.class) + "]",
                "setObjectiveTargetPlayerId [4]",
                "setObjective [" + ConversionUtils.parseEnum((short) 2, Thing.HeroParty.Objective.class) + "]"), creatureCalls);
    }

    @Test
    void playerObjectiveIsMarkedOnTheCreature() {
        creatureThing.setThing(creature());

        for (short target = 0; target <= 4; target++) {
            creatureScript.doAction(action(ActionType.MAKE_OBJECTIVE, "targetId", target));
        }

        assertEquals(List.of("setPlayerObjective [null]", "setPlayerObjective [" + ObjectiveType.KILL + "]",
                "setPlayerObjective [" + ObjectiveType.IMPRISON + "]", "setPlayerObjective [" + ObjectiveType.CONVERT + "]"),
                creatureCalls);
    }

    @Test
    void otherCreatureActionsAreThePlayerAndLevelActions() {
        creatureThing.setThing(creature());
        creatureScript.doAction(action(ActionType.FLAG, "flagId", (short) 4, "flag", (short) 0x0A, "value", 9));
        creatureScript.doAction(action(ActionType.WIN_GAME));

        assertEquals(9, kit.flag(4));
        assertEquals(List.of("endGame [" + HERO + ", true]"), kit.calls("endGame"));
    }

    // Parties

    private TriggerControl party(boolean created, List<ICreatureController> members) {
        IPartyController party = ScriptKit.stub(IPartyController.class, (m, a) -> switch (m.getName()) {
            case "isCreated" -> created;
            case "getActualMembers" -> members;
            default -> ScriptKit.NOTHING;
        });
        return new PartyTriggerControl(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController, 1, party);
    }

    private static ICreatureController member(boolean dead, boolean incapacitated) {
        return creature(Map.of("isDead", dead, "isIncapacitated", incapacitated), new ArrayList<>());
    }

    @Test
    void partyCreated() {
        assertFalse(party(false, List.of()).isActive(condition(TargetType.PARTY_CREATED, ComparisonType.NONE)));
        assertTrue(party(true, List.of()).isActive(condition(TargetType.PARTY_CREATED, ComparisonType.NONE)));
    }

    @Test
    void partyMembersKilledAndIncapacitatedAreCounted() {
        List<ICreatureController> members = List.of(member(true, true), member(true, false), member(false, true), member(false, false));
        TriggerControl created = party(true, members);
        TriggerControl notYet = party(false, members);

        TriggerGenericData twoKilled = condition(TargetType.PARTY_MEMBERS_KILLED, ComparisonType.EQUAL_TO, "unknown", (short) 0, "value", 2);
        TriggerGenericData threeKilled = condition(TargetType.PARTY_MEMBERS_KILLED, ComparisonType.EQUAL_TO, "unknown", (short) 0, "value", 3);
        TriggerGenericData twoDown = condition(TargetType.PARTY_MEMBERS_INCAPACITATED, ComparisonType.GREATER_OR_EQUAL_TO, "unknown", (short) 0, "value", 2);
        TriggerGenericData threeDown = condition(TargetType.PARTY_MEMBERS_INCAPACITATED, ComparisonType.GREATER_OR_EQUAL_TO, "unknown", (short) 0, "value", 3);

        assertTrue(created.isActive(twoKilled));
        assertFalse(created.isActive(threeKilled));
        assertTrue(created.isActive(twoDown));
        assertFalse(created.isActive(threeDown));
        assertFalse(notYet.isActive(twoKilled));
        assertFalse(notYet.isActive(twoDown));
    }

    @Test
    void partyCapturesAreNotCountedYet() {
        TriggerControl created = party(true, List.of(member(true, true)));

        assertTrue(created.isActive(condition(TargetType.PARTY_MEMBERS_CAPTURED, ComparisonType.EQUAL_TO, "value", 0)));
        assertFalse(created.isActive(condition(TargetType.PARTY_MEMBERS_CAPTURED, ComparisonType.GREATER_THAN, "value", 0)));
        assertFalse(created.isActive(condition(TargetType.PARTY_MEMBERS_CAPTURED, ComparisonType.NONE, "value", 0)));
    }

    @Test
    void partyScriptFallsBackToTheLevelConditions() {
        kit.gameTime = 3;
        assertTrue(party(false, List.of()).isActive(condition(TargetType.LEVEL_TIME, ComparisonType.EQUAL_TO, "value", 3)));
    }

    // Doors and objects

    @Test
    void doorDestroyed() {
        DoorTriggerControl door = new DoorTriggerControl(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController, 1,
                HERO, kit.playerService);
        boolean[] destroyed = {false};
        door.setThing(ScriptKit.stub(IDoorController.class, (m, a) -> m.getName().equals("isDestroyed") ? destroyed[0] : ScriptKit.NOTHING));
        TriggerControl doorScript = door;

        assertFalse(doorScript.isActive(condition(TargetType.DOOR_DESTROYED, ComparisonType.NONE)));
        destroyed[0] = true;
        assertTrue(doorScript.isActive(condition(TargetType.DOOR_DESTROYED, ComparisonType.NONE)));
        kit.flags.put(1, 1);
        assertTrue(doorScript.isActive(condition(TargetType.FLAG, ComparisonType.EQUAL_TO, "targetId", (short) 1, "flag", (short) 1, "value", 1)));
    }

    @Test
    void objectClaimedIsNotFollowedYet() {
        ObjectTriggerControl object = new ObjectTriggerControl(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController, 1,
                HERO, kit.playerService);
        object.setThing(ScriptKit.stub(IObjectController.class, (m, a) -> ScriptKit.NOTHING));
        TriggerControl objectScript = object;

        assertFalse(objectScript.isActive(condition(TargetType.OBJECT_CLAIMED, ComparisonType.NONE)));
        kit.flags.put(1, 1);
        assertTrue(objectScript.isActive(condition(TargetType.FLAG, ComparisonType.EQUAL_TO, "targetId", (short) 1, "flag", (short) 1, "value", 1)));
    }
}
