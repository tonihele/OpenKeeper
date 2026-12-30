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
package toniarts.openkeeper.tools.convert.map;

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.PossessedMovement;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.creature.CreatureController;
import toniarts.openkeeper.tools.convert.map.Variable.CreatureStats.StatType;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests the first-person speed modifier for possessed creatures.
 */
class PossessedMovementTest {

    @Test
    void originalModifierTriplesMovementSpeed() {
        assertMovementSpeeds(200, 1.5f, 2.7f, 0.75f);
    }

    @Test
    void customModifierScalesMovementSpeed() {
        assertMovementSpeeds(50, 0.75f, 1.35f, 0.375f);
    }

    @Test
    void zeroModifierPreservesMovementSpeed() {
        assertMovementSpeeds(0, 0.5f, 0.9f, 0.25f);
    }

    private void assertMovementSpeeds(int modifier, float walk, float run, float creep) {
        Creature creature = new Creature();
        creature.getAttributes().setSpeed(0.5f);
        creature.getAttributes().setRunSpeed(0.9f);
        creature.getAttributes().setShuffleSpeed(0.25f);

        DefaultEntityData entityData = new DefaultEntityData();
        EntityId entity = entityData.createEntity();

        CreatureComponent component = new CreatureComponent();
        component.speed = 0.5f;
        component.runSpeed = 0.9f;
        entityData.setComponent(entity, component);

        // DK II uses stat 21 for all three movement modes.
        Map<StatType, Variable.CreatureFirstPerson> stats = Map.of(
                StatType.SPEED_TILES_PER_SECOND,
                PossessionFixtures.firstPersonStat(StatType.SPEED_TILES_PER_SECOND, modifier),
                StatType.RUN_SPEED_TILES_PER_SECOND,
                PossessionFixtures.firstPersonStat(StatType.RUN_SPEED_TILES_PER_SECOND, 400));

        IKwdFile levelData = stub(IKwdFile.class, "getCreatureFirstPersonStats", stats);
        ILevelInfo levelInfo = stub(ILevelInfo.class, "getLevelData", levelData);

        CreatureController controller = new CreatureController(entity, entityData, creature,
                null, null, null, Map.of(), null, null, null, levelInfo, null, null, null);

        assertSpeed(controller, entityData, entity, PossessedMovement.SPEED_WALK, walk);
        assertSpeed(controller, entityData, entity, PossessedMovement.SPEED_RUN, run);
        assertSpeed(controller, entityData, entity, PossessedMovement.SPEED_CREEP, creep);
    }

    private void assertSpeed(CreatureController controller, DefaultEntityData entityData,
            EntityId entity, byte mode, float expected) {
        controller.setPossessedMovement(new Vector2f(0, 1), 0, 0, mode);
        assertEquals(expected, entityData.getComponent(entity, PossessedMovement.class).speed, 0.0001f);
    }

    private static <T> T stub(Class<T> type, String methodName, Object result) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> {
                    if (methodName.equals(method.getName())) {
                        return result;
                    }
                    throw new AssertionError(method.getName());
                }));
    }

}
