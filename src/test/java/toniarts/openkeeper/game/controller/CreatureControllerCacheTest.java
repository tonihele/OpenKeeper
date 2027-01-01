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
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CallToArms;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.FollowTarget;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * A creature has one controller, and so one state machine, for as long as the
 * controller is in use. With a second one, a creature sent to a Call to Arms
 * banner by one controller kept the banner as its follow target while the
 * other ran its AI, and every idle creature that looked for a leader to follow
 * crashed on the banner.
 */
class CreatureControllerCacheTest {

    private static final short PLAYER_ID = 3;

    private final EntityData entityData = new DefaultEntityData();
    private final CreaturesController controller = new CreaturesController(stub(IKwdFile.class), entityData,
            Collections.emptyMap(), stub(IGameTimer.class), stub(IGameController.class), stub(IMapController.class), null);

    @Test
    void keepsTheControllerInUseWhenAnOlderCopyOfTheIdGoes() {
        EntityId creature = creature();

        // The controller of a creature in the keeper's hand is collected, an older copy of its ID lives on elsewhere
        EntityId olderId = new EntityId(creature.getId());
        WeakReference<ICreatureController> collected = new WeakReference<>(controller.createController(olderId));
        assumeTrue(collect(collected), "the old controller was not collected");

        // Dropped, the creature's AI takes a new controller
        ICreatureController inUse = controller.createController(new EntityId(creature.getId()));

        // Then the older copy of the ID goes too
        WeakReference<EntityId> olderIdReference = new WeakReference<>(olderId);
        olderId = null;
        assumeTrue(collect(olderIdReference), "the older ID was not collected");

        assertSame(inUse, controller.createController(new EntityId(creature.getId())));
    }

    @Test
    void followsOnlyCreatures() {
        ICreatureController follower = controller.createController(creature());
        EntityId leader = creature();
        entityData.setComponent(follower.getEntityId(), new FollowTarget(leader));

        assertEquals(leader, follower.getFollowTarget().getEntityId());

        EntityId banner = entityData.createEntity();
        entityData.setComponents(banner, new CallToArms(0, 0, 0, 0, CallToArms.UP), new Position(0, new Vector3f()),
                new Owner(PLAYER_ID, PLAYER_ID));
        entityData.setComponent(follower.getEntityId(), new FollowTarget(banner));

        assertNull(follower.getFollowTarget());
    }

    private EntityId creature() {
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new CreatureComponent(), new Owner(PLAYER_ID, PLAYER_ID),
                new Position(0, new Vector3f()));
        return creature;
    }

    private static boolean collect(WeakReference<?> reference) {
        for (int i = 0; i < 50 && reference.get() != null; i++) {
            System.gc();
        }
        return reference.get() == null;
    }

    private static <T> T stub(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Class<?> returnType = method.getReturnType();
            if (returnType == List.class) {
                return List.of();
            }
            if (returnType.isInterface()) {
                return stub(returnType);
            }
            return returnType.isPrimitive() && returnType != void.class ? Array.get(Array.newInstance(returnType, 1), 0) : null;
        }));
    }

}
