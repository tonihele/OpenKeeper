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
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Trigger;
import toniarts.openkeeper.game.controller.IDoorsController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.creature.IPartyController;
import toniarts.openkeeper.game.controller.door.IDoorController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.data.ActionPoint;
import toniarts.openkeeper.game.logic.IGameLogicUpdatable;
import toniarts.openkeeper.game.trigger.actionpoint.ActionPointTriggerLogicController;
import toniarts.openkeeper.game.trigger.creature.CreatureTriggerLogicController;
import toniarts.openkeeper.game.trigger.door.DoorTriggerLogicController;
import toniarts.openkeeper.game.trigger.object.ObjectTriggerLogicController;
import toniarts.openkeeper.game.trigger.party.PartyTriggerLogicController;
import toniarts.openkeeper.game.trigger.player.PlayerTriggerLogicController;
import toniarts.openkeeper.tools.convert.map.ActionPointFixtures;
import toniarts.openkeeper.tools.convert.map.DoorFixtures;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.TriggerAction.ActionType;
import toniarts.openkeeper.tools.convert.map.TriggerFixtures;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.ComparisonType;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.TargetType;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The logic loop parts that create the scripts of a level and run them every tick: the keepers', the action
 * points', the hero parties' and the scripts of the creatures, doors and objects on the map.
 */
class TriggerLogicControllerTest {

    private ScriptKit kit;
    private final EntityData entityData = new DefaultEntityData();

    @BeforeEach
    void setUp() {
        kit = new ScriptKit();
    }

    /** A script whose root adds one to the flag with the script id, so each run is counted */
    private void countingScript(int id) {
        kit.add(TriggerFixtures.condition(id, TargetType.LEVEL_PAY_DAY, ComparisonType.NONE, 0, 1000 + id, 255),
                TriggerFixtures.action(1000 + id, ActionType.FLAG, 0, "flagId", (short) id, "flag", (short) 0x12, "value", 1));
    }

    /** A script that adds one to its flag each time its thing exists, two ticks a round */
    private void createdScript(int id, TargetType created) {
        kit.add(TriggerFixtures.condition(id, created, ComparisonType.NONE, 1000 + id, 0, 255),
                TriggerFixtures.action(1000 + id, ActionType.FLAG, 0, "flagId", (short) id, "flag", (short) 0x12, "value", 1));
    }

    private static void ticks(IGameLogicUpdatable logic, int count) {
        logic.start();
        for (int i = 0; i < count; i++) {
            logic.processTick(0.1f);
        }
        logic.stop();
    }

    @Test
    void actionPointScriptsRun() {
        countingScript(5);
        kit.actionPoints.put(1, new ActionPoint(TriggerFixtures.withTrigger(ActionPointFixtures.actionPoint(1, 2, 2, 2, 2), 5)));
        kit.actionPoints.put(2, new ActionPoint(ActionPointFixtures.actionPoint(2, 3, 3, 3, 3)));

        ticks(new ActionPointTriggerLogicController(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController, null), 3);

        assertEquals(1, kit.flag(5), "the root action runs once");
    }

    @Test
    void partyScriptsRun() {
        countingScript(6);
        List<IPartyController> parties = new ArrayList<>();
        for (int triggerId : new int[]{6, 0}) {
            parties.add(ScriptKit.stub(IPartyController.class, (m, a) -> m.getName().equals("getTriggerId") ? triggerId : ScriptKit.NOTHING));
        }
        kit.answers.put("getParties", a -> parties);

        ticks(new PartyTriggerLogicController(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController), 3);

        assertEquals(1, kit.flag(6));
    }

    @Test
    void keeperScriptsRun() {
        countingScript(7);
        kit.keeper(Player.KEEPER1_ID, 7);
        kit.keeper(Player.KEEPER2_ID, 0);

        ticks(new PlayerTriggerLogicController(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController, kit.playerService), 3);

        assertEquals(1, kit.flag(7));
    }

    private EntityId entity(Object kind, int triggerId) {
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, (com.simsilica.es.EntityComponent) kind, new Trigger(triggerId));
        return entity;
    }

    @Test
    void creatureScriptsFollowTheirCreatures() {
        kit.keeper(Player.GOOD_PLAYER_ID, 0);
        kit.keeper(Player.KEEPER1_ID, 0);
        kit.keeper(Player.NEUTRAL_PLAYER_ID, 0);
        for (int id = 11; id <= 14; id++) {
            createdScript(id, TargetType.CREATURE_CREATED);
        }
        kit.things.put(Thing.GoodCreature.class, List.of(
                TriggerFixtures.withTrigger(WorldFixtures.goodCreature((short) 5, Thing.Creature.CreatureFlag.values()[0]), 11),
                WorldFixtures.goodCreature((short) 5, Thing.Creature.CreatureFlag.values()[0])));
        kit.things.put(Thing.KeeperCreature.class, List.of(
                TriggerFixtures.withTrigger(WorldFixtures.placedKeeperCreature((short) 5, Player.KEEPER1_ID, 2, 2, 0), Player.KEEPER1_ID, 12),
                WorldFixtures.placedKeeperCreature((short) 5, Player.KEEPER1_ID, 2, 2, 0)));
        kit.things.put(Thing.NeutralCreature.class, List.of(
                TriggerFixtures.withTrigger(WorldFixtures.placedNeutral((short) 5, 3, 3), 13),
                WorldFixtures.placedNeutral((short) 5, 3, 3)));
        kit.things.put(Thing.HeroParty.class, List.of(WorldFixtures.heroParty((short) 1, "Party", 0,
                TriggerFixtures.withTrigger(WorldFixtures.goodCreature((short) 5, Thing.Creature.CreatureFlag.values()[0]), 14),
                WorldFixtures.goodCreature((short) 5, Thing.Creature.CreatureFlag.values()[0]))));
        List<EntityId> wrapped = new ArrayList<>();
        kit.answers.put("createController", a -> {
            wrapped.add((EntityId) a[0]);
            return ScriptKit.stub(ICreatureController.class, (m, args) -> ScriptKit.NOTHING);
        });

        // One creature is on the map from the start, another one arrives later
        entity(new CreatureComponent(), 11);
        CreatureTriggerLogicController logic = new CreatureTriggerLogicController(kit.game, kit.level, kit.timer, kit.map,
                kit.creaturesController, kit.playerService, entityData);
        ticks(logic, 2);
        assertEquals(1, kit.flag(11));
        assertEquals(0, kit.flag(12));

        // A met condition is skipped on the tick after its round, so the next round of the first script ends a tick later
        entity(new CreatureComponent(), 12);
        ticks(logic, 3);
        assertEquals(2, kit.flag(11));
        assertEquals(1, kit.flag(12));
        assertEquals(0, kit.flag(13), "no creature, the script waits");
        assertEquals(0, kit.flag(14));
        assertEquals(2, wrapped.size());
    }

    @Test
    void doorAndObjectScriptsRunWithTheirThings() {
        countingScript(21);
        countingScript(22);
        kit.things.put(Thing.Door.class, List.of(
                TriggerFixtures.withTrigger(DoorFixtures.placedDoor((short) 1, 2, 2, Player.KEEPER1_ID, Thing.Door.DoorFlag.values()[0]), Player.KEEPER1_ID, 21),
                DoorFixtures.placedDoor((short) 1, 3, 3, Player.KEEPER1_ID, Thing.Door.DoorFlag.values()[0])));
        kit.things.put(Thing.Object.class, List.of(
                WorldFixtures.objectThing((short) 1, Player.KEEPER1_ID, 4, 4, 0, 0, 22),
                WorldFixtures.objectThing((short) 1, Player.KEEPER1_ID, 5, 5, 0, 0, 0)));
        entity(new DoorComponent((short) 1, false, false), 21);
        entity(new ObjectComponent((short) 1, null), 22);
        List<String> wrapped = new ArrayList<>();
        IDoorsController doors = ScriptKit.stub(IDoorsController.class, (m, a) -> {
            if (m.getName().equals("createController")) {
                wrapped.add("door");
                return ScriptKit.stub(IDoorController.class, (dm, da) -> ScriptKit.NOTHING);
            }
            return ScriptKit.NOTHING;
        });
        IObjectsController objects = ScriptKit.stub(IObjectsController.class, (m, a) -> {
            if (m.getName().equals("createController")) {
                wrapped.add("object");
                return ScriptKit.stub(IObjectController.class, (om, oa) -> ScriptKit.NOTHING);
            }
            return ScriptKit.NOTHING;
        });

        ticks(new DoorTriggerLogicController(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController, kit.playerService,
                entityData, doors), 2);
        ticks(new ObjectTriggerLogicController(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController, kit.playerService,
                entityData, objects), 2);

        assertEquals(1, kit.flag(21));
        assertEquals(1, kit.flag(22));
        assertEquals(List.of("door", "object"), wrapped);
    }
}
