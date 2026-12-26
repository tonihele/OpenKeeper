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
package toniarts.openkeeper.game.controller;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Senses;
import toniarts.openkeeper.game.component.Threat;
import toniarts.openkeeper.game.controller.creature.ThreatSource;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.logic.DecaySystem;
import toniarts.openkeeper.game.logic.GameLogicManager;
import toniarts.openkeeper.game.logic.IGameLogicUpdatable;
import toniarts.openkeeper.game.logic.PositionSystem;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.TrapFiringFixtures;
import toniarts.openkeeper.utils.Point;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A shot's threat is there when the creatures look for what scares them, with
 * the systems in the order of the game's logic loop: decay, the game time and
 * the position lookup, the creatures, the traps and shots.
 */
class ShotScareTest {

    private static final short GAS_CLOUD_ID = 58;
    private static final short PLAYER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final int TICKS_PER_SECOND = 4;
    private static final int MAP_SIZE = 8;

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final Map<Point, IMapTileInformation> tiles = new HashMap<>();
    private final GameTimeController gameTimer = new GameTimeController();
    private final Shot gasCloud = TrapFiringFixtures.shot(GAS_CLOUD_ID, Shot.ProcessType.GAS, Shot.DamageType.RANGE_FROM_ORIGIN, 300);
    private final List<Integer> threatsSeen = new ArrayList<>();
    private final EntityId creature = entityData.createEntity();
    private final PositionSystem positionSystem;
    private final ShotsController shotsController;
    private final GameLogicManager gameLoop;
    private boolean trapFires;

    ShotScareTest() {
        entityData.setComponents(creature, new Owner(ENEMY_ID, ENEMY_ID), new Position(0, new Vector3f(3.5f, 1, 3)),
                new Senses(4, 4), new CreatureComponent());

        Terrain floor = TerrainFixtures.terrain((short) 1, TerrainFixtures.flags(), 0, 0, 0, (short) 0);
        IMapDataInformation<?> mapData = stub(IMapDataInformation.class, Map.of(
                "getWidth", args -> MAP_SIZE,
                "getHeight", args -> MAP_SIZE,
                "getTile", args -> args.length == 1 ? getTile((Point) args[0]) : getTile(new Point((int) args[0], (int) args[1]))));
        IMapController mapController = stub(IMapController.class, Map.of("getMapData", args -> mapData, "getTerrain", args -> floor,
                "isSolid", args -> false));
        positionSystem = new PositionSystem(mapController, entityData, null, null, null);
        IKwdFile kwdFile = stub(IKwdFile.class, Map.of("getShotById", args -> gasCloud,
                "getGameLevel", args -> ShotFixtures.gameLevel(TICKS_PER_SECOND)));
        shotsController = new ShotsController(kwdFile, entityData, null, gameTimer,
                stub(IGameController.class, Map.of("getEntityLookupService", args -> positionSystem)), mapController,
                stub(ILevelInfo.class, Map.of("getPlayer", args -> new Keeper(false, (short) args[0]))), null, null, null);

        gameLoop = new GameLogicManager(new DecaySystem(entityData), gameTimer, positionSystem,
                system(() -> threatsSeen.add(getThreatSeen())),
                system(() -> {
                    if (trapFires) {
                        fire();
                        trapFires = false;
                    }
                }));
    }

    @Test
    void trapShotScaresOnTheNextTickOnly() {
        trapFires = true;

        tick(4);

        assertEquals(List.of(0, 300, 0, 0), threatsSeen);
    }

    @Test
    void keeperSpellScaresOnTheTickItIsCastOnly() {
        tick(1);
        gameLoop.enqueueAction(this::fire);

        tick(3);

        assertEquals(List.of(0, 300, 0, 0), threatsSeen);
    }

    private void fire() {
        shotsController.createShot(GAS_CLOUD_ID, 0, 1, PLAYER_ID, new Vector3f(3, 1, 3), null, null);
    }

    private void tick(int times) {
        for (int i = 0; i < times; i++) {
            gameLoop.processTick(1f / TICKS_PER_SECOND);
        }
    }

    /**
     * The threat the creature's AI finds, like CreatureController does
     */
    private int getThreatSeen() {
        return positionSystem.getSensedEntities(creature).stream()
                .filter(entity -> entityData.getComponent(entity, Threat.class) != null && ThreatSource.isThreateningUs(entityData, entity, creature))
                .mapToInt(entity -> entityData.getComponent(entity, Threat.class).threat)
                .sum();
    }

    private IMapTileInformation getTile(Point point) {
        if (point.x < 0 || point.y < 0 || point.x >= MAP_SIZE || point.y >= MAP_SIZE) {
            return null;
        }
        return tiles.computeIfAbsent(point, p -> stub(IMapTileInformation.class, Map.of("getX", args -> p.x, "getY", args -> p.y,
                "hashCode", args -> p.hashCode(), "equals", args -> args[0] == tiles.get(p))));
    }

    private static IGameLogicUpdatable system(Runnable tick) {
        return stub(IGameLogicUpdatable.class, Map.of("processTick", args -> {
            tick.run();
            return null;
        }));
    }

    private static <T> T stub(Class<T> type, Map<String, Function<Object[], Object>> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> answers.containsKey(method.getName()) ? answers.get(method.getName()).apply(args) : null));
    }

}
