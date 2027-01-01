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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Fearless;
import toniarts.openkeeper.game.component.FollowTarget;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Objective;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Party;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.task.ITaskManager;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureFlagFixtures;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A hero that is converted leaves its party (DKII.EXE 0x48D050)
 */
class CreatureConvertTest {

    private static final MiscType MONEY_STAKE = MiscType.GAMBLING_MODIFY_CREATURE_MONEY_MONEY_PER_SECOND;

    private final EntityData entityData = new DefaultEntityData();

    @AfterEach
    void tearDown() {
        entityData.close();
    }

    @Test
    void convertedFollowerNoLongerFollowsThePartyLeader() {
        EntityId leaderId = entityData.createEntity();
        entityData.setComponent(leaderId, new Position(0, new Vector3f(4, 0, 4)));
        ICreatureController leader = stub(ICreatureController.class, "getEntityId", leaderId);
        IPartyController party = stub(IPartyController.class, "getPartyLeader", leader);
        ICreaturesController creatures = (ICreaturesController) Proxy.newProxyInstance(CreatureConvertTest.class.getClassLoader(),
                new Class<?>[]{ICreaturesController.class}, (proxy, method, args) -> method.getName().equals("createController") ? leader : party);
        EntityId hero = entityData.createEntity();
        entityData.setComponents(hero, new Owner(Player.GOOD_PLAYER_ID, Player.GOOD_PLAYER_ID), new CreatureComponent(),
                new Position(0, new Vector3f(5, 0, 4)), new Health(100, 100), new Fearless(), new Gold(0, 1000), new Party(1, true),
                new Objective(Thing.HeroParty.Objective.KILL_PLAYER, Player.KEEPER1_ID, 0));
        CreatureController controller = new CreatureController(hero, entityData,
                CreatureFlagFixtures.creature((short) 5, EnumSet.noneOf(Creature.CreatureFlag.class)), null,
                stub(ITaskManager.class, null, null), () -> 0,
                Map.of(MONEY_STAKE, CreatureSleepFixtures.variable(MONEY_STAKE, 1)), creatures,
                stub(IEntityPositionLookup.class, "getSensedEntities", Set.of()), null, null, null, null, null);
        controller.getStateMachine().changeState(CreatureState.IDLE);
        assertEquals(CreatureState.FOLLOW, controller.getStateMachine().getCurrentState());

        controller.convertCreature(Player.KEEPER1_ID);

        assertNotEquals(CreatureState.FOLLOW, controller.getStateMachine().getCurrentState());
        assertNull(controller.getParty());
        Party left = entityData.getComponent(hero, Party.class);
        assertEquals(1, left.partyId);
        assertFalse(left.activeMember);
        assertNull(entityData.getComponent(hero, FollowTarget.class));
    }

    /**
     * A stub that answers one method, the others return nothing
     */
    private static <T> T stub(Class<T> type, String name, Object answer) {
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getName().equals(name)) {
                return answer;
            }
            return method.getReturnType() == boolean.class ? false : null;
        };
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

}
