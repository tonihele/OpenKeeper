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
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * The sparks of a Workshop anvil: DK II throws the anvil's own effect on every
 * fourth second a creature has worked at it (DKII.EXE 0x470860). A Steel
 * Bucket spills its Lava Spill on the same seconds, from a point of its model.
 */
public class WorkshopSparkSystemTest {

    private static final int TICKS_PER_SECOND = 4;
    private static final short ANVIL = 15;
    private static final short STEEL_BUCKET = 16;
    private static final int SPARKS_FOR_FORGE = 42;
    private static final int LAVA_SPILL = 69;
    private static final Point TILE = new Point(3, 4);

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final List<String> effects = new ArrayList<>();
    private final List<String> events = new ArrayList<>();
    private final WorkshopSparkSystem system = new WorkshopSparkSystem(entityData, kwdFile(), events());

    @Test
    public void anvilSparksOnEveryFourthSecondOfWork() {
        furniture(ANVIL);
        EntityId worker = entityData.createEntity();
        entityData.setComponent(worker, new CreatureAi(0, CreatureState.WORK, (short) 1));

        List<Integer> sparkTicks = new ArrayList<>();
        for (int tick = 1; tick <= 9 * TICKS_PER_SECOND; tick++) {
            work(worker, tick, true);
            int before = effects.size();
            system.processTick(1f / TICKS_PER_SECOND);
            if (effects.size() > before) {
                sparkTicks.add(tick);
            }
        }

        assertEquals(List.of(4 * TICKS_PER_SECOND, 8 * TICKS_PER_SECOND), sparkTicks);
        Vector3f anvil = WorldUtils.pointToVector3f(TILE);
        assertEquals(List.of(SPARKS_FOR_FORGE + " at " + anvil, SPARKS_FOR_FORGE + " at " + anvil), effects);
    }

    @Test
    public void bucketSpillsLavaOnEveryFourthSecondOfWork() {
        EntityId bucket = furniture(STEEL_BUCKET);
        EntityId worker = entityData.createEntity();
        entityData.setComponent(worker, new CreatureAi(0, CreatureState.WORK, (short) 1));

        for (int tick = 1; tick <= 9 * TICKS_PER_SECOND; tick++) {
            work(worker, tick, true);
            system.processTick(1f / TICKS_PER_SECOND);
            if (tick == 4 * TICKS_PER_SECOND) {
                assertEquals(List.of(GameEventType.LAVA_SPILL + " " + bucket), events);
            }
        }

        // The view pours the bucket's effect from the point on its model
        assertEquals(List.of(GameEventType.LAVA_SPILL + " " + bucket, GameEventType.LAVA_SPILL + " " + bucket), events);
        assertEquals(List.of(), effects);
    }

    @Test
    public void noSparksAwayFromAnAnvilOrBeforeTheWorkStarts() {
        furniture(STEEL_BUCKET);
        EntityId atBucket = entityData.createEntity();
        entityData.setComponent(atBucket, new CreatureAi(0, CreatureState.WORK, (short) 1));
        work(atBucket, 4 * TICKS_PER_SECOND, true);
        system.processTick(1f / TICKS_PER_SECOND);
        assertEquals(List.of(), effects, "Only the anvil sparks");

        furniture(ANVIL);
        entityData.removeEntity(atBucket);
        EntityId walking = entityData.createEntity();
        entityData.setComponent(walking, new CreatureAi(0, CreatureState.WORK, (short) 1));
        work(walking, 4 * TICKS_PER_SECOND, false);
        EntityId idle = entityData.createEntity();
        entityData.setComponent(idle, new CreatureAi(0, CreatureState.IDLE, (short) 1));
        work(idle, 4 * TICKS_PER_SECOND, true);
        system.processTick(1f / TICKS_PER_SECOND);
        assertEquals(List.of(), effects, "The creature has to be at work at the anvil");
    }

    private EntityId furniture(short objectId) {
        EntityId piece = entityData.createEntity();
        entityData.setComponents(piece, new ObjectComponent(objectId, null),
                new Position(0, WorldUtils.pointToVector3f(TILE)));
        return piece;
    }

    private void work(EntityId worker, int ticks, boolean started) {
        entityData.setComponent(worker, new TaskComponent(1, null, TILE, TaskType.MANUFACTURE,
                (float) ticks / TICKS_PER_SECOND, started));
    }

    private static IKwdFile kwdFile() {
        GameLevel level = CreatureSleepFixtures.level(TICKS_PER_SECOND);
        return (IKwdFile) Proxy.newProxyInstance(WorkshopSparkSystemTest.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getGameLevel" ->
                level;
            case "getObject" ->
                (int) args[0] == ANVIL ? GameObjectFixtures.objectWithEffect(ANVIL, SPARKS_FOR_FORGE)
                : GameObjectFixtures.objectWithEffect(STEEL_BUCKET, LAVA_SPILL);
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
    }

    private GameEventService events() {
        return (GameEventService) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{GameEventService.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("emitEffect")) {
                        effects.add(args[0] + " at " + args[1]);
                    } else {
                        events.add(args[0] + " " + args[1]);
                    }
                    return null;
                });
    }

}
