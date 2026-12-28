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
package toniarts.openkeeper.mcp;

import com.jme3.math.Vector3f;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.EventLog;
import toniarts.openkeeper.game.controller.SyntheticWorld;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.game.state.loop.GameLoopManager;
import toniarts.openkeeper.game.state.session.GameSessionListener;
import toniarts.openkeeper.game.state.session.GameSessionServerService;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

/**
 * The source of the running game and the read tools on it, without a GUI: the game loops of the real
 * {@link GameLoopManager} on the synthetic level, which are not started (the tools read through the same hold of
 * the loops that a running game uses).
 */
class RunningGameSourceTest {

    private final McpJsonMapper json = McpWorldServer.jsonMapper();
    private SyntheticWorld synthetic;
    private GameLoopManager loop;
    private EventLog log;
    private RunningGameSource source;
    private WorldTools tools;
    private EntityData data;

    @BeforeEach
    void setUp() {
        synthetic = new SyntheticWorld(32, 24, 1);
        data = new DefaultEntityData();
        GameSessionServerService service = (GameSessionServerService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{GameSessionServerService.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getServerEntityData" -> data;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "test service";
                    default -> method.getReturnType() == boolean.class ? (Object) false : method.getReturnType() == int.class ? (Object) 0 : null;
                });
        // The loops want the plug of the dungeon heart, which the synthetic level has no use for
        IKwdFile level = synthetic.level();
        GameObject plug = GameObjectFixtures.gameObject(FiveByFiveRotatedController.OBJECT_PLUG_ID, new ArtResource());
        IKwdFile withPlug = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getObject") && args != null && ((Number) args[0]).intValue() == FiveByFiveRotatedController.OBJECT_PLUG_ID) {
                        return plug;
                    }
                    try {
                        method.setAccessible(true);
                        return method.invoke(level, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        loop = new GameLoopManager(withPlug, service, null, false);
        log = RunningGameSource.newLog(loop, EventLog.Texts.load(null, null));
        source = new RunningGameSource(loop, log);
        tools = WorldTools.forSource(json, () -> source);
    }

    @AfterEach
    void tearDown() {
        synthetic.close();
    }

    private EntityId creature(short owner, int x, int y) {
        EntityId id = data.createEntity();
        data.setComponents(id, new CreatureComponent(), new Owner(owner, owner), new Position(0f, new Vector3f(x, 0, y)));
        return id;
    }

    private Map<String, Object> ok(String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        McpSchema.CallToolResult result = tools.call(name, arguments);
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        assertFalse(result.isError(), () -> name + " failed: " + text);
        try {
            return json.readValue(text, new TypeRef<Map<String, Object>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void theBridgeHasTheFiveReadTools() {
        assertEquals(List.of("level_status", "level_summary", "level_creatures", "level_map", "level_loose_gold", "level_boxes", "level_tile", "level_attacks", "level_research", "level_tasks", "level_compare_strength", "level_can_dig", "level_dig_path", "level_line_of_sight", "level_portal_creatures", "level_available", "level_room_forecast", "level_events"),
                tools.definitions().stream().map(McpSchema.Tool::name).toList());
    }

    @Test
    void readingHoldsTheLoopsAndThrowsNothingAway() {
        AtomicBoolean ran = new AtomicBoolean();
        String value = source.read(() -> {
            ran.set(true);
            return "read";
        });
        assertEquals("read", value);
        assertTrue(ran.get());
        // The hold is reentrant: a read inside a read does not deadlock
        assertEquals(2, source.<Integer>read(() -> source.read(() -> 2)));
    }

    @Test
    void theStatusShowsTheLevelAndItsPlayers() {
        Map<String, Object> status = ok("level_status");
        assertTrue(status.containsKey("level"));
        assertTrue(status.containsKey("players"));
        assertEquals(Map.of("ended", false, "won", false), status.get("result"));
        assertEquals(source.game().getLevelInfo().getPlayers().size(), ((List<?>) status.get("players")).size());
    }

    @Test
    void theEndedResultIsReportedAsDeliveredWhenAClientReadsIt() {
        // The game waits for this at the level end, see docs/mcp-world.md
        AtomicInteger delivered = new AtomicInteger();
        source.onResultDelivered(delivered::incrementAndGet);

        ok("level_status");
        ok("level_events");
        assertEquals(0, delivered.get(), "nothing has ended yet");

        source.game().endGame(McpBridgeState.KEEPER, true);
        assertEquals(true, ((Map<?, ?>) ok("level_status").get("result")).get("ended"));
        assertEquals(1, delivered.get(), "the status with result.ended counts as read");

        log.end(true, McpBridgeState.KEEPER);
        ok("level_events");
        assertEquals(2, delivered.get(), "so does the end event");
    }

    @Test
    void theCreaturesAreTheServersCreaturesAndCanBeFilteredByOwner() {
        creature((short) 3, 5, 5);
        creature((short) 3, 6, 5);
        creature((short) 4, 20, 10);

        Map<String, Object> all = ok("level_creatures");
        assertEquals(3, ((Number) all.get("count")).intValue());
        Map<String, Object> theirs = ok("level_creatures", "owner", 4);
        assertEquals(1, ((Number) theirs.get("count")).intValue());
        Map<?, ?> first = (Map<?, ?>) ((List<?>) all.get("creatures")).get(0);
        assertEquals(List.of(5, 5), first.get("tile"));
        assertEquals(3, ((Number) first.get("owner")).intValue());
    }

    @Test
    void aTileShowsTheTerrain() {
        Map<String, Object> tile = ok("level_tile", "x", 1, "y", 1);
        assertEquals(List.of(1, 1), tile.get("tile"));
        assertTrue(tile.containsKey("terrain"));
        assertTrue(tile.containsKey("entities"));
    }

    @Test
    void theEventsComeFromTheLogAndFlagChangesAreSeenOnTheNextRead() {
        source.read(() -> null);
        log.message(1, (short) 3);
        log.speech(2, true);
        log.end(true, (short) 3);

        Map<String, Object> events = ok("level_events");
        List<?> list = (List<?>) events.get("events");
        assertEquals(List.of("message", "speech", "end"), list.stream().map(e -> ((Map<?, ?>) e).get("type")).toList());
        assertEquals(3, ((Number) events.get("last")).intValue());
        assertEquals("won by player 3", ((Map<?, ?>) list.get(2)).get("text"));
        assertEquals(1, ((List<?>) ok("level_events", "after", 2).get("events")).size());
    }

    @Test
    void lastShownIsTheNewestEntryOfTheListAndNotTheSoundEntriesLast() {
        source.read(() -> null);
        log.message(1, (short) 3);
        log.logSounds(new toniarts.openkeeper.game.event.GameEvent(toniarts.openkeeper.game.event.GameEventType.CREATURE_HURT,
                toniarts.openkeeper.game.event.GameEvent.ThingFlag.CREATURE, 1, null, 0, null, new toniarts.openkeeper.utils.Point(1, 1)), null);

        Map<String, Object> events = ok("level_events");
        assertEquals(1, ((List<?>) events.get("events")).size());
        assertEquals(1, ((Number) events.get("lastShown")).intValue());
        assertTrue(((Number) events.get("last")).intValue() > 1, String.valueOf(events));
        // Following lastShown, nothing is listed and lastShown stays
        Map<String, Object> next = ok("level_events", "after", 1);
        assertEquals(List.of(), next.get("events"));
        assertEquals(1, ((Number) next.get("lastShown")).intValue());
    }

    /** An attack event as the {@link AttackWatcher} writes it */
    private void attack(String text, long tick, long target, long... attackers) {
        List<Map<String, Object>> by = new java.util.ArrayList<>();
        for (long attacker : attackers) {
            by.add(Map.of("id", attacker, "kind", "creature"));
        }
        log.log("attack", text, Map.of("tick", tick, "target", Map.of("id", target, "kind", "creature"), "attackers", by));
    }

    /** A sound entry of the creature {@code entity}; 57 and 58 are also used as thing type ids, which are no creatures */
    private void sound(toniarts.openkeeper.game.event.GameEventType type, long entity) {
        log.logSounds(new toniarts.openkeeper.game.event.GameEvent(type,
                toniarts.openkeeper.game.event.GameEvent.ThingFlag.CREATURE, 57,
                toniarts.openkeeper.game.event.GameEvent.ThingFlag.CREATURE, 57,
                new com.simsilica.es.EntityId(entity), new toniarts.openkeeper.utils.Point(1, 1)), null);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> eventsOf(Object... keysAndValues) {
        return (List<Map<String, Object>>) ok("level_events", keysAndValues).get("events");
    }

    private static List<Object> texts(List<Map<String, Object>> events) {
        return events.stream().map(e -> e.get("text")).toList();
    }

    @Test
    void theEventsOfOneCreatureAreThoseItTakesPartInAsTargetOrAttacker() {
        source.read(() -> null);
        log.message(1, (short) 3);
        attack("57 is attacked", 1, 57, 90);
        attack("57 attacks", 2, 60, 91, 57);
        attack("others", 3, 61, 92);

        assertEquals(List.of("57 is attacked", "57 attacks"), texts(eventsOf("ids", List.of(57))));
        assertEquals(List.of("57 is attacked", "57 attacks", "others"), texts(eventsOf("ids", List.of(57, 92))));
        // Nothing is asked of the world, so a creature that is gone is found too, and an unknown one has nothing
        assertEquals(List.of(), eventsOf("ids", List.of(12345)));
        // Without 'ids' the answer is the whole log
        assertEquals(4, eventsOf().size());
    }

    @Test
    void aSoundEntryBelongsToTheCreatureOfItsEntityNotOfItsThingTypes() {
        source.read(() -> null);
        sound(toniarts.openkeeper.game.event.GameEventType.CREATURE_DIE, 70);

        String kinds = "sound,sound_missing";
        assertFalse(eventsOf("kind", kinds, "ids", List.of(70)).isEmpty());
        assertEquals(List.of(), eventsOf("kind", kinds, "ids", List.of(57)));
        // The sound log stays opt-in
        assertEquals(List.of(), eventsOf("ids", List.of(70)));
    }

    @Test
    void theCreatureFilterComesBeforeTheLimitAndWorksWithAfterAndTicks() {
        source.read(() -> null);
        attack("first", 10, 57, 90);
        attack("second", 20, 57, 90);
        attack("other", 30, 61, 92);

        Map<String, Object> newest = ok("level_events", "ids", List.of(57), "limit", 1);
        assertEquals("second", ((Map<?, ?>) ((List<?>) newest.get("events")).get(0)).get("text"));
        assertEquals(1, ((Number) newest.get("skipped")).intValue());
        assertEquals(2, ((Number) newest.get("lastShown")).intValue());

        Map<String, Object> next = ok("level_events", "ids", List.of(57), "after", 2);
        assertEquals(List.of(), next.get("events"));
        assertEquals(2, ((Number) next.get("lastShown")).intValue());
        attack("third", 40, 57, 90);
        assertEquals(List.of("third"), texts(eventsOf("ids", List.of(57), "after", 2)));

        assertEquals(List.of("second"), texts(eventsOf("ids", List.of(57), "fromTick", 15, "toTick", 35)));
        assertEquals(List.of(), eventsOf("ids", List.of(57), "kind", "message"));
    }

    @Test
    void theListenerOfTheBridgeFeedsTheLog() {
        GameSessionListener listener = McpBridgeState.listener(log);
        listener.onShowMessage(7);
        listener.onPlaySpeech(5, false, false, 0);
        listener.onSetWidescreen(true);
        listener.onGameEnded(false);
        // Everything else is ignored, also the methods of Object
        listener.onGamePaused();
        assertSame(listener, listener);
        assertEquals(listener.hashCode(), listener.hashCode());

        List<?> events = (List<?>) ok("level_events").get("events");
        assertEquals(List.of("message", "speech", "widescreen", "end"),
                events.stream().map(e -> ((Map<?, ?>) e).get("type")).toList());
        assertTrue(((Map<?, ?>) events.get(1)).get("text").toString().startsWith("speech 5 (no text)"));
        assertEquals("lost by player 3", ((Map<?, ?>) events.get(3)).get("text"));
    }

    @Test
    void withoutAGameTheToolsSaySo() {
        WorldTools none = WorldTools.forSource(json, () -> {
            throw new ToolException("no game is running yet");
        });
        McpSchema.CallToolResult result = none.call("level_status", Map.of());
        assertTrue(result.isError());
        assertTrue(((McpSchema.TextContent) result.content().get(0)).text().contains("no game is running"));
    }
}
