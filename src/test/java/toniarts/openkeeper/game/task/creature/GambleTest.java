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
package toniarts.openkeeper.game.task.creature;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.Casino;
import toniarts.openkeeper.game.component.Casino.PayOut;
import toniarts.openkeeper.game.component.CasinoBigWinner;
import toniarts.openkeeper.game.component.CasinoDisco;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.GamblingFearless;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.controller.room.CasinoController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.storage.IRoomObjectControl;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.CasinoVariableFixtures;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import toniarts.openkeeper.game.controller.CreaturesController;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Gambling in the Casino follows the rules of the original: once a second the
 * creature's mood and gold change by the pay out setting of the casino, every
 * four seconds the keeper pays or takes the casino's share, and the creature
 * may hit the jackpot and become the keeper's big winner
 */
class GambleTest {

    private static final short KEEPER = 3;
    private static final int NO_JACKPOT = 0;
    private static final int JACKPOT = Gamble.JACKPOT_NUMBER;

    private final EntityData entityData = new DefaultEntityData();
    private final EntityId casinoId = entityData.createEntity();
    private final Map<MiscType, MiscVariable> gameSettings = new EnumMap<>(MiscType.class);
    private final List<Integer> keeperPayments = new ArrayList<>();
    private final List<int[]> goldPiles = new ArrayList<>();
    private final List<EntityId> spun = new ArrayList<>();
    private int keeperGold = 5000;
    private double gameTime;
    private EntityId creatureId;
    private ICreatureController creature;

    @BeforeEach
    void setUp() {
        setting(MiscType.GAMBLING_MODIFY_CREATURE_MONEY_SMILES_PER_SECOND, 1);
        setting(MiscType.GAMBLING_MODIFY_CREATURE_MONEY_MONEY_PER_SECOND, -8);
        setting(MiscType.GAMBLING_MODIFY_CREATURE_ANGER_SMILES_PER_SECOND, -2000);
        setting(MiscType.GAMBLING_MODIFY_CREATURE_ANGER_MONEY_PER_SECOND, 100);
        setting(MiscType.GAMBLING_CREATURE_JACKPOT_CHANCE_SMILES_PER_SECOND, 5000);
        setting(MiscType.GAMBLING_CREATURE_JACKPOT_CHANCE_MONEY_PER_SECOND, 20000);
        setting(MiscType.GAMBLING_JACKPOT_BASIC_AMOUNT, 1000);
        setting(MiscType.GAMBLING_JACKPOT_PAY_TIME_LIMIT, 240);
        setting(MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY, 2000);
        setting(MiscType.GAMBLING_DELAY_BEFORE_BECOMING_FEARLESS_SECONDS, 30);

        creatureId = entityData.createEntity();
        entityData.setComponents(creatureId, new Gold(100, 400), new CreatureMood(10000, 0, 0, 10000, 0, 3000),
                new Owner(KEEPER, KEEPER), creatureComponent(300));
        creature = creature();
    }

    @ParameterizedTest
    @EnumSource(PayOut.class)
    void disabledMoodsPreserveAngerWhileCasinoGoldAndTimingContinue(PayOut mode) {
        IKwdFile kwd = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (p, m, a) -> List.of());
        CreaturesController controller = new CreaturesController(kwd, entityData, Map.of(), () -> 0, null, null, null);
        controller.setCreatureMoodsEnabled(false);
        CreatureMood frozen = entityData.getComponent(creatureId, CreatureMood.class);
        Gamble gamble = gamble(mode, NO_JACKPOT);
        gamble.executeTask(creature, 4);
        assertSame(frozen, entityData.getComponent(creatureId, CreatureMood.class));
        assertEquals(mode == PayOut.SMILES ? 104 : 68, gold());
        if (mode == PayOut.SMILES) {
            assertEquals(List.of(4), keeperPayments);
        } else {
            assertEquals(32, goldPiles.getFirst()[2]);
        }
        controller.setCreatureMoodsEnabled(true);
        gamble.executeTask(creature, 5);
        assertEquals(mode == PayOut.SMILES ? 8000 : 10100,
                entityData.getComponent(creatureId, CreatureMood.class).general);
        assertEquals(mode == PayOut.SMILES ? 105 : 60, gold());
    }

    @Test
    void creatureWithMoreGoldThanTheMoneyModeStakeMayGamble() {
        Gamble gamble = gamble(PayOut.SMILES, NO_JACKPOT);
        assertTrue(gamble.isValid(creature));

        entityData.setComponent(creatureId, new Gold(8, 400));
        assertFalse(gamble.isValid(creature));
        assertEquals(TaskType.GAMBLE, gamble.getTaskType());
    }

    @Test
    void creaturesWinGoldAndCheerUpOnceASecondWhenTheCasinoPaysInSmiles() {
        Gamble gamble = gamble(PayOut.SMILES, NO_JACKPOT);

        gamble.executeTask(creature, 0.75f);
        assertEquals(100, gold());

        gamble.executeTask(creature, 1f);
        assertEquals(101, gold());
        CreatureMood mood = entityData.getComponent(creatureId, CreatureMood.class);
        assertEquals(8000, mood.general);
        assertEquals(8000, mood.noWork);
        assertEquals(1000, mood.other);

        gamble.executeTask(creature, 2.25f);
        assertEquals(102, gold());
        mood = entityData.getComponent(creatureId, CreatureMood.class);
        assertEquals(6000, mood.general);
        assertEquals(0, mood.other);
    }

    @Test
    void theKeeperPaysTheCasinoWinningsEveryFourSecondsInSmilesMode() {
        Gamble gamble = gamble(PayOut.SMILES, NO_JACKPOT);

        gamble.executeTask(creature, 3f);
        assertTrue(keeperPayments.isEmpty());

        gamble.executeTask(creature, 4f);
        assertEquals(List.of(4), keeperPayments);
    }

    @Test
    void creatureWinningsStopAtTheGoldItCanCarry() {
        entityData.setComponent(creatureId, new Gold(400, 400));
        Gamble gamble = gamble(PayOut.SMILES, NO_JACKPOT);

        gamble.executeTask(creature, 1f);

        assertEquals(400, gold());
    }

    @Test
    void creaturesLoseGoldAndGetAngrierWhenTheCasinoPaysInMoney() {
        Gamble gamble = gamble(PayOut.MONEY, NO_JACKPOT);

        gamble.executeTask(creature, 2f);

        assertEquals(84, gold());
        CreatureMood mood = entityData.getComponent(creatureId, CreatureMood.class);
        assertEquals(10200, mood.general);
        assertEquals(10200, mood.noWork);
        assertEquals(3200, mood.other);
        assertEquals(0, mood.noFood);
    }

    @Test
    void theCasinoTakingsAreLeftOnItsCentreTileInMoneyMode() {
        Gamble gamble = gamble(PayOut.MONEY, NO_JACKPOT);

        gamble.executeTask(creature, 4f);

        assertEquals(1, goldPiles.size());
        assertEquals(6, goldPiles.get(0)[0]);
        assertEquals(6, goldPiles.get(0)[1]);
        assertEquals(32, goldPiles.get(0)[2]);
        assertEquals(2000, goldPiles.get(0)[3]);
        assertTrue(keeperPayments.isEmpty());
    }

    @Test
    void creatureStopsGamblingWhenItCanNoLongerCoverTheStake() {
        entityData.setComponent(creatureId, new Gold(20, 400));
        Gamble gamble = gamble(PayOut.MONEY, NO_JACKPOT);

        gamble.executeTask(creature, 5f);

        assertEquals(4, gold());
        assertFalse(gamble.isValid(creature));
    }

    @Test
    void theJackpotMakesTheCreatureTheKeepersBigWinner() {
        Gamble gamble = gamble(PayOut.SMILES, JACKPOT);

        gamble.executeTask(creature, 3f);

        CasinoBigWinner bigWinner = entityData.getComponent(creatureId, CasinoBigWinner.class);
        assertEquals(240, bigWinner.timeLeft);
        assertEquals(1000, bigWinner.winnings);
        assertEquals(0, bigWinner.slapCount);

        // It collects the winnings later, and stops gambling
        assertTrue(keeperPayments.isEmpty());
        assertEquals(101, gold());
        assertFalse(gamble.isValid(creature));
    }

    @Test
    void theBigWinnerWinsTheKeepersWagesWhenTheyAreMoreThanTheJackpot() {
        EntityId otherCreature = entityData.createEntity();
        entityData.setComponents(otherCreature, new Owner(KEEPER, KEEPER), creatureComponent(900));
        EntityId enemyCreature = entityData.createEntity();
        entityData.setComponents(enemyCreature, new Owner((short) 4, (short) 4), creatureComponent(5000));

        gamble(PayOut.SMILES, JACKPOT).executeTask(creature, 1f);

        assertEquals(1200, entityData.getComponent(creatureId, CasinoBigWinner.class).winnings);
    }

    @Test
    void theKeeperHasOnlyOneBigWinnerAtATime() {
        EntityId otherCreature = entityData.createEntity();
        entityData.setComponents(otherCreature, new Owner(KEEPER, KEEPER), new CasinoBigWinner(10, 1000, 0));

        gamble(PayOut.SMILES, JACKPOT).executeTask(creature, 1f);

        assertNull(entityData.getComponent(creatureId, CasinoBigWinner.class));
    }

    @Test
    void creaturesStopGamblingWhileTheCasinoIsInDiscoMode() {
        Gamble gamble = gamble(PayOut.SMILES, NO_JACKPOT);

        entityData.setComponent(casinoId, new CasinoDisco(0));

        assertFalse(gamble.isValid(creature));
    }

    @Test
    void thePayOutSettingIsKeptOnTheCasinoEntity() {
        EntityId casinoId = entityData.createEntity();
        CasinoController casino = new CasinoController(casinoId, entityData, null, new RoomInstance(new Room()), null, null);
        assertEquals(PayOut.SMILES, casino.getPayOut());

        casino.setPayOut(PayOut.MONEY);

        assertEquals(PayOut.MONEY, entityData.getComponent(casinoId, Casino.class).payOut);
        assertEquals(PayOut.MONEY, new CasinoController(casinoId, entityData, null, new RoomInstance(new Room()), null, null).getPayOut());
    }

    @Test
    void theGamblerSpinsOneOfTheWheelsOfItsRouletteTableEveryFourSeconds() {
        EntityId wheel1 = rouletteWheel(5, 5.49f);
        EntityId wheel2 = rouletteWheel(5, 4.51f);
        EntityId otherTable = rouletteWheel(7, 7.49f);
        Gamble gamble = gamble(PayOut.MONEY, NO_JACKPOT);

        gamble.executeTask(creature, 3f);
        assertFalse(isSpinning(wheel1) || isSpinning(wheel2));

        gamble.executeTask(creature, 4f);
        assertTrue(isSpinning(wheel1) ^ isSpinning(wheel2));
        assertFalse(isSpinning(otherTable));
    }

    @Test
    void fearlessForDelaySecondsAfterLeavingOnlyIfGambledFullDelay() {
        // The gold is enough for the whole test, and no jackpot
        entityData.setComponent(creatureId, new Gold(400, 400));
        Gamble gamble = gamble(PayOut.SMILES, NO_JACKPOT);

        // 29 seconds is not enough
        gamble.executeTask(creature, 29f);
        gameTime = 100;
        gamble.leaveCasino(creature);
        assertFalse(fearless().isFearless(101));

        // The last second arms it, but it is not fearless while it still gambles
        Gamble second = gamble(PayOut.SMILES, NO_JACKPOT);
        second.executeTask(creature, 1f);
        assertFalse(fearless().isFearless(150));
        assertEquals(30, fearless().secondsLeft);
        gameTime = 200;
        second.leaveCasino(creature);
        assertTrue(fearless().isFearless(229.9));
        assertFalse(fearless().isFearless(230));

        // Another full delay arms a new window, the progress of a short visit is kept
        Gamble third = gamble(PayOut.SMILES, NO_JACKPOT);
        third.executeTask(creature, 10f);
        third.leaveCasino(creature);
        assertEquals(20, fearless().secondsLeft);
        assertFalse(fearless().armed);
        Gamble fourth = gamble(PayOut.SMILES, NO_JACKPOT);
        fourth.executeTask(creature, 20f);
        assertTrue(fearless().armed);
        gameTime = 300;
        fourth.leaveCasino(creature);
        assertTrue(fearless().isFearless(329));
    }

    private GamblingFearless fearless() {
        return entityData.getComponent(creatureId, GamblingFearless.class);
    }

    @Test
    void theAlcoveBarrelsAreTheTargetOfAGamblerStandingAtThem() {
        rouletteWheel(5, 5.49f);
        assertNull(gamble(PayOut.SMILES, NO_JACKPOT).getTaskTarget());

        EntityId barrels = entityData.createEntity();
        entityData.setComponents(barrels, new ObjectComponent(CasinoController.ALCOVE_BARRELS_OBJECT_ID, null),
                new Position(0, new Vector3f(5, 1, 4.6f)));
        assertEquals(barrels, gamble(PayOut.SMILES, NO_JACKPOT).getTaskTarget());
    }

    private EntityId rouletteWheel(float x, float z) {
        EntityId wheel = entityData.createEntity();
        entityData.setComponents(wheel, new ObjectComponent(CasinoController.ROULETTE_WHEEL_OBJECT_ID, null),
                new Position(0, new Vector3f(x, 1, z)),
                new ObjectViewState(CasinoController.ROULETTE_WHEEL_OBJECT_ID, GameObject.State.NONE,
                        ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true));
        return wheel;
    }

    private boolean isSpinning(EntityId wheel) {
        return spun.contains(wheel);
    }

    private IObjectController objectController(EntityId entityId) {
        return (IObjectController) Proxy.newProxyInstance(IObjectController.class.getClassLoader(), new Class<?>[]{IObjectController.class}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "getEntityId":
                    return entityId;
                case "spin":
                    spun.add(entityId);
                    return null;
                default:
                    throw new UnsupportedOperationException(method.getName());
            }
        });
    }

    private Gamble gamble(PayOut payOut, int jackpotRoll) {
        RoomInstance roomInstance = new RoomInstance(new Room());
        for (int x = 5; x <= 7; x++) {
            for (int y = 5; y <= 7; y++) {
                roomInstance.addCoordinate(new Point(x, y));
            }
        }
        IRoomObjectControl control = (IRoomObjectControl) Proxy.newProxyInstance(IRoomObjectControl.class.getClassLoader(), new Class<?>[]{IRoomObjectControl.class}, (proxy, method, args) -> {
            if ("isFullCapacity".equals(method.getName())) {
                return false;
            }
            if ("addItem".equals(method.getName())) {
                return args[0]; // The gambler is counted in the room
            }
            throw new UnsupportedOperationException(method.getName());
        });
        IRoomController room = (IRoomController) Proxy.newProxyInstance(IRoomController.class.getClassLoader(), new Class<?>[]{IRoomController.class}, (proxy, method, args) -> {
            return switch (method.getName()) {
                case "getRoomInstance" ->
                    roomInstance;
                case "isRemoved", "isDestroyed" ->
                    false;
                case "getOwnerId" ->
                    KEEPER;
                case "getObjectControl" ->
                    control;
                case "getEntityId" ->
                    casinoId;
                default ->
                    throw new UnsupportedOperationException(method.getName());
            };
        });
        IGameWorldController gameWorldController = (IGameWorldController) Proxy.newProxyInstance(IGameWorldController.class.getClassLoader(), new Class<?>[]{IGameWorldController.class}, (proxy, method, args) -> {
            if ("substractGold".equals(method.getName())) {
                int amount = (int) args[0];
                keeperPayments.add(amount);
                int paid = Math.min(amount, keeperGold);
                keeperGold -= paid;
                return amount - paid;
            }
            throw new UnsupportedOperationException(method.getName());
        });
        IObjectsController objectsController = (IObjectsController) Proxy.newProxyInstance(IObjectsController.class.getClassLoader(), new Class<?>[]{IObjectsController.class}, (proxy, method, args) -> {
            if ("addLooseGold".equals(method.getName())) {
                goldPiles.add(new int[]{(int) args[0], (int) args[1], (int) args[2], (int) args[3]});
                return null;
            }
            throw new UnsupportedOperationException(method.getName());
        });
        IEntityPositionLookup entityPositionLookup = (IEntityPositionLookup) Proxy.newProxyInstance(IEntityPositionLookup.class.getClassLoader(), new Class<?>[]{IEntityPositionLookup.class}, (proxy, method, args) -> {
            if ("getEntityTypesInLocation".equals(method.getName())) {
                List<IObjectController> objects = new ArrayList<>();
                for (EntityId entityId : entityData.findEntities(null, Position.class)) {
                    if (args[0].equals(WorldUtils.vectorToPoint(entityData.getComponent(entityId, Position.class).position))) {
                        objects.add(objectController(entityId));
                    }
                }
                return objects;
            }
            throw new UnsupportedOperationException(method.getName());
        });
        return new Gamble(null, null, entityPositionLookup, new Point(5, 5), KEEPER, room, null, entityData, gameWorldController,
                objectsController, gameSettings, () -> gameTime, () -> payOut, fixedRandom(jackpotRoll));
    }

    private ICreatureController creature() {
        return (ICreatureController) Proxy.newProxyInstance(ICreatureController.class.getClassLoader(), new Class<?>[]{ICreatureController.class}, (proxy, method, args) -> {
            Gold gold = entityData.getComponent(creatureId, Gold.class);
            return switch (method.getName()) {
                case "getEntityId" ->
                    creatureId;
                case "getOwnerId" ->
                    KEEPER;
                case "getGold" ->
                    gold.gold;
                case "getMaxGold" ->
                    gold.maxGold;
                case "addGold" -> {
                    entityData.setComponent(creatureId, new Gold(gold.gold + (int) args[0], gold.maxGold));
                    yield null;
                }
                case "substractGold" -> {
                    entityData.setComponent(creatureId, new Gold(gold.gold - (int) args[0], gold.maxGold));
                    yield null;
                }
                default ->
                    throw new UnsupportedOperationException(method.getName());
            };
        });
    }

    private static CreatureComponent creatureComponent(int pay) {
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.pay = pay;
        return creatureComponent;
    }

    private int gold() {
        return entityData.getComponent(creatureId, Gold.class).gold;
    }

    private void setting(MiscType type, int value) {
        gameSettings.put(type, CasinoVariableFixtures.miscVariable(type, value));
    }

    private static RandomGenerator fixedRandom(int value) {
        return new RandomGenerator() {

            @Override
            public long nextLong() {
                return value;
            }

            @Override
            public int nextInt(int bound) {
                return value;
            }
        };
    }

}
