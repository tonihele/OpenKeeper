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

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CastShot;
import toniarts.openkeeper.game.component.CombatPitFighter;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.CreatureMeleeAttack;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Invisible;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.IShotsController;
import toniarts.openkeeper.game.controller.ShotsController;
import toniarts.openkeeper.game.controller.room.CombatPitController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.logic.ShotSystem;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.tools.convert.map.CombatPitFixtures;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.CreatureSpell.AlternativeShot;
import toniarts.openkeeper.tools.convert.map.CreatureSpell.CreatureSpellFlag;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CombatPitFightTest {

    private static final short FIGHTER = 1;
    private static final short KEEPER = Player.KEEPER1_ID;
    private static final short ENEMY = Player.KEEPER1_ID + 1;
    private static final int MAX_PIT_LEVEL = 8;
    private static final short FIREBALL_SPELL = 1;
    private static final int PIT_SPELL_DAMAGE = 300 * 25 / 128;

    private EntityData entityData;
    private Map<Short, Creature> creatures;
    private Map<MiscType, MiscVariable> gameSettings;
    private Map<EntityId, Set<EntityId>> sensed;
    private CombatPitController pitController;
    private EntityId pit;
    private IShotsController shotsController;
    private EntityId us;
    private EntityId other;
    private Shot spellShot;

    @BeforeEach
    void setUp() {
        entityData = new DefaultEntityData();
        creatures = Map.of(FIGHTER, CombatPitFixtures.pitCreature(FIGHTER));
        gameSettings = new HashMap<>();
        gameSettings.put(MiscType.COMBAT_PIT_MAX_EXPERIENCE_LEVEL, CombatPitFixtures.pitVariable(MiscType.COMBAT_PIT_MAX_EXPERIENCE_LEVEL, MAX_PIT_LEVEL));
        gameSettings.put(MiscType.COMBAT_PIT_MELEE_DAMAGE_MODIFIER_PERCENTAGE, CombatPitFixtures.pitVariable(MiscType.COMBAT_PIT_MELEE_DAMAGE_MODIFIER_PERCENTAGE, 100));
        sensed = new HashMap<>();
        pitController = buildPit();
        pit = pitController.getEntityId();
    }

    @Test
    void pitFighterGoesForAnEnemyFighterFirst() {
        EntityId us = createFighter(KEEPER, 1, 5, pit);
        createFighter(KEEPER, 1, 6, pit);
        EntityId enemy = createFighter(ENEMY, 1, 8, pit);

        assertEquals(enemy, createController(us).getAttackTarget().getEntityId());
    }

    @Test
    void pitFighterLeavesTheFightersOfTheNextPitAlone() {
        EntityId us = createFighter(KEEPER, 1, 5, pit);
        createFighter(ENEMY, 1, 12, pit);

        assertNull(createController(us).getAttackTarget());
    }

    @Test
    void pitFighterFightsItsOwnSideWhenThereIsNoEnemy() {
        EntityId us = createFighter(KEEPER, 1, 5, pit);
        EntityId friend = createFighter(KEEPER, 1, 7, pit);

        assertEquals(friend, createController(us).getAttackTarget().getEntityId());
    }

    @Test
    void invisibleEnemyIsNoTarget() {
        EntityId us = createFighter(KEEPER, 1, 5, null);
        EntityId enemy = createFighter(ENEMY, 1, 6, null);
        sensed.put(us, Set.of(enemy));
        assertEquals(enemy, createController(us).getAttackTarget().getEntityId());

        entityData.setComponent(enemy, new Invisible(30));
        assertNull(createController(us).getAttackTarget());
    }

    @Test
    void pitFighterLeavesCreaturesOutsideThePitAlone() {
        EntityId us = createFighter(KEEPER, 1, 5, pit);
        EntityId outsider = createFighter(ENEMY, 1, 6, null);
        sensed.put(us, Set.of(outsider));

        assertNull(createController(us).getAttackTarget());
    }

    @Test
    void creatureOutsideThePitLeavesPitFightersAlone() {
        EntityId us = createFighter(ENEMY, 1, 5, null);
        EntityId fighter = createFighter(KEEPER, 1, 6, pit);
        sensed.put(us, Set.of(fighter));

        assertNull(createController(us).getAttackTarget());
    }

    @Test
    void fighterAtTheTopPitLevelIsNotFought() {
        EntityId us = createFighter(KEEPER, 1, 5, pit);
        createFighter(ENEMY, MAX_PIT_LEVEL, 6, pit);

        assertNull(createController(us).getAttackTarget());
    }

    @Test
    void fighterAtTheTopPitLevelDoesNotFight() {
        EntityId us = createFighter(KEEPER, MAX_PIT_LEVEL, 5, pit);
        createFighter(ENEMY, 1, 6, pit);

        assertNull(createController(us).getAttackTarget());
    }

    @Test
    void pitFightersDealNormalDamageAndTakeAFifthOfIt() {
        EntityId us = createFighter(KEEPER, 1, 5, pit);
        EntityId other = createFighter(KEEPER, 1, 6, pit);
        faceToFace(other);

        createController(us).executeAttack(other);

        // DK II counts in 128ths, so the 20 % are 25 of 128
        assertEquals(19, entityData.getComponent(other, Damage.class).damage);
    }

    @Test
    void pitMeleeModifierIsThePercentageOfTheDamage() {
        gameSettings.put(MiscType.COMBAT_PIT_MELEE_DAMAGE_MODIFIER_PERCENTAGE, CombatPitFixtures.pitVariable(MiscType.COMBAT_PIT_MELEE_DAMAGE_MODIFIER_PERCENTAGE, 150));
        EntityId us = createFighter(KEEPER, 1, 5, pit);
        EntityId other = createFighter(KEEPER, 1, 6, pit);
        faceToFace(other);

        createController(us).executeAttack(other);

        assertEquals(29, entityData.getComponent(other, Damage.class).damage);
    }

    @Test
    void beatingTheOpponentCheersTheVictorUpOnce() {
        gameSettings.put(MiscType.MODIFY_ANGER_OF_COMBAT_PIT_VICTOR, CombatPitFixtures.pitVariable(MiscType.MODIFY_ANGER_OF_COMBAT_PIT_VICTOR, -16400));
        EntityId us = createFighter(KEEPER, 1, 5, pit);
        EntityId beaten = createFighter(ENEMY, 1, 6, pit);
        entityData.setComponents(us, new AttackTarget(beaten), new CreatureMood(0, 0, 0, 0, 0, 20000));
        entityData.setComponent(beaten, new Unconscious(10.0));

        assertNull(createController(us).getAttackTarget());
        assertEquals(3600, entityData.getComponent(us, CreatureMood.class).other);

        createController(us).getAttackTarget();
        assertEquals(3600, entityData.getComponent(us, CreatureMood.class).other);
    }

    @Test
    void opponentLeavingThePitIsNoWin() {
        EntityId us = createFighter(KEEPER, 1, 5, pit);
        EntityId gone = createFighter(ENEMY, 1, 6, null);
        entityData.setComponents(us, new AttackTarget(gone), new CreatureMood(0, 0, 0, 0, 0, 20000));
        entityData.setComponent(gone, new Unconscious(10.0));

        assertNull(createController(us).getAttackTarget());
        assertEquals(20000, entityData.getComponent(us, CreatureMood.class).other);
    }

    @Test
    void pitFightersShotHitsAFighterOfItsOwnKeeper() {
        cast(ShotFixtures.fireball(), pit);

        assertEquals(PIT_SPELL_DAMAGE, entityData.getComponent(other, Damage.class).damage);
        assertNull(entityData.getComponent(us, Damage.class));
    }

    @Test
    void shotOutsideThePitLeavesItsOwnKeepersCreaturesAlone() {
        cast(ShotFixtures.fireball(), null);

        assertNull(entityData.getComponent(other, Damage.class));
    }

    @Test
    void pitFightersBlastHurtsAllTheFightersInReachForTheirPart() {
        cast(ShotFixtures.gasMissile(), pit);

        // Also the one that fired it, a blast only spares the things of the shot's player
        assertEquals(PIT_SPELL_DAMAGE, entityData.getComponent(other, Damage.class).damage);
        assertEquals(PIT_SPELL_DAMAGE, entityData.getComponent(us, Damage.class).damage);
    }

    @Test
    void blastOutsideThePitLeavesItsOwnKeepersCreaturesAlone() {
        cast(ShotFixtures.gasMissile(), null);

        assertNull(entityData.getComponent(other, Damage.class));
        assertNull(entityData.getComponent(us, Damage.class));
    }

    @Test
    void pitFightersInstantAttackHurtsForThePitsPart() {
        cast(ShotFixtures.thunderbolt(), pit);

        assertEquals(PIT_SPELL_DAMAGE, entityData.getComponent(other, Damage.class).damage);
    }

    /**
     * One of our creatures casts a spell for 300 damage at another one, two
     * tiles away. The shot flies until it is gone or hurts the caster. What it
     * leaves where it hits is a blast of 3 tiles
     *
     * @param shot the spell's shot
     * @param pitId the Combat Pit the two fight in, {@code null} for none
     */
    private void cast(Shot shot, EntityId pitId) {
        spellShot = shot;
        Shot blast = ShotFixtures.timeShot(ShotFixtures.GAS_MISSILE_CLOUD_ID, 8, 3);
        Creature warlock = ShotFixtures.caster(FIREBALL_SPELL, 0);
        ShotFixtures.setSize(warlock, 0.5f, 0.9f);
        creatures = Map.of(FIGHTER, warlock);
        us = createFighter(KEEPER, 1, 5, pitId);
        other = createFighter(KEEPER, 1, 7, pitId);
        IKwdFile kwdFile = stub(IKwdFile.class, (name, args) -> switch (name) {
            case "getShotById" -> (short) args[0] == ShotFixtures.GAS_MISSILE_CLOUD_ID ? blast : shot;
            case "getCreature" -> warlock;
            case "getGameLevel" -> CreatureSleepFixtures.level(4);
            default -> null;
        });
        GameEventService gameEventService = stub(GameEventService.class, (name, args) -> null);
        IEntityPositionLookup positionLookup = stub(IEntityPositionLookup.class, (name, args) -> List.of(us, other).stream()
                .filter(entity -> new Point((int) args[0], (int) args[1]).equals(WorldUtils.vectorToPoint(entityData.getComponent(entity, Position.class).position)))
                .toList());
        shotsController = new ShotsController(kwdFile, entityData, gameSettings, () -> 10.0,
                stub(IGameController.class, (name, args) -> positionLookup), null, null, null, null, gameEventService);
        FakeMapData mapData = new FakeMapData(10, 10);
        ShotSystem shotSystem = new ShotSystem(entityData, kwdFile, gameEventService, shotsController, positionLookup,
                stub(IMapInformation.class, (name, args) -> name.equals("getMapData") ? mapData : null), Map.of(), () -> 10.0);

        entityData.setComponent(us, new CastShot(FIREBALL_SPELL, other, 4, 10.0));
        createController(us).releaseCastShot();
        for (int turn = 0; turn < 10 && entityData.getComponent(us, Damage.class) == null; turn++) {
            shotSystem.processTick(0.25f);
        }
        shotSystem.stop();
    }

    /**
     * Face to face, so no bonus for hitting from the side or back
     */
    private void faceToFace(EntityId entity) {
        entityData.setComponent(entity, new Position(FastMath.PI, entityData.getComponent(entity, Position.class).position));
    }

    /**
     * One room with two pits in it, the creatures fight on 4..6, 4..8 and on
     * 4..6, 12..13
     */
    private CombatPitController buildPit() {
        RoomInstance roomInstance = new RoomInstance(CombatPitFixtures.pitRoom());
        for (int x = 3; x <= 7; x++) {
            for (int y = 3; y <= 14; y++) {
                if (y != 10 || x == 3) {
                    roomInstance.addCoordinate(new Point(x, y));
                }
            }
        }
        IObjectsController objectsController = stub(IObjectsController.class,
                (name, args) -> "loadObject".equals(name) ? entityData.createEntity() : null);
        CombatPitController controller = new CombatPitController(entityData.createEntity(), entityData, null, roomInstance, objectsController, Map.of(), null);
        controller.construct();
        return controller;
    }

    private EntityId createFighter(short ownerId, int level, int z, EntityId pitId) {
        EntityId entity = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = FIGHTER;
        entityData.setComponents(entity, creatureComponent, new Owner(ownerId, ownerId), new Health(1000, 1000),
                new Position(0, new Vector3f(5, 0, z)), new CreatureMeleeAttack(0, 100, 1, 1.5f),
                new CreatureExperience(level, 0, 1000, 10, 0));
        if (pitId != null) {
            entityData.setComponent(entity, new CombatPitFighter(pitId, 20));
        }
        return entity;
    }

    private CreatureController createController(EntityId entity) {
        Map<Short, Keeper> keepers = Map.of(KEEPER, new Keeper(false, KEEPER), ENEMY, new Keeper(false, ENEMY));
        IKwdFile kwdFile = stub(IKwdFile.class, (name, args) -> switch (name) {
            case "getCreature" -> creatures.get((Short) args[0]);
            case "getGameLevel" -> CreatureSleepFixtures.level(4);
            case "getCreatureSpellById" -> ShotFixtures.creatureSpell(FIREBALL_SPELL, EnumSet.of(CreatureSpellFlag.IS_ATTACKING, CreatureSpellFlag.CAST_ON_OTHERS),
                    AlternativeShot.NONE, ShotFixtures.FIREBALL_ID, 300);
            case "getShotById" -> spellShot;
            default -> null;
        });
        ILevelInfo levelInfo = stub(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" -> kwdFile;
            case "getPlayer" -> keepers.get((Short) args[0]);
            default -> null;
        });
        IGameTimer gameTimer = stub(IGameTimer.class, (name, args) -> "getGameTime".equals(name) ? 10.0 : null);
        IEntityPositionLookup positionLookup = stub(IEntityPositionLookup.class,
                (name, args) -> "getSensedEntities".equals(name) ? sensed.getOrDefault((EntityId) args[0], Set.of()) : null);
        ICreaturesController creaturesController = stub(ICreaturesController.class, (name, args) -> switch (name) {
            case "isValidEntity" -> true;
            case "createController" -> createController((EntityId) args[0]);
            default -> null;
        });
        IMapController mapController = stub(IMapController.class,
                (name, args) -> "getRoomController".equals(name) ? pitController : null);
        INavigationService navigationService = stub(INavigationService.class, (name, args) -> switch (name) {
            case "findPath" -> new DefaultGraphPath<>();
            case "isReachable" -> true;
            default -> null;
        });

        return new CreatureController(entity, entityData, creatures.get(FIGHTER), navigationService,
                null, gameTimer, gameSettings, creaturesController, positionLookup, mapController, levelInfo, null, shotsController,
                stub(GameEventService.class, (name, args) -> null));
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
