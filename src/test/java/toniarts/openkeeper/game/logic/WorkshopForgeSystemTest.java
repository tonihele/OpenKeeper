/*
 * Copyright (C) 2026 OpenKeeper
 *
 * OpenKeeper is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * OpenKeeper is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with OpenKeeper. If not, see <http://www.gnu.org/licenses/>.
 */
package toniarts.openkeeper.game.logic;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.CreatureFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.tools.convert.map.TrainingVariableFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.*;

class WorkshopForgeSystemTest {
    private static final Point FORGE_TILE = new Point(12, 14);
    private final DefaultEntityData data = new DefaultEntityData();
    private final List<GameEvent> sent = new ArrayList<>();
    private final Map<Point, List<EntityId>> tiles = new HashMap<>();
    private final IKwdFile level = proxy(IKwdFile.class, (name, args) -> switch (name) {
        case "getGameLevel" -> TrainingVariableFixtures.gameLevel(4);
        case "getCreature" -> CreatureFixtures.creatureWithShotDelay(switch ((short) args[0]) {
            case 10 -> 0.25f;
            case 28 -> 0.829834f;
            case 35 -> 0;
            default -> 1.25f;
        });
        case "getObject" -> SoundFixtures.object("CUSTOM_FORGE_BANK");
        default -> throw new UnsupportedOperationException(name);
    });
    private final ServerGameEventService events = new ServerGameEventService(data,
            proxy(PlayerService.class, (name, args) -> {
                if (name.equals("sendEvent")) {
                    assertNull(args[7], "The forge is positional and audible to all players");
                    sent.add(new GameEvent((GameEventType) args[0], (GameEvent.ThingFlag) args[1], (int) args[2],
                            (GameEvent.ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]));
                }
                return null;
            }));
    private final WorkshopForgeSystem system = new WorkshopForgeSystem(data, level,
            proxy(IEntityPositionLookup.class, (name, args) -> tiles.getOrDefault((Point) args[0], List.of())), events);

    @AfterEach
    void close() {
        system.stop();
        data.close();
    }

    @Test
    void trollRequestsFromFirstTickAfterDelayAndThenOnEveryTick() {
        EntityId forge = furniture((short) 15, FORGE_TILE);
        EntityId troll = worker((short) 10);
        duration(troll, 0);
        system.processTick(0.25f);
        assertTrue(sent.isEmpty());
        for (int tick = 1; tick <= 12; tick++) {
            duration(troll, tick / 4f);
            system.processTick(0.25f);
        }
        assertEquals(12, sent.size(), "The delay applies once, not once per animation loop");
        assertTrue(sent.stream().allMatch(event -> event.entity.equals(forge)));
    }

    @Test
    void bileDemonWaitsFiveTicksBeforeFirstRequest() {
        furniture((short) 15, FORGE_TILE);
        EntityId bile = worker((short) 3);
        for (int tick = 0; tick < 5; tick++) {
            duration(bile, tick / 4f);
            system.processTick(0.25f);
        }
        assertTrue(sent.isEmpty());
        duration(bile, 1.25f);
        system.processTick(0.25f);
        assertEquals(1, sent.size());
        duration(bile, 1.5f);
        system.processTick(0.25f);
        assertEquals(2, sent.size());
    }

    @Test
    void delayIsTruncatedToWholeTicksAndZeroDelayCanPlayImmediately() {
        furniture((short) 15, FORGE_TILE);
        EntityId knight = worker((short) 28);
        duration(knight, 0.5f);
        system.processTick(0.25f);
        assertTrue(sent.isEmpty());
        duration(knight, 0.75f);
        system.processTick(0.25f);
        assertEquals(1, sent.size());
        data.removeEntity(knight);
        worker((short) 35);
        system.processTick(0.25f);
        assertEquals(2, sent.size());
    }

    @Test
    void eventUsesTheAnvilEntityBankAndPositionRatherThanTheWorker() {
        furniture((short) 16, FORGE_TILE);
        EntityId forge = furniture((short) 15, FORGE_TILE);
        EntityId troll = worker((short) 10);
        duration(troll, 0.25f);
        system.processTick(0.25f);
        assertEquals(1, sent.size());
        GameEvent event = sent.getFirst();
        assertEquals(GameEventType.WORKSHOP_FORGE, event.type);
        assertEquals(GameEvent.ThingFlag.OBJECT, event.subjectKind);
        assertEquals(15, event.subjectId);
        assertEquals(forge, event.entity);
        assertEquals(FORGE_TILE, event.position);
        assertEquals(List.of(new GameEventSounds.Sound("CUSTOM_FORGE_BANK", 0x112, FORGE_TILE)),
                GameEventSounds.getSounds(event, level));
        assertEquals(0x112, ThingSounds.FORGE_HIT);
        assertTrue(GameEventSounds.isExclusive(event.type));
    }

    @Test
    void otherWorkshopFurnitureAndMissingAnvilAreSilent() {
        furniture((short) 16, FORGE_TILE);
        EntityId troll = worker((short) 10);
        duration(troll, 2);
        system.processTick(0.25f);
        assertTrue(sent.isEmpty());
        EntityId forge = furniture((short) 15, FORGE_TILE);
        data.removeEntity(forge);
        system.processTick(0.25f);
        assertTrue(sent.isEmpty());
    }

    @Test
    void walkingUnstartedAndOtherTasksAreSilent() {
        furniture((short) 15, FORGE_TILE);
        EntityId troll = worker((short) 10);
        data.setComponent(troll, new TaskComponent(1, null, FORGE_TILE, TaskType.MANUFACTURE, 2, false));
        system.processTick(0.25f);
        duration(troll, 2);
        data.setComponent(troll, new CreatureAi(0, CreatureState.IDLE, (short) 10));
        system.processTick(0.25f);
        data.setComponent(troll, new CreatureAi(0, CreatureState.WORK, (short) 10));
        data.setComponent(troll, new Navigation());
        system.processTick(0.25f);
        data.removeComponent(troll, Navigation.class);
        data.setComponent(troll, new TaskComponent(1, null, FORGE_TILE, TaskType.TRAIN, 2, true));
        system.processTick(0.25f);
        assertTrue(sent.isEmpty());
    }

    @Test
    void pickupDeathTaskRemovalAndAiRemovalStopRequests() {
        furniture((short) 15, FORGE_TILE);
        EntityId troll = worker((short) 10);
        duration(troll, 2);
        system.processTick(0.25f);
        assertEquals(1, sent.size());
        data.setComponent(troll, new InHand());
        system.processTick(0.25f);
        data.removeComponent(troll, InHand.class);
        data.setComponent(troll, new Death());
        system.processTick(0.25f);
        data.removeComponent(troll, Death.class);
        data.removeComponent(troll, TaskComponent.class);
        system.processTick(0.25f);
        duration(troll, 2);
        data.removeComponent(troll, CreatureAi.class);
        system.processTick(0.25f);
        assertEquals(1, sent.size());
    }

    @Test
    void changingWorkstationsStartsTheDelayAgainAtTheNewAnvil() {
        EntityId first = furniture((short) 15, FORGE_TILE);
        Point nextTile = new Point(16, 14);
        EntityId second = furniture((short) 15, nextTile);
        EntityId troll = worker((short) 10);
        duration(troll, 2);
        system.processTick(0.25f);
        data.setComponent(troll, new TaskComponent(2, null, nextTile, TaskType.MANUFACTURE, 0, true));
        system.processTick(0.25f);
        assertEquals(1, sent.size());
        data.setComponent(troll, new TaskComponent(2, null, nextTile, TaskType.MANUFACTURE, 0.25f, true));
        system.processTick(0.25f);
        assertEquals(List.of(first, second), sent.stream().map(event -> event.entity).toList());
    }

    @Test
    void removingTheWorkersEntityStopsRequests() {
        furniture((short) 15, FORGE_TILE);
        EntityId troll = worker((short) 10);
        duration(troll, 2);
        system.processTick(0.25f);
        data.removeEntity(troll);
        system.processTick(0.25f);
        assertEquals(1, sent.size());
    }

    private EntityId worker(short creatureId) {
        EntityId id = data.createEntity();
        data.setComponents(id, new CreatureAi(0, CreatureState.WORK, creatureId),
                new Position(0, new Vector3f(11, 0, 14)));
        duration(id, 0);
        return id;
    }

    private void duration(EntityId worker, float duration) {
        data.setComponent(worker, new TaskComponent(1, null, FORGE_TILE, TaskType.MANUFACTURE, duration, true));
    }

    private EntityId furniture(short objectId, Point tile) {
        EntityId id = data.createEntity();
        data.setComponents(id, new ObjectComponent(objectId, ObjectType.MANUFACTURER),
                new Position(0, new Vector3f(tile.x, 0, tile.y)));
        tiles.computeIfAbsent(tile, key -> new ArrayList<>()).add(id);
        return id;
    }

    private static <T> T proxy(Class<T> type, BiFunction<String, Object[], Object> handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.apply(method.getName(), args)));
    }
}
