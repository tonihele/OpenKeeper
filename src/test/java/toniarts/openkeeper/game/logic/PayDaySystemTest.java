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

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CallToArms;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.CreaturePay;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.PayDayClock;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.player.PlayerStatsControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.sound.MentorType;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.PayDayFixtures;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PayDaySystemTest {

    private static final short KEEPER = Player.KEEPER1_ID;
    private static final short GOBLIN = 7;
    private static final short IMP = 1;
    private static final int WAGE = 500;
    private static final int ANGER_NO_PAY = 60;
    private static final int FIRST_PAY_DAY = 100;
    private static final int FREQUENCY = 200;
    private static final int TICKS_PER_SECOND = 4;
    private static final int CUT_OFF_TICKS = 120;
    private static final int CUT_OFF = CUT_OFF_TICKS / TICKS_PER_SECOND;
    private static final int REEVALUATION = 4;

    private final EntityData entityData = new DefaultEntityData();
    private final Map<Short, Creature> creatures = new HashMap<>();
    private final PlayerStatsControl keeperStats = new PlayerStatsControl();
    private final List<String> events = new ArrayList<>();
    private PayDaySystem payDaySystem;
    private double gameTime;

    PayDaySystemTest() {
        creatures.put(GOBLIN, PayDayFixtures.creature(GOBLIN, ANGER_NO_PAY));
        creatures.put(IMP, PayDayFixtures.creature(IMP, 0));
        payDaySystem = createPayDaySystem();
        payDaySystem.start();
    }

    private PayDaySystem createPayDaySystem() {
        return new PayDaySystem(entityData, kwdFile(), () -> gameTime,
                List.of(playerController(Player.GOOD_PLAYER_ID, new PlayerStatsControl()), playerController(KEEPER, keeperStats)),
                gameSettings(),
                (GameEventService) Proxy.newProxyInstance(GameEventService.class.getClassLoader(), new Class<?>[]{GameEventService.class},
                        (proxy, method, args) -> {
                            // Who is owed at that moment shows that the keeper is told before anybody is paid
                            events.add(args[0] + " to " + args[1] + ", owed " + entityData.findEntities(null, CreaturePay.class).size());
                            return null;
                        }));
    }

    /**
     * DK II posts message 0x2E to the keeper on the pay day tick, before the
     * wages (0x4BE1A0). Its speech is 1153.
     */
    @Test
    void theKeeperIsToldThatItIsPayDay() {
        addCreature(KEEPER, GOBLIN, WAGE, false);

        tick(0);
        tick(FIRST_PAY_DAY - 0.25);
        assertEquals(List.of(), events);

        tick(FIRST_PAY_DAY);
        assertEquals(List.of("PAY_DAY to " + KEEPER + ", owed 0"), events);
        assertEquals(List.of(new GameEventSounds.Sound("SPEECH_MENTOR", MentorType.MISC007.getId(), null)),
                GameEventSounds.getSounds(new GameEvent(GameEventType.PAY_DAY, null, 0, null, 0, null, null), kwdFile()));
        assertEquals(1153, MentorType.MISC007.getId());
    }

    @Test
    void nobodyIsOwedBeforeTheFirstPayDay() {
        EntityId goblin = addCreature(KEEPER, GOBLIN, WAGE, false);

        tick(0);
        tick(FIRST_PAY_DAY - 0.25);

        assertEquals(0, owed(goblin));
        assertEquals(0, keeperStats.getPayDays());
    }

    @Test
    void creaturesAreOwedTheirWageOnPayDay() {
        EntityId goblin = addCreature(KEEPER, GOBLIN, WAGE, false);

        tick(0);
        tick(FIRST_PAY_DAY);

        assertEquals(WAGE, owed(goblin));
        assertEquals(1, keeperStats.getPayDays());
    }

    @Test
    void payDayNowPaysOnTheNextTick() {
        EntityId goblin = addCreature(KEEPER, GOBLIN, WAGE, false);
        tick(0);

        payDaySystem.payDayNow(KEEPER);
        tick(1);

        assertEquals(WAGE, owed(goblin));
        assertEquals(1, keeperStats.getPayDays());
    }

    @Test
    void payDayNowDoesNothingBeforeThePayDayClockStarts() {
        addCreature(KEEPER, IMP, 0, true);
        tick(0);

        payDaySystem.payDayNow(KEEPER);
        tick(1);

        assertEquals(0, keeperStats.getPayDays());
    }

    @Test
    void workersDoNotStartThePayDayClock() {
        addCreature(KEEPER, IMP, 0, true);
        tick(0);
        EntityId goblin = addCreature(KEEPER, GOBLIN, WAGE, false);
        tick(50);

        tick(FIRST_PAY_DAY);
        assertEquals(0, owed(goblin));

        tick(50 + FIRST_PAY_DAY);
        assertEquals(WAGE, owed(goblin));
    }

    @Test
    void payDaysFollowAtTheFrequencyAndTheWageAddsUp() {
        EntityId goblin = addCreature(KEEPER, GOBLIN, WAGE, false);

        tick(0);
        tick(FIRST_PAY_DAY);
        tick(FIRST_PAY_DAY + FREQUENCY - 0.25);
        assertEquals(WAGE, owed(goblin));

        tick(FIRST_PAY_DAY + FREQUENCY);
        assertEquals(2 * WAGE, owed(goblin));
        assertEquals(2, keeperStats.getPayDays());
    }

    @Test
    void aCreatureThatIsNotPaidGetsAngryUntilItIs() {
        EntityId goblin = addCreature(KEEPER, GOBLIN, WAGE, false);

        tick(0);
        tick(FIRST_PAY_DAY);
        assertEquals(ANGER_NO_PAY / 4, mood(goblin).noPay);

        tick(FIRST_PAY_DAY + 0.25);
        assertEquals(2 * ANGER_NO_PAY / 4, mood(goblin).noPay);

        // The creature collects its pay
        entityData.removeComponent(goblin, CreaturePay.class);
        tick(FIRST_PAY_DAY + 0.5);
        assertEquals(0, mood(goblin).noPay);
    }

    @Test
    void aCreatureTorturingItselfDoesNotGetAngrierForNoPay() {
        EntityId mistress = addCreature(KEEPER, GOBLIN, WAGE, false);
        EntityId device = entityData.createEntity();
        entityData.setComponent(mistress, new TaskComponent(1, device, null, TaskType.TORTURE, 0, true));
        tick(0);
        tick(FIRST_PAY_DAY);
        tick(FIRST_PAY_DAY + 0.25);
        assertEquals(WAGE, entityData.getComponent(mistress, CreaturePay.class).unpaid);
        assertEquals(0, mood(mistress).noPay);

        // Whipping a victim is work like any other
        entityData.setComponent(mistress, new TaskComponent(1, addCreature(KEEPER, GOBLIN, 0, false), null, TaskType.TORTURE, 0, true));
        tick(FIRST_PAY_DAY + 0.5);
        assertEquals(ANGER_NO_PAY / 4, mood(mistress).noPay);
    }

    @Test
    void aFightingCreatureDoesNotGetAngrierForNoPay() {
        EntityId goblin = addCreature(KEEPER, GOBLIN, WAGE, false);
        tick(0);
        tick(FIRST_PAY_DAY);

        entityData.setComponent(goblin, new CreatureAi(FIRST_PAY_DAY, CreatureState.FIGHT, GOBLIN));
        tick(FIRST_PAY_DAY + 0.25);

        assertEquals(ANGER_NO_PAY / 4, mood(goblin).noPay);
    }

    @Test
    void nobodyIsOwedAWageWhileTheCallToArmsIsUp() {
        EntityId goblin = addCreature(KEEPER, GOBLIN, WAGE, false);
        EntityId banner = entityData.createEntity();
        entityData.setComponents(banner, new CallToArms(0, 0, 0, 0, CallToArms.UP), new Owner(KEEPER, KEEPER));

        tick(0);
        tick(FIRST_PAY_DAY);
        assertNull(entityData.getComponent(goblin, CreaturePay.class));
        assertEquals(1, keeperStats.getPayDays());

        // The pay day after the banner is gone pays again
        entityData.removeEntity(banner);
        tick(FIRST_PAY_DAY + FREQUENCY);
        assertEquals(WAGE, owed(goblin));
    }

    @Test
    void aNewPayDayLetsACreatureThatGaveUpTryAgain() {
        EntityId goblin = addCreature(KEEPER, GOBLIN, WAGE, false);

        tick(0);
        tick(FIRST_PAY_DAY);
        entityData.setComponent(goblin, new CreaturePay(WAGE, CreaturePay.MAX_COLLECTION_ATTEMPTS, FIRST_PAY_DAY + REEVALUATION, false));

        tick(FIRST_PAY_DAY + FREQUENCY);
        assertEquals(0, entityData.getComponent(goblin, CreaturePay.class).attempts);
    }

    @Test
    void creaturesThatJoinJustBeforePayDayWaitForTheNextOne() {
        addCreature(KEEPER, GOBLIN, WAGE, false);
        tick(0);
        EntityId newcomer = addCreature(KEEPER, GOBLIN, WAGE, false);
        tick(FIRST_PAY_DAY - CUT_OFF + 1);

        tick(FIRST_PAY_DAY);
        assertEquals(0, owed(newcomer));

        tick(FIRST_PAY_DAY + FREQUENCY);
        assertEquals(WAGE, owed(newcomer));
    }

    @Test
    void cutOffTimeIsInTicksNotSeconds() {
        addCreature(KEEPER, GOBLIN, WAGE, false);
        tick(0);

        // 40 seconds before the pay day, outside the 30 seconds (120 ticks) of the cut off
        EntityId newcomer = addCreature(KEEPER, GOBLIN, WAGE, false);
        tick(FIRST_PAY_DAY - 40);

        tick(FIRST_PAY_DAY);
        assertEquals(WAGE, owed(newcomer));
    }

    @Test
    void prisonersAreNotPaid() {
        EntityId goblin = addCreature(KEEPER, GOBLIN, WAGE, false);
        entityData.setComponents(goblin, new Owner(KEEPER, Player.GOOD_PLAYER_ID), new CreatureImprisoned(0, 0));

        tick(0);
        tick(FIRST_PAY_DAY);

        assertNull(entityData.getComponent(goblin, CreaturePay.class));
    }

    /**
     * Only a room of somebody else keeps a creature from its pay (DKII.EXE
     * 0x491A70)
     */
    @Test
    void theKeepersOwnPrisonersArePaid() {
        EntityId goblin = addCreature(KEEPER, GOBLIN, WAGE, false);
        entityData.setComponent(goblin, new CreatureImprisoned(0, 0));

        tick(0);
        tick(FIRST_PAY_DAY);

        assertEquals(WAGE, owed(goblin));
    }

    @Test
    void heroesAreNotPaid() {
        EntityId knight = addCreature(Player.GOOD_PLAYER_ID, GOBLIN, WAGE, false);

        tick(0);
        tick(FIRST_PAY_DAY);

        assertNull(entityData.getComponent(knight, CreaturePay.class));
    }

    @Test
    void theClockIsEmptyBeforeItStarts() {
        addCreature(KEEPER, IMP, 0, true);

        tick(0);

        assertEquals(new PayDayClock(0, 0, 0), payDayClock(KEEPER));
        assertEquals(0f, payDayClock(KEEPER).getTimeLeftFraction());
    }

    @Test
    void theClockCountsDownToThePayDayAndShowsItsCost() {
        addCreature(KEEPER, GOBLIN, WAGE, false);
        addCreature(KEEPER, GOBLIN, 300, false);

        tick(0);
        assertEquals(new PayDayClock(FIRST_PAY_DAY, FIRST_PAY_DAY, WAGE + 300), payDayClock(KEEPER));
        assertEquals(1f, payDayClock(KEEPER).getTimeLeftFraction());

        tick(FIRST_PAY_DAY / 4.0);
        assertEquals(0.75f, payDayClock(KEEPER).getTimeLeftFraction());
    }

    @Test
    void theClockStartsAgainOnPayDay() {
        addCreature(KEEPER, GOBLIN, WAGE, false);

        tick(0);
        tick(FIRST_PAY_DAY - 1);
        assertEquals(1, payDayClock(KEEPER).timeLeft);

        tick(FIRST_PAY_DAY);
        assertEquals(new PayDayClock(FREQUENCY, FREQUENCY, WAGE), payDayClock(KEEPER));
    }

    @Test
    void theClockOfALoadedGameGoesOn() {
        EntityId goblin = addCreature(KEEPER, GOBLIN, WAGE, false);
        tick(0);
        tick(FIRST_PAY_DAY);
        assertEquals(WAGE, owed(goblin));

        // A loaded game has a new system on the same entities
        payDaySystem = createPayDaySystem();
        payDaySystem.start();
        tick(FIRST_PAY_DAY + 50);

        assertEquals(1, entityData.findEntities(null, PayDayClock.class).size());
        assertEquals(new PayDayClock(FREQUENCY - 50, FREQUENCY, WAGE), payDayClock(KEEPER));

        tick(FIRST_PAY_DAY + FREQUENCY - 1);
        assertEquals(WAGE, owed(goblin));
        tick(FIRST_PAY_DAY + FREQUENCY);
        assertEquals(2 * WAGE, owed(goblin));
    }

    @Test
    void theCostLeavesOutWhoIsNotPaidOnTheNextPayDay() {
        addCreature(KEEPER, GOBLIN, WAGE, false);
        EntityId prisoner = addCreature(KEEPER, GOBLIN, 300, false);
        entityData.setComponents(prisoner, new Owner(KEEPER, Player.GOOD_PLAYER_ID), new CreatureImprisoned());
        addCreature(Player.GOOD_PLAYER_ID, GOBLIN, 200, false);

        tick(0);

        // Joins too close to the pay day, it is paid on the one after
        tick(FIRST_PAY_DAY - CUT_OFF + 1);
        addCreature(KEEPER, GOBLIN, 100, false);
        tick(FIRST_PAY_DAY - CUT_OFF + 2);

        assertEquals(WAGE, payDayClock(KEEPER).cost);
    }

    @Test
    void aCreatureComingLaterStartsTheClock() {
        tick(0);
        tick(30);
        assertEquals(0, payDayClock(KEEPER).timeLeft);

        // E.g. out of the portal
        addCreature(KEEPER, GOBLIN, WAGE, false);
        tick(31);

        assertEquals(new PayDayClock(FIRST_PAY_DAY, FIRST_PAY_DAY, WAGE), payDayClock(KEEPER));
    }

    @Test
    void aNeutralCreatureJoiningStartsTheClock() {
        EntityId goblin = addCreature(Player.NEUTRAL_PLAYER_ID, GOBLIN, WAGE, false);
        tick(0);
        tick(30);
        assertEquals(0, payDayClock(KEEPER).timeLeft);

        // Found on the map, it joins the keeper
        entityData.setComponent(goblin, new Owner(KEEPER, KEEPER));
        tick(31);
        assertEquals(new PayDayClock(FIRST_PAY_DAY, FIRST_PAY_DAY, WAGE), payDayClock(KEEPER));

        tick(31 + FIRST_PAY_DAY);
        assertEquals(WAGE, owed(goblin));
    }

    @Test
    void onlyTheKeepersHaveAClock() {
        assertEquals(1, entityData.getEntities(PayDayClock.class).size());

        payDaySystem.stop();
        assertEquals(0, entityData.getEntities(PayDayClock.class).size());
    }

    /**
     * DK II's gold figure blinks while the pay day is less than the cut off
     * time away, and for 10 seconds after a pay day it blinked for (0x414BC0)
     */
    @Test
    void theClockWarnsBeforeThePayDayAndTenSecondsAfterIt() {
        payDaySystem.start();
        addCreature(KEEPER, GOBLIN, WAGE, false);

        tick(0);
        assertFalse(payDayClock(KEEPER).isWarning(CUT_OFF, false), "Not at the start of the clock");
        tick(FIRST_PAY_DAY - CUT_OFF);
        assertFalse(payDayClock(KEEPER).isWarning(CUT_OFF, false));
        tick(FIRST_PAY_DAY - CUT_OFF + 1);
        assertTrue(payDayClock(KEEPER).isWarning(CUT_OFF, false));

        tick(FIRST_PAY_DAY);
        assertTrue(payDayClock(KEEPER).isWarning(CUT_OFF, true));
        assertFalse(payDayClock(KEEPER).isWarning(CUT_OFF, false), "Only when it warned before the pay day");
        tick(FIRST_PAY_DAY + 9);
        assertTrue(payDayClock(KEEPER).isWarning(CUT_OFF, true));
        tick(FIRST_PAY_DAY + 10);
        assertFalse(payDayClock(KEEPER).isWarning(CUT_OFF, true));

        assertFalse(new PayDayClock(0, 0, 0).isWarning(CUT_OFF, true), "Not before the clock starts");
    }

    private PayDayClock payDayClock(short keeperId) {
        for (var entity : entityData.getEntities(PayDayClock.class, Owner.class)) {
            if (entity.get(Owner.class).ownerId == keeperId) {
                return entity.get(PayDayClock.class);
            }
        }
        return null;
    }


    private void tick(double time) {
        gameTime = time;
        payDaySystem.processTick(0.25f);
    }

    private EntityId addCreature(short ownerId, short creatureId, int pay, boolean worker) {
        EntityId entityId = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = creatureId;
        creatureComponent.pay = pay;
        creatureComponent.worker = worker;
        entityData.setComponent(entityId, creatureComponent);
        entityData.setComponent(entityId, new Owner(ownerId, ownerId));
        entityData.setComponent(entityId, new Gold(0, 1000));
        entityData.setComponent(entityId, new CreatureMood());
        return entityId;
    }

    private int owed(EntityId entityId) {
        CreaturePay pay = entityData.getComponent(entityId, CreaturePay.class);
        return pay != null ? pay.unpaid : 0;
    }

    private CreatureMood mood(EntityId entityId) {
        return entityData.getComponent(entityId, CreatureMood.class);
    }

    private Map<MiscType, MiscVariable> gameSettings() {
        Map<MiscType, MiscVariable> settings = new EnumMap<>(MiscType.class);
        settings.put(MiscType.TIME_BEFORE_FIRST_PAY_DAY_SECONDS, PayDayFixtures.payDayVariable(MiscType.TIME_BEFORE_FIRST_PAY_DAY_SECONDS, FIRST_PAY_DAY));
        settings.put(MiscType.PAY_DAY_FREQUENCY_SECONDS, PayDayFixtures.payDayVariable(MiscType.PAY_DAY_FREQUENCY_SECONDS, FREQUENCY));
        settings.put(MiscType.PAY_DAY_CUT_OFF_TIME_SECONDS, PayDayFixtures.payDayVariable(MiscType.PAY_DAY_CUT_OFF_TIME_SECONDS, CUT_OFF_TICKS));
        return settings;
    }

    private IKwdFile kwdFile() {
        return (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> {
                    if ("getCreature".equals(method.getName())) {
                        return creatures.get((Short) args[0]);
                    }
                    if ("getGameLevel".equals(method.getName())) {
                        return PayDayFixtures.gameLevel(TICKS_PER_SECOND);
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private static IPlayerController playerController(short playerId, PlayerStatsControl statsControl) {
        Keeper keeper = new Keeper(false, playerId);
        return (IPlayerController) Proxy.newProxyInstance(IPlayerController.class.getClassLoader(), new Class<?>[]{IPlayerController.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getKeeper" ->
                keeper;
            case "getStatsControl" ->
                statsControl;
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
    }

}
