/* Copyright (C) 2026 OpenKeeper. SPDX-License-Identifier: GPL-3.0-or-later */
package toniarts.openkeeper.game.event;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.*;
import static toniarts.openkeeper.game.event.GameEvent.ThingFlag.*;

/**
 * The server turns each kind of event into one message to the players: what
 * it is about, what it points at, and on which tile
 */
class ServerGameEventServiceTest {

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final List<Object[]> sent = new ArrayList<>();
    private final ServerGameEventService events = new ServerGameEventService(entityData,
            (PlayerService) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{PlayerService.class},
                    (proxy, method, args) -> {
                        assertEquals("sendEvent", method.getName());
                        sent.add(args);
                        return null;
                    }));

    private final Vector3f where = WorldUtils.pointToVector3f(7, 9);
    private final Point tile = new Point(7, 9);

    @Test
    void anEventAtAPlaceGoesToEveryPlayerOnItsTile() {
        events.emit(GameEventType.CREATURE_LEFT, CREATURE, 13, where);
        events.emit(GameEventType.CREATURE_LEFT, where);

        assertSent(0, GameEventType.CREATURE_LEFT, CREATURE, 13, null, 0, null, tile, null);
        assertSent(1, GameEventType.CREATURE_LEFT, null, 0, null, 0, null, tile, null);
    }

    @Test
    void anEventPointingAtAThingNamesItsKindAndType() {
        EntityId creature = thing(creature((short) 4));
        EntityId door = thing(new DoorComponent((short) 2, false, false));
        EntityId trap = thing(new TrapComponent((short) 8));
        EntityId object = thing(new ObjectComponent((short) 11, null));
        EntityId nothing = entityData.createEntity();

        events.emitAt(GameEventType.CREATURE_LEFT, CREATURE, 13, creature, where);
        events.emitAt(GameEventType.CREATURE_LEFT, CREATURE, 13, door, where);
        events.emitAt(GameEventType.CREATURE_LEFT, CREATURE, 13, trap, where);
        events.emitAt(GameEventType.CREATURE_LEFT, CREATURE, 13, object, where);
        events.emitAt(GameEventType.CREATURE_LEFT, CREATURE, 13, nothing, where);
        events.emitAt(GameEventType.CREATURE_LEFT, CREATURE, 13, null, where);

        assertSent(0, GameEventType.CREATURE_LEFT, CREATURE, 13, CREATURE, 4, creature, tile, null);
        assertSent(1, GameEventType.CREATURE_LEFT, CREATURE, 13, DOOR, 2, door, tile, null);
        assertSent(2, GameEventType.CREATURE_LEFT, CREATURE, 13, TRAP, 8, trap, tile, null);
        assertSent(3, GameEventType.CREATURE_LEFT, CREATURE, 13, OBJECT, 11, object, tile, null);
        assertSent(4, GameEventType.CREATURE_LEFT, CREATURE, 13, null, 0, nothing, tile, null);
        assertSent(5, GameEventType.CREATURE_LEFT, CREATURE, 13, null, 0, null, tile, null);
    }

    @Test
    void anEventAboutADoorNamesTheDoorAndAThingOfNoKindIsLeftOut() {
        EntityId door = thing(new DoorComponent((short) 3, true, false));
        EntityId nothing = entityData.createEntity();

        events.emit(GameEventType.CREATURE_LEFT, door, where);
        events.emit(GameEventType.CREATURE_LEFT, nothing, where);

        assertEquals(1, sent.size(), "nothing is said about a thing that is no creature, door, trap nor object");
        assertSent(0, GameEventType.CREATURE_LEFT, DOOR, 3, null, 0, door, tile, null);
    }

    @Test
    void anEventForOnePlayerGoesOnlyToThem() {
        events.emitToPlayer(GameEventType.CREATURE_LEFT, tile, (short) 3);
        events.emitToPlayer(GameEventType.CREATURE_LEFT, (short) 4);

        assertSent(0, GameEventType.CREATURE_LEFT, null, 0, null, 0, null, tile, (short) 3);
        assertSent(1, GameEventType.CREATURE_LEFT, null, 0, null, 0, null, null, (short) 4);
    }

    private EntityId thing(com.simsilica.es.EntityComponent component) {
        EntityId entity = entityData.createEntity();
        entityData.setComponent(entity, component);
        return entity;
    }

    private void assertSent(int index, GameEventType type, GameEvent.ThingFlag subjectKind, int subjectId,
            GameEvent.ThingFlag targetKind, int targetId, EntityId entity, Point position, Short playerId) {
        assertArrayEquals(new Object[]{type, subjectKind, subjectId, targetKind, targetId, entity, position, playerId},
                sent.get(index), "event " + index);
    }

    private static CreatureComponent creature(short creatureId) {
        CreatureComponent creature = new CreatureComponent();
        creature.creatureId = creatureId;
        return creature;
    }
}
