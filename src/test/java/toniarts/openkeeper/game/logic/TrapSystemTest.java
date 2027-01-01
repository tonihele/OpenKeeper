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

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Threat;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.component.TrapFiring;
import toniarts.openkeeper.game.component.TrapTarget;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.game.component.TriggerWave;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.IShotsController;
import toniarts.openkeeper.game.controller.player.PlayerManaControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.tools.convert.map.TrapFiringFixtures;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrapSystemTest {

    private static final short KEEPER = 3;
    private static final short ENEMY = 4;
    private static final short SENTRY = 3;
    private static final short SPIKE = 10;
    private static final short FEAR = 8;
    private static final short TRIGGER = 9;
    private static final short GUARD_POST = 11;
    private static final short GAS = 1;
    private static final short MAGIC_DOOR_TRAP = 12;
    private static final short MAGIC_DOOR = 4;
    private static final short CANNON_BALL = 44;
    private static final short SPIKE_SHOT = 27;
    private static final short FEAR_SHOT = 25;
    private static final short TRIGGER_SHOT = 39;
    private static final short GAS_SHOT = 58;
    private static final short DOOR_FIREBALL = 57;
    private static final int POWERLESS_EFFECT = 315;
    private static final int IDLE_EFFECT = 110;
    private static final short IMP = 1;
    private static final short REAPER = 2;
    private static final short THIEF = 18;
    private static final Point TRAP_TILE = new Point(10, 10);

    private final EntityData entityData = new DefaultEntityData();
    private final Map<Integer, Trap> traps = new HashMap<>();
    private final Map<Short, Creature> creatures = new HashMap<>();
    private final Set<Point> walls = new HashSet<>();
    private final List<Fired> shots = new ArrayList<>();
    private final List<Object[]> flyingShots = new ArrayList<>();
    private final List<Integer> effects = new ArrayList<>();
    private final Map<Short, Shot> shotTypes = new HashMap<>();
    private final List<Launch> launches = new ArrayList<>();
    private final List<Object> firedSounds = new ArrayList<>();
    private final List<EntityId> entities = new ArrayList<>();
    private boolean shotsFly = false;
    private final Keeper keeper = new Keeper(false, KEEPER);
    private double gameTime = 0;
    private Object[] lastEffect;
    private TrapSystem trapSystem;

    private record Fired(short trapId, EntityId target) {

    }

    private record Launch(int shotId, Point tile) {
    }

    TrapSystemTest() {
        traps.put((int) SENTRY, TrapFiringFixtures.withShotOffset(TrapFiringFixtures.withManaCost(
                TrapFiringFixtures.trap(SENTRY, Trap.TriggerType.LINE_OF_SIGHT, 5, 6, CANNON_BALL), 250), 0.5f, 0.53f));
        traps.put((int) SPIKE, TrapFiringFixtures.trap(SPIKE, Trap.TriggerType.PRESSURE, 1, 4, SPIKE_SHOT));
        traps.put((int) FEAR, TrapFiringFixtures.withThreat(
                TrapFiringFixtures.trap(FEAR, Trap.TriggerType.LINE_OF_SIGHT, 3, 6, FEAR_SHOT), 600, 60));
        traps.put((int) TRIGGER, TrapFiringFixtures.trap(TRIGGER, Trap.TriggerType.TRIGGER, 1, 4, TRIGGER_SHOT));
        traps.put((int) GUARD_POST, TrapFiringFixtures.trap(GUARD_POST, Trap.TriggerType.PRESSURE, 6, 1, (short) 0));
        traps.put((int) GAS, TrapFiringFixtures.trap(GAS, Trap.TriggerType.PRESSURE, 1, 4, GAS_SHOT));
        traps.get((int) GAS).getFlags().addAll(EnumSet.of(Trap.TrapFlag.INVISIBLE, Trap.TrapFlag.REVEAL_WHEN_FIRED));
        traps.put((int) MAGIC_DOOR_TRAP, TrapFiringFixtures.withPowerlessEffect(TrapFiringFixtures.withShotData(
                TrapFiringFixtures.withManaCost(TrapFiringFixtures.trap(MAGIC_DOOR_TRAP, Trap.TriggerType.PRESSURE, 4, 8, DOOR_FIREBALL),
                        500), 150, 0), POWERLESS_EFFECT));
        creatures.put(IMP, TrapFiringFixtures.creature(IMP, Creature.CreatureFlag.IS_WORKER));
        creatures.put(REAPER, TrapFiringFixtures.creature(REAPER, Creature.CreatureFlag.IS_HORNY));
        creatures.put(THIEF, TrapFiringFixtures.creature(THIEF, Creature.CreatureFlag.REVEALS_ADJACENT_TRAPS));
        keeper.setMana(1000);
    }

    @Test
    void sentryFiresAtEnemyInSight() {
        addTrap(SENTRY, TRAP_TILE);
        EntityId enemy = addCreature(IMP, ENEMY, 13, 10);

        tick();

        assertEquals(List.of(new Fired(SENTRY, enemy)), shots);
    }

    @Test
    void aTrapMakesItsTriggerSoundWhenItFires() {
        addTrap(SENTRY, TRAP_TILE);
        addCreature(IMP, ENEMY, 13, 10);

        tick();

        assertEquals(List.of(List.of(GameEventType.TRAP_FIRED, ThingFlag.TRAP, (int) SENTRY)), firedSounds);
    }

    @Test
    void sentryKeepsItsVictimUntilAStrictlyNearerOneComes() {

        // No mana for the shot, so the sentry aims every tick without firing
        keeper.setMana(0);
        EntityId sentry = addTrap(SENTRY, TRAP_TILE);
        EntityId first = addCreature(IMP, ENEMY, 14, 10);
        tick();
        assertEquals(first, entityData.getComponent(sentry, TrapTarget.class).target);

        // Like DK II (0x4A9400), one just as near doesn't take over, though it would be found first
        EntityId second = addCreature(IMP, ENEMY, 6, 10);
        gameTime += 0.25;
        tick();
        assertEquals(first, entityData.getComponent(sentry, TrapTarget.class).target);

        // One strictly nearer does
        entityData.setComponent(second, new Position(0, new Vector3f(7, WorldUtils.FLOOR_HEIGHT, 10)));
        gameTime += 0.25;
        tick();
        assertEquals(second, entityData.getComponent(sentry, TrapTarget.class).target);
        assertTrue(shots.isEmpty());
    }

    @Test
    void sentryKeepsItsVictimThroughItsRecharge() {
        addTrap(SENTRY, TRAP_TILE);
        EntityId first = addCreature(IMP, ENEMY, 14, 10);
        tick();

        // Just as near and found first, but the sentry keeps aiming at its victim while it recharges
        addCreature(IMP, ENEMY, 6, 10);
        for (int i = 0; i < 100 && shots.size() < 2; i++) {
            gameTime += 0.25;
            tick();
        }

        assertEquals(List.of(new Fired(SENTRY, first), new Fired(SENTRY, first)), shots);
    }

    @Test
    void sentryKeepsItsVictimAtTheEdgeOfItsRange() {
        keeper.setMana(0);
        EntityId sentry = addTrap(SENTRY, TRAP_TILE);

        // A new victim has to be inside the range of 5 tiles
        EntityId enemy = addCreature(IMP, ENEMY, 15, 10);
        tick();
        assertNull(entityData.getComponent(sentry, TrapTarget.class));

        // The victim of the tick before may stand on its edge (0x4A9400)
        entityData.setComponent(enemy, new Position(0, new Vector3f(14, WorldUtils.FLOOR_HEIGHT, 10)));
        gameTime += 0.25;
        tick();
        entityData.setComponent(enemy, new Position(0, new Vector3f(15, WorldUtils.FLOOR_HEIGHT, 10)));
        gameTime += 0.25;
        tick();
        assertEquals(enemy, entityData.getComponent(sentry, TrapTarget.class).target);

        // And fires at it there
        keeper.setMana(1000);
        gameTime += 0.25;
        tick();
        assertEquals(List.of(new Fired(SENTRY, enemy)), shots);
    }

    @Test
    void sentrySendsAFlyingShotAfterTheEnemy() {
        shotsFly = true;
        EntityId sentry = addTrap(SENTRY, TRAP_TILE);
        EntityId enemy = addCreature(IMP, ENEMY, 13, 10);

        tick();

        assertTrue(shots.isEmpty());
        assertEquals(1, flyingShots.size());
        Object[] shot = flyingShots.get(0);
        assertEquals(CANNON_BALL, shot[0]);
        assertEquals(new Vector3f(10.5f, WorldUtils.FLOOR_HEIGHT + 0.53f, 10), shot[4]);
        assertEquals(enemy, shot[5]);
        assertEquals(sentry, shot[6]);
        assertEquals(0f, shot[7]);
        assertEquals(List.of(new Launch(CANNON_BALL, TRAP_TILE)), launches);
    }

    @Test
    void pressureTrapShotHitsAtOnce() {
        shotsFly = true;
        addTrap(SPIKE, TRAP_TILE);
        EntityId enemy = addCreature(IMP, ENEMY, 10, 10);

        tick();

        assertTrue(flyingShots.isEmpty());
        assertEquals(List.of(new Fired(SPIKE, enemy)), shots);
        assertEquals(List.of(new Launch(SPIKE_SHOT, TRAP_TILE)), launches);
        tick();
        assertEquals(1, launches.size(), "No second launch while recharging");
    }

    @Test
    void sentryPaysManaForTheShot() {
        addTrap(SENTRY, TRAP_TILE);
        addCreature(IMP, ENEMY, 13, 10);

        tick();

        assertEquals(750, keeper.getMana());
    }

    @Test
    void sentryDoesNotFireWithoutMana() {
        keeper.setMana(249);
        addTrap(SENTRY, TRAP_TILE);
        EntityId enemy = addCreature(IMP, ENEMY, 13, 10);

        tick();
        assertTrue(shots.isEmpty());
        assertTrue(launches.isEmpty());

        // The trap keeps trying, it didn't start to recharge
        keeper.setMana(250);
        gameTime = 0.25;
        tick();
        assertEquals(List.of(new Fired(SENTRY, enemy)), shots);
        assertEquals(List.of(new Launch(CANNON_BALL, TRAP_TILE)), launches);
    }

    @Test
    void sentryIgnoresEnemyOutOfRange() {
        addTrap(SENTRY, TRAP_TILE);
        addCreature(IMP, ENEMY, 10, 15);

        tick();

        assertTrue(shots.isEmpty());
    }

    @Test
    void sentryIgnoresOwnAndNeutralCreatures() {
        addTrap(SENTRY, TRAP_TILE);
        addCreature(IMP, KEEPER, 11, 10);
        addCreature(IMP, Player.NEUTRAL_PLAYER_ID, 12, 10);

        tick();

        assertTrue(shots.isEmpty());
    }

    @Test
    void wallBlocksTheSentrysSight() {
        addTrap(SENTRY, TRAP_TILE);
        addCreature(IMP, ENEMY, 13, 10);
        walls.add(new Point(12, 10));

        tick();

        assertTrue(shots.isEmpty());
    }

    @Test
    void sentryAimsAtTheNearestEnemy() {
        addTrap(SENTRY, TRAP_TILE);
        addCreature(IMP, ENEMY, 14, 10);
        EntityId nearest = addCreature(IMP, ENEMY, 10, 8);

        tick();

        assertEquals(List.of(new Fired(SENTRY, nearest)), shots);
    }

    @Test
    void sentryWaitsForItsRecharge() {
        addTrap(SENTRY, TRAP_TILE);
        EntityId enemy = addCreature(IMP, ENEMY, 13, 10);

        tick();
        gameTime = 5.75;
        tick();
        assertEquals(1, shots.size());

        gameTime = 6;
        tick();
        assertEquals(List.of(new Fired(SENTRY, enemy), new Fired(SENTRY, enemy)), shots);
    }

    @Test
    void trapWaitsForItsChargeTime() {
        TrapFiringFixtures.withChargeTime(traps.get((int) SENTRY), 0.5f);
        addTrap(SENTRY, TRAP_TILE);
        addCreature(IMP, ENEMY, 13, 10);

        tick();
        gameTime = 0.25;
        tick();
        assertTrue(shots.isEmpty());

        gameTime = 0.5;
        tick();
        assertEquals(1, shots.size());
    }

    @Test
    void spikeFiresWhenEnemyStepsOnIt() {
        addTrap(SPIKE, TRAP_TILE);
        EntityId enemy = addCreature(IMP, ENEMY, 10, 10);

        tick();

        assertEquals(List.of(new Fired(SPIKE, enemy)), shots);
    }

    @Test
    void spikeIgnoresEnemyNextToIt() {
        addTrap(SPIKE, TRAP_TILE);
        addCreature(IMP, ENEMY, 11, 10);

        tick();

        assertTrue(shots.isEmpty());
    }

    @Test
    void aTrapShowsItsIdleEffectAtItsTopEveryFewSeconds() {
        TrapFiringFixtures.withIdleEffect(traps.get((int) SPIKE), IDLE_EFFECT, 2, 0.5f);
        EntityId trap = addTrap(SPIKE, TRAP_TILE);

        // The time counts from the placing, and the delay has to be over
        assertEquals(List.of(2.25, 4.5), idleEffectTimes(4.5));
        assertEquals(entityData.getComponent(trap, Position.class).position.add(0, 0.5f, 0), lastEffect[1]);
    }

    @Test
    void onlyTheOwnerSeesTheIdleEffectOfAHiddenTrap() {
        TrapFiringFixtures.withIdleEffect(traps.get((int) GAS), IDLE_EFFECT, 2, 0.75f);
        addHiddenTrap(GAS, TRAP_TILE);

        assertEquals(List.of(2.25), idleEffectTimes(3));
        assertEquals(KEEPER, lastEffect[3]);
    }

    @Test
    void aBlueprintShowsNoIdleEffect() {
        TrapFiringFixtures.withIdleEffect(traps.get((int) SPIKE), IDLE_EFFECT, 2, 0.5f);
        EntityId trap = addTrap(SPIKE, TRAP_TILE);
        entityData.setComponent(trap, new TrapViewState(SPIKE, true));

        assertTrue(idleEffectTimes(5).isEmpty());

        // It is overdue once the trap is built
        entityData.setComponent(trap, new TrapViewState(SPIKE, false));
        gameTime += 0.25;
        tick();
        assertEquals(List.of(IDLE_EFFECT), effects);
    }

    private List<Double> idleEffectTimes(double endTime) {
        List<Double> times = new ArrayList<>();
        for (gameTime = 0; gameTime <= endTime; gameTime += 0.25) {
            int shown = effects.size();
            tick();
            if (effects.size() > shown) {
                times.add(gameTime);
            }
        }
        return times;
    }

    @Test
    void blueprintNeverFires() {
        EntityId trap = addTrap(SPIKE, TRAP_TILE);
        entityData.setComponent(trap, new TrapViewState(SPIKE, true));
        addCreature(IMP, ENEMY, 10, 10);

        tick();

        assertTrue(shots.isEmpty());
        assertTrue(launches.isEmpty());
    }

    @Test
    void creaturesThatCanNotSetOffTrapsAreIgnored() {
        addTrap(SPIKE, TRAP_TILE);
        EntityId unconscious = addCreature(IMP, ENEMY, 10, 10);
        entityData.setComponent(unconscious, new Unconscious(0));
        EntityId inHand = addCreature(IMP, ENEMY, 10, 10);
        entityData.setComponent(inHand, new InHand());

        // The data flag OpenKeeper calls IS_HORNY, only the Horned Reaper has it
        addCreature(REAPER, ENEMY, 10, 10);

        tick();

        assertTrue(shots.isEmpty());
    }

    @Test
    void sentryIgnoresPrisonersAndTortureVictims() {
        addTrap(SENTRY, TRAP_TILE);
        EntityId prisoner = addCreature(IMP, ENEMY, 12, 10);
        entityData.setComponent(prisoner, new CreatureImprisoned(0, 0));
        EntityId tortured = addCreature(IMP, ENEMY, 11, 10);
        entityData.setComponent(tortured, new CreatureTortured(0, 0, 0));

        tick();

        assertTrue(shots.isEmpty());
    }

    @Test
    void fearTrapThreatensOnlyAfterItFires() {
        EntityId trap = addTrap(FEAR, TRAP_TILE);

        tick();
        assertNull(entityData.getComponent(trap, Threat.class));

        addCreature(IMP, ENEMY, 12, 10);
        gameTime = 1;
        tick();
        assertEquals(600, entityData.getComponent(trap, Threat.class).threat);
    }

    @Test
    void threatLastsItsDurationFromTheLastShot() {
        EntityId trap = addTrap(FEAR, TRAP_TILE);
        EntityId enemy = addCreature(IMP, ENEMY, 12, 10);

        tick();

        // Fires again after the recharge, which renews the threat
        gameTime = 6;
        tick();
        entityData.removeComponent(enemy, Position.class);
        gameTime = 65.75;
        tick();
        assertEquals(600, entityData.getComponent(trap, Threat.class).threat);

        gameTime = 66;
        tick();
        assertNull(entityData.getComponent(trap, Threat.class));
    }

    @Test
    void trapsWithoutThreatMakeNone() {
        EntityId trap = addTrap(SENTRY, TRAP_TILE);
        addCreature(IMP, ENEMY, 13, 10);

        tick();

        assertNull(entityData.getComponent(trap, Threat.class));
    }

    @Test
    void trapNextToTriggerTrapLeavesTheTriggeringToIt() {
        addTrap(TRIGGER, TRAP_TILE);
        addTrap(SPIKE, new Point(11, 10));
        addCreature(IMP, ENEMY, 11, 10);

        tick();

        assertTrue(shots.isEmpty());
    }

    @Test
    void trapDiagonalToTriggerTrapStillTriggersItself() {
        addTrap(TRIGGER, TRAP_TILE);
        addTrap(SPIKE, new Point(11, 11));
        EntityId enemy = addCreature(IMP, ENEMY, 11, 11);

        tick();

        assertEquals(List.of(new Fired(SPIKE, enemy)), shots);
    }

    @Test
    void triggerTrapSetsOffTrapsAsItsWaveReachesThem() {
        addTrap(TRIGGER, TRAP_TILE);
        addTrap(SPIKE, new Point(11, 10));
        addTrap(SPIKE, new Point(10, 9));
        walls.add(new Point(10, 9));
        EntityId enemy = addCreature(IMP, ENEMY, 10, 10);

        tick();
        assertEquals(List.of(new Fired(TRIGGER, enemy)), shots);

        gameTime = 0.75;
        tick();
        assertEquals(1, shots.size());

        // The trap that sees the victim aims at it, the one behind the wall just fires
        gameTime = 1;
        tick();
        assertEquals(List.of(new Fired(TRIGGER, enemy), new Fired(SPIKE, enemy), new Fired(SPIKE, null)), shots);
    }

    @Test
    void triggerWaveEndsAtOneTile() {
        addTrap(TRIGGER, TRAP_TILE);
        addTrap(SPIKE, new Point(11, 11));
        addTrap(SPIKE, new Point(12, 10));
        EntityId enemy = addCreature(IMP, ENEMY, 10, 10);

        tick();
        entityData.removeComponent(enemy, Position.class);
        for (gameTime = 0.25; gameTime <= 5; gameTime += 0.25) {
            tick();
        }

        assertEquals(List.of(new Fired(TRIGGER, enemy)), shots);
        assertTrue(entityData.getEntities(TriggerWave.class).isEmpty());
    }

    @Test
    void triggerWaveIsKeptInTheEntityData() {
        addTrap(TRIGGER, TRAP_TILE);
        addTrap(SPIKE, new Point(11, 10));
        EntityId enemy = addCreature(IMP, ENEMY, 10, 10);

        tick();
        assertEquals(1, entityData.getEntities(TriggerWave.class).size());

        // A loaded game starts with a new system on the same entities
        trapSystem = null;
        gameTime = 2;
        tick();

        assertEquals(List.of(new Fired(TRIGGER, enemy), new Fired(SPIKE, enemy)), shots);
    }

    @Test
    void triggerTrapLeavesOtherKeepersAndRechargingTrapsAlone() {
        addTrap(TRIGGER, TRAP_TILE);
        EntityId enemyTrap = addTrap(SPIKE, new Point(11, 10));
        entityData.setComponent(enemyTrap, new Owner(ENEMY, ENEMY));
        EntityId rechargingTrap = addTrap(SPIKE, new Point(9, 10));
        entityData.setComponent(rechargingTrap, new TrapFiring(10, TrapFiring.NOT_CHARGING, 0));
        EntityId enemy = addCreature(IMP, ENEMY, 10, 10);

        tick();
        entityData.removeComponent(enemy, Position.class);
        for (gameTime = 0.25; gameTime <= 5; gameTime += 0.25) {
            tick();
        }

        assertEquals(List.of(TRIGGER), shots.stream().map(Fired::trapId).toList());
    }

    @Test
    void trapWithoutShotNeverFires() {
        EntityId guardPost = addTrap(GUARD_POST, TRAP_TILE);
        addCreature(IMP, ENEMY, 10, 10);

        tick();

        assertTrue(shots.isEmpty());
        assertNull(entityData.getComponent(guardPost, TrapFiring.class));
    }

    @Test
    void hiddenTrapShowsItselfWhenItFires() {
        EntityId trap = addHiddenTrap(GAS, TRAP_TILE);
        addCreature(IMP, ENEMY, 10, 10);

        tick();

        assertFalse(entityData.getComponent(trap, TrapViewState.class).hidden);
    }

    @Test
    void hiddenTrapStaysHiddenUntilItFires() {
        EntityId trap = addHiddenTrap(GAS, TRAP_TILE);
        addCreature(IMP, ENEMY, 11, 10);

        tick();

        assertTrue(entityData.getComponent(trap, TrapViewState.class).hidden);
    }

    @Test
    void trapThatIsNotRevealedWhenFiredStaysHidden() {
        EntityId trap = addHiddenTrap(SPIKE, TRAP_TILE);
        addCreature(IMP, ENEMY, 10, 10);

        tick();

        assertEquals(1, shots.size());
        assertTrue(entityData.getComponent(trap, TrapViewState.class).hidden);
    }

    @Test
    void creatureThatRevealsTrapsRevealsTheEnemyTrapsAroundIt() {
        EntityId diagonal = addHiddenTrap(SPIKE, TRAP_TILE);
        EntityId below = addHiddenTrap(SPIKE, new Point(10, 12));
        EntityId twoTilesAway = addHiddenTrap(SPIKE, new Point(9, 13));
        addCreature(THIEF, ENEMY, 11, 11);

        tick();

        assertFalse(entityData.getComponent(diagonal, TrapViewState.class).hidden);
        assertFalse(entityData.getComponent(below, TrapViewState.class).hidden);
        assertTrue(entityData.getComponent(twoTilesAway, TrapViewState.class).hidden);
    }

    @Test
    void ownAndOrdinaryCreaturesRevealNoTraps() {
        EntityId trap = addHiddenTrap(SPIKE, TRAP_TILE);
        addCreature(THIEF, KEEPER, 11, 10);
        addCreature(IMP, ENEMY, 10, 11);

        tick();

        assertTrue(entityData.getComponent(trap, TrapViewState.class).hidden);
    }

    @Test
    void magicDoorFiresAtEnemyAroundIt() {
        shotsFly = true;
        EntityId door = addMagicDoor(false);
        EntityId enemy = addCreature(IMP, ENEMY, 12, 11);

        tick();

        assertEquals(1, flyingShots.size());
        Object[] shot = flyingShots.get(0);
        assertEquals(DOOR_FIREBALL, shot[0]);
        assertEquals(150, shot[1]);
        assertEquals(KEEPER, shot[3]);
        assertEquals(new Vector3f(10, WorldUtils.FLOOR_HEIGHT + 0.5f, 10), shot[4]);
        assertEquals(enemy, shot[5]);
        assertEquals(door, shot[6]);
        assertEquals(500, keeper.getMana());
        assertEquals(List.of(new Launch(DOOR_FIREBALL, TRAP_TILE)), launches);
    }

    @Test
    void openMagicDoorDoesNotFire() {
        shotsFly = true;
        addMagicDoor(true);
        addCreature(IMP, ENEMY, 12, 10);

        tick();

        assertTrue(flyingShots.isEmpty());
        assertEquals(1000, keeper.getMana());
    }

    @Test
    void magicDoorFiresOnlyAtTheTilesAroundItInLine() {
        shotsFly = true;
        addMagicDoor(false);
        addCreature(IMP, ENEMY, 13, 10);
        addCreature(IMP, ENEMY, 10, 12);
        walls.add(new Point(10, 11));

        tick();

        assertTrue(flyingShots.isEmpty());
    }

    @Test
    void magicDoorWaitsForItsRecharge() {
        shotsFly = true;
        addMagicDoor(false);
        addCreature(IMP, ENEMY, 11, 10);

        tick();
        gameTime = 7.75;
        tick();
        assertEquals(1, flyingShots.size());

        gameTime = 8;
        tick();
        assertEquals(2, flyingShots.size());
        assertEquals(0, keeper.getMana());
    }

    @Test
    void magicDoorDoesNotFireWithoutMana() {
        shotsFly = true;
        keeper.setMana(499);
        addMagicDoor(false);
        addCreature(IMP, ENEMY, 11, 10);

        tick();
        assertTrue(flyingShots.isEmpty());
        assertTrue(launches.isEmpty());

        // DK II shows the trap's powerless effect instead (0x4A55F0)
        assertEquals(List.of(POWERLESS_EFFECT), effects);

        // The door keeps trying, it didn't start to recharge
        keeper.setMana(500);
        gameTime = 0.25;
        tick();
        assertEquals(1, flyingShots.size());
        assertEquals(List.of(POWERLESS_EFFECT), effects);
        assertEquals(List.of(new Launch(DOOR_FIREBALL, TRAP_TILE)), launches);

        // With the sound of the door's trap
        assertEquals(List.of(List.of(GameEventType.TRAP_FIRED, ThingFlag.TRAP, (int) MAGIC_DOOR_TRAP)), firedSounds);
    }

    @Test
    void magicDoorDoesNotAnnounceAShotThatWasNotCreated() {
        shotsFly = false;
        addMagicDoor(false);
        addCreature(IMP, ENEMY, 11, 10);
        tick();
        assertTrue(launches.isEmpty());
    }

    @Test
    void trapShotThatHitsAtOnceShowsItsCreationEffect() {
        shotTypes.put(SPIKE_SHOT, TrapFiringFixtures.withCreationEffect(TrapFiringFixtures.shot(SPIKE_SHOT, Shot.ProcessType.NONE, null), 119));
        addTrap(SPIKE, TRAP_TILE);
        addCreature(IMP, ENEMY, 10, 10);

        tick();
        tick();

        assertEquals(1, shots.size());
        assertEquals(List.of(119), effects);
    }

    @Test
    void lightningTrapLeavesTheCreationEffectToTheBolt() {
        shotTypes.put(SPIKE_SHOT, TrapFiringFixtures.withCreationEffect(TrapFiringFixtures.shot(SPIKE_SHOT, Shot.ProcessType.LIGHTNING, null), 283));
        addTrap(SPIKE, TRAP_TILE);
        addCreature(IMP, ENEMY, 10, 10);

        tick();

        assertEquals(1, shots.size());
        assertTrue(effects.isEmpty());
    }

    /** DK II turns a tracking trap by 256 of 2048 angle units per tick, at 4 ticks a second: 180° a second */
    private static final float QUARTER_SECOND_TURN = FastMath.QUARTER_PI;

    /** DK II turns an idle one by 10 of 2048 units per tick */
    private static final float QUARTER_SECOND_IDLE_TURN = 10 * FastMath.TWO_PI / 2048;

    private static final float ANGLE_DELTA = 1e-4f;

    @Test
    void sentryTurnsGraduallyTowardsItsVictim() {
        EntityId sentry = addTrackingSentry();
        addCreature(IMP, ENEMY, 13, 10);

        tick();
        assertEquals(QUARTER_SECOND_TURN, rotation(sentry), ANGLE_DELTA);
        tickAt(0.25);
        assertEquals(FastMath.HALF_PI, rotation(sentry), ANGLE_DELTA);
        tickAt(0.5);
        assertEquals(FastMath.HALF_PI, rotation(sentry), ANGLE_DELTA);
    }

    @Test
    void sentryTurnsTheShortWayAcrossTheBackOfTheCircle() {
        EntityId sentry = addTrackingSentry();
        turnTo(sentry, 2.5f);
        addCreature(IMP, ENEMY, TRAP_TILE.x + 3 * FastMath.sin(-2.5f), TRAP_TILE.y + 3 * FastMath.cos(-2.5f));

        tick();
        assertEquals(2.5f + QUARTER_SECOND_TURN - FastMath.TWO_PI, rotation(sentry), ANGLE_DELTA);
        tickAt(0.25);
        assertEquals(-2.5f, rotation(sentry), ANGLE_DELTA);
    }

    @Test
    void sentryAimsTwoTilesBeyondItsRangeWithoutFiring() {
        EntityId sentry = addTrackingSentry();
        addCreature(IMP, ENEMY, 16, 10);

        tick();

        assertEquals(QUARTER_SECOND_TURN, rotation(sentry), ANGLE_DELTA);
        assertTrue(shots.isEmpty());
        assertNull(entityData.getComponent(sentry, TrapTarget.class));
    }

    @Test
    void idleSentryTurnsSlowly() {
        EntityId sentry = addTrackingSentry();
        addCreature(IMP, ENEMY, 17, 10);

        tick();
        assertEquals(-QUARTER_SECOND_IDLE_TURN, rotation(sentry), ANGLE_DELTA);
        tickAt(0.25);
        assertEquals(-2 * QUARTER_SECOND_IDLE_TURN, rotation(sentry), ANGLE_DELTA);
    }

    @Test
    void sentryThatLosesItsVictimTurnsOnSlowlyFromThere() {
        EntityId sentry = addTrackingSentry();
        EntityId enemy = addCreature(IMP, ENEMY, 13, 10);
        tick();

        entityData.removeEntity(enemy);
        tickAt(0.25);

        assertEquals(QUARTER_SECOND_TURN - QUARTER_SECOND_IDLE_TURN, rotation(sentry), ANGLE_DELTA);
    }

    @Test
    void sentryTurnsAsFarInTheSameGameTimeWhateverTheTickLength() {
        EntityId sentry = addTrackingSentry();
        addCreature(IMP, ENEMY, 10, 7);

        for (int i = 0; i < 4; i++) {
            gameTime = i * 0.0625;
            tick(0.0625f);
        }

        assertEquals(QUARTER_SECOND_TURN, Math.abs(rotation(sentry)), ANGLE_DELTA);
    }

    @Test
    void trapThatDoesNotTrackKeepsItsDirection() {
        EntityId sentry = addTrap(SENTRY, TRAP_TILE);
        addCreature(IMP, ENEMY, 13, 10);

        tick();
        tickAt(0.25);

        assertEquals(0, rotation(sentry));
    }

    @Test
    void blueprintAndMagicDoorDoNotTurn() {
        EntityId sentry = addTrackingSentry();
        entityData.setComponent(sentry, new TrapViewState(SENTRY, true));
        traps.get((int) MAGIC_DOOR_TRAP).getFlags().add(Trap.TrapFlag.TRACK_NEAREST_TARGET);
        EntityId door = addMagicDoor(false);
        addCreature(IMP, ENEMY, 11, 10);

        tick();

        assertEquals(0, rotation(sentry));
        assertEquals(0, rotation(door));
    }

    private EntityId addTrackingSentry() {
        traps.get((int) SENTRY).getFlags().add(Trap.TrapFlag.TRACK_NEAREST_TARGET);
        return addTrap(SENTRY, TRAP_TILE);
    }

    private void turnTo(EntityId trap, float rotation) {
        Position position = entityData.getComponent(trap, Position.class);
        entityData.setComponent(trap, new Position(rotation, position.position));
    }

    private float rotation(EntityId entityId) {
        return entityData.getComponent(entityId, Position.class).rotation;
    }

    private void tickAt(double time) {
        gameTime = time;
        tick();
    }

    private void tick() {
        tick(0.25f);
    }

    private void tick(float tpf) {
        if (trapSystem == null) {
            trapSystem = new TrapSystem(entityData, kwdFile(), () -> gameTime, positionLookup(), playerControllers(),
                    shotsController(), (GameEventService) Proxy.newProxyInstance(GameEventService.class.getClassLoader(),
                            new Class<?>[]{GameEventService.class}, (proxy, method, args) -> {
                                if (method.getName().startsWith("emitEffect")) {
                                    lastEffect = args;
                                    effects.add((int) args[0]);
                                } else if (method.getName().equals("emit") && args[0] == GameEventType.SHOT_LAUNCH) {
                                    assertEquals(ThingFlag.SHOT, args[1]);
                                    launches.add(new Launch((int) args[2], WorldUtils.vectorToPoint((Vector3f) args[3])));
                                } else if (method.getName().equals("emit") && args[0] == GameEventType.TRAP_FIRED) {
                                    firedSounds.add(List.of(args[0], args[1], args[2]));
                                } else {
                                    throw new UnsupportedOperationException(method.getName());
                                }
                                return null;
                            }));
        }
        trapSystem.processTick(tpf);
    }

    private EntityId addTrap(short trapId, Point tile) {
        EntityId entityId = entityData.createEntity();
        entities.add(entityId);
        entityData.setComponent(entityId, new TrapComponent(trapId));
        entityData.setComponent(entityId, new TrapViewState(trapId, false));
        entityData.setComponent(entityId, new Owner(KEEPER, KEEPER));
        entityData.setComponent(entityId, new Health(1000, 1000));
        Vector3f position = WorldUtils.pointToVector3f(tile);
        position.y = WorldUtils.FLOOR_HEIGHT;
        entityData.setComponent(entityId, new Position(0, position));
        return entityId;
    }

    private EntityId addMagicDoor(boolean open) {
        EntityId entityId = entityData.createEntity();
        entities.add(entityId);
        Vector3f position = WorldUtils.pointToVector3f(TRAP_TILE);
        position.y = WorldUtils.FLOOR_HEIGHT;
        entityData.setComponents(entityId, new DoorComponent(MAGIC_DOOR, false, false),
                new DoorViewState(MAGIC_DOOR, false, false, open), new TrapComponent(MAGIC_DOOR_TRAP),
                new Owner(KEEPER, KEEPER), new Health(12000, 12000), new Position(0, position));
        return entityId;
    }

    private EntityId addHiddenTrap(short trapId, Point tile) {
        EntityId entityId = addTrap(trapId, tile);
        entityData.setComponent(entityId, new TrapViewState(trapId, false, true));
        return entityId;
    }

    private EntityId addCreature(short creatureId, short ownerId, float x, float y) {
        EntityId entityId = entityData.createEntity();
        entities.add(entityId);
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = creatureId;
        entityData.setComponent(entityId, creatureComponent);
        entityData.setComponent(entityId, new Owner(ownerId, ownerId));
        entityData.setComponent(entityId, new Health(100, 100));
        entityData.setComponent(entityId, new Position(0, new Vector3f(x, WorldUtils.FLOOR_HEIGHT, y)));
        return entityId;
    }

    /**
     * The real line of sight is the position system's, here a wall anywhere
     * between the two tiles blocks it
     */
    private boolean hasLineOfSight(Vector3f from, Vector3f to) {
        Point start = WorldUtils.vectorToPoint(from);
        Point end = WorldUtils.vectorToPoint(to);
        for (Point wall : walls) {
            if (wall.x >= Math.min(start.x, end.x) && wall.x <= Math.max(start.x, end.x)
                    && wall.y >= Math.min(start.y, end.y) && wall.y <= Math.max(start.y, end.y)) {
                return false;
            }
        }
        return true;
    }

    private IEntityPositionLookup positionLookup() {
        return (IEntityPositionLookup) Proxy.newProxyInstance(IEntityPositionLookup.class.getClassLoader(),
                new Class<?>[]{IEntityPositionLookup.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getEntitiesInLocation")) {
                        Point tile = args.length == 2 ? new Point((Integer) args[0], (Integer) args[1]) : (Point) args[0];
                        return entitiesOn(tile);
                    }
                    if (method.getName().equals("hasLineOfSight")) {
                        return hasLineOfSight((Vector3f) args[0], (Vector3f) args[1]);
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private List<EntityId> entitiesOn(Point tile) {
        List<EntityId> result = new ArrayList<>();
        for (EntityId entityId : entities) {
            Position position = entityData.getComponent(entityId, Position.class);
            if (position != null && tile.equals(WorldUtils.vectorToPoint(position.position))) {
                result.add(entityId);
            }
        }
        return result;
    }

    private IShotsController shotsController() {
        return (IShotsController) Proxy.newProxyInstance(IShotsController.class.getClassLoader(),
                new Class<?>[]{IShotsController.class}, (proxy, method, args) -> {
                    if (method.getName().equals("fireShot")) {
                        if (shotsFly) {
                            flyingShots.add(args);
                        }
                        return shotsFly;
                    }
                    if (method.getName().equals("createShot")) {

                        // The shots that hit at once, every trap here has a shot of its own
                        Trap trap = traps.values().stream().filter(t -> t.getShotTypeId() == (Short) args[0]).findFirst().orElseThrow();
                        shots.add(new Fired(trap.getTrapId(), (EntityId) args[5]));
                        return null;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private Map<Short, IPlayerController> playerControllers() {
        PlayerManaControl manaControl = new PlayerManaControl(keeper, Map.of(Variable.MiscVariable.MiscType.MAXIMUM_MANA_THRESHOLD,
                TrapFiringFixtures.miscVariable(Variable.MiscVariable.MiscType.MAXIMUM_MANA_THRESHOLD, 200000)));
        IPlayerController playerController = (IPlayerController) Proxy.newProxyInstance(IPlayerController.class.getClassLoader(),
                new Class<?>[]{IPlayerController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getKeeper" ->
                keeper;
            case "getManaControl" ->
                manaControl;
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        return Map.of(KEEPER, playerController);
    }

    private IKwdFile kwdFile() {
        return (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getTrapById" ->
                traps.get((Integer) args[0]);
            case "getCreature" ->
                creatures.get((Short) args[0]);
            case "getShotById" ->
                shotTypes.getOrDefault((Short) args[0], TrapFiringFixtures.shot((Short) args[0], Shot.ProcessType.NONE, null));
            case "getVariables" ->
                Map.of(Variable.MiscVariable.MiscType.TRIGGER_TRAP_TRIGGER_SPEED_TILES_PER_SECOND,
                        TrapFiringFixtures.miscVariable(Variable.MiscVariable.MiscType.TRIGGER_TRAP_TRIGGER_SPEED_TILES_PER_SECOND, 4096));
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
    }

}
