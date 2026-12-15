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
package toniarts.openkeeper.game.controller.creature;

import com.badlogic.gdx.ai.pfa.GraphPath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CastShot;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureMeleeAttack;
import toniarts.openkeeper.game.component.CreatureSpell;
import toniarts.openkeeper.game.component.CreatureSpells;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IShotsController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.tools.convert.map.CombatCreatureFixtures;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Creatures with an attack spell shoot it at targets out of melee reach, and
 * trainees shoot at the wall targets
 */
class CreatureSpellAttackTest {

    private static final short CASTER = 1;
    private static final short SPELL_ID = 7;
    private static final short KEEPER = Player.KEEPER1_ID;
    private static final short HERO = Player.GOOD_PLAYER_ID;

    private EntityData entityData;
    private Map<Short, Creature> creatures;
    private List<Object[]> shots;
    private EntityId us;
    private EntityId spellEntity;

    @BeforeEach
    void setUp() {
        entityData = new DefaultEntityData();
        creatures = new HashMap<>();
        creatures.put(CASTER, CombatCreatureFixtures.fighter(CASTER, Creature.FightStyle.SUPPORT));
        shots = new ArrayList<>();
        us = createCreature(KEEPER, new Vector3f(5, 0, 4));
        spellEntity = entityData.createEntity();
        entityData.setComponent(spellEntity, new CreatureSpell(SPELL_ID, us, 1, 5));
        entityData.setComponent(us, new CreatureSpells(List.of(spellEntity)));
    }

    @Test
    void trainingShotLeavesAndStartsTheRecharge() {
        EntityId wallTarget = entityData.createEntity();

        controller().castTrainingShot(wallTarget);

        assertEquals(1, shots.size());
        assertEquals(KEEPER, shots.get(0)[3]);
        assertEquals(wallTarget, shots.get(0)[5]);
        assertEquals(us, shots.get(0)[6]);
        assertEquals(10.0, entityData.getComponent(spellEntity, CreatureSpell.class).attactStartTime);

        // Still recharging, so nothing more leaves
        controller().castTrainingShot(wallTarget);
        assertEquals(1, shots.size());
    }

    @Test
    void creatureWithoutSpellsHasNothingToShootInTraining() {
        entityData.removeComponent(us, CreatureSpells.class);

        controller().castTrainingShot(entityData.createEntity());

        assertTrue(shots.isEmpty());
        assertFalse(controller().hasRangedAttackReady());
    }

    @Test
    void rangedAttackIsReadyOnlyAfterTheRecharge() {
        CreatureController controller = controller();
        assertTrue(controller.hasRangedAttackReady());

        controller.castTrainingShot(entityData.createEntity());

        assertFalse(controller.hasRangedAttackReady());
    }

    @Test
    void targetBeyondMeleeReachIsShotAt() {
        EntityId target = createCreature(HERO, new Vector3f(8, 0, 4));

        controller().executeAttack(target);

        CastShot shot = entityData.getComponent(us, CastShot.class);
        assertNotNull(shot);
        assertEquals(SPELL_ID, shot.creatureSpellId);
        assertEquals(target, shot.target);
        assertEquals(10.0, entityData.getComponent(spellEntity, CreatureSpell.class).attactStartTime);
    }

    @Test
    void targetBeyondEverythingIsNotShotAt() {
        EntityId target = createCreature(HERO, new Vector3f(20, 0, 4));

        controller().executeAttack(target);

        assertNull(entityData.getComponent(us, CastShot.class));
    }

    @Test
    void supportCreatureAttacksFromAsFarAsItsSpellReaches() {
        EntityId target = createCreature(HERO, new Vector3f(8, 0, 4));

        // The spell reaches 5 tiles, the melee 1.5
        assertTrue(controller().isWithinAttackDistance(target));
        assertFalse(controller().isWithinAttackDistance(createCreature(HERO, new Vector3f(20, 0, 4))));
    }

    @Test
    void creatureReachesOnlyAsFarAsTheMeleeWhileTheSpellRecharges() {
        creatures.put(CASTER, CombatCreatureFixtures.fighter(CASTER, Creature.FightStyle.BLOCKER));
        entityData.setComponent(spellEntity, new CreatureSpell(SPELL_ID, us, 1000, 5));
        entityData.setComponent(spellEntity, new CreatureSpell(entityData.getComponent(spellEntity, CreatureSpell.class), 10.0));
        EntityId target = createCreature(HERO, new Vector3f(8, 0, 4));

        assertFalse(controller().isWithinAttackDistance(target));
    }

    private EntityId createCreature(short ownerId, Vector3f position) {
        EntityId entity = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = CASTER;
        entityData.setComponents(entity, creatureComponent, new Owner(ownerId, ownerId), new Health(1000, 1000),
                new Position(0, position), new CreatureMeleeAttack(0, 100, 1, 1.5f));
        return entity;
    }

    private CreatureController controller() {
        Map<Short, Keeper> keepers = Map.of(KEEPER, new Keeper(false, KEEPER), HERO, new Keeper(false, HERO));
        IKwdFile kwdFile = stub(IKwdFile.class, (name, args) -> switch (name) {
            case "getCreature" -> creatures.get((Short) args[0]);
            case "getGameLevel" -> CreatureSleepFixtures.level(4);
            case "getCreatureSpellById" -> CombatCreatureFixtures.attackSpell();
            default -> null;
        });
        ILevelInfo levelInfo = stub(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" -> kwdFile;
            case "getPlayer" -> keepers.get((Short) args[0]);
            default -> null;
        });
        IGameTimer gameTimer = stub(IGameTimer.class, (name, args) -> "getGameTime".equals(name) ? 10.0 : null);
        IEntityPositionLookup positionLookup = stub(IEntityPositionLookup.class, (name, args) -> "getSensedEntities".equals(name) ? Set.of() : null);
        ICreaturesController creaturesController = stub(ICreaturesController.class, (name, args) -> "isValidEntity".equals(name) ? true : null);
        GraphPath<?> path = stub(GraphPath.class, (name, args) -> null);
        INavigationService navigationService = stub(INavigationService.class, (name, args) -> switch (name) {
            case "findPath" -> path;
            case "isReachable" -> true;
            default -> null;
        });
        IShotsController shotsController = stub(IShotsController.class, (name, args) -> {
            if ("createShot".equals(name)) {
                shots.add(args);
            }
            return null;
        });
        return new CreatureController(us, entityData, creatures.get(CASTER), navigationService,
                null, gameTimer, Map.of(), creaturesController, positionLookup, null, levelInfo, null, shotsController,
                stub(toniarts.openkeeper.game.event.GameEventService.class, (name, args) -> null));
    }

    @FunctionalInterface
    private interface Answer {

        Object answer(String name, Object[] args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Object result = answer.answer(method.getName(), args);
            if (result == null && method.getReturnType() == boolean.class) {
                return false;
            }
            return result;
        });
    }
}
