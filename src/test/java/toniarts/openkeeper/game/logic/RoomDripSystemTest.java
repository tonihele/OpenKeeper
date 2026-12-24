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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.game.component.RoomDrips;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.map.WallSection;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Water drips from the ceiling of a Combat Pit and a Torture Chamber, and flies
 * buzz in them (DKII.EXE 0x4D7A60 and 0x4F1D60)
 */
class RoomDripSystemTest {

    private static final int TICKS_PER_SECOND = 4;
    private static final short TORTURE_CHAMBER = 12;
    private static final short CASINO = 15;
    private static final short COMBAT_PIT = 16;
    private static final int DRIP = 90;
    private static final int FLIES = 52;

    private record Effect(int id, Vector3f position, double time) {

    }

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final EntityId roomId = entityData.createEntity();
    private final List<Effect> effects = new ArrayList<>();
    private RoomInstance room;
    private double gameTime;
    private final RoomDripSystem system = new RoomDripSystem(entityData, kwdFile(), mapController(), () -> gameTime,
            gameEventService());

    @Test
    void waterDripsWithinFourSecondsAndFliesComeWithinThirtyTwo() {
        build(COMBAT_PIT, false);
        run(600);

        checkIntervals(DRIP, 4);
        checkIntervals(FLIES, 32);

        // The timers are game state, they are kept on the room
        assertNotNull(entityData.getComponent(roomId, RoomDrips.class));
    }

    @Test
    void theFliesStayInTheMiddleAndWaterDripsAlongTheWallsToo() {
        build(TORTURE_CHAMBER, false);

        // The wall to the north of the room, every second tile of it is ornate
        room.setWallSections(List.of(new WallSection(WallSection.WallDirection.SOUTH,
                List.of(new Point(4, 4), new Point(5, 4), new Point(6, 4), new Point(7, 4), new Point(8, 4)))));
        run(6000);

        Set<Vector3f> inside = new HashSet<>();
        for (int x = 5; x <= 7; x++) {
            for (int y = 5; y <= 7; y++) {
                inside.add(new Vector3f(x, WorldUtils.FLOOR_HEIGHT, y));
            }
        }
        assertEquals(inside, positions(FLIES));
        inside.add(new Vector3f(5, WorldUtils.FLOOR_HEIGHT, 4));
        inside.add(new Vector3f(7, WorldUtils.FLOOR_HEIGHT, 4));
        assertEquals(inside, positions(DRIP));
    }

    @Test
    void aRuinAndTheOtherRoomsStayDry() {
        build(COMBAT_PIT, true);
        run(60);
        build(CASINO, false);
        run(60);

        assertEquals(List.of(), effects);
    }

    private void checkIntervals(int effectId, int seconds) {
        List<Double> times = effects.stream().filter(effect -> effect.id() == effectId).map(Effect::time).toList();
        assertTrue(times.size() >= 600 / seconds - 1, "Too few: " + times);
        for (int i = 1; i < times.size(); i++) {
            double interval = times.get(i) - times.get(i - 1);
            assertTrue(interval > 0 && interval <= seconds, "Got " + interval);
        }
    }

    private Set<Vector3f> positions(int effectId) {
        Set<Vector3f> positions = new HashSet<>();
        effects.stream().filter(effect -> effect.id() == effectId).forEach(effect -> positions.add(effect.position()));
        return positions;
    }

    /**
     * A room of 5x5 tiles, 3x3 of them inside
     */
    private void build(short id, boolean destroyed) {
        room = new RoomInstance(RoomFixtures.roomWithEffects(id, DRIP, FLIES));
        for (int y = 4; y <= 8; y++) {
            for (int x = 4; x <= 8; x++) {
                room.addCoordinate(new Point(x, y));
            }
        }
        entityData.setComponent(roomId, new RoomComponent(id, destroyed, new Point(6, 6)));
    }

    private void run(int seconds) {
        for (int tick = 0; tick < seconds * TICKS_PER_SECOND; tick++) {
            gameTime += 1d / TICKS_PER_SECOND;
            system.processTick(1f / TICKS_PER_SECOND);
        }
    }

    private IKwdFile kwdFile() {
        GameLevel level = CreatureSleepFixtures.level(TICKS_PER_SECOND);
        return (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> {
                    assertEquals("getGameLevel", method.getName());
                    return level;
                });
    }

    private IMapController mapController() {
        IRoomController controller = (IRoomController) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IRoomController.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getRoomInstance" ->
                room;
            case "getRoom" ->
                room.getRoom();
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        return (IMapController) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IMapController.class},
                (proxy, method, args) -> {
                    assertEquals("getRoomController", method.getName());
                    return controller;
                });
    }

    private GameEventService gameEventService() {
        return (GameEventService) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{GameEventService.class},
                (proxy, method, args) -> {
                    assertEquals("emitEffect", method.getName());
                    effects.add(new Effect((int) args[0], (Vector3f) args[1], gameTime));
                    return null;
                });
    }

}
