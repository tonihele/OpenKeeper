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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.simsilica.es.EntityData;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.utils.Point;

/**
 * The sound log of the game events the server emits, on a proxy level with a few sound categories.
 */
class SoundLogTest {

    private final List<SoundLog.Entry> log = new ArrayList<>();
    private ServerGameEventService service;

    private void serviceAtTick(long tick) {
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> method.getName().equals("getCreature") && (short) args[0] == 1
                        ? SoundFixtures.creature("IMP_BANK") : null);
        // The game events reach the players through the player service, the world logs them there
        PlayerService players = (PlayerService) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{PlayerService.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("sendEvent")) {
                        GameEvent event = new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (Integer) args[2],
                                (ThingFlag) args[3], (Integer) args[4], (com.simsilica.es.EntityId) args[5], (Point) args[6]);
                        log.addAll(SoundLog.describe(tick, event, (Short) args[7], level));
                    }
                    return null;
                });
        EntityData data = new DefaultEntityData();
        service = new ServerGameEventService(data, players);
    }

    @Test
    void aGameEventWithASoundIsLoggedWithItsCategoryEventPositionAndTick() {
        serviceAtTick(42);
        service.emit(GameEventType.CREATURE_HURT, ThingFlag.CREATURE, 1, new Point(2, 3));

        assertEquals(1, log.size());
        SoundLog.Entry entry = log.get(0);
        assertEquals(SoundLog.SOUND, entry.kind());
        Map<String, Object> fields = entry.fields();
        assertEquals(42L, fields.get("tick"));
        assertEquals("CREATURE_HURT", fields.get("event"));
        assertEquals("IMP_BANK", fields.get("category"));
        assertEquals(ThingSounds.CREATURE_HIT, fields.get("soundEvent"));
        assertEquals(Map.of("x", 2, "y", 3), fields.get("tile"));
        assertEquals(Map.of("kind", "CREATURE", "id", 1), fields.get("subject"));
        assertNull(fields.get("player"), "null means all players");
        assertNull(fields.get("entity"));
    }

    @Test
    void aGameEventWithoutASoundIsLoggedAsMissing() {
        serviceAtTick(7);
        // A creature type without a sound category
        service.emit(GameEventType.CREATURE_HURT, ThingFlag.CREATURE, 9, new Point(1, 1));

        assertEquals(1, log.size());
        SoundLog.Entry missing = log.get(0);
        assertEquals(SoundLog.SOUND_MISSING, missing.kind());
        assertEquals(7L, missing.fields().get("tick"));
        assertEquals("CREATURE_HURT", missing.fields().get("event"));
        assertEquals(Map.of("kind", "CREATURE", "id", 9), missing.fields().get("subject"));
    }
}
