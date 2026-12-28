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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import com.simsilica.es.EntityId;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.logic.IGameLogicUpdatable;
import toniarts.openkeeper.utils.WorldUtils;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * The level tools on campaign level 1 of the user's Dungeon Keeper II files. They need the DK2 folder and the
 * converted assets (see docs/mcp-world.md) and are skipped when those are not configured. Nothing of the game
 * data is part of the repository.
 */
@ExtendWith(Dk2SettingGuard.class)
class RealLevelTest {

    private static final long KEEPER = 3;
    private static final short KEEPER_SHORT = 3;

    private final McpJsonMapper json = McpWorldServer.jsonMapper();
    private WorldTools tools;
    private LevelConfig config;
    private LevelWorld world;

    @BeforeEach
    void setUp() {
        config = LevelConfig.fromEnvironment();
        try {
            config.resolve("1");
        } catch (ToolException e) {
            // Says which path is missing, so that a skipped run is not mistaken for a passed one
            assumeTrue(false, "SKIPPED, no Dungeon Keeper II data: DK2 folder = " + config.dk2Folder() + " (set "
                    + LevelConfig.DK2_PROPERTY + " or " + LevelConfig.DK2_ENVIRONMENT + "), converted assets = "
                    + config.assetsFolder() + " (set " + LevelConfig.ASSETS_PROPERTY + " or " + LevelConfig.ASSETS_ENVIRONMENT
                    + "): " + e.getMessage());
        }
        tools = new WorldTools(json, () -> config);
    }

    @AfterEach
    void tearDown() {
        if (tools != null) {
            tools.close();
        }
        if (world != null) {
            world.close();
        }
    }

    /** A level of its own, for what the tools can't reach */
    private LevelWorld loadWorld() {
        LevelConfig.Source source = config.resolve("1");
        world = new LevelWorld(source.dk2(), source.mapFile(), source.name(), source.textsFolder(), source.textsName(), 1, 1);
        return world;
    }

    /** A system of the game logic that always fails */
    private static final class FailingSystem implements IGameLogicUpdatable {

        @Override
        public void start() {
        }

        @Override
        public void stop() {
        }

        @Override
        public void processTick(float tpf) {
            throw new IllegalStateException("broken on purpose");
        }
    }

    // ------------------------------------------------------------ helpers
    private McpSchema.CallToolResult raw(String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return tools.call(name, arguments);
    }

    private static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    private Map<String, Object> ok(String name, Object... keysAndValues) {
        McpSchema.CallToolResult result = raw(name, keysAndValues);
        assertFalse(result.isError(), () -> name + " failed: " + text(result));
        try {
            return json.readValue(text(result), new TypeRef<Map<String, Object>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String error(String name, Object... keysAndValues) {
        McpSchema.CallToolResult result = raw(name, keysAndValues);
        assertTrue(result.isError(), () -> name + " should fail: " + text(result));
        return text(result);
    }

    @SuppressWarnings("unchecked")
    private static <T> T get(Object map, String key) {
        return (T) ((Map<String, Object>) map).get(key);
    }

    private List<Map<String, Object>> creatures(Object... filter) {
        return get(ok("level_creatures", filter), "creatures");
    }

    // ------------------------------------------------------------ the tests
    @Test
    void loadsLevelOneAndPlaysIt() {
        Map<String, Object> loaded = ok("load_level", "level", "1");
        assertEquals("level1", loaded.get("level"));
        assertEquals(KEEPER, ((Number) loaded.get("keeper")).longValue());
        assertTrue(((Number) get(loaded.get("map"), "width")).intValue() > 0);
        assertTrue(((List<?>) loaded.get("roomTypes")).contains("Lair"));

        // The start of the level: the keeper's imps and no gold yet
        List<Map<String, Object>> own = creatures("owner", KEEPER);
        assertFalse(own.isEmpty());
        assertTrue(own.stream().anyMatch(c -> c.get("type").equals("Imp")));
        Map<String, Object> status = ok("level_status");
        assertEquals(0, ((Number) status.get("ticks")).intValue());
        assertEquals(Map.of("ended", false, "won", false), status.get("result"));

        // The script tells the player what to do: speech with its text, and flags change
        Map<String, Object> step = ok("level_step", "seconds", 30);
        assertEquals(120, ((Number) step.get("ticks")).intValue());
        assertFalse(step.containsKey("errors"), () -> String.valueOf(step.get("errors")));
        Map<String, Object> events = ok("level_events");
        List<Map<String, Object>> list = get(events, "events");
        assertTrue(list.stream().anyMatch(e -> e.get("type").equals("speech")), () -> String.valueOf(list));
        assertTrue(((Number) get(ok("level_events", "after", 1000), "last")).longValue() >= list.size());

        // Tile info: a floor tile of the dungeon and a tagged tile
        Map<String, Object> tile = ok("level_tile", "x", 14, "y", 28);
        assertNotNull(tile.get("terrain"));
        assertEquals(false, tile.get("solid"));
        assertEquals(KEEPER, ((Number) tile.get("owner")).longValue());
        assertEquals("Dungeon Heart", get(tile.get("room"), "type"));
    }

    @Test
    void theTutorialsFlashingTilesAreInTheStatusAndAgreeWithTheTiles() {
        ok("load_level", "level", "1");
        // The script lets tiles flash with speech 5 ("click on the flashing seam"): wait for the speech, not for a tick
        boolean spoken = false;
        for (int i = 0; i < 20 && !spoken; i++) {
            ok("level_step", "seconds", 30);
            List<Map<String, Object>> speeches = get(ok("level_events", "kind", "speech"), "events");
            spoken = speeches.stream().anyMatch(e -> String.valueOf(e.get("text")).startsWith("speech 5:"));
        }
        assertTrue(spoken, () -> "level 1 should tell the player where to dig (speech 5): " + ok("level_events", "kind", "speech,flash"));

        Map<String, Object> status = ok("level_status");
        List<List<Number>> flashed = get(status, "flashedTiles");
        assertFalse(flashed.isEmpty(), () -> String.valueOf(status));
        assertEquals(flashed.size(), ((Number) status.get("flashedCount")).intValue());
        for (List<Number> tile : flashed) {
            assertEquals(true, ok("level_tile", "x", tile.get(0), "y", tile.get(1)).get("flashed"), () -> "tile " + tile);
        }
        // The first target of the tutorial is the seam of gold
        assertTrue(flashed.stream().anyMatch(t -> t.get(0).intValue() == 14 && t.get(1).intValue() == 24), () -> String.valueOf(flashed));
        List<Map<String, Object>> events = get(ok("level_events", "kind", "flash"), "events");
        assertFalse(events.isEmpty());
        assertTrue(String.valueOf(events.get(0).get("text")).startsWith("on for player " + KEEPER), () -> String.valueOf(events));
    }

    @Test
    void tagsTilesAndHandlesTheHand() {
        ok("load_level", "level", "1");
        ok("level_step", "ticks", 4);

        // Tagging: the answer counts the tagged tiles, untagging takes them back
        Map<String, Object> tagged = ok("level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24);
        assertEquals(1, ((Number) tagged.get("tagged")).intValue());
        assertEquals(true, ok("level_tile", "x", 14, "y", 24).get("tagged"));
        assertEquals(0, ((Number) ok("level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24, "tag", false).get("tagged")).intValue());

        // The hand: pick an imp up and put it back on its tile
        Map<String, Object> imp = creatures("owner", KEEPER).stream().filter(c -> c.get("type").equals("Imp")).findFirst().orElseThrow();
        long id = ((Number) imp.get("id")).longValue();
        List<Number> at = get(imp, "tile");
        assertTrue(error("level_drop", "id", id, "x", at.get(0), "y", at.get(1)).contains("not in the hand"));
        assertEquals(true, ok("level_pick_up", "id", id).get("inHand"));
        assertTrue(error("level_pick_up", "id", id).contains("in the hand already"));
        ok("level_step", "ticks", 4);
        Map<String, Object> dropped = ok("level_drop", "id", id, "x", at.get(0), "y", at.get(1));
        assertEquals(false, dropped.get("inHand"));

        // What the game doesn't allow is a tool error
        assertTrue(error("level_pick_up", "id", 999999999).contains("no creature"));
        assertTrue(error("level_build_room", "type", "Lair", "x1", 1, "y1", 1, "x2", 2, "y2", 2).length() > 0);
        assertTrue(error("level_build_room", "type", "Nothing", "x1", 1, "y1", 1, "x2", 2, "y2", 2).contains("unknown room type"));
        assertTrue(error("level_tile", "x", 100000, "y", 1).contains("'x' must be from 0 to"));
    }

    @Test
    void anUnknownLevelIsAToolErrorAndALevelCanBeReloaded() {
        assertTrue(error("load_level", "level", "level99").contains("has no level 'level99'"));
        ok("load_level", "level", "1", "seed", 3);
        ok("level_step", "ticks", 8);
        Map<String, Object> again = ok("load_level", "level", "level1");
        assertEquals("level1", again.get("level"));
        assertEquals(0, ((Number) ok("level_status").get("ticks")).intValue());
    }

    @Test
    void diggingEarnsGoldAndARoomIsBuilt() {
        // The first seam of the tutorial, then the cave for the lair, like a player does. With 4 substeps the
        // imps dig as they do in the game
        ok("load_level", "level", "1", "substeps", 4);
        ok("level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24);
        ok("level_step", "seconds", 40);
        List<Map<String, Object>> players = get(ok("level_status"), "players");
        Map<String, Object> keeper = players.stream().filter(p -> ((Number) p.get("id")).longValue() == KEEPER).findFirst().orElseThrow();
        assertTrue(((Number) keeper.get("gold")).intValue() > 0, () -> String.valueOf(keeper));

        ok("level_tag_tiles", "x1", 8, "y1", 26, "x2", 10, "y2", 30);
        ok("level_step", "seconds", 60);
        // 9 tiles at 300 gold are what the first seam pays for
        Map<String, Object> built = ok("level_build_room", "type", "Lair", "x1", 8, "y1", 26, "x2", 10, "y2", 28);
        assertEquals("Lair", built.get("room"));
        ok("level_step", "seconds", 20);
        List<Map<String, Object>> rooms = get(ok("level_status"), "rooms");
        assertTrue(rooms.stream().anyMatch(r -> r.get("type").equals("Lair")), () -> String.valueOf(rooms));
    }

    @Test
    void theSoundLogShowsTheSoundsOfTheGameEvents() {
        // Digging, claiming and building make game events, with 4 substeps the imps work as in the game
        ok("load_level", "level", "1", "substeps", 4);
        ok("level_tag_tiles", "x1", 14, "y1", 24, "x2", 14, "y2", 24);
        ok("level_step", "seconds", 60);
        ok("level_tag_tiles", "x1", 8, "y1", 26, "x2", 10, "y2", 30);
        ok("level_step", "seconds", 60);
        long ticks = ((Number) ok("level_status").get("ticks")).longValue();

        // The sound log is opt-in, the plain log has none of it
        List<Map<String, Object>> plain = get(ok("level_events", "limit", 5000), "events");
        assertTrue(plain.stream().noneMatch(e -> e.get("type").toString().startsWith("sound")), () -> String.valueOf(plain));

        List<Map<String, Object>> sounds = get(ok("level_events", "kind", "sound", "limit", 20000), "events");
        assertFalse(sounds.isEmpty(), "level 1 plays sounds");
        for (Map<String, Object> sound : sounds) {
            assertEquals("sound", sound.get("type"));
            assertTrue(((Number) sound.get("tick")).longValue() >= 0 && ((Number) sound.get("tick")).longValue() <= ticks, () -> String.valueOf(sound));
            assertFalse(sound.get("event").toString().isEmpty());
            assertFalse(sound.get("category").toString().isEmpty(), () -> String.valueOf(sound));
            assertTrue(((Number) sound.get("soundEvent")).intValue() > 0, () -> String.valueOf(sound));
            assertTrue(sound.containsKey("tile") && sound.containsKey("player") && sound.containsKey("entity"));
        }
        // Sounds of a tick range
        long middle = ticks / 2;
        List<Map<String, Object>> late = get(ok("level_events", "kind", "sound", "fromTick", middle, "limit", 20000), "events");
        assertTrue(late.size() < sounds.size() && late.stream().allMatch(e -> ((Number) e.get("tick")).longValue() >= middle));

        List<Map<String, Object>> missing = get(ok("level_events", "kind", "sound_missing", "limit", 20000), "events");
        Map<String, Integer> byCategory = new java.util.TreeMap<>();
        Map<String, Integer> byEvent = new java.util.TreeMap<>();
        for (Map<String, Object> sound : sounds) {
            byCategory.merge(sound.get("category").toString(), 1, Integer::sum);
            byEvent.merge(sound.get("category") + "/" + sound.get("event") + "/" + sound.get("soundEvent"), 1, Integer::sum);
        }
        Map<String, Integer> misses = new java.util.TreeMap<>();
        for (Map<String, Object> miss : missing) {
            misses.merge(miss.get("event") + " " + miss.get("subject") + " " + miss.get("reason"), 1, Integer::sum);
        }
        System.out.println("SOUNDLOG level 1 after " + ticks + " ticks: " + sounds.size() + " sounds, " + missing.size() + " misses");
        System.out.println("SOUNDLOG categories " + byCategory);
        System.out.println("SOUNDLOG events " + byEvent);
        System.out.println("SOUNDLOG misses " + misses);
    }

    @Test
    void theSharedReadToolsOnTheWorldAnswerLikeTheLevelTools() {
        // The same level at tick 0, once through load_level and once as a WorldSource of its own world
        ok("load_level", "level", "1");
        Map<String, Object> viaLevelTools = ok("level_status");
        List<Map<String, Object>> creaturesViaLevelTools = creatures();

        LevelWorld w = loadWorld();
        WorldTools shared = WorldTools.forSource(json, () -> w);
        assertEquals(List.of("level_status", "level_summary", "level_creatures", "level_map", "level_loose_gold", "level_boxes", "level_tile", "level_attacks", "level_research", "level_tasks", "level_compare_strength", "level_can_dig", "level_dig_path", "level_line_of_sight", "level_portal_creatures", "level_available", "level_room_forecast", "level_events"),
                shared.definitions().stream().map(McpSchema.Tool::name).toList());
        Map<String, Object> viaSource = parse(shared.call("level_status", Map.of()));
        assertEquals(viaLevelTools, viaSource);
        assertEquals(creaturesViaLevelTools.size(), ((Number) get(parse(shared.call("level_creatures", Map.of())), "count")).intValue());

        // The events: what the world logs is read through the source
        w.step(40);
        Map<String, Object> events = parse(shared.call("level_events", Map.of()));
        assertEquals(w.lastEvent(), ((Number) events.get("last")).longValue());
        Map<String, Object> tile = parse(shared.call("level_tile", Map.of("x", 5, "y", 5)));
        assertEquals(List.of(5, 5), tile.get("tile"));
    }

    private Map<String, Object> parse(McpSchema.CallToolResult result) {
        assertFalse(result.isError(), () -> text(result));
        try {
            return json.readValue(text(result), new TypeRef<Map<String, Object>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void theErrorsOfTheGameLogicAreReported() throws ReflectiveOperationException {
        LevelWorld w = loadWorld();
        w.step(2);
        assertTrue(w.errors().isEmpty(), () -> String.valueOf(w.errors()));

        // A system that throws is swallowed by the logic manager, the world still has to report it
        Field field = w.logicManager().getClass().getDeclaredField("updatables");
        field.setAccessible(true);
        ((IGameLogicUpdatable[]) field.get(w.logicManager()))[1] = new FailingSystem();
        w.logicManager().enqueueAction(() -> {
            throw new IllegalArgumentException("queued and broken");
        });
        w.step(1);
        assertEquals("java.lang.IllegalStateException: broken on purpose", w.errors().get("FailingSystem"), () -> String.valueOf(w.errors()));
        assertEquals("java.lang.IllegalArgumentException: queued and broken", w.errors().get("queued action"));
        // The game goes on
        w.step(2);
        assertEquals(5, w.ticks());
    }

    @Test
    void tagsWithReversedCornersLikeWithOrderedOnes() {
        LevelWorld w = loadWorld();
        int ordered = w.tagTiles(13, 23, 15, 25, true);
        assertTrue(ordered > 0, "the rectangle around the first seam has tiles to dig");
        w.tagTiles(13, 23, 15, 25, false);
        assertEquals(0, w.tagTiles(13, 23, 15, 25, false));
        assertEquals(ordered, w.tagTiles(15, 25, 13, 23, true));
        w.tagTiles(15, 25, 13, 23, false);
        assertEquals(ordered, w.tagTiles(13, 25, 15, 23, true));
        assertEquals(ordered, w.tagTiles(15, 23, 13, 25, true));
    }

    @Test
    void theDropUsesTheEnginesChecksForDoors() {
        LevelWorld w = loadWorld();
        w.step(2);
        List<EntityId> imps = w.creatures().stream().filter(c -> w.ownerOf(c) == KEEPER && w.tileOf(c) != null).limit(2).toList();
        assertEquals(2, imps.size());
        for (int i = 0; i < 2; i++) {
            EntityId imp = imps.get(i);
            var tile = w.tileOf(imp);
            assertEquals(null, w.pickUp(imp));
            // A blueprint door is not an obstacle for the engine, a real door is
            boolean blueprint = i == 0;
            EntityId door = w.entityData().createEntity();
            w.entityData().setComponents(door, new Position(0, WorldUtils.pointToVector3f(tile)),
                    new DoorComponent((short) 1, false, blueprint));
            w.step(1);
            String failure = w.drop(imp, tile.x, tile.y);
            if (blueprint) {
                assertEquals(null, failure);
            } else {
                assertTrue(failure.startsWith("something on the tile blocks the drop: a door stands on it"), failure);
            }
        }
    }

    @Test
    void aRefusedDropNamesTheReasonAndANearbyTileThatWorks() {
        LevelWorld w = loadWorld();
        w.step(2);
        EntityId imp = w.creatures().stream().filter(c -> w.ownerOf(c) == KEEPER && w.tileOf(c) != null).findFirst().orElseThrow();
        // Rock, for a worker too
        assertEquals(null, w.pickUp(imp));
        String rock = w.drop(imp, 0, 0);
        assertTrue(rock.contains("the tile is solid"), rock);

        // The middle of the Dungeon Heart is no place for a fighter, but for a worker
        toniarts.openkeeper.utils.Point middle = null;
        for (int x = 1; x < 80 && middle == null; x++) {
            for (int y = 1; y < 80 && middle == null; y++) {
                int fx = x;
                int fy = y;
                boolean heart = w.read(() -> {
                    var tile = w.map().getMapData().getTile(fx, fy);
                    return tile != null && tile.getOwnerId() == KEEPER
                            && w.level().getRoomByTerrain(tile.getTerrainId()) != null
                            && w.level().getRoomByTerrain(tile.getTerrainId()).getTileConstruction() == toniarts.openkeeper.tools.convert.map.Room.TileConstruction._5_BY_5_ROTATED
                            && toniarts.openkeeper.game.controller.DropValidator.isInsideRoom(w.map().getMapData(), tile);
                });
                if (heart) {
                    middle = new toniarts.openkeeper.utils.Point(x, y);
                }
            }
        }
        assertNotNull(middle, "level 1 has a Dungeon Heart");
        String worker = w.drop(imp, middle.x, middle.y);
        assertEquals(null, worker, "a worker is dropped on the middle of the heart");

        // The same imp as a fighter, once it has landed
        w.step(20);
        assertEquals(null, w.pickUp(imp));
        var component = new toniarts.openkeeper.game.component.CreatureComponent(w.entityData().getComponent(imp, toniarts.openkeeper.game.component.CreatureComponent.class));
        component.worker = false;
        w.entityData().setComponent(imp, component);
        String fighter = w.drop(imp, middle.x, middle.y);
        assertNotNull(fighter);
        assertTrue(fighter.contains("middle 3x3 of the Dungeon Heart"), fighter);
        java.util.regex.Matcher near = java.util.regex.Pattern.compile("Nearest tile where it works: x (\\d+), y (\\d+)").matcher(fighter);
        assertTrue(near.find(), fighter);
        assertEquals(null, w.drop(imp, Integer.parseInt(near.group(1)), Integer.parseInt(near.group(2))), "the named tile takes the fighter");
    }

    @Test
    void onlyTheCreatureOnTopOfTheHandIsDroppedAndTheRefusalNamesTheTop() {
        LevelWorld w = loadWorld();
        w.step(2);
        List<EntityId> imps = w.creatures().stream().filter(c -> w.ownerOf(c) == KEEPER && w.tileOf(c) != null).limit(2).toList();
        assertEquals(2, imps.size());
        var first = w.tileOf(imps.get(0));
        var second = w.tileOf(imps.get(1));
        assertEquals(null, w.pickUp(imps.get(0)));
        assertEquals(null, w.pickUp(imps.get(1)));
        String refused = w.drop(imps.get(0), first.x, first.y);
        assertNotNull(refused);
        assertTrue(refused.contains("not on top of the hand") && refused.contains("creature " + imps.get(1).getId()), refused);
        assertTrue(w.read(() -> w.inHand(imps.get(0))), "the refused creature stays in the hand");
        // Last in, first out, drops right after each other work
        assertEquals(null, w.drop(imps.get(1), second.x, second.y));
        assertEquals(null, w.drop(imps.get(0), first.x, first.y));
    }

    @Test
    void theStatusListsEverythingInTheHandTopFirst() {
        LevelWorld w = loadWorld();
        w.step(2);
        assertEquals(List.of(), w.read(() -> LevelReadTools.hand(w)), "an empty hand is an empty list");
        List<EntityId> imps = w.creatures().stream().filter(c -> w.ownerOf(c) == KEEPER && w.tileOf(c) != null).limit(3).toList();
        assertEquals(3, imps.size());
        var tiles = imps.stream().map(w::tileOf).toList();
        for (EntityId imp : imps) {
            assertEquals(null, w.pickUp(imp));
        }
        List<Object> hand = w.read(() -> LevelReadTools.hand(w));
        assertEquals(List.of(imps.get(2).getId(), imps.get(1).getId(), imps.get(0).getId()),
                hand.stream().map(e -> ((Number) ((Map<?, ?>) e).get("id")).longValue()).toList(), "the last picked up is first");
        Map<?, ?> top = (Map<?, ?>) hand.get(0);
        assertEquals("creature", top.get("kind"));
        for (String key : List.of("type", "owner", "level", "state", "health", "maxHealth", "worker", "inHand")) {
            assertTrue(top.containsKey(key), key);
        }
        assertEquals(true, top.get("inHand"));

        // Gold in the hand, on top
        EntityId gold = w.entityData().createEntity();
        w.entityData().setComponents(gold, new toniarts.openkeeper.game.component.ObjectComponent((short) 1,
                toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType.GOLD),
                new toniarts.openkeeper.game.component.Gold(250, 250));
        w.game().getPlayerController(KEEPER_SHORT).getHandControl().push(gold, 0);
        Map<?, ?> goldEntry = (Map<?, ?>) w.read(() -> LevelReadTools.hand(w)).get(0);
        assertEquals("object", goldEntry.get("kind"));
        assertEquals(250, goldEntry.get("amount"));
        assertEquals(4, w.read(() -> LevelReadTools.hand(w)).size());
        w.game().getPlayerController(KEEPER_SHORT).getHandControl().pop();

        // After a drop the top one is gone
        assertEquals(null, w.drop(imps.get(2), tiles.get(2).x, tiles.get(2).y));
        hand = w.read(() -> LevelReadTools.hand(w));
        assertEquals(2, hand.size());
        assertEquals(imps.get(1).getId(), ((Number) ((Map<?, ?>) hand.get(0)).get("id")).longValue());
    }

    // ------------------------------------------------------------ level_drop_all
    private static Map<String, Object> dropAll(LevelWorld w, int x, int y, Boolean fighters) {
        Map<String, Object> values = new HashMap<>();
        values.put("x", x);
        values.put("y", y);
        if (fighters != null) {
            values.put("fighters", fighters);
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) new LevelActionTools(() -> w).dropAll(new ToolArgs(values, java.util.Set.of("x", "y", "fighters")));
        return result;
    }

    private static List<Long> ids(Object entries) {
        return ((List<?>) entries).stream().map(e -> ((Number) ((Map<?, ?>) e).get("id")).longValue()).toList();
    }

    private static List<EntityId> pickUpImps(LevelWorld w, int count) {
        List<EntityId> imps = w.creatures().stream().filter(c -> w.ownerOf(c) == KEEPER && w.tileOf(c) != null).limit(count).toList();
        assertEquals(count, imps.size());
        for (EntityId imp : imps) {
            assertEquals(null, w.pickUp(imp));
        }
        return imps;
    }

    private static void makeFighter(LevelWorld w, EntityId creature) {
        var component = new toniarts.openkeeper.game.component.CreatureComponent(w.entityData().getComponent(creature, toniarts.openkeeper.game.component.CreatureComponent.class));
        component.worker = false;
        w.entityData().setComponent(creature, component);
    }

    @Test
    void dropAllDropsTheHandInOrderTopFirstAndAnEmptyHandIsNothing() {
        LevelWorld w = loadWorld();
        w.step(2);
        Map<String, Object> none = dropAll(w, 14, 24, null);
        assertEquals(List.of(), none.get("dropped"));
        assertEquals(null, none.get("stopped"));
        assertEquals(List.of(), none.get("hand"));

        var spot = w.tileOf(w.creatures().stream().filter(c -> w.ownerOf(c) == KEEPER && w.tileOf(c) != null).findFirst().orElseThrow());
        List<EntityId> imps = pickUpImps(w, 3);
        Map<String, Object> result = dropAll(w, spot.x, spot.y, null);
        assertEquals(List.of(imps.get(2).getId(), imps.get(1).getId(), imps.get(0).getId()), ids(result.get("dropped")));
        assertEquals(null, result.get("stopped"));
        assertEquals(List.of(), result.get("hand"));
        for (Object entry : (List<?>) result.get("dropped")) {
            assertEquals(List.of(spot.x, spot.y), ((Map<?, ?>) entry).get("tile"));
            assertEquals(false, ((Map<?, ?>) entry).get("moved"));
        }
    }

    @Test
    void dropAllSendsFightersFromTheMiddleOfTheHeartToTheNearestTile() {
        LevelWorld w = loadWorld();
        w.step(2);
        List<EntityId> imps = pickUpImps(w, 2);
        imps.forEach(imp -> makeFighter(w, imp));
        toniarts.openkeeper.utils.Point middle = null;
        for (int x = 1; x < 80 && middle == null; x++) {
            for (int y = 1; y < 80 && middle == null; y++) {
                int fx = x;
                int fy = y;
                boolean heart = w.read(() -> {
                    var tile = w.map().getMapData().getTile(fx, fy);
                    return tile != null && tile.getOwnerId() == KEEPER
                            && w.level().getRoomByTerrain(tile.getTerrainId()) != null
                            && w.level().getRoomByTerrain(tile.getTerrainId()).getTileConstruction() == toniarts.openkeeper.tools.convert.map.Room.TileConstruction._5_BY_5_ROTATED
                            && toniarts.openkeeper.game.controller.DropValidator.isInsideRoom(w.map().getMapData(), tile);
                });
                if (heart) {
                    middle = new toniarts.openkeeper.utils.Point(x, y);
                }
            }
        }
        assertNotNull(middle);
        Map<String, Object> result = dropAll(w, middle.x, middle.y, null);
        assertEquals(null, result.get("stopped"), String.valueOf(result));
        assertEquals(List.of(imps.get(1).getId(), imps.get(0).getId()), ids(result.get("dropped")));
        for (Object entry : (List<?>) result.get("dropped")) {
            assertEquals(true, ((Map<?, ?>) entry).get("moved"));
            assertTrue(!List.of(middle.x, middle.y).equals(((Map<?, ?>) entry).get("tile")), "not on the middle of the heart");
        }
        assertEquals(List.of(), result.get("hand"));
    }

    @Test
    void dropAllWithFightersOnlyLeavesAWorkerOnTopInTheHandAndSaysSo() {
        LevelWorld w = loadWorld();
        w.step(2);
        var spot = w.tileOf(w.creatures().stream().filter(c -> w.ownerOf(c) == KEEPER && w.tileOf(c) != null).findFirst().orElseThrow());
        List<EntityId> imps = pickUpImps(w, 3);
        // Picked up last (top): a fighter, then a worker, then a fighter at the bottom
        makeFighter(w, imps.get(2));
        makeFighter(w, imps.get(0));
        Map<String, Object> result = dropAll(w, spot.x, spot.y, true);
        assertEquals(List.of(imps.get(2).getId()), ids(result.get("dropped")), "the fighter on top is dropped");
        String stopped = (String) result.get("stopped");
        assertNotNull(stopped);
        assertTrue(stopped.contains("worker") && stopped.contains("stays in"), stopped);
        assertEquals(List.of(imps.get(1).getId(), imps.get(0).getId()), ids(result.get("hand")), "the worker blocks the fighter below it");

        // A worker on top: nothing is dropped
        Map<String, Object> again = dropAll(w, spot.x, spot.y, true);
        assertEquals(List.of(), again.get("dropped"));
        assertEquals(2, ((List<?>) again.get("hand")).size());
        // Without the filter the rest goes
        Map<String, Object> all = dropAll(w, spot.x, spot.y, false);
        assertEquals(List.of(imps.get(1).getId(), imps.get(0).getId()), ids(all.get("dropped")));
        assertEquals(List.of(), all.get("hand"));
    }
}
