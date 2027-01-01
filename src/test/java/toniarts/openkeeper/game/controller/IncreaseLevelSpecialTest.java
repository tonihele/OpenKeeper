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

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureGoldFixtures;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The Increase Level special raises every creature of its keeper a level and
 * heals each one to full health at the new level (DKII.EXE 0x4A42C0)
 */
class IncreaseLevelSpecialTest {

    private static final short IMP_ID = 1;

    private final EntityData entityData = new DefaultEntityData();
    private final Creature imp = CreatureGoldFixtures.goldCreature(IMP_ID, 0, (short) 0);
    private final CreaturesController controller = new CreaturesController(kwdFile(), entityData,
            Collections.emptyMap(), stub(IGameTimer.class), gameController(), stub(IMapController.class), null, null);

    @Test
    void creaturesAreHealedToFullHealth() {
        EntityId hurt = spawnHurtImp(1);

        controller.increaseLevelOfCreatures(Player.KEEPER1_ID, 1);

        assertEquals(2, entityData.getComponent(hurt, CreatureExperience.class).level);
        Health health = entityData.getComponent(hurt, Health.class);
        assertEquals(health.maxHealth, health.health);
    }

    @Test
    void creaturesAtTheTopLevelAreHealedToo() {
        EntityId hurt = spawnHurtImp(10);

        controller.increaseLevelOfCreatures(Player.KEEPER1_ID, 1);

        Health health = entityData.getComponent(hurt, Health.class);
        assertEquals(health.maxHealth, health.health);
    }

    private EntityId spawnHurtImp(int level) {
        EntityId entityId = controller.spawnCreature(IMP_ID, Player.KEEPER1_ID, level, new Vector2f(5, 5),
                ICreaturesController.SpawnType.ENTRANCE);
        Health health = entityData.getComponent(entityId, Health.class);
        entityData.setComponent(entityId, new Health(health.maxHealth / 4, health.maxHealth));
        return entityId;
    }

    private IKwdFile kwdFile() {
        return (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getCreature", "getImp" ->
                imp;
            case "getThings" ->
                List.of();
            case "getGameLevel" ->
                CreatureSleepFixtures.level(4);
            default ->
                defaultValue(method.getReturnType());
        });
    }

    private static IGameController gameController() {
        return (IGameController) Proxy.newProxyInstance(IncreaseLevelSpecialTest.class.getClassLoader(), new Class<?>[]{IGameController.class},
                (proxy, method, args) -> method.getName().equals("getGameEventService") ? stub(GameEventService.class) : defaultValue(method.getReturnType()));
    }

    private static <T> T stub(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(IncreaseLevelSpecialTest.class.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> defaultValue(method.getReturnType())));
    }

    private static Object defaultValue(Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        if (type == double.class) {
            return 0d;
        }
        if (type == float.class) {
            return 0f;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == short.class) {
            return (short) 0;
        }
        if (type == byte.class) {
            return (byte) 0;
        }
        return null;
    }
}
