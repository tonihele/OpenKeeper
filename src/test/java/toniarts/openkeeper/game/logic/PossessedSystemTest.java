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

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.PossessedMovement;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.player.PlayerManaControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.TrapFiringFixtures;
import toniarts.openkeeper.tools.convert.map.Variable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The possessed attack handling of the possessed system
 */
class PossessedSystemTest {

    private final EntityData entityData = new DefaultEntityData();

    private int swings;
    private int releases;
    private final List<String> possessions = new ArrayList<>();
    private double gameTime;

    private <T> T stub(Class<T> type, Function<String, Object> answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (proxy, method, args) -> answer.apply(method.getName())));
    }

    private PossessedSystem system(Runnable onSwing) {
        return system(onSwing, List.of());
    }

    private PossessedSystem system(Runnable onSwing, Collection<IPlayerController> players) {
        ICreatureController controller = stub(ICreatureController.class, name -> {
            if ("setPossession".equals(name)) {
                releases++;
            }
            if ("executePossessedAttack".equals(name)) {
                swings++;
                onSwing.run();
            }
            return null;
        });
        ICreaturesController creatures = stub(ICreaturesController.class, name -> controller);
        IGameController game = (IGameController) Proxy.newProxyInstance(IGameController.class.getClassLoader(),
                new Class<?>[] {IGameController.class}, (proxy, method, args) -> {
                    if ("setPossession".equals(method.getName())) {
                        possessions.add(args[0] + "/" + args[1]);
                    }
                    if ("getGameTimer".equals(method.getName())) {
                        return stub(IGameTimer.class, name -> gameTime);
                    }
                    return null;
                });
        return new PossessedSystem(players, entityData, game, creatures);
    }

    private EntityId possessed(boolean attackHeld, double attackPressTime) {
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new Possessed(0, 0, attackHeld, attackPressTime), new Owner((short) 2, (short) 2));
        return creature;
    }

    @Test
    void releasedAttackIsRemovedAfterItsSwing() {
        EntityId creature = possessed(false, 1);

        system(() -> { }).processTick(0.1f);

        assertEquals(1, swings);
        assertFalse(entityData.getComponent(creature, Possessed.class).isAttackPending());
    }

    @Test
    void heldAttackIsKept() {
        EntityId creature = possessed(true, 1);

        system(() -> { }).processTick(0.1f);

        assertEquals(1, swings);
        assertTrue(entityData.getComponent(creature, Possessed.class).attackHeld);
    }

    @Test
    void frozenCreatureDoesNotSwingAndItsHeldInputIsDropped() {
        EntityId creature = possessed(true, 1);
        entityData.setComponent(creature, new Frozen(0, 5));

        system(() -> { }).processTick(0.1f);

        assertEquals(0, swings);
        assertFalse(entityData.getComponent(creature, Possessed.class).isAttackPending());
    }

    @Test
    void frozenCreatureQuickClickDoesNotSwingAfterThaw() {
        EntityId creature = possessed(false, 1);
        entityData.setComponent(creature, new Frozen(0, 5));
        PossessedSystem system = system(() -> { });

        system.processTick(0.1f);
        entityData.removeComponent(creature, Frozen.class);
        system.processTick(0.1f);
        system.processTick(0.1f);

        assertEquals(0, swings);
    }

    @Test
    void heldButtonDuringFreezeNeedsANewPressAfterThaw() {
        EntityId creature = possessed(true, 1);
        entityData.setComponent(creature, new Frozen(0, 5));
        PossessedSystem system = system(() -> { });
        system.processTick(0.1f);
        entityData.removeComponent(creature, Frozen.class);

        system.processTick(0.1f);
        assertEquals(0, swings);

        entityData.setComponent(creature, new Possessed(0, 0, true, 2));
        system.processTick(0.1f);
        assertEquals(1, swings);
    }

    @Test
    void attackPressedBeforeFreezingDoesNotSwingFrozenButNormalAfterThawWithNewPress() {
        EntityId creature = possessed(false, 1);
        PossessedSystem system = system(() -> { });
        entityData.setComponent(creature, new Frozen(0, 5));
        system.processTick(0.1f);
        entityData.removeComponent(creature, Frozen.class);
        entityData.setComponent(creature, new Possessed(0, 0, false, 3));

        system.processTick(0.1f);

        assertEquals(1, swings);
    }

    @Test
    void quickClickDuringSwingInSameTickIsKept() {
        EntityId creature = possessed(false, 1);

        // A press and release written in the same game tick get the same press time
        system(() -> entityData.setComponent(creature, new Possessed(0, 0, false, 1))).processTick(0.1f);

        assertTrue(entityData.getComponent(creature, Possessed.class).isAttackPending());
    }

    @Test
    void newPressDuringSwingIsKept() {
        EntityId creature = possessed(false, 1);

        // The session thread writes a new press while the swing is processed
        system(() -> entityData.setComponent(creature, new Possessed(0, 0, true, 2))).processTick(0.1f);

        Possessed attack = entityData.getComponent(creature, Possessed.class);
        assertTrue(attack.attackHeld);
        assertEquals(2, attack.attackPressTime);
    }

    @Test
    void creatureAlreadyPossessedWhenTheSystemStartsIsReportedToTheGame() {
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new Possessed(0, 0), new Owner((short) 2, (short) 2),
                new PossessedMovement(new Vector2f(1, 0), 0, 0, 1));
        PossessedSystem system = system(() -> { });

        // The clients aren't listening before the game starts
        assertTrue(possessions.isEmpty());

        system.start();

        assertEquals(List.of(creature + "/2"), possessions);
        assertNull(entityData.getComponent(creature, PossessedMovement.class), "Nobody moves the creature yet");
    }

    @Test
    void newlyPossessedCreatureIsReportedAndItsEndToo() {
        PossessedSystem system = system(() -> { });
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new Possessed(0, 0), new Owner((short) 2, (short) 2));

        system.processTick(0.1f);

        assertEquals(List.of(creature + "/2"), possessions);

        entityData.removeComponent(creature, Possessed.class);
        system.processTick(0.1f);

        assertEquals(List.of(creature + "/2", "null/2"), possessions);
    }

    @Test
    void possessionEndsWhenTheOwnerCannotPayTheManaAfterASecond() {
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new Possessed(10, 0), new Owner((short) 2, (short) 2));
        PossessedSystem system = system(() -> { });

        gameTime = 0.5;
        system.processTick(0.5f);

        assertEquals(0, releases);

        gameTime = 1;
        system.processTick(0.5f);

        assertEquals(1, releases);
    }

    @Test
    void theManaIsCheckedByTheGameTimeInALoadedGame() {
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new Possessed(10, 1000), new Owner((short) 2, (short) 2));
        PossessedSystem system = system(() -> { });
        system.start();

        gameTime = 1000.5;
        system.processTick(0.25f);

        assertEquals(0, releases);

        gameTime = 1001;
        system.processTick(0.25f);

        assertEquals(1, releases);
    }

    @Test
    void possessionGoesOnWhileTheOwnerCanPayTheMana() {
        Keeper keeper = new Keeper(false, (short) 2);
        keeper.setMana(1000);
        PlayerManaControl manaControl = new PlayerManaControl(keeper, Map.of(Variable.MiscVariable.MiscType.MAXIMUM_MANA_THRESHOLD,
                TrapFiringFixtures.miscVariable(Variable.MiscVariable.MiscType.MAXIMUM_MANA_THRESHOLD, 200000)));
        IPlayerController owner = stub(IPlayerController.class, name -> switch (name) {
            case "getKeeper" ->
                keeper;
            case "getManaControl" ->
                manaControl;
            default ->
                null;
        });
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new Possessed(10, 0, true, 5), new Owner((short) 2, (short) 2));
        PossessedSystem system = system(() -> { }, List.of(owner));

        gameTime = 1;
        system.processTick(0.5f);

        assertEquals(0, releases);

        // The check is made again a second later, the attack that was held stays
        Possessed possessed = entityData.getComponent(creature, Possessed.class);
        assertEquals(1, possessed.manaCheckTime);
        assertTrue(possessed.attackHeld);
        assertEquals(5, possessed.attackPressTime);
    }
}
