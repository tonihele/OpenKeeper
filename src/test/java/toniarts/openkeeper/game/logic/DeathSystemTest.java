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
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.entity.IEntityController;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.GraveyardFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class DeathSystemTest {

    private final EntityData entityData = new DefaultEntityData();
    private final List<GameEvent> events = new ArrayList<>();
    private final PlayerService players = (PlayerService) Proxy.newProxyInstance(PlayerService.class.getClassLoader(),
            new Class<?>[]{PlayerService.class}, (proxy, method, args) -> {
                assertEquals("sendEvent", method.getName());
                assertNull(args[7]);
                events.add(new GameEvent((GameEventType) args[0], (GameEvent.ThingFlag) args[1], (int) args[2],
                        (GameEvent.ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]));
                return null;
            });
    private final DeathSystem system = new DeathSystem(entityData, Map.of(
            Variable.MiscVariable.MiscType.DEAD_BODY_DIES_AFTER_SECONDS,
            GraveyardFixtures.miscVariable(Variable.MiscVariable.MiscType.DEAD_BODY_DIES_AFTER_SECONDS, 2)),
            positionLookup(), new ServerGameEventService(entityData, players));

    @Test
    void bodyDecaysAfterTheLevelTime() {
        EntityId corpse = createCorpse();

        tick(6);
        assertNotNull(entityData.getComponent(corpse, Death.class));

        tick(2);
        assertNull(entityData.getComponent(corpse, Death.class));
    }

    @Test
    void bodyDoesNotDecayWhileItIsCarried() {
        EntityId corpse = createCorpse();
        EntityId imp = entityData.createEntity();
        entityData.setComponent(corpse, new HauledBy(imp));

        tick(20);
        assertTrue(events.isEmpty());
        entityData.setComponent(corpse, new Position(0, new Vector3f(5, 1, 7)));
        assertNotNull(entityData.getComponent(corpse, Death.class));

        entityData.removeComponent(corpse, HauledBy.class);
        tick(6);
        assertNotNull(entityData.getComponent(corpse, Death.class));

        assertTrue(events.isEmpty());
        tick(3);
        assertNull(entityData.getComponent(corpse, Death.class));
        assertEquals(1, events.size());
        GameEvent event = events.getFirst();
        assertEquals(GameEventType.CORPSE_REMOVED, event.type);
        assertEquals(corpse, event.entity);
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> null);
        assertEquals(List.of(new GameEventSounds.Sound("OBJECT_FLIES", 244, new Point(5, 7))),
                GameEventSounds.getSounds(event, level));
    }

    @Test
    void nonCreatureAndPositionlessRemainsDecaySilently() {
        EntityId other = createCorpse();
        entityData.removeComponent(other, CreatureComponent.class);
        EntityId missing = createCorpse();
        entityData.removeComponent(missing, Position.class);
        tick(10);
        assertTrue(events.isEmpty());
    }

    private EntityId createCorpse() {
        EntityId corpse = entityData.createEntity();
        entityData.setComponents(corpse, new Death(0), new CreatureComponent(), new Position(0, new Vector3f(2, 1, 3)));
        tick(1);
        return corpse;
    }

    private void tick(int ticks) {
        for (int i = 0; i < ticks; i++) {
            system.processTick(0.25f);
        }
    }

    private IEntityPositionLookup positionLookup() {
        IEntityController entityController = (IEntityController) Proxy.newProxyInstance(
                IEntityController.class.getClassLoader(), new Class<?>[]{IEntityController.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "removePossession" -> null;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        return (IEntityPositionLookup) Proxy.newProxyInstance(
                IEntityPositionLookup.class.getClassLoader(), new Class<?>[]{IEntityPositionLookup.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getEntityController" -> entityController;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
