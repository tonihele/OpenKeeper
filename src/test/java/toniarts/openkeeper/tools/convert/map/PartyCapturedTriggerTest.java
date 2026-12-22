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
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Party;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.creature.CreatureController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.PartyController;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.HealthSystem;
import toniarts.openkeeper.game.trigger.TriggerControl;
import toniarts.openkeeper.game.trigger.party.PartyTriggerControl;
import toniarts.openkeeper.tools.convert.ResourceChunkReader;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.ComparisonType;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Synthetic fixtures exercise captured conditions through real creature lifecycle paths. */
class PartyCapturedTriggerTest {

    @Test
    void readsNamedPartyFromConditionPayload() throws Exception {
        var condition = new TriggerGeneric(null);
        condition.setType(TriggerGeneric.TargetType.PARTY_MEMBERS_CAPTURED);
        var data = ByteBuffer.wrap(new byte[]{3, 7, 0, 0, 2, 0, 0, 0}).order(ByteOrder.LITTLE_ENDIAN);
        assertTrue(KwdFile.readLevelCondition(condition, new ResourceChunkReader(data)));
        assertEquals(ComparisonType.EQUAL_TO, condition.getTargetValueComparison());
        assertEquals(7, condition.getUserData("partyId").intValue());
        assertEquals(2, condition.getUserData("value").intValue());
    }

    @Test
    void overlappingSpawnsCanMakeTheCountNegative() {
        try (Fixture first = new Fixture(4); Fixture second = new Fixture(4)) {
            second.instances.add(first.party);
            assertTrue(second.fires(ComparisonType.LESS_THAN, 0));
            assertTrue(second.fires(ComparisonType.EQUAL_TO, -4));
            first.knockOut(2);
            assertTrue(second.fires(ComparisonType.EQUAL_TO, -3));
        }
    }

    @Test
    void partyAndLevelTreesReadTheNamedPartyIncludingDetachedHeroesAtZero() {
        try (Fixture f = new Fixture(4); Fixture zero = new Fixture(4, true, (short) 0)) {
            f.instances.add(zero.party);
            f.definitions.put((short) 0, zero.party);
            f.knockOut(2);
            assertTrue(f.fires(f.party, (short) 0, ComparisonType.EQUAL_TO, -1));
            assertTrue(f.fires(null, (short) 0, ComparisonType.EQUAL_TO, -1));
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 1));
        }
    }

    @Test
    void followerThreeFallsBeforeLeaderOne() {
        try (Fixture f = new Fixture(4)) {
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 0));
            f.knockOut(2);
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 1), "Hero 3 loses membership");
            f.controllers.get(0).setObjectiveTargetActionPointId(17);
            f.knockOut(0);
            assertSame(f.controllers.get(3), f.party.getPartyLeader());
            assertEquals(17, f.party.getPartyLeader().getObjectiveTargetActionPointId());
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 1));
            f.data.setComponent(f.ids.get(2), new CreatureImprisoned(0, 0));
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 1));
            f.data.removeComponent(f.ids.get(2), CreatureImprisoned.class);
            f.recover(2);
            f.knockOut(3);
            assertSame(f.controllers.get(1), f.party.getPartyLeader());
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 1));
        }
    }

    @Test
    void fourSuccessiveLeaderKnockoutsRetainMembership() {
        try (Fixture f = new Fixture(4)) {
            for (int slot : new int[]{1, 4, 3, 2}) {
                f.knockOut(slot - 1);
            }
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 0));
            assertSame(f.controllers.get(1), f.party.getPartyLeader());
        }
    }

    @Test
    void zeroPartyKeepsItsLeaderAndCount() {
        try (Fixture f = new Fixture(4, true, (short) 0)) {
            f.knockOut(2);
            f.knockOut(0);
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 0));
            assertSame(f.controllers.get(0), f.party.getPartyLeader());
        }
    }

    @ParameterizedTest
    @CsvSource({
        "LESS_THAN,0,false", "LESS_THAN,1,false", "LESS_THAN,2,true",
        "LESS_OR_EQUAL_TO,0,false", "LESS_OR_EQUAL_TO,1,true", "LESS_OR_EQUAL_TO,2,true",
        "EQUAL_TO,0,false", "EQUAL_TO,1,true", "EQUAL_TO,2,false",
        "GREATER_THAN,0,true", "GREATER_THAN,1,false", "GREATER_THAN,2,false",
        "GREATER_OR_EQUAL_TO,0,true", "GREATER_OR_EQUAL_TO,1,true", "GREATER_OR_EQUAL_TO,2,false",
        "NOT_EQUAL_TO,0,true", "NOT_EQUAL_TO,1,false", "NOT_EQUAL_TO,2,true",
        "NONE,1,false"
    })
    void comparesCapturedCountAndExecutesItsChildAction(ComparisonType comparison, int value, boolean expected) {
        try (Fixture f = new Fixture()) {
            f.convert(1, (short) 3);
            assertEquals(expected, f.fires(comparison, value));
        }
    }

    @Test
    void prisonTortureAndStartingUnconsciousDoNotByThemselvesDetachMembers() {
        try (Fixture f = new Fixture()) {
            f.data.setComponent(f.ids.get(0), new CreatureImprisoned(0, 0));
            f.data.setComponent(f.ids.get(1), new CreatureTortured(0, 0, 0));
            f.data.setComponent(f.ids.get(2), new Unconscious(0));
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 0));
            assertFalse(f.fires(ComparisonType.GREATER_THAN, 0));
        }
    }

    @Test
    void ordinaryKnockoutCountsBeforeDeathAndRecoveryDoesNotRestoreMembership() {
        try (Fixture f = new Fixture()) {
            f.knockOut(1);
            assertNotNull(f.data.getComponent(f.ids.get(1), Unconscious.class));
            assertFalse(f.controllers.get(1).isDead());
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 1));
            f.recover(1);
            assertFalse(f.controllers.get(1).isIncapacitated());
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 1));
        }
    }

    @Test
    void imprisoningAKnockedOutMemberDoesNotCountItTwice() {
        try (Fixture f = new Fixture()) {
            f.knockOut(1);
            f.data.setComponent(f.ids.get(1), new CreatureImprisoned(0, 0));
            f.data.setComponent(f.ids.get(1), new Owner(Player.GOOD_PLAYER_ID, (short) 3));
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 1));
            f.data.removeComponent(f.ids.get(1), CreatureImprisoned.class);
            f.recover(1);
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 1));
        }
    }

    @Test
    void leaderKnockoutDoesNotCountAndPromotedLeadersKeepThatRole() {
        try (Fixture f = new Fixture(2)) {
            f.knockOut(0);
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 0));
            assertSame(f.controllers.get(1), f.party.getPartyLeader());
            f.knockOut(1);
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 0));
            f.recover(0);
            f.knockOut(0);
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 0));
        }
    }

    @Test
    void successiveKnockoutsPromoteLeadersWithoutAnInterveningLeaderQuery() {
        try (Fixture f = new Fixture(2)) {
            f.knockOut(0);
            f.knockOut(1);
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 0));
        }
    }

    @Test
    void successorsFollowReverseSpawnOrderAndNeverReelectFormerLeaders() {
        try (Fixture f = new Fixture(4)) {
            f.knockOut(0);
            assertSame(f.controllers.get(3), f.party.getPartyLeader());
            f.recover(0);
            f.knockOut(3);
            assertSame(f.controllers.get(2), f.party.getPartyLeader());
            f.recover(3);
            f.knockOut(2);
            assertSame(f.controllers.get(1), f.party.getPartyLeader());
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 0));
        }
    }

    @Test
    void convertedAndRecoveredOrdinaryMembersCannotBecomeSuccessors() {
        try (Fixture f = new Fixture(4)) {
            f.convert(3, (short) 3);
            f.convert(3, Player.GOOD_PLAYER_ID);
            f.knockOut(2);
            f.recover(2);
            f.knockOut(0);
            assertSame(f.controllers.get(1), f.party.getPartyLeader());
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 2));
        }
    }

    @Test
    void anUnflaggedMemberIsNotAFallbackSuccessor() {
        try (Fixture f = new Fixture(2, false)) {
            f.knockOut(0);
            assertSame(f.controllers.get(0), f.party.getPartyLeader());
            f.knockOut(1);
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 1));
        }
    }

    @Test
    void aMissingFollowerIsSkippedDuringSuccession() {
        try (Fixture f = new Fixture(3)) {
            f.data.removeEntity(f.ids.get(2));
            f.knockOut(0);
            assertSame(f.controllers.get(1), f.party.getPartyLeader());
        }
    }

    @Test
    void conversionAndReturningToHeroesFollowTheNativeCountSequence() {
        try (Fixture f = new Fixture()) {
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 0));
            f.convert(1, (short) 3);
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 1));
            f.convert(1, Player.GOOD_PLAYER_ID);
            assertEquals(Player.GOOD_PLAYER_ID, f.controllers.get(1).getOwnerId());
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 1));
            f.knockOut(2);
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 2));
            f.knockOut(0);
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 2));
        }
    }

    @ParameterizedTest
    @CsvSource({"0", "1"})
    void conversionCountsBothLeadersAndOrdinaryMembers(int member) {
        try (Fixture f = new Fixture()) {
            f.convert(member, (short) 3);
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 1));
        }
    }

    @Test
    void assigningTheSameHeroOwnerDoesNotDetachAMember() {
        try (Fixture f = new Fixture()) {
            f.convert(1, Player.GOOD_PLAYER_ID);
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 0));
        }
    }

    @Test
    void missingAndDeadMembersCountAgainstTheOriginalRoster() {
        try (Fixture f = new Fixture()) {
            f.data.removeComponent(f.ids.get(1), Health.class);
            f.data.removeEntity(f.ids.get(2));
            assertTrue(f.fires(ComparisonType.EQUAL_TO, 2));
        }
    }

    @Test
    void levelTreeCountsTheRosterWhileThePartyTreeIsDormant() {
        try (Fixture f = new Fixture(4, true, (short) 0)) {
            PartyController uncreated = new PartyController(f.roster);
            f.instances.clear();
            f.definitions.put((short) 0, uncreated);
            assertTrue(f.fires(null, (short) 0, ComparisonType.EQUAL_TO, 4));
            assertFalse(f.fires(uncreated, (short) 0, ComparisonType.EQUAL_TO, 4));
        }
    }

    @Test
    void uncreatedPartyDoesNotActivateEvenForZeroCount() {
        try (Fixture f = new Fixture()) {
            PartyController uncreated = new PartyController(f.roster);
            assertFalse(f.fires(uncreated, uncreated.getPartyId(), ComparisonType.EQUAL_TO, 0));
        }
    }

    private static final class Fixture implements AutoCloseable {
        final EntityData data = new DefaultEntityData();
        final Thing.HeroParty roster = new Thing.HeroParty();
        final PartyController party;
        final Map<Short, PartyController> definitions = new HashMap<>();
        final List<PartyController> instances = new ArrayList<>();
        final List<EntityId> ids = new ArrayList<>();
        final List<CreatureController> controllers = new ArrayList<>();
        final Creature definition = new Creature();
        final AtomicInteger flag = new AtomicInteger();
        final ICreaturesController creatures;
        final ILevelInfo level;
        final HealthSystem health;
        final Map<MiscType, Variable.MiscVariable> settings = Map.of(
                MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, variable(MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, 100),
                MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND, variable(MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND, 0),
                MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND, variable(MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND, 0));
        TriggerGeneric condition;
        TriggerAction action;

        Fixture() { this(3); }

        Fixture(int count) { this(count, true); }

        Fixture(int count, boolean followerFlags) { this(count, followerFlags, (short) 1); }

        Fixture(int count, boolean followerFlags, short partyId) {
            roster.setId(partyId);
            definition.setCreatureId((short) 7);
            definition.setFlags(EnumSet.of(Creature.CreatureFlag.GENERATE_DEAD_BODY));
            var members = new ArrayList<Thing.GoodCreature>();
            for (int i = 0; i < count; i++) {
                var member = new Thing.GoodCreature();
                member.setCreatureId((short) 7);
                member.setFlags(i == 0 ? EnumSet.of(Thing.Creature.CreatureFlag.LEADER)
                        : (followerFlags ? EnumSet.of(Thing.Creature.CreatureFlag.FOLLOWER)
                                : EnumSet.noneOf(Thing.Creature.CreatureFlag.class)));
                members.add(member);
            }
            roster.setHeroPartyMembers(members);
            party = new PartyController(roster);
            party.create();
            instances.add(party);
            definitions.put(partyId, party);
            creatures = proxy(ICreaturesController.class, (p, m, a) -> switch (m.getName()) {
                case "getParty" -> definitions.get(a[0]);
                case "getPartyInstances" -> instances;
                case "getPartyById" -> { assertEquals(party.getId(), a[0]); yield party; }
                case "createController" -> controllers.get(ids.indexOf(a[0]));
                default -> throw new UnsupportedOperationException(m.getName());
            });
            IKwdFile kwd = proxy(IKwdFile.class, (p, m, a) -> switch (m.getName()) {
                case "getCreature" -> definition;
                case "getTriggers" -> Map.of(1, condition, 2, action);
                default -> throw new UnsupportedOperationException(m.getName());
            });
            level = proxy(ILevelInfo.class, (p, m, a) -> switch (m.getName()) {
                case "getLevelData" -> kwd;
                case "getFlag" -> flag.get();
                case "setFlag" -> { flag.set((int) a[1]); yield null; }
                default -> throw new UnsupportedOperationException(m.getName());
            });
            GameEventService events = proxy(GameEventService.class, (p, m, a) -> null);
            for (Thing.GoodCreature member : members) {
                EntityId id = data.createEntity();
                ids.add(id);
                CreatureComponent component = new CreatureComponent();
                component.creatureId = 7;
                data.setComponents(id, component, new Health(100, 100), new Owner((short) 1, (short) 1),
                        new Party(party.getId()), new CreatureAi(0, CreatureState.WANDER, (short) 7));
                var controller = new CreatureController(id, data, definition, null, null, () -> 0,
                        settings, creatures, null, null, level, null, null, events);
                controllers.add(controller);
                party.addMemberInstance(member, controller);
            }
            health = new HealthSystem(data, null, settings, creatures, level, List.of(), null, () -> 0, events);
        }

        void knockOut(int index) {
            data.setComponent(ids.get(index), new Damage(100));
            health.processTick(.25f);
        }

        void recover(int index) {
            data.removeComponent(ids.get(index), Unconscious.class);
            data.setComponent(ids.get(index), new Health(100, 100));
        }

        void convert(int index, short owner) {
            // Retain a harmless requested state so AI task selection is independent of this conversion test.
            data.setComponent(ids.get(index), new CreatureAi(0, CreatureState.IDLE, (short) 7, CreatureState.WANDER));
            controllers.get(index).convertCreature(owner);
        }

        boolean fires(ComparisonType comparison, int threshold) {
            return fires(party, party.getPartyId(), comparison, threshold);
        }

        boolean fires(PartyController testedParty, short partyId, ComparisonType comparison, int threshold) {
            flag.set(0);
            condition = new TriggerGeneric(null);
            condition.setId(1);
            condition.setIdChild(2);
            condition.setRepeatTimes((short) 255);
            condition.setType(TriggerGeneric.TargetType.PARTY_MEMBERS_CAPTURED);
            condition.setTargetValueComparison(comparison);
            condition.setUserData("partyId", partyId);
            condition.setUserData("value", threshold);
            action = PartyMemberTriggerFixtures.setFlag(2, 0, 1);
            TriggerControl control = testedParty == null
                    ? new TriggerControl(null, level, () -> 0, null, creatures, null, 1)
                    : new PartyTriggerControl(null, level, () -> 0, null, creatures, 1, testedParty, null);
            control.update(.25f);
            control.update(.25f);
            return flag.get() == 1;
        }

        @Override
        public void close() {
            health.stop();
            data.close();
        }
    }

    private static Variable.MiscVariable variable(MiscType type, int value) {
        var variable = new Variable.MiscVariable();
        variable.setVariableId(type);
        variable.setValue(value);
        return variable;
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
