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
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.PossessionInfluence;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.PossessionFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.CreatureStats.StatType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The keeper's creatures move faster while they see the creature it possesses
 */
class PossessionInfluenceSystemTest {

    private static final short KEEPER = 3;
    private static final short ENEMY = 4;

    private final EntityData entityData = new DefaultEntityData();
    private final Set<Vector3f> hidden = new HashSet<>();
    private int tick = 1;
    private final PossessionInfluenceSystem system = new PossessionInfluenceSystem(entityData,
            stub(IKwdFile.class, Map.of("getGameLevel", args -> CreatureSleepFixtures.level(4), "getCreatureFirstPersonStats",
                    args -> Map.of(StatType.SPEED_TILES_PER_SECOND, PossessionFixtures.firstPersonStat(StatType.SPEED_TILES_PER_SECOND, 200)))),
            stub(IGameTimer.class, Map.of("getGameTime", args -> tick / 4.0)),
            stub(IEntityPositionLookup.class, Map.of("hasLineOfSight", args -> !hidden.contains((Vector3f) args[1]))));
    private final EntityId possessed = creature(KEEPER, 1);
    private final EntityId near = creature(KEEPER, 2);
    private final EntityId far = creature(KEEPER, 40);
    private final EntityId enemy = creature(ENEMY, 3);

    @Test
    void ownCreaturesThatSeeThePossessedOneAreFasterUntilThePossessionEnds() {
        hidden.add(new Vector3f(40, 0, 0));
        entityData.setComponent(possessed, new Possessed(0, 0));
        nextTicks(1);

        assertSpeed(3, near);
        assertSpeed(2, far);
        assertSpeed(2, enemy);
        assertSpeed(2, possessed);

        entityData.removeComponent(possessed, Possessed.class);
        nextTicks(1);

        assertSpeed(2, near);
        assertNull(entityData.getComponent(near, PossessionInfluence.class));
    }

    @Test
    void sightIsLookedAtEvery21Ticks() {
        hidden.add(new Vector3f(40, 0, 0));
        entityData.setComponent(possessed, new Possessed(0, 0));
        nextTicks(1);

        hidden.clear();
        hidden.add(new Vector3f(2, 0, 0));
        nextTicks(18);
        assertSpeed(3, near);
        assertSpeed(2, far);

        nextTicks(1);
        assertSpeed(2, near);
        assertSpeed(3, far);

        // It doesn't add up
        nextTicks(42);
        assertSpeed(3, far);
    }

    @Test
    void slapDuringTheInfluenceStaysWhenItEnds() {
        entityData.setComponent(possessed, new Possessed(0, 0));
        nextTicks(1);
        entityData.setComponent(near, new Mobile(true, false, false, 4.5f, true));

        entityData.removeComponent(possessed, Possessed.class);
        nextTicks(1);

        assertSpeed(3, near);
        assertEquals(true, entityData.getComponent(near, Mobile.class).canFly);
        assertEquals(true, entityData.getComponent(near, Mobile.class).running);
    }

    private void nextTicks(int ticks) {
        for (int i = 0; i < ticks; i++) {
            tick++;
            system.processTick(0.25f);
        }
    }

    private void assertSpeed(float speed, EntityId creature) {
        assertEquals(speed, entityData.getComponent(creature, Mobile.class).maxSpeed, 0.0001f);
    }

    private EntityId creature(short ownerId, float x) {
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new CreatureComponent(), new Owner(ownerId, ownerId), new Mobile(false, false, false, 2f),
                new Position(0, new Vector3f(x, 0, 0)));
        return creature;
    }

    private interface Answer {

        Object answer(Object[] args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, Map<String, Answer> answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> answers.get(method.getName()).answer(args));
    }

}
