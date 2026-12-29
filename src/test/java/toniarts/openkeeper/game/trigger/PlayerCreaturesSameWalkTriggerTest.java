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
package toniarts.openkeeper.game.trigger;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.player.PlayerCreatureControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.PlayerCreature;
import toniarts.openkeeper.game.event.ServerEvents;
import toniarts.openkeeper.game.trigger.player.PlayerTriggerControl;
import toniarts.openkeeper.tools.convert.map.CombatExperienceFixtures;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A creature that the level script creates is counted for its player right
 * away, like in DK II where a creature is entered in its owner's list and
 * counts the moment it gets its owner (0x4B4C30), and the Player Creatures
 * condition reads those (0x4C7B20). Level 19 creates its princes and asks
 * "Player Creatures = 0" of them in the same walk of the tree, with a count
 * that lagged a tick behind the level was lost on its first tick
 */
class PlayerCreaturesSameWalkTriggerTest {

    private static final short KEEPER = 3;

    @Test
    void creatureCreatedInTheWalkIsCountedInTheSameWalk() {
        EntityData entityData = new DefaultEntityData();
        Creature prince = CombatExperienceFixtures.creature((short) 2);
        PlayerCreatureControl record = new PlayerCreatureControl(new Keeper(false, KEEPER), null, List.of(prince));
        record.start(entityData);
        try {
            int[] flags = new int[2];
            IKwdFile kwd = stub(IKwdFile.class, (proxy, method, args)
                    -> method.getName().equals("getTriggers") ? Map.of(1, new TriggerGeneric(null)) : prince);
            ILevelInfo level = stub(ILevelInfo.class, (proxy, method, args) -> switch (method.getName()) {
                case "getLevelData" ->
                    kwd;
                case "getFlag" ->
                    flags[(Integer) args[0]];
                default -> { // setFlag
                    flags[(Integer) args[0]] = (Integer) args[1];
                    yield null;
                }
            });
            IPlayerController player = stub(IPlayerController.class, (proxy, method, args) -> record);
            IGameController game = stub(IGameController.class, (proxy, method, args) -> player);

            // Creates the creature the way the game does: the components, then the announcement
            ICreaturesController creatures = stub(ICreaturesController.class, (proxy, method, args) -> {
                EntityId entityId = entityData.createEntity();
                CreatureComponent creatureComponent = new CreatureComponent();
                creatureComponent.creatureId = (Short) args[0];
                entityData.setComponents(entityId, creatureComponent, new Health(100, 100), new Owner((Short) args[1], (Short) args[1]));
                PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_ADDED, entityData, entityId);
                return entityId;
            });
            PlayerTriggerControl control = new PlayerTriggerControl(game, level, null, null, creatures, 1, KEEPER, null, null);

            // Create Creature, and next to it: when Player Creatures [prince] = 0, flag 1 += 1
            TriggerActionData create = new TriggerActionData(2, null, TriggerAction.ActionType.CREATE_CREATURE);
            create.setUserData("creatureId", prince.getCreatureId());
            create.setUserData("playerId", KEEPER);
            create.setUserData("level", (short) 1);
            create.setUserData("flag", (short) 0);
            create.setUserData("posX", 10);
            create.setUserData("posY", 20);
            TriggerGenericData noPrince = new TriggerGenericData(3, (short) 1);
            noPrince.setType(TriggerGeneric.TargetType.PLAYER_CREATURES);
            noPrince.setComparison(TriggerGeneric.ComparisonType.EQUAL_TO);
            noPrince.setUserData("creatureId", prince.getCreatureId());
            noPrince.setUserData("flag", (short) 1); // Compare with the value
            noPrince.setUserData("value", 0);
            TriggerActionData princeIsDead = new TriggerActionData(4, null, TriggerAction.ActionType.FLAG);
            princeIsDead.setUserData("flagId", (short) 1);
            princeIsDead.setUserData("flag", (short) 18); // Value, +=
            princeIsDead.setUserData("value", 1);
            noPrince.attachChild(princeIsDead);
            control.root.attachChild(create);
            control.root.attachChild(noPrince);

            control.walk(control.root, (short) 1);

            assertEquals(1, record.getTypeCount(prince));
            assertEquals(0, flags[1], "the prince was just created, the count must show it");
        } finally {
            record.stop();
            entityData.close();
        }
    }

    private static <T> T stub(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
