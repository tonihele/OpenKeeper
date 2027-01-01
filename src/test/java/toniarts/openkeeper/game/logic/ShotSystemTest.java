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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.ShotFlight;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.game.controller.IShotsController;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.DoorFixtures;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShotSystemTest {

    private static final float DELTA = 0.0001f;
    private static final short PLAYER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final short IMP_ID = 1;
    private static final short WOODEN_DOOR = 1;
    private static final short BARRICADE = 6;

    private DefaultEntityData entityData;
    private final Shot fireball = ShotFixtures.fireball();
    private final Shot raiseDead = ShotFixtures.raiseDead();
    private final Shot cyclone = ShotFixtures.cyclone();
    private final Map<Short, Shot> shotsById = Map.of(ShotFixtures.FIREBALL_ID, fireball, ShotFixtures.RAISE_DEAD_ID, raiseDead, ShotFixtures.CYCLONE_ID, cyclone,
            ShotFixtures.GAS_MISSILE_ID, ShotFixtures.gasMissile(), ShotFixtures.GRENADE_ID, ShotFixtures.grenade(),
            ShotFixtures.HAIL_STORM_ID, ShotFixtures.hailStorm(), ShotFixtures.CREATE_CREATURE_ID, ShotFixtures.createCreature(),
            ShotFixtures.GAS_MISSILE_CLOUD_ID, ShotFixtures.gasCloud(ShotFixtures.GAS_MISSILE_CLOUD_ID));
    private final Shot guidedBolt = ShotFixtures.guidedBolt();
    private final Creature imp = ShotFixtures.creature(IMP_ID, EnumSet.noneOf(Creature.CreatureFlag.class),
            EnumSet.noneOf(Creature.CreatureFlag3.class));
    private final List<EntityId> creatures = new ArrayList<>();
    private final Set<Point> solidTiles = new HashSet<>();
    private final List<EntityId[]> hits = new ArrayList<>();
    private final List<EntityId[]> damages = new ArrayList<>();
    private final List<Vector3f> turns = new ArrayList<>();
    private final List<Object[]> effects = new ArrayList<>();
    private final List<EntityId> areaDamages = new ArrayList<>();
    private final List<Object[]> childShots = new ArrayList<>();
    private final List<Object[]> bounceEvents = new ArrayList<>();
    private final List<Object[]> moments = new ArrayList<>();
    private ShotSystem shotSystem;
    private double gameTime = 0;

    @BeforeEach
    void setUp() {
        entityData = new DefaultEntityData();
        ShotFixtures.setSize(imp, 0.14f, 0.5f);
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getShotById" -> (Short) args[0] == ShotFixtures.GUIDED_BOLT_ID ? guidedBolt : shotsById.get((Short) args[0]);
            case "getGameLevel" -> ShotFixtures.gameLevel(4);
            case "getCreature" -> imp;
            case "getDoorById" -> (Integer) args[0] == BARRICADE
                    ? DoorFixtures.door(BARRICADE, 0, Door.DoorFlag.IS_BARRICADE) : DoorFixtures.door(WOODEN_DOOR, 0);
            case "getVariables" -> Map.of(MiscType.GRAVITY_CONSTANT, VariableFixtures.miscVariable(MiscType.GRAVITY_CONSTANT, 240));
            case "getObject" -> GameObjectFixtures.furniture(((Number) args[0]).shortValue(), 0.5f);
            default -> throw new UnsupportedOperationException(method.getName());
        });
        IShotsController shotsController = (IShotsController) Proxy.newProxyInstance(IShotsController.class.getClassLoader(),
                new Class<?>[]{IShotsController.class}, (proxy, method, args) -> {
                    if (method.getName().equals("hit")) {
                        hits.add(new EntityId[]{(EntityId) args[0], (EntityId) args[1]});
                        return null;
                    }
                    if (method.getName().equals("dealDamage")) {
                        damages.add(new EntityId[]{(EntityId) args[0], (EntityId) args[1]});
                        return null;
                    }
                    if (method.getName().equals("fly")) {
                        turns.add(positionOf((EntityId) args[0]).clone());
                        return null;
                    }
                    if (method.getName().equals("processAt")) {
                        moments.add(args);
                        return null;
                    }
                    if (method.getName().equals("damageArea")) {
                        areaDamages.add((EntityId) args[0]);
                        return null;
                    }
                    if (method.getName().equals("createChildShot")) {
                        childShots.add(args);
                        return null;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        IEntityPositionLookup positionLookup = (IEntityPositionLookup) Proxy.newProxyInstance(IEntityPositionLookup.class.getClassLoader(),
                new Class<?>[]{IEntityPositionLookup.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getEntitiesInLocation") && args.length == 2) {
                        return creaturesOn(new Point((Integer) args[0], (Integer) args[1]));
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        FakeMapData mapData = new FakeMapData(10, 10);
        IMapInformation<?> mapInformation = (IMapInformation<?>) Proxy.newProxyInstance(IMapInformation.class.getClassLoader(),
                new Class<?>[]{IMapInformation.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getMapData" -> mapData;
            case "isSolid" -> solidTiles.contains((Point) args[0]);
            default -> throw new UnsupportedOperationException(method.getName());
        });

        GameEventService gameEventService = (GameEventService) Proxy.newProxyInstance(GameEventService.class.getClassLoader(),
                new Class<?>[]{GameEventService.class}, (proxy, method, args) -> {
                    if (method.getName().equals("emitEffect")) {
                        effects.add(args);
                        return null;
                    }
                    if (method.getName().equals("emit") && args[0] == GameEventType.SHOT_BOUNCE) {
                        bounceEvents.add(args);
                        return null;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });

        shotSystem = new ShotSystem(entityData, kwdFile, gameEventService, shotsController, positionLookup, mapInformation, Map.of(),
                () -> gameTime);
    }

    @AfterEach
    void tearDown() {
        shotSystem.stop();
        entityData.close();
    }

    @Test
    void shotFliesItsVelocityEachTurn() {
        EntityId shot = createShot(new Vector3f(1, 1.3f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertEquals(1.9f, positionOf(shot).x, DELTA);
        assertEquals(59, entityData.getComponent(shot, ShotFlight.class).health);
    }

    @Test
    void shotHitsAnArmedEnemyTrap() {
        EntityId trap = createTrap(ENEMY_ID, new Vector3f(2, 1, 1), false);
        EntityId shot = createShot(new Vector3f(1.9f, 1.1f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertEquals(1, hits.size());
        assertEquals(trap, hits.get(0)[1]);
    }

    /**
     * Shots hit a rolling Boulder, whoever it belongs to (0x4B5800, 0x4B58E0)
     */
    @Test
    void shotHitsItsOwnersBoulder() {
        EntityId boulder = createBoulder(PLAYER_ID, new Vector3f(2, 1, 1));
        createShot(new Vector3f(1.6f, 1.1f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertEquals(1, hits.size());
        assertEquals(boulder, hits.get(0)[1]);
    }

    @Test
    void shotHitsAnEnemyBoulder() {
        EntityId boulder = createBoulder(ENEMY_ID, new Vector3f(2, 1, 1));
        createShot(new Vector3f(1.6f, 1.1f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertEquals(1, hits.size());
        assertEquals(boulder, hits.get(0)[1]);
    }

    @Test
    void raiseDeadFliesThroughABoulder() {
        createBoulder(ENEMY_ID, new Vector3f(2, 1, 1));
        createShot(ShotFixtures.RAISE_DEAD_ID, new Vector3f(1.6f, 1.1f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertTrue(hits.isEmpty());
    }

    @Test
    void shotFliesOverAHiddenTrap() {
        createTrap(ENEMY_ID, new Vector3f(2, 1, 1), true);
        EntityId shot = createShot(new Vector3f(1.9f, 1.1f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertTrue(hits.isEmpty());
        assertNotNull(positionOf(shot));
    }

    @Test
    void shotHitsAClosedEnemyDoor() {
        EntityId door = createDoor(WOODEN_DOOR, ENEMY_ID, new Vector3f(2, 1, 1), false);
        createShot(new Vector3f(1.9f, 1.1f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertEquals(1, hits.size());
        assertEquals(door, hits.get(0)[1]);
    }

    @Test
    void shotStopsAtAClosedDoorOfItsOwnSide() {
        EntityId door = createDoor(WOODEN_DOOR, PLAYER_ID, new Vector3f(2, 1, 1), false);
        createShot(new Vector3f(1.9f, 1.1f, 1), new Vector3f(0.9f, 0, 0), 0);

        // 0x4B5800 and 0x4B58E0 take a closed door whoever owns it
        shotSystem.processTick(0.25f);

        assertEquals(1, hits.size());
        assertEquals(door, hits.get(0)[1]);
    }

    @Test
    void shotFliesThroughAnOpenDoorAndABarricade() {
        createDoor(WOODEN_DOOR, ENEMY_ID, new Vector3f(2, 1, 1), true);
        createDoor(BARRICADE, ENEMY_ID, new Vector3f(5, 1, 1), false);
        EntityId throughDoor = createShot(new Vector3f(1.1f, 1.1f, 1), new Vector3f(0.9f, 0, 0), 0);
        EntityId overBarricade = createShot(new Vector3f(4.1f, 1.1f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertTrue(hits.isEmpty());
        assertTrue(damages.isEmpty());
        assertEquals(2, positionOf(throughDoor).x, DELTA);
        assertEquals(5, positionOf(overBarricade).x, DELTA);
    }

    @Test
    void shotStopsAtAShutDoorItFliesIntoAndDamagesIt() {
        EntityId door = createDoor(WOODEN_DOOR, ENEMY_ID, new Vector3f(2, 1, 1), false);
        EntityId shot = createShot(new Vector3f(1, 1.1f, 1), new Vector3f(0.9f, 0, 0), 0);

        // The door stops the move as a wall does, the shot does its damage to it and dies there (0x4B2030)
        shotSystem.processTick(0.25f);

        assertNull(positionOf(shot));
        assertEquals(1, damages.size());
        assertEquals(door, damages.get(0)[1]);
    }

    @Test
    void shotThatDoesNotDieAtSolidsStaysInFrontOfTheShutDoor() {
        fireball.getFlags().remove(Shot.ShotFlag.DIE_WHEN_HIT_SOLID);
        createDoor(WOODEN_DOOR, ENEMY_ID, new Vector3f(2, 1, 1), false);
        EntityId shot = createShot(new Vector3f(1, 1.1f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);
        shotSystem.processTick(0.25f);

        assertTrue(positionOf(shot).x < 1.5f);
        assertEquals(new Vector3f(), entityData.getComponent(shot, ShotFlight.class).velocity);
        assertEquals(1, damages.size());
    }

    @Test
    void bouncingShotDoesNoDamageToTheShutDoor() {
        fireball.getFlags().add(Shot.ShotFlag.BOUNCE);
        createDoor(WOODEN_DOOR, ENEMY_ID, new Vector3f(2, 1, 1), false);
        createShot(new Vector3f(1, 1.1f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertTrue(damages.isEmpty());
    }

    @Test
    void shotFiredInsideAShutDoorFliesOutOfIt() {
        createDoor(WOODEN_DOOR, ENEMY_ID, new Vector3f(2, 1, 1), false);
        EntityId shot = createShot(new Vector3f(2.3f, 1.1f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertEquals(3.2f, positionOf(shot).x, DELTA);
    }

    @Test
    void shotHitsAnEnemyCreatureAndDies() {
        EntityId enemy = createCreature(ENEMY_ID, new Vector3f(2, 1, 1));
        EntityId shot = createShot(new Vector3f(1.8f, 1.3f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertEquals(1, hits.size());
        assertEquals(shot, hits.get(0)[0]);
        assertEquals(enemy, hits.get(0)[1]);
        assertNull(positionOf(shot));
    }

    @Test
    void shotDoesNotStepOverACreatureHalfwayAlongItsMove() {
        EntityId enemy = createCreature(ENEMY_ID, new Vector3f(1.45f, 1, 1));
        EntityId shot = createShot(new Vector3f(1, 1.3f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);
        assertTrue(hits.isEmpty());
        assertEquals(1.45f, positionOf(shot).x, DELTA);

        shotSystem.processTick(0.25f);
        assertEquals(1, hits.size());
        assertEquals(enemy, hits.get(0)[1]);
    }

    @Test
    void hitSetsOffTheShotsHitEffectWhereTheShotIs() {
        createCreature(ENEMY_ID, new Vector3f(2, 1, 1));
        createShot(new Vector3f(1.8f, 1.3f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertEquals(1, effects.size());
        assertEquals(ShotFixtures.FIREBALL_HIT_EFFECT_ID, effects.get(0)[0]);
        assertEquals(new Vector3f(1.8f, 1.3f, 1), effects.get(0)[1]);
    }

    @Test
    void shotWithoutAWallEffectSetsOffNothingAtTheWall() {
        solidTiles.add(new Point(2, 1));
        createShot(new Vector3f(1, 1.3f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertTrue(effects.isEmpty());
    }

    @Test
    void shotFliesThroughItsOwnersCreatures() {
        createCreature(PLAYER_ID, new Vector3f(2, 1, 1));
        EntityId shot = createShot(new Vector3f(1.8f, 1.3f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertTrue(hits.isEmpty());
        assertNotNull(positionOf(shot));
    }

    @Test
    void raiseDeadHitsADeadBodyAndDies() {
        createCreature(ENEMY_ID, new Vector3f(1.5f, 1, 1));
        EntityId deadBody = createCreature(ENEMY_ID, new Vector3f(2, 1, 1));
        entityData.removeComponent(deadBody, Health.class);
        entityData.setComponent(deadBody, new Death(0));
        EntityId shot = createShot(new Vector3f(1.3f, 1.3f, 1), new Vector3f(0.5f, 0, 0), 3);
        entityData.setComponent(shot, new ShotFlight(ShotFixtures.RAISE_DEAD_ID, PLAYER_ID, null, null, 9, 0, new Vector3f(0.5f, 0, 0),
                new Vector3f(1.3f, 1.3f, 1), 3, raiseDead.getHealth()));

        // Through the living on the first turn
        shotSystem.processTick(0.25f);
        assertTrue(hits.isEmpty());

        shotSystem.processTick(0.25f);
        assertEquals(1, hits.size());
        assertEquals(deadBody, hits.get(0)[1]);
        assertNull(positionOf(shot));
    }

    @Test
    void shotAtCreaturesFliesThroughADeadBody() {
        EntityId deadBody = createCreature(ENEMY_ID, new Vector3f(2, 1, 1));
        entityData.removeComponent(deadBody, Health.class);
        entityData.setComponent(deadBody, new Death(0));
        EntityId shot = createShot(new Vector3f(1.8f, 1.3f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertTrue(hits.isEmpty());
        assertNotNull(positionOf(shot));
    }

    @Test
    void shotDiesAtAWall() {
        solidTiles.add(new Point(2, 1));
        EntityId shot = createShot(new Vector3f(1, 1.3f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertNull(positionOf(shot));
    }

    @Test
    void shotThatHitsAWallRunsItsHitSolidProcess() {
        solidTiles.add(new Point(2, 1));
        EntityId shot = createShot(new Vector3f(1, 1.3f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertEquals(1, moments.size());
        assertEquals(shot, moments.get(0)[0]);
        assertEquals(Shot.ShotProcessFlag.HIT_SOLID, moments.get(0)[1]);
        assertTrue(((Vector3f) moments.get(0)[2]).x < 2);
    }

    @Test
    void guidedShotTurnsTowardsItsTargetOnlyOnEveryEighthTurn() {
        EntityId target = createCreature(ENEMY_ID, new Vector3f(5, 1, 4));
        EntityId shot = createGuidedShot(new Vector3f(1, 1.25f, 1), new Vector3f(0.7f, 0, 0), target);

        // Turn 7, the shot flies straight
        gameTime = 7 / 4.0;
        shotSystem.processTick(0.25f);

        assertEquals(new Vector3f(1.7f, 1.25f, 1), positionOf(shot));

        // Turn 8, the shot turns to the middle of its target: 3.3 tiles east and 3 tiles south of it, at its height
        gameTime = 8 / 4.0;
        shotSystem.processTick(0.25f);

        Vector3f velocity = entityData.getComponent(shot, ShotFlight.class).velocity;
        assertEquals(0.7f, velocity.length(), DELTA);
        assertEquals(3.3f / 3, velocity.x / velocity.z, DELTA);
        assertEquals(0, velocity.y, DELTA);
        assertEquals(1.7f + velocity.x, positionOf(shot).x, DELTA);
        assertEquals(1 + velocity.z, positionOf(shot).z, DELTA);
    }

    @Test
    void guidedShotWhoseTargetIsGoneFliesOnStraight() {
        EntityId target = createCreature(ENEMY_ID, new Vector3f(5, 1, 4));
        EntityId shot = createGuidedShot(new Vector3f(1, 1.25f, 1), new Vector3f(0.7f, 0, 0), target);
        creatures.remove(target);
        entityData.removeEntity(target);

        gameTime = 8 / 4.0;
        shotSystem.processTick(0.25f);

        assertEquals(new Vector3f(1.7f, 1.25f, 1), positionOf(shot));
    }

    @Test
    void shotDiesOutOfTheSpellsRange() {
        EntityId shot = createShot(new Vector3f(1, 1.3f, 1), new Vector3f(0.9f, 0, 0), 1.5f);

        shotSystem.processTick(0.25f);
        assertNotNull(positionOf(shot));

        shotSystem.processTick(0.25f);
        shotSystem.processTick(0.25f);
        assertNull(positionOf(shot));
    }

    @Test
    void shotThatWorksEveryTurnHasItsTurnBeforeItMoves() {
        EntityId shot = createShot(new Vector3f(1, 1.3f, 1), new Vector3f(0.25f, 0, 0), 0.4f);
        entityData.setComponent(shot, new ShotFlight(ShotFixtures.CYCLONE_ID, PLAYER_ID, null, null, 3, 0, new Vector3f(0.25f, 0, 0),
                new Vector3f(1, 1.3f, 1), 0.4f, cyclone.getHealth()));

        shotSystem.processTick(0.25f);
        shotSystem.processTick(0.25f);

        assertEquals(List.of(new Vector3f(1, 1.3f, 1), new Vector3f(1.25f, 1.3f, 1)), turns);
    }

    @Test
    void shotThatWorksOnAHitHasNoTurn() {
        createShot(new Vector3f(1, 1.3f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertTrue(turns.isEmpty());
    }

    @Test
    void shotDiesWhenItsHealthRunsOut() {
        EntityId shot = createShot(new Vector3f(1, 1.3f, 1), new Vector3f(0, 0, 0), 0);
        entityData.setComponent(shot, new ShotFlight(entityData.getComponent(shot, ShotFlight.class), 2));

        shotSystem.processTick(0.25f);
        assertNotNull(positionOf(shot));

        shotSystem.processTick(0.25f);
        assertNull(positionOf(shot));
        assertTrue(childShots.isEmpty());
    }

    @Test
    void shotDamagesAroundItOnEveryTurnItLives() {
        EntityId shot = createShot(new Vector3f(1, 1.3f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);
        shotSystem.processTick(0.25f);

        assertEquals(List.of(shot, shot), areaDamages);
    }

    @Test
    void gasMissileLeavesItsCloudWhereItHitsACreature() {
        createCreature(ENEMY_ID, new Vector3f(2, 1, 1));
        EntityId shot = createShot(ShotFixtures.GAS_MISSILE_ID, new Vector3f(1.8f, 1.3f, 1), new Vector3f(0.5f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertChildShot(shot, ShotFixtures.GAS_MISSILE_CLOUD_ID, new Vector3f(1.8f, 1.3f, 1));
        assertNull(positionOf(shot));
    }

    @Test
    void gasMissileLeavesItsCloudAtAWall() {
        solidTiles.add(new Point(2, 1));
        EntityId shot = createShot(ShotFixtures.GAS_MISSILE_ID, new Vector3f(1, 1.3f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        // The last step before the wall
        assertChildShot(shot, ShotFixtures.GAS_MISSILE_CLOUD_ID, new Vector3f(1.45f, 1.3f, 1));
        assertNull(positionOf(shot));
    }

    @Test
    void grenadeExplodesWhenItsTimeRunsOut() {
        EntityId shot = createShot(ShotFixtures.GRENADE_ID, new Vector3f(1, 1, 1), new Vector3f(0.3f, 0, 0), 0);
        entityData.setComponent(shot, new ShotFlight(entityData.getComponent(shot, ShotFlight.class), 1));

        shotSystem.processTick(0.25f);

        assertChildShot(shot, ShotFixtures.GRENADE_EXPLOSION_ID, new Vector3f(1.3f, 1, 1));
        assertNull(positionOf(shot));
    }

    @Test
    void grenadeOutOfTheSpellsRangeExplodesAtTheEndOfItsTurn() {
        EntityId shot = createShot(ShotFixtures.GRENADE_ID, new Vector3f(1, 1, 1), new Vector3f(0.3f, 0, 0), 0.5f);

        shotSystem.processTick(0.25f);
        shotSystem.processTick(0.25f);
        assertTrue(childShots.isEmpty());

        shotSystem.processTick(0.25f);
        assertChildShot(shot, ShotFixtures.GRENADE_EXPLOSION_ID, new Vector3f(1.9f, 1, 1));
        assertNull(positionOf(shot));
    }

    @Test
    void grenadeFallsAndBouncesOffTheFloorLowerEachTime() {
        EntityId shot = createShot(ShotFixtures.GRENADE_ID, new Vector3f(1, 1.5f, 1), new Vector3f(0.3f, 0, 0), 0);

        // The gravity of 240 pulls it down 240/256 tiles a turn faster, it goes under the floor and bounces with
        // 2/3 of that speed
        shotSystem.processTick(0.25f);
        assertEquals(1, positionOf(shot).y, DELTA);
        assertEquals(0.625f, entityData.getComponent(shot, ShotFlight.class).velocity.y, DELTA);
        assertEquals(1, bounceEvents.size());
        assertEquals(GameEvent.ThingFlag.SHOT, bounceEvents.get(0)[1]);
        assertEquals((int) ShotFixtures.GRENADE_ID, bounceEvents.get(0)[2]);

        // On the floor it doesn't fall, it goes up, then comes down faster than it went up
        shotSystem.processTick(0.25f);
        assertEquals(1.625f, positionOf(shot).y, DELTA);
        shotSystem.processTick(0.25f);
        assertEquals(1.3125f, positionOf(shot).y, DELTA);

        // The next bounce is 2/3 of the last one, not of the speed it came down with
        shotSystem.processTick(0.25f);
        assertEquals(1, positionOf(shot).y, DELTA);
        assertEquals(0.625f * 2 / 3, entityData.getComponent(shot, ShotFlight.class).velocity.y, DELTA);
        assertEquals(2, bounceEvents.size());
        assertEquals(2.2f, positionOf(shot).x, DELTA);
    }

    @Test
    void grenadeBouncesOffAWallWithHalfItsSpeed() {
        solidTiles.add(new Point(2, 1));
        EntityId shot = createShot(ShotFixtures.GRENADE_ID, new Vector3f(1.3f, 1, 1), new Vector3f(0.3f, 0, 0), 0);

        shotSystem.processTick(0.25f);
        assertEquals(1.45f, positionOf(shot).x, DELTA);
        assertEquals(-0.15f, entityData.getComponent(shot, ShotFlight.class).velocity.x, DELTA);

        shotSystem.processTick(0.25f);
        assertEquals(1.3f, positionOf(shot).x, DELTA);
        assertTrue(bounceEvents.isEmpty());
    }

    @Test
    void grenadeTurnsOnlyTheSpeedAcrossTheWall() {
        solidTiles.add(new Point(1, 2));
        EntityId shot = createShot(ShotFixtures.GRENADE_ID, new Vector3f(1, 1, 1.35f), new Vector3f(0.2f, 0, 0.2f), 0);

        shotSystem.processTick(0.25f);

        assertEquals(new Vector3f(0.2f, 0, -0.1f), entityData.getComponent(shot, ShotFlight.class).velocity);
        assertEquals(1.1f, positionOf(shot).x, DELTA);
        assertEquals(1.45f, positionOf(shot).z, DELTA);
    }

    @Test
    void grenadeSlowedDownByAWallStopsButLivesOn() {
        solidTiles.add(new Point(2, 1));
        EntityId shot = createShot(ShotFixtures.GRENADE_ID, new Vector3f(1.499f, 1, 1), new Vector3f(0.003f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        ShotFlight flight = entityData.getComponent(shot, ShotFlight.class);
        assertEquals(0, flight.velocity.x, DELTA);
        assertEquals(15, flight.health);
        assertEquals(1.499f, positionOf(shot).x, DELTA);
    }

    @Test
    void shotThatDoesNotBounceStaysAtTheWallWithItsVelocity() {
        solidTiles.add(new Point(2, 1));
        EntityId shot = createShot(ShotFixtures.GAS_MISSILE_CLOUD_ID, new Vector3f(1, 1.3f, 1), new Vector3f(0.9f, 0, 0), 0);

        shotSystem.processTick(0.25f);

        assertEquals(new Vector3f(1, 1.3f, 1), positionOf(shot));
        assertEquals(new Vector3f(0.9f, 0, 0), entityData.getComponent(shot, ShotFlight.class).velocity);
        assertTrue(bounceEvents.isEmpty());
    }

    @Test
    void hailStormGoesOntoItsTargetAndLeavesItsStormThere() {

        // An enemy where the shot starts isn't hit, the shot hits its target
        createCreature(ENEMY_ID, new Vector3f(1, 1, 1));
        EntityId target = createCreature(ENEMY_ID, new Vector3f(4, 1, 1));
        EntityId shot = createHailStorm(target);

        shotSystem.processTick(0.25f);

        assertEquals(1, hits.size());
        assertEquals(target, hits.get(0)[1]);
        assertChildShot(shot, ShotFixtures.HAIL_STORM_CLOUD_ID, new Vector3f(4, 1, 1));
        assertNull(positionOf(shot));
    }

    @Test
    void hailStormWithoutItsTargetLeavesItsStormWhereItIs() {
        EntityId shot = createHailStorm(null);

        shotSystem.processTick(0.25f);

        assertTrue(hits.isEmpty());
        assertChildShot(shot, ShotFixtures.HAIL_STORM_CLOUD_ID, new Vector3f(1, 1.3f, 1));
        assertNull(positionOf(shot));
    }

    @Test
    void shotDoesWhatItDoesAtItsEndWhenItDies() {

        // The Create Creature a Skeleton Army shot left on its target (0x4AB180)
        EntityId shot = createShot(ShotFixtures.CREATE_CREATURE_ID, new Vector3f(4, 1, 1), new Vector3f(), 0);

        shotSystem.processTick(0.25f);

        assertEquals(List.of(new Vector3f(4, 1, 1)), turns);
        assertNull(positionOf(shot));
    }

    @Test
    void shotCastOnItsShooterHitsOnlyItsShooter() {
        createCreature(ENEMY_ID, new Vector3f(2, 1, 1));
        EntityId shooter = createCreature(ENEMY_ID, new Vector3f(2, 1, 1));
        EntityId shot = entityData.createEntity();
        entityData.setComponents(shot,
                new Position(0, new Vector3f(2, 1.3f, 1)),
                new ShotFlight(ShotFixtures.FIREBALL_ID, PLAYER_ID, shooter, shooter, 50, 0, new Vector3f(), new Vector3f(2, 1.3f, 1),
                        0, fireball.getHealth()));

        shotSystem.processTick(0.25f);

        assertEquals(1, hits.size());
        assertEquals(shooter, hits.get(0)[1]);
    }

    private EntityId createHailStorm(EntityId target) {
        EntityId shot = entityData.createEntity();
        entityData.setComponents(shot,
                new Position(0, new Vector3f(1, 1.3f, 1)),
                new ShotFlight(ShotFixtures.HAIL_STORM_ID, PLAYER_ID, null, target, 10, 2, new Vector3f(), new Vector3f(1, 1.3f, 1),
                        4, 1));
        return shot;
    }

    private void assertChildShot(EntityId shot, short shotTypeId, Vector3f position) {
        assertEquals(1, childShots.size());
        assertEquals(shot, childShots.get(0)[0]);
        assertEquals(shotTypeId, childShots.get(0)[1]);
        Vector3f childPosition = (Vector3f) childShots.get(0)[2];
        assertEquals(position.x, childPosition.x, DELTA);
        assertEquals(position.y, childPosition.y, DELTA);
        assertEquals(position.z, childPosition.z, DELTA);
    }

    private EntityId createShot(Vector3f position, Vector3f velocity, float maxRange) {
        return createShot(ShotFixtures.FIREBALL_ID, position, velocity, maxRange);
    }

    private EntityId createShot(short shotId, Vector3f position, Vector3f velocity, float maxRange) {
        EntityId shot = entityData.createEntity();
        entityData.setComponents(shot,
                new Position(0, new Vector3f(position)),
                new ShotFlight(shotId, PLAYER_ID, null, null, 50, 0, velocity, new Vector3f(position), maxRange,
                        shotsById.get(shotId).getHealth()));
        return shot;
    }

    private EntityId createGuidedShot(Vector3f position, Vector3f velocity, EntityId target) {
        EntityId shot = entityData.createEntity();
        entityData.setComponents(shot,
                new Position(0, new Vector3f(position)),
                new ShotFlight(ShotFixtures.GUIDED_BOLT_ID, PLAYER_ID, null, target, 50, 0, velocity, new Vector3f(position), 0,
                        guidedBolt.getHealth()));
        return shot;
    }

    private EntityId createCreature(short ownerId, Vector3f position) {
        EntityId creature = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = IMP_ID;
        creatureComponent.height = imp.getAttributes().getHeight();
        entityData.setComponents(creature,
                new Position(0, position),
                creatureComponent,
                new Health(100, 100),
                new Owner(ownerId, ownerId));
        creatures.add(creature);
        return creature;
    }

    private EntityId createBoulder(short ownerId, Vector3f position) {
        EntityId boulder = entityData.createEntity();
        entityData.setComponents(boulder,
                new Position(0, position),
                new ObjectComponent(ObjectsController.OBJECT_BOULDER_ID, null),
                new Health(100, 100),
                new Owner(ownerId, ownerId));
        creatures.add(boulder);
        return boulder;
    }

    private EntityId createTrap(short ownerId, Vector3f position, boolean hidden) {
        EntityId trap = entityData.createEntity();
        entityData.setComponents(trap,
                new Position(0, position),
                new TrapViewState((short) 1, false, hidden),
                new Health(100, 100),
                new Owner(ownerId, ownerId));
        creatures.add(trap);
        return trap;
    }

    private EntityId createDoor(short doorId, short ownerId, Vector3f position, boolean open) {
        EntityId door = entityData.createEntity();
        entityData.setComponents(door,
                new Position(0, position),
                new DoorComponent(doorId, false, false),
                new DoorViewState(doorId, false, false, open),
                new Health(100, 100),
                new Owner(ownerId, ownerId));
        creatures.add(door);
        return door;
    }

    private List<EntityId> creaturesOn(Point tile) {
        List<EntityId> result = new ArrayList<>();
        for (EntityId creature : creatures) {
            if (tile.equals(WorldUtils.vectorToPoint(positionOf(creature)))) {
                result.add(creature);
            }
        }
        return result;
    }

    private Vector3f positionOf(EntityId entity) {
        Position position = entityData.getComponent(entity, Position.class);
        return position != null ? position.position : null;
    }

}
