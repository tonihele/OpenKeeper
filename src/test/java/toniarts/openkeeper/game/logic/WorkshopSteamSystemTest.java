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
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.game.component.WorkshopSteam;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * The steam of the Workshop: DK II puts the room's "Workshop Steam" effect on a
 * furniture tile every 8 to 24 seconds and plays the steam sound there, with
 * nobody at work (DKII.EXE 0x4F4B20). On a timer of its own a Steel Bucket
 * spills lava.
 */
public class WorkshopSteamSystemTest {

    private static final int TICKS_PER_SECOND = 4;
    private static final short WORKSHOP = 10;
    private static final int WORKSHOP_STEAM = 50;
    private static final short STEEL_BUCKET = 16;

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final List<String> effects = new ArrayList<>();
    private final List<String> events = new ArrayList<>();
    private final List<Double> steamTimes = new ArrayList<>();
    private final Room workshop = RoomFixtures.roomWithEffects(WORKSHOP, 12, 49, WORKSHOP_STEAM, 51, 93);
    private final EntityId furniture = entityData.createEntity();
    private boolean manufacturer = true;
    private double gameTime;
    private final WorkshopSteamSystem system = new WorkshopSteamSystem(entityData, kwdFile(), mapController(),
            () -> gameTime, gameEventService());

    @Test
    public void emptyWorkshopSteamsEveryEightToTwentyFourSeconds() {
        EntityId room = entityData.createEntity();
        entityData.setComponent(room, new RoomComponent(WORKSHOP, false, new Point(5, 5)));
        entityData.setComponent(furniture, new Position(0, new Vector3f(5, 1.2f, 6)));

        run(200);

        assertTrue(steamTimes.size() >= 200 / 24, "Steam at least every 24 seconds, got " + steamTimes);
        assertTrue(steamTimes.get(0) < 4.5, "The first steam comes within four seconds, got " + steamTimes);
        for (int i = 1; i < steamTimes.size(); i++) {
            double interval = steamTimes.get(i) - steamTimes.get(i - 1);
            assertTrue(interval >= 8 && interval < 24, "8 to 24 seconds apart, got " + interval);
        }

        // The steam rises from the floor of the furniture tile, and that is where it is heard
        Vector3f place = new Vector3f(5, WorldUtils.FLOOR_HEIGHT, 6);
        assertEquals(Set.of(WORKSHOP_STEAM + " at " + place), Set.copyOf(effects));
        assertEquals(Set.of(GameEventType.WORKSHOP_STEAM + " " + ThingFlag.ROOM + " " + WORKSHOP + " at " + place), Set.copyOf(events));
        assertEquals(effects.size(), events.size());

        // The timer is game state, it is kept on the room
        assertNotNull(entityData.getComponent(room, WorkshopSteam.class));
    }

    @Test
    public void aBucketSpillsLavaEveryEightToTwentyFourSeconds() {
        EntityId room = entityData.createEntity();
        entityData.setComponent(room, new RoomComponent(WORKSHOP, false, new Point(5, 5)));
        entityData.setComponents(furniture, new ObjectComponent(STEEL_BUCKET, null), new Position(0, new Vector3f(5, 1.2f, 6)));

        List<Double> spillTimes = new ArrayList<>();
        for (int tick = 0; tick < 200 * TICKS_PER_SECOND; tick++) {
            gameTime += 1d / TICKS_PER_SECOND;
            int before = events.size();
            system.processTick(1f / TICKS_PER_SECOND);
            if (events.subList(before, events.size()).contains(GameEventType.LAVA_SPILL + " " + furniture)) {
                spillTimes.add(gameTime);
            }
        }

        assertTrue(spillTimes.size() >= 200 / 24, "A spill at least every 24 seconds, got " + spillTimes);
        assertTrue(spillTimes.get(0) < 4.5, "The first spill comes within four seconds, got " + spillTimes);
        for (int i = 1; i < spillTimes.size(); i++) {
            double interval = spillTimes.get(i) - spillTimes.get(i - 1);
            assertTrue(interval >= 8 && interval < 24, "8 to 24 seconds apart, got " + interval);
        }

        // The view pours the effect from the bucket's model, the hiss is at the bucket
        String hiss = GameEventType.WORKSHOP_STEAM + " " + ThingFlag.ROOM + " " + WORKSHOP + " at " + new Vector3f(5, 1.2f, 6);
        assertEquals(spillTimes.size(), events.stream().filter(hiss::equals).count());
    }

    @Test
    public void onlyAStandingWorkshopWithFurnitureSteams() {
        EntityId destroyed = entityData.createEntity();
        entityData.setComponent(destroyed, new RoomComponent(WORKSHOP, true, new Point(5, 5)));
        entityData.setComponent(furniture, new Position(0, new Vector3f(5, 1, 6)));
        run(60);
        assertEquals(List.of(), effects, "A destroyed Workshop is quiet");

        // Another room
        manufacturer = false;
        entityData.setComponent(destroyed, new RoomComponent(WORKSHOP, false, new Point(5, 5)));
        run(60);
        assertEquals(List.of(), effects, "Only the Workshop steams");

        // A Workshop too small for furniture
        manufacturer = true;
        entityData.removeComponent(furniture, Position.class);
        run(60);
        assertEquals(List.of(), effects, "The steam needs a furniture tile");
        assertEquals(List.of(), events);
    }

    private void run(int seconds) {
        for (int tick = 0; tick < seconds * TICKS_PER_SECOND; tick++) {
            gameTime += 1d / TICKS_PER_SECOND;
            int before = effects.size();
            system.processTick(1f / TICKS_PER_SECOND);
            if (effects.size() > before) {
                steamTimes.add(gameTime);
            }
        }
    }

    private IKwdFile kwdFile() {
        GameLevel level = CreatureSleepFixtures.level(TICKS_PER_SECOND);
        return (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getGameLevel" ->
                level;
            case "getObject" ->
                GameObjectFixtures.objectWithEffect(STEEL_BUCKET, 69);
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
    }

    private IMapController mapController() {
        IRoomController room = (IRoomController) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IRoomController.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "hasObjectControl" ->
                manufacturer && args[0] == ObjectType.MANUFACTURER;
            case "getRoom" ->
                workshop;
            case "getFloorFurniture" ->
                entityData.getComponent(furniture, Position.class) != null ? Set.of(furniture) : Set.of();
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        return (IMapController) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IMapController.class},
                (proxy, method, args) -> {
                    assertEquals("getRoomController", method.getName());
                    return room;
                });
    }

    private GameEventService gameEventService() {
        return (GameEventService) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{GameEventService.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("emitEffect")) {
                        effects.add(args[0] + " at " + args[1]);
                    } else if (args.length == 2) {
                        events.add(args[0] + " " + args[1]);
                    } else {
                        events.add(args[0] + " " + args[1] + " " + args[2] + " at " + args[3]);
                    }
                    return null;
                });
    }

}
