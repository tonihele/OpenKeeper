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
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Creature.AnimationType;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A Mistress is heard and seen whipping her victim, lash after lash
 */
class TortureWhipSystemTest {

    private static final float TICK = 0.25f;
    private static final short MISTRESS = 4;
    private static final Vector3f VICTIM_POSITION = new Vector3f(3, 1, 4);

    private final EntityData entityData = new DefaultEntityData();
    private final EntityId mistress = entityData.createEntity();
    private final double[] gameTime = new double[1];
    private final List<String> events = new ArrayList<>();
    private final TortureWhipSystem whipSystem;
    private final CreatureViewSystem viewSystem;

    TortureWhipSystemTest() {

        // The whip animation lasts 100 frames at 30 fps
        Creature creature = CreatureSleepFixtures.sleeper(0);
        CreatureSleepFixtures.setSwing(creature, AnimationType.SPECIAL_1, 100, 30, 0, 0);
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> "getCreature".equals(method.getName()) ? creature : null);
        GameEventService gameEventService = (GameEventService) Proxy.newProxyInstance(
                GameEventService.class.getClassLoader(), new Class<?>[]{GameEventService.class}, (proxy, method, args) -> {
                    events.add(gameTime[0] + " " + args[0] + " " + (mistress.equals(args[1]) ? "mistress" : args[1]));
                    return null;
                });
        whipSystem = new TortureWhipSystem(entityData, 4, () -> gameTime[0], gameEventService);
        viewSystem = new CreatureViewSystem(entityData, kwdFile);
    }

    @Test
    void everyLashIsHeardAsItStartsAndHitsTheVictimSixTurnsLater() {
        EntityId victim = entityData.createEntity();
        entityData.setComponents(victim, new CreatureComponent(), new Position(0, VICTIM_POSITION));
        torture(victim);

        tick(28);

        // The second lash starts when the animation is over, after 14 turns
        assertEquals(List.of("0.25 TORTURE_WHIP mistress", "1.75 237 " + VICTIM_POSITION,
                "3.75 TORTURE_WHIP mistress", "5.25 237 " + VICTIM_POSITION), events);
    }

    @Test
    void aMistressOnADeviceIsNotWhipping() {
        EntityId wheel = entityData.createEntity();
        entityData.setComponents(wheel, new ObjectComponent((short) 8, AbstractRoomController.ObjectType.TORTUREE),
                new Position(0, VICTIM_POSITION));
        torture(wheel);

        tick(28);
        assertEquals(List.of(), events);
    }

    private void torture(EntityId target) {
        entityData.setComponents(mistress, new CreatureViewState(MISTRESS, 0, AnimationType.IDLE_1),
                new Position(0, new Vector3f(3, 1, 3)),
                new CreatureAi(0, CreatureState.WORK, MISTRESS),
                new TaskComponent(1, target, null, TaskType.TORTURE, 0, true));
    }

    private void tick(int ticks) {
        for (int i = 0; i < ticks; i++) {
            gameTime[0] += TICK;
            viewSystem.processTick(TICK);
            whipSystem.processTick(TICK);
        }
    }
}
