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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.CombatPitBody;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.room.CombatPitController;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.tools.convert.map.CombatPitFixtures;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * A knocked out fighter sinks into the floor of the Combat Pit and rises again
 * on the edge of it (DKII.EXE 0x459850 and 0x4599D0)
 */
class CombatPitBodySystemTest {

    private static final int TICKS_PER_SECOND = 4;
    private static final Vector3f PIT_FLOOR = new Vector3f(3.2f, WorldUtils.FLOOR_HEIGHT, 2.9f);

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final EntityId fighter = entityData.createEntity();
    private final List<Vector3f> effects = new ArrayList<>();
    private CombatPitController pit;
    private double gameTime = 100;
    private CombatPitBodySystem system;

    @BeforeEach
    void setUp() {
        IObjectsController objectsController = (IObjectsController) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IObjectsController.class},
                (proxy, method, args) -> method.getName().equals("loadObject") ? entityData.createEntity() : null);

        // 5x5 tiles, the pit itself is the 3x3 in the middle
        RoomInstance room = new RoomInstance(CombatPitFixtures.pitRoom());
        room.setOwnerId(Player.KEEPER1_ID);
        for (int x = 1; x <= 5; x++) {
            for (int y = 1; y <= 5; y++) {
                room.addCoordinate(new Point(x, y));
            }
        }
        pit = new CombatPitController(entityData.createEntity(), entityData, null, room, objectsController, () -> gameTime);
        pit.construct();
        GameLevel level = CreatureSleepFixtures.level(TICKS_PER_SECOND);
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> {
                    assertEquals("getGameLevel", method.getName());
                    return level;
                });
        IMapController mapController = (IMapController) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IMapController.class},
                (proxy, method, args) -> {
                    assertEquals("getRoomControllerByCoordinates", method.getName());
                    return room.hasCoordinate((Point) args[0]) ? pit : null;
                });
        GameEventService events = (GameEventService) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{GameEventService.class},
                (proxy, method, args) -> {
                    assertEquals("emitEffect", method.getName());
                    assertEquals(329, args[0]);
                    effects.add(((Vector3f) args[1]).clone());
                    return null;
                });
        system = new CombatPitBodySystem(entityData, kwdFile, mapController, () -> gameTime, events);
    }

    @Test
    void theBodySinksAndRisesOnTheEdgeOfThePit() {
        entityData.setComponents(fighter, new Position(1, PIT_FLOOR), new Unconscious(gameTime));

        // It lies where it fell for ten ticks
        tick(10);
        assertNull(entityData.getComponent(fighter, CombatPitBody.class));
        assertEquals(List.of(), effects);
        tick(1);
        assertEquals(List.of(PIT_FLOOR), effects);

        // An eighth of a tile a tick down
        tick(4);
        assertEquals(PIT_FLOOR.add(0, -0.5f, 0), position());
        assertEquals(1, effects.size());
        tick(4);
        Vector3f place = position();
        assertEquals(WorldUtils.UNDERFLOOR_HEIGHT, place.y);
        assertTrue(pit.getSpectatorTiles().contains(WorldUtils.vectorToPoint(place)), "Not on the edge: " + place);
        assertEquals(List.of(PIT_FLOOR, place), effects);

        // And up again, there it stays
        tick(4);
        assertEquals(place.add(0, 0.5f, 0), position());
        assertNotNull(entityData.getComponent(fighter, CombatPitBody.class));
        tick(40);
        assertEquals(place.add(0, 1, 0), position());
        assertNull(entityData.getComponent(fighter, CombatPitBody.class));
        assertEquals(2, effects.size());
    }

    @Test
    void aBodyElsewhereAndACarriedOneStayWhereTheyAre() {
        Vector3f edge = new Vector3f(1, WorldUtils.FLOOR_HEIGHT, 1);
        EntityId carried = entityData.createEntity();
        entityData.setComponents(fighter, new Position(0, edge), new Unconscious(gameTime));
        entityData.setComponents(carried, new Position(0, PIT_FLOOR), new Unconscious(gameTime), new HauledBy(fighter));

        tick(40);

        assertEquals(List.of(), effects);
        assertEquals(edge, position());
        assertEquals(PIT_FLOOR, entityData.getComponent(carried, Position.class).position);
    }

    @Test
    void aWorkerPullsTheSinkingBodyUp() {
        entityData.setComponents(fighter, new Position(0, PIT_FLOOR), new Unconscious(gameTime));
        tick(15);
        assertEquals(PIT_FLOOR.add(0, -0.5f, 0), position());

        entityData.setComponent(fighter, new HauledBy(entityData.createEntity()));
        tick(4);

        assertEquals(PIT_FLOOR, position());
        assertNull(entityData.getComponent(fighter, CombatPitBody.class));
    }

    @Test
    void aFighterThatIsAwakeAgainIsNoBody() {
        entityData.setComponents(fighter, new Position(0, PIT_FLOOR), new Unconscious(gameTime));
        tick(12);
        assertNotNull(entityData.getComponent(fighter, CombatPitBody.class));

        entityData.removeComponent(fighter, Unconscious.class);
        tick(1);

        assertNull(entityData.getComponent(fighter, CombatPitBody.class));
    }

    private Vector3f position() {
        return entityData.getComponent(fighter, Position.class).position;
    }

    private void tick(int ticks) {
        for (int i = 0; i < ticks; i++) {
            gameTime += 1d / TICKS_PER_SECOND;
            system.processTick(1f / TICKS_PER_SECOND);
        }
    }

}
