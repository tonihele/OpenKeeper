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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureGenerator;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.PortalAttracted;
import toniarts.openkeeper.game.component.PortalCreatureLimit;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.logic.CreatureAttraction;
import toniarts.openkeeper.game.logic.CreatureSpawnSystem;
import toniarts.openkeeper.game.logic.PortalCreatureChoice;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;

/**
 * The advice tools (level_compare_strength, level_can_dig, level_line_of_sight,
 * level_portal_creatures), the same for the headless world and the running game (see the
 * subclasses), on level 1 of the user's Dungeon Keeper II files.
 */
abstract class AdviceContract {

    static final short KEEPER = 3;
    static final short DWARVES = 1;

    final McpJsonMapper json = McpWorldServer.jsonMapper();

    abstract WorldTools tools();

    abstract WorldSource source();

    /** Lets the game run, without a tool: the headless world steps, the running game is ticked */
    abstract void run(int ticks);

    // ------------------------------------------------------------ helpers
    private McpSchema.CallToolResult raw(String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return tools().call(name, arguments);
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

    private IMapController map() {
        return source().map();
    }

    private IMapTileController tile(Point p) {
        return map().getMapData().getTile(p);
    }

    private boolean sees(Point p) {
        return ((Vigil.Watched) source()).vigil().sees(p);
    }

    /** Free floor of the keeper, the {@code n}th of them */
    private Point ownFloor(int n) {
        List<Point> floors = new ArrayList<>();
        for (int y = 0; y < source().height(); y++) {
            for (int x = 0; x < source().width(); x++) {
                Point p = new Point(x, y);
                if (tile(p).getOwnerId() == KEEPER && !map().isSolid(p) && map().getRoomControllerByCoordinates(p) == null) {
                    floors.add(p);
                }
            }
        }
        return floors.get(n % floors.size());
    }

    /** Floor the keeper has not explored, far from all of the keeper's land */
    private Point darkFloor() {
        Point own = ownFloor(0);
        for (int y = 1; y < source().height() - 1; y++) {
            for (int x = 1; x < source().width() - 1; x++) {
                Point p = new Point(x, y);
                if (!map().isSolid(p) && !sees(p) && Vigil.distance(p, own) > 15) {
                    return p;
                }
            }
        }
        assumeTrue(false, "level 1 has no unexplored floor");
        return null;
    }

    private Creature type(String name) {
        return source().level().getCreatureList().stream().filter(c -> c.getName().equals(name)).findFirst().orElseThrow();
    }

    private EntityId spawn(String name, short owner, int level, Point p) {
        return source().game().getGameWorldController().getCreaturesController().spawnCreature(type(name).getCreatureId(), owner,
                level, new Vector2f(p.x, p.y), ICreaturesController.SpawnType.PLACE);
    }

    private static List<Long> ids(EntityId... entities) {
        return java.util.Arrays.stream(entities).map(EntityId::getId).toList();
    }

    /** The keeper's fighters, as level_creatures lists them */
    private List<Long> fighters() {
        List<Map<String, Object>> creatures = get(ok("level_creatures", "owner", (int) KEEPER), "creatures");
        return creatures.stream().filter(c -> !(Boolean) c.get("worker")).map(c -> ((Number) c.get("id")).longValue()).toList();
    }

    // ------------------------------------------------------------ level_can_dig
    /** The first seam of the tutorial, as in {@link ActionToolsContract} */
    private static final Point SEAM = new Point(14, 24);

    private Map<String, Object> canDig(Point p) {
        return ok("level_can_dig", "x1", p.x, "y1", p.y);
    }

    private static List<Integer> at(Point p) {
        return List.of(p.x, p.y);
    }

    private static String reasonOf(Map<String, Object> answer) {
        Map<String, Object> no = get(answer, "no");
        assertEquals(1, no.size(), answer::toString);
        return no.keySet().iterator().next();
    }

    private Terrain terrain(Predicate<Terrain> wanted) {
        return source().level().getTerrainList().stream().filter(wanted).findFirst().orElseThrow();
    }

    private static boolean has(Terrain t, Terrain.TerrainFlag flag) {
        return t.getFlags().contains(flag);
    }

    private void setTerrain(Point p, Terrain terrain) {
        ((IMapTileController) tile(p)).setTerrainId(terrain.getTerrainId());
    }

    @Test
    void aSeamBesideTheDungeonCanBeDugAndNothingIsTagged() {
        Map<String, Object> answer = canDig(SEAM);

        assertEquals(true, answer.get("canDig"), answer::toString);
        assertEquals(List.of(at(SEAM)), answer.get("now"));
        assertNull(answer.get("no"));
        assertEquals(false, ok("level_tile", "x", SEAM.x, "y", SEAM.y).get("tagged"));
    }

    @Test
    void openFloorAndHardRockAreNamed() {
        Point floor = ownFloor(0);
        assertEquals("alreadyOpen", reasonOf(canDig(floor)));

        setTerrain(floor, terrain(t -> has(t, Terrain.TerrainFlag.SOLID) && !has(t, Terrain.TerrainFlag.TAGGABLE)
                && !has(t, Terrain.TerrainFlag.OWNABLE)));
        Map<String, Object> answer = canDig(floor);
        assertEquals("notDiggable", reasonOf(answer), answer::toString);
        assertEquals(false, answer.get("canDig"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aWalledInTileCanBeDugOnlyAfterItsNeighbours() {
        // The dungeon and the walls around it
        Point floor = ownFloor(0);
        Map<String, Object> all = ok("level_can_dig", "x1", floor.x - 6, "y1", floor.y - 2, "x2", floor.x + 6, "y2", floor.y + 10);
        List<List<Integer>> after = (List<List<Integer>>) all.get("afterOthers");
        assertTrue(after != null && !((List<?>) all.get("now")).isEmpty(), all::toString);

        Point walledIn = new Point(after.get(0).get(0), after.get(0).get(1));
        Map<String, Object> alone = canDig(walledIn);
        assertEquals("noFloorBeside", reasonOf(alone), alone::toString);
        assertEquals(false, alone.get("canDig"));
    }

    @Test
    void theFogTellsNothingAboutATile() {
        Point dark = darkFloor();
        Map<String, Object> open = canDig(dark);
        assertEquals("notExplored", reasonOf(open), open::toString);

        setTerrain(dark, terrain(t -> has(t, Terrain.TerrainFlag.SOLID) && has(t, Terrain.TerrainFlag.TAGGABLE)));
        assertEquals(open, canDig(dark), "rock and floor in the fog read the same");
    }

    @Test
    void withoutAnImpThatCanWorkNothingCanBeDug() {
        source().creatures().stream()
                .filter(id -> source().ownerOf(id) == KEEPER
                        && source().entityData().getComponent(id, CreatureComponent.class).worker)
                .forEach(id -> source().entityData().setComponent(id, new Unconscious(0)));

        assertEquals("noImp", reasonOf(canDig(SEAM)));
    }

    @Test
    void canDigChecksItsArguments() {
        assertTrue(error("level_can_dig", "x1", 1, "y1", 1, "x2", 2).contains("x2 and y2"), error("level_can_dig", "x1", 1, "y1", 1, "x2", 2));
        assertTrue(error("level_can_dig", "x1", 0, "y1", 0, "x2", 20, "y2", 20).contains("at most"), error("level_can_dig", "x1", 0, "y1", 0, "x2", 20, "y2", 20));
        assertTrue(error("level_can_dig", "x1", 1).contains("missing argument 'y1'"));
    }

    // ------------------------------------------------------------ level_line_of_sight
    private Map<String, Object> sight(Point from, Point to) {
        return ok("level_line_of_sight", "x", from.x, "y", from.y, "toX", to.x, "toY", to.y);
    }

    /** Three open explored tiles in a row */
    private Point openRow() {
        for (int y = 1; y < source().height() - 1; y++) {
            for (int x = 1; x < source().width() - 3; x++) {
                Point p = new Point(x, y);
                if (java.util.stream.IntStream.range(0, 3).mapToObj(i -> new Point(p.x + i, p.y))
                        .allMatch(q -> !map().isSolid(q) && sees(q))) {
                    return p;
                }
            }
        }
        throw new AssertionError("level 1 has no explored row of floor");
    }

    @Test
    void openFloorIsClearAndRockBlocks() {
        Point from = openRow();
        Point to = new Point(from.x + 2, from.y);

        Map<String, Object> free = sight(from, to);
        assertEquals(true, free.get("clear"), free::toString);
        assertEquals(2.0, ((Number) free.get("distance")).doubleValue());

        setTerrain(new Point(from.x + 1, from.y), terrain(t -> has(t, Terrain.TerrainFlag.SOLID) && has(t, Terrain.TerrainFlag.TAGGABLE)));
        Map<String, Object> blocked = sight(from, to);
        assertEquals(false, blocked.get("clear"), blocked::toString);
    }

    @Test
    void theTargetCanBeACreature() {
        Point from = openRow();
        EntityId goblin = spawn("Goblin", KEEPER, 1, new Point(from.x + 2, from.y));
        EntityId dwarf = spawn("Dwarf", DWARVES, 1, new Point(from.x + 1, from.y));

        for (EntityId target : List.of(goblin, dwarf)) {
            Map<String, Object> answer = ok("level_line_of_sight", "x", from.x, "y", from.y, "id", target.getId());
            assertEquals(true, answer.get("clear"), answer::toString);
        }
    }

    @Test
    void theLineIsUnknownInTheFog() {
        Point from = ownFloor(0);
        Point dark = darkFloor();
        Map<String, Object> answer = sight(from, dark);
        assertNull(answer.get("clear"), answer::toString);
        assertEquals(answer, sight(dark, from));

        EntityId hidden = spawn("Dwarf", DWARVES, 1, dark);
        String refused = error("level_line_of_sight", "x", from.x, "y", from.y, "id", hidden.getId());
        assertEquals("no creature with id " + hidden.getId() + " that you can see", refused);
    }

    @Test
    void theLineOfSightChecksItsArguments() {
        assertTrue(error("level_line_of_sight", "x", 1, "y", 1).contains("toX and toY, or as id"));
        assertTrue(error("level_line_of_sight", "x", 1, "y", 1, "toX", 2).contains("toX and toY"));
        assertTrue(error("level_line_of_sight", "x", 1, "y", 1, "toX", 2, "toY", 2, "id", 1).contains("or as id"));
        assertTrue(error("level_line_of_sight", "x", 1, "y", 1, "id", 999999).contains("no creature with id"));
    }

    // ------------------------------------------------------------ level_compare_strength
    @Test
    void theStrengthIsTheSameSumAsInTheSummary() {
        Point floor = ownFloor(0);
        spawn("Goblin", KEEPER, 2, floor);
        spawn("Warlock", KEEPER, 1, floor);
        spawn("Dwarf", DWARVES, 3, floor);
        Map<String, Object> summary = ok("level_summary");

        Map<String, Object> answer = ok("level_compare_strength", "ids", fighters(), "x", floor.x, "y", floor.y, "radius", 30);

        assertEquals(get(summary.get("strength"), "ourFighters"), (Object) answer.get("us"));
        assertEquals(get(summary.get("strength"), "knownEnemies"), (Object) answer.get("enemies"));
        assertNull(answer.get("skipped"));
        assertTrue(((String) answer.get("note")).contains("traps"), answer::toString);
    }

    @Test
    void theVerdictSaysWhoIsStronger() {
        Point floor = ownFloor(0);
        EntityId goblin = spawn("Goblin", KEEPER, 1, floor);
        assertEquals("noEnemySeen", ok("level_compare_strength", "ids", ids(goblin), "x", floor.x, "y", floor.y).get("verdict"));

        for (int i = 0; i < 4; i++) {
            spawn("Dwarf", DWARVES, 4, floor);
        }
        Map<String, Object> weak = ok("level_compare_strength", "ids", ids(goblin), "x", floor.x, "y", floor.y);
        assertEquals("weaker", weak.get("verdict"), weak::toString);
        assertEquals(4, ((Number) get(weak.get("enemies"), "n")).intValue());
        assertTrue(((String) weak.get("text")).contains("Fighters 1 vs 4"), weak::toString);

        List<Long> troop = new ArrayList<>(ids(goblin));
        for (int i = 0; i < 20; i++) {
            troop.add(spawn("Goblin", KEEPER, 8, floor).getId());
        }
        Map<String, Object> strong = ok("level_compare_strength", "ids", troop, "x", floor.x, "y", floor.y);
        assertEquals("stronger", strong.get("verdict"), strong::toString);
    }

    @Test
    void idsThatCannotFightAreNamedAndNotCounted() {
        Point floor = ownFloor(0);
        EntityId goblin = spawn("Goblin", KEEPER, 1, floor);
        EntityId imp = spawn("Imp", KEEPER, 1, floor);
        EntityId dead = spawn("Goblin", KEEPER, 1, floor);
        EntityId down = spawn("Goblin", KEEPER, 1, floor);
        EntityId jailed = spawn("Goblin", KEEPER, 1, floor);
        EntityId held = spawn("Goblin", KEEPER, 1, floor);
        EntityId foreign = spawn("Dwarf", DWARVES, 1, floor);
        run(1);
        ok("level_pick_up", "id", held.getId());
        source().entityData().setComponent(dead, new Death(0));
        source().entityData().setComponent(down, new Unconscious(0));
        source().entityData().setComponent(jailed, new CreatureImprisoned(0, 0));
        List<Long> ids = new ArrayList<>(ids(goblin, imp, dead, down, jailed, held, foreign));
        ids.add(999999L);

        Map<String, Object> answer = ok("level_compare_strength", "ids", ids, "x", floor.x, "y", floor.y);

        assertEquals(1, ((Number) get(answer.get("us"), "n")).intValue(), answer::toString);
        Map<String, String> skipped = get(answer, "skipped");
        assertEquals("imp, not a fighter", skipped.get(String.valueOf(imp.getId())), answer::toString);
        assertEquals("dead", skipped.get(String.valueOf(dead.getId())));
        assertEquals("unconscious", skipped.get(String.valueOf(down.getId())));
        assertEquals("captive", skipped.get(String.valueOf(jailed.getId())));
        assertEquals("in your hand, drop it first", skipped.get(String.valueOf(held.getId())));
        assertEquals("not your creature", skipped.get(String.valueOf(foreign.getId())));
        assertEquals("no such creature of yours", skipped.get("999999"));
        assertEquals(7, skipped.size());
    }

    @Test
    void theStrengthShowsNothingFromTheFog() {
        Point floor = ownFloor(0);
        EntityId goblin = spawn("Goblin", KEEPER, 1, floor);
        Point dark = darkFloor();
        EntityId hidden = spawn("Dwarf", DWARVES, 4, dark);

        Map<String, Object> there = ok("level_compare_strength", "ids", ids(goblin, hidden), "x", dark.x, "y", dark.y);

        assertEquals("unknown", there.get("verdict"), there::toString);
        assertEquals(0, ((Number) get(there.get("enemies"), "n")).intValue());
        assertTrue(((String) there.get("text")).contains("not explored"), there::toString);
        // A hidden enemy's id reads like an id that does not exist
        assertEquals("no such creature of yours", get(there.get("skipped"), String.valueOf(hidden.getId())));
    }

    @Test
    void theStrengthChecksItsArguments() {
        assertTrue(error("level_compare_strength", "ids", List.of(1), "y", 1).contains("missing argument 'x'"));
        assertTrue(error("level_compare_strength", "ids", List.of(), "x", 1, "y", 1).contains("'ids'"));
        assertTrue(error("level_compare_strength", "ids", List.of("a"), "x", 1, "y", 1).contains("'ids'"));
        assertTrue(error("level_compare_strength", "ids", List.of(1), "x", -1, "y", 1).contains("'x'"));
    }

    private Map<String, Object> propose(Point p) {
        return ok("level_compare_strength", "x", p.x, "y", p.y);
    }

    private static List<Long> groupIds(Map<String, Object> answer) {
        List<Map<String, Object>> group = get(answer, "group");
        return group.stream().map(m -> ((Number) m.get("id")).longValue()).toList();
    }

    private static int number(Object map, String key) {
        return ((Number) get(map, key)).intValue();
    }

    @Test
    void aWeakEnemyNeedsOnlyASmallGroup() {
        Point floor = ownFloor(0);
        for (int i = 0; i < 12; i++) {
            spawn("Goblin", KEEPER, 4, floor);
        }
        spawn("Dwarf", DWARVES, 1, floor);

        Map<String, Object> answer = propose(floor);

        assertEquals("stronger", answer.get("verdict"), answer::toString);
        assertEquals(LevelAdviceTools.RESERVE, ((Number) answer.get("reserve")).doubleValue());
        List<Long> group = groupIds(answer);
        assertTrue(group.size() <= 2, answer::toString);
        assertEquals(group.size(), number(answer.get("us"), "n"));
        for (String sum : List.of("health", "meleeDamage")) {
            assertTrue(number(answer.get("us"), sum) >= LevelAdviceTools.RESERVE * number(answer.get("enemies"), sum), answer::toString);
        }
        List<Map<String, Object>> members = get(answer, "group");
        assertEquals("Goblin", members.get(0).get("type"));
        assertEquals(4, number(members.get(0), "level"));
        assertTrue(number(members.get(0), "health") > 0);
        // The same ids, asked the old way, give the same numbers and no proposal
        Map<String, Object> named = ok("level_compare_strength", "ids", group, "x", floor.x, "y", floor.y);
        assertEquals("stronger", named.get("verdict"), named::toString);
        assertEquals((Object) answer.get("us"), named.get("us"));
        assertNull(named.get("group"));
        assertNull(named.get("reserve"));
    }

    @Test
    void unfitFightersAreNotProposed() {
        Point floor = ownFloor(0);
        EntityId fit = spawn("Goblin", KEEPER, 8, floor);
        EntityId hurt = spawn("Goblin", KEEPER, 8, floor);
        EntityId asleep = spawn("Goblin", KEEPER, 8, floor);
        EntityId busy = spawn("Goblin", KEEPER, 8, floor);
        EntityId down = spawn("Goblin", KEEPER, 8, floor);
        EntityId held = spawn("Goblin", KEEPER, 8, floor);
        spawn("Imp", KEEPER, 1, floor);
        run(1);
        ok("level_pick_up", "id", held.getId());
        // After the tick, so nobody is in a fight with it yet
        spawn("Dwarf", DWARVES, 1, floor);
        Health health = source().entityData().getComponent(hurt, Health.class);
        source().entityData().setComponent(hurt, new Health(health.maxHealth * 2 / 5, health.maxHealth));
        setState(asleep, CreatureState.SLEEPING);
        setState(busy, CreatureState.MELEE_ATTACK);
        source().entityData().setComponent(down, new Unconscious(0));

        Map<String, Object> answer = propose(floor);

        assertEquals(List.of(fit.getId()), groupIds(answer), answer::toString);
        assertEquals(1, number(answer, "available"));
        Map<String, Object> leftOut = get(answer, "leftOut");
        for (String why : List.of("injured", "sleeping", "fighting or fleeing", "unconscious", "in your hand, drop it first")) {
            assertEquals(1, number(leftOut, why), answer::toString);
        }
        assertTrue(number(leftOut, "imp, not a fighter") >= 1, answer::toString);
    }

    /** Sets the anger of a creature; a Goblin is unhappy at 16383 and angry over twice that */
    private void setAnger(EntityId id, int hunger, int pay) {
        source().entityData().setComponent(id, new CreatureMood(0, hunger, 0, 0, pay, 0));
    }

    @Test
    void angryAndVeryHungryFightersAreNotProposed() {
        Point floor = ownFloor(0);
        EntityId fit = spawn("Goblin", KEEPER, 8, floor);
        EntityId peckish = spawn("Goblin", KEEPER, 8, floor);
        EntityId unpaid = spawn("Goblin", KEEPER, 8, floor);
        EntityId hungry = spawn("Goblin", KEEPER, 8, floor);
        EntityId angry = spawn("Goblin", KEEPER, 8, floor);
        run(1);
        spawn("Dwarf", DWARVES, 1, floor);
        setAnger(peckish, 10000, 0);
        setAnger(unpaid, 0, 20000);
        setAnger(hungry, 20000, 0);
        setAnger(angry, 0, 40000);

        Map<String, Object> answer = propose(floor);

        assertEquals(3, number(answer, "available"), answer::toString);
        assertTrue(List.of(fit.getId(), peckish.getId(), unpaid.getId()).containsAll(groupIds(answer)), answer::toString);
        assertEquals(1, number(get(answer, "leftOut"), "very hungry"));
        assertEquals(1, number(get(answer, "leftOut"), "angry"));
        assertFalse(((String) answer.get("text")).contains("would be enough"), answer::toString);
        // Named by ids they are counted as before
        Map<String, Object> named = ok("level_compare_strength", "ids", List.of(hungry.getId(), angry.getId()), "x", floor.x, "y", floor.y);
        assertEquals(2, number(named.get("us"), "n"), named::toString);
    }

    @Test
    void theTextTellsWhenOnlyTheUpsetOnesWouldMakeTheGroupEnough() {
        Point floor = ownFloor(0);
        spawn("Goblin", KEEPER, 1, floor);
        List<EntityId> upset = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            upset.add(spawn("Goblin", KEEPER, 8, floor));
        }
        run(1);
        spawn("Dwarf", DWARVES, 4, floor);
        spawn("Dwarf", DWARVES, 4, floor);
        upset.forEach(id -> setAnger(id, 20000, 0));

        Map<String, Object> answer = propose(floor);

        assertNull(answer.get("group"), answer::toString);
        assertEquals(8, number(get(answer, "leftOut"), "very hungry"));
        assertTrue(((String) answer.get("text")).contains("With the 8 angry or very hungry ones they would be enough"), answer::toString);
    }

    private void setState(EntityId id, CreatureState state) {
        CreatureAi ai = source().entityData().getComponent(id, CreatureAi.class);
        source().entityData().setComponent(id, new CreatureAi(source().time(), state, ai.creatureId));
    }

    @Test
    void allTogetherTooWeakGetsNoGroup() {
        Point floor = ownFloor(0);
        spawn("Goblin", KEEPER, 1, floor);
        spawn("Goblin", KEEPER, 1, floor);
        for (int i = 0; i < 4; i++) {
            spawn("Dwarf", DWARVES, 4, floor);
        }

        Map<String, Object> answer = propose(floor);

        assertEquals("weaker", answer.get("verdict"), answer::toString);
        assertNull(answer.get("group"));
        assertTrue(((String) answer.get("text")).startsWith("All 2 available are not enough"), answer::toString);
        assertEquals(2, number(answer.get("us"), "n"));
        assertEquals(4, number(answer.get("enemies"), "n"));
    }

    @Test
    void noGroupWithoutASeenEnemy() {
        Point floor = ownFloor(0);
        spawn("Goblin", KEEPER, 1, floor);
        Point dark = darkFloor();
        spawn("Dwarf", DWARVES, 1, dark);

        Map<String, Object> here = propose(floor);
        assertEquals("noEnemySeen", here.get("verdict"), here::toString);
        assertNull(here.get("group"));
        Map<String, Object> there = propose(dark);
        assertEquals("unknown", there.get("verdict"), there::toString);
        assertNull(there.get("group"));
        assertEquals(0, number(there.get("enemies"), "n"));
    }

    // ------------------------------------------------------------ level_portal_creatures
    private IPlayerController keeper() {
        return source().game().getPlayerController(KEEPER);
    }

    private Room room(String name) {
        return source().level().getRooms().stream().filter(r -> r.getName().equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError(name + " not in " + source().level().getRooms().stream().map(Room::getName).toList()));
    }

    /** Lets the keeper attract exactly these types besides what the level gives */
    private void attractable(String... names) {
        for (String name : names) {
            keeper().getCreatureControl().setTypeAvailable(type(name), true);
            // Level 1 only has Goblins in its pool, give the others as many
            var pool = source().level().getCreaturePool(KEEPER);
            pool.putIfAbsent((int) type(name).getCreatureId(), pool.get((int) type("Goblin").getCreatureId()));
        }
    }

    private void claimPortal() {
        for (int y = 0; y < source().height(); y++) {
            for (int x = 0; x < source().width(); x++) {
                IRoomController room = map().getRoomControllerByCoordinates(new Point(x, y));
                if (room != null && room.getRoom().getRoomId() == source().level().getPortal().getRoomId()) {
                    map().changeRoomOwner(new Point(x, y), KEEPER);
                    // The script of level 1 closes the Portals
                    keeper().getRoomControl().setPortalsOpen(true);
                    return;
                }
            }
        }
        throw new AssertionError("level 1 has a Portal");
    }

    /** A new room of the keeper on ground made for it, {@code slot} keeps the rooms apart */
    private void build(String name, int slot, int width, int height) {
        Terrain floor = source().level().getTerrain(tile(ownFloor(0)).getTerrainId());
        Point corner = new Point(2 + slot * 7, 2);
        for (int y = corner.y; y < corner.y + height; y++) {
            for (int x = corner.x; x < corner.x + width; x++) {
                map().alterTerrain(new Point(x, y), floor.getTerrainId(), KEEPER);
            }
        }
        source().game().getLevelInfo().getPlayer(KEEPER).setGold(100000);
        source().game().getPlayerController(KEEPER).getRoomControl().setTypeAvailable(room(name), true);
        source().game().getGameWorldController().build(new Vector2f(corner.x, corner.y),
                new Vector2f(corner.x + width - 1, corner.y + height - 1), KEEPER, room(name).getRoomId());
        // The rooms of a selection are built over the next ticks
        run(40);
        assertNotNull(map().getRoomControllerByCoordinates(corner), name + " was not built");
    }

    private Map<String, Object> portalCreatures() {
        return ok("level_portal_creatures");
    }

    private String portalOf(Map<String, Object> answer) {
        return (String) answer.get("portal");
    }

    private String creature(String name) {
        return get(get(portalCreatures(), "creatures"), name);
    }

    @Test
    void withoutAPortalEachCreatureStillSaysWhatItNeeds() {
        attractable("Goblin", "Warlock", "Troll", "Bile Demon");

        Map<String, Object> answer = portalCreatures();

        assertTrue(portalOf(answer).startsWith("no Portal claimed"), answer::toString);
        assertEquals("requirements met", creature("Goblin"));
        assertEquals("no: Library required", creature("Warlock"));
        assertEquals("no: Work Shop required", creature("Troll"));
        assertEquals("no: Hatchery required, 25 tiles; Work Shop required", creature("Bile Demon"));
    }

    @Test
    void theImpAndUniqueCreaturesAreNotListed() {
        attractable("Imp", "Unique Goblin");

        Map<String, Object> creatures = get(portalCreatures(), "creatures");

        assertNull(creatures.get("Imp"));
        assertNull(creatures.get("Unique Goblin"));
    }

    @Test
    void anOpenPortalWithMetRequirementsSaysYes() {
        attractable("Goblin");
        claimPortal();

        assertEquals("yes", creature("Goblin"));
        String portal = portalOf(portalCreatures());
        assertTrue(portal.equals("open") || portal.startsWith("waiting"), portal);
    }

    @Test
    void thePortalIsWaitingUntilItsNextTryIsDue() {
        attractable("Goblin");
        claimPortal();
        EntityId portal = portalEntity();
        CreatureGenerator generator = source().entityData().getComponent(portal, CreatureGenerator.class);

        source().entityData().setComponent(portal, new CreatureGenerator(generator.entrance, source().time(), 3));
        assertTrue(portalOf(portalCreatures()).startsWith("waiting"), portalOf(portalCreatures()));

        source().entityData().setComponent(portal, new CreatureGenerator(generator.entrance, source().time() - 100000, 3));
        assertEquals("open", portalOf(portalCreatures()));
    }

    private EntityId portalEntity() {
        return keeper().getRoomControl().getRoomControllers().get(source().level().getPortal()).iterator().next().getEntityId();
    }

    @Test
    void closedPortalsBringNothing() {
        attractable("Goblin");
        claimPortal();
        keeper().getRoomControl().setPortalsOpen(false);

        assertEquals("nothing comes now: the Portals are closed", portalOf(portalCreatures()));
        assertEquals("requirements met", creature("Goblin"));
    }

    @Test
    void theCreatureLimitIsNamed() {
        attractable("Goblin");
        claimPortal();
        EntityId limit = source().entityData().findEntities(null, Owner.class, PortalCreatureLimit.class).stream()
                .filter(id -> source().ownerOf(id) == KEEPER).findFirst().orElseThrow();
        source().entityData().setComponent(limit, new PortalCreatureLimit(5, 5));

        assertEquals("nothing comes now: creature limit reached (5 of 5)", portalOf(portalCreatures()));
    }

    @Test
    void tooLittleLairSpaceHoldsBackEverything() {
        attractable("Goblin");
        claimPortal();
        spawn("Goblin", KEEPER, 1, ownFloor(0));

        assertTrue(portalOf(portalCreatures()).contains("not enough Lair space"), portalOf(portalCreatures()));
    }

    @Test
    void aWorkshopNeedsFurnitureAndARoomItsSize() {
        attractable("Troll", "Bile Demon");

        build("Work Shop", 0, 2, 2);
        claimPortal();
        assertTrue(creature("Troll").startsWith("no: Work Shop has no place for it yet"), creature("Troll"));

        build("Work Shop", 1, 3, 3);
        claimPortal();
        assertEquals("yes", creature("Troll"));

        build("Hatchery", 2, 3, 2);
        assertEquals("no: Hatchery too small, 6 of 25 tiles", creature("Bile Demon"));
    }

    @Test
    void anEmptiedPoolSaysNoneLeftWithoutTheNumber() {
        attractable("Goblin");
        claimPortal();
        int goblins = source().level().getCreaturePool(KEEPER).get((int) type("Goblin").getCreatureId()).getValue();
        for (int i = 0; i < goblins; i++) {
            source().entityData().setComponent(spawn("Goblin", KEEPER, 1, ownFloor(i)), new PortalAttracted());
        }

        assertEquals("no: none left", creature("Goblin"));
    }

    @Test
    void theSkeletonComesFromThePrison() {
        attractable("Skeleton");
        keeper().getRoomControl().setTypeAvailable(room("Prison"), true);

        assertEquals("never through the Portal, comes from the Prison", creature("Skeleton"));
    }

    @Test
    void theRequirementsAreTheOnesOfTheGame() {
        for (String state : List.of("nothing", "small rooms", "rooms")) {
            if (state.equals("small rooms")) {
                build("Work Shop", 0, 2, 2);
                build("Hatchery", 2, 3, 2);
            } else if (state.equals("rooms")) {
                build("Library", 1, 4, 4);
                build("Hatchery", 3, 5, 5);
            }
            for (Creature c : source().level().getCreatureList()) {
                List<String> unmet = PortalAdvice.unmet(source(), keeper(), c);
                boolean rooms = unmet.stream().anyMatch(t -> t.contains("tiles") || t.startsWith("not enough"));
                assertEquals(!CreatureAttraction.isSatisfied(c, keeper(), source().level()), rooms,
                        () -> state + " " + c.getName() + " " + unmet);
            }
        }
    }

    @Test
    void theYesIsTheOneOfThePortalsChoice() {
        build("Work Shop", 0, 3, 3);
        build("Hatchery", 1, 3, 2);
        claimPortal();
        IRoomController portal = keeper().getRoomControl().getRoomControllers().get(source().level().getPortal()).iterator().next();
        PortalCreatureChoice choice = new PortalCreatureChoice(source().entityData(), new Random(1));
        for (Creature c : source().level().getCreatureList()) {
            keeper().getCreatureControl().setTypeAvailable(c, true);
        }
        Map<String, Object> creatures = get(portalCreatures(), "creatures");

        boolean someYes = false;
        for (Creature c : source().level().getCreatureList()) {
            boolean game = choice.canChooseCreature(keeper(), portal,
                    source().game().getGameWorldController().getCreaturesController(),
                    t -> t.equals(c) && CreatureSpawnSystem.isCreatureAvailableFromPool(source().entityData(), KEEPER, t,
                            source().level().getCreaturePool(KEEPER))
                            && CreatureAttraction.isSatisfied(t, keeper(), source().level()));
            assertEquals(game, "yes".equals(creatures.get(c.getName())), () -> c.getName() + " " + creatures.get(c.getName()));
            someYes |= game;
        }
        assertTrue(someYes, creatures::toString);
    }

    @Test
    void askingAboutThePortalChangesNothing() {
        attractable("Goblin");
        claimPortal();
        long event = source().lastEvent();
        double time = source().time();
        Map<String, Object> first = portalCreatures();

        assertEquals(first, portalCreatures());
        assertEquals(event, source().lastEvent());
        assertEquals(time, source().time());
    }

    // ------------------------------------------------------------ several Portals
    private static final short MERCENARY_PORTAL = CreatureSpawnSystem.HERO_PORTAL_ROOM_ID;

    private Room mercenaryPortal() {
        return source().level().getRoomById(MERCENARY_PORTAL);
    }

    /** A Portal is not built by a player: lays its ground, the map makes the room of it */
    private void addPortal(Room type, int slot) {
        Point corner = new Point(2 + slot * 7, 2);
        for (int y = corner.y; y < corner.y + 3; y++) {
            for (int x = corner.x; x < corner.x + 3; x++) {
                source().game().getGameWorldController().alterTerrain(new Point(x, y), type.getTerrainId(), KEEPER);
            }
        }
        run(40);
        assertNotNull(map().getRoomControllerByCoordinates(corner), type.getName() + " was not made");
        // The script of level 1 closes the Portals
        keeper().getRoomControl().setPortalsOpen(true);
    }

    private EntityId entityOf(Room type, int index) {
        return keeper().getRoomControl().getRoomControllers().get(type).stream().map(IRoomController::getEntityId)
                .sorted(Comparator.comparingLong(EntityId::getId)).toList().get(index);
    }

    /** A Portal that waits for its next try, or one whose try is due */
    private void setDue(EntityId portal, boolean due) {
        CreatureGenerator generator = source().entityData().getComponent(portal, CreatureGenerator.class);
        source().entityData().setComponent(portal,
                new CreatureGenerator(generator.entrance, due ? source().time() - 100000 : source().time(), 3));
    }

    @Test
    void aSecondPortalRaisesTheLimit() {
        claimPortal();
        run(2);
        int one = ((Number) get(get(ok("level_status"), "portal"), "capacity")).intValue();

        addPortal(source().level().getPortal(), 0);
        run(2);

        int two = ((Number) get(get(ok("level_status"), "portal"), "capacity")).intValue();
        assertEquals(one + (int) source().game().getLevelVariable(
                Variable.MiscVariable.MiscType.CREATURES_SUPPORTED_PER_ADDITIONAL_PORTAL), two);
        assertTrue(((String) ok("level_summary").get("portal")).endsWith("/" + two));
    }

    @Test
    void oneDuePortalOfTwoIsEnough() {
        attractable("Goblin");
        claimPortal();
        addPortal(source().level().getPortal(), 0);
        Room portal = source().level().getPortal();

        setDue(entityOf(portal, 0), false);
        setDue(entityOf(portal, 1), false);
        assertTrue(portalOf(portalCreatures()).startsWith("waiting"), portalOf(portalCreatures()));

        setDue(entityOf(portal, 1), true);
        assertEquals("open", portalOf(portalCreatures()));
    }

    @Test
    void aDueMercenaryPortalDoesNotOpenForWhatOnlyThePortalBrings() {
        attractable("Goblin");
        assertFalse(PortalCreatureChoice.isAvailableVia(type("Goblin"), mercenaryPortal()));
        claimPortal();
        addPortal(mercenaryPortal(), 0);

        setDue(entityOf(source().level().getPortal(), 0), false);
        setDue(entityOf(mercenaryPortal(), 0), true);

        assertEquals("yes", creature("Goblin"));
        assertTrue(portalOf(portalCreatures()).startsWith("waiting"), portalOf(portalCreatures()));
    }

    @Test
    void aMercenaryPortalAloneDoesNotBringWhatOnlyThePortalBrings() {
        attractable("Goblin");
        addPortal(mercenaryPortal(), 0);

        assertEquals("no: comes only through a Portal, you hold none", creature("Goblin"));
        assertEquals("open, but no creature meets its requirements", portalOf(portalCreatures()));
    }

    @Test
    void theOtherPortalsAreNamedWithTheirTile() {
        Map<String, Object> answer = portalCreatures();

        Map<String, Object> portals = get(answer, "portals");
        assertEquals(0, ((Number) portals.get("yours")).intValue());
        List<Map<String, Object>> others = get(portals, "others");
        assertEquals(1, others.size(), others::toString);
        assertEquals("neutral", others.get(0).get("owner"));
        assertEquals(source().level().getPortal().getName(), others.get(0).get("name"));
        List<Integer> at = get(others.get(0), "tile");
        assertEquals(source().level().getPortal().getRoomId(),
                map().getRoomControllerByCoordinates(new Point(at.get(0), at.get(1))).getRoom().getRoomId());
    }

    @Test
    void theOnlyPortalOfTheLevelBeingYoursAddsNothing() {
        claimPortal();

        assertNull(portalCreatures().get("portals"));
    }

    @Test
    void severalPortalsOfYoursAreCounted() {
        claimPortal();
        addPortal(mercenaryPortal(), 0);

        assertEquals(2, ((Number) get(get(portalCreatures(), "portals"), "yours")).intValue());
    }

    @Test
    void theFogHidesAPortalNobodyHasSeen() {
        System.setProperty(LevelMapTools.FOG_PROPERTY, "true");
        try {
            assertNull(portalCreatures().get("portals"));
        } finally {
            System.clearProperty(LevelMapTools.FOG_PROPERTY);
        }
    }

    // ------------------------------------------------------------ level_dig_path
    @Test
    @SuppressWarnings("unchecked")
    void aPathToASeamIsNamedWithRectanglesThatCanBeTagged() {
        Map<String, Object> answer = ok("level_dig_path", "toX", SEAM.x, "toY", SEAM.y);

        assertEquals(true, answer.get("reachable"), answer::toString);
        List<List<Integer>> tag = (List<List<Integer>>) answer.get("tag");
        assertFalse(tag.isEmpty(), answer::toString);
        assertEquals(false, ok("level_tile", "x", SEAM.x, "y", SEAM.y).get("tagged"), "naming the way tags nothing");
        int dug = 0;
        for (List<Integer> r : tag) {
            Map<String, Object> tagged = ok("level_tag_tiles", "x1", r.get(0), "y1", r.get(1), "x2", r.get(2), "y2", r.get(3));
            int tiles = (r.get(2) - r.get(0) + 1) * (r.get(3) - r.get(1) + 1);
            assertEquals(tiles, ((Number) tagged.get("tagged")).intValue(), "every tile of " + r + " takes the tag");
            dug += tiles;
        }
        assertEquals(dug, ((Number) answer.get("digTiles")).intValue(), answer::toString);
    }

    @Test
    void aPathIntoHardRockHasNoWay() {
        setTerrain(SEAM, terrain(t -> has(t, Terrain.TerrainFlag.SOLID) && !has(t, Terrain.TerrainFlag.TAGGABLE)
                && !has(t, Terrain.TerrainFlag.OWNABLE)));

        Map<String, Object> answer = ok("level_dig_path", "toX", SEAM.x, "toY", SEAM.y);

        assertEquals(false, answer.get("reachable"), answer::toString);
        assertNull(answer.get("tag"));
        assertNotNull(answer.get("blocked"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void withTheFogOfLevelMapAnUnexploredGoalIsNotLookedAt() {
        Point dark = darkFloor();

        Map<String, Object> answer = (Map<String, Object>) new LevelPathTools(this::source, true)
                .path(new ToolArgs(Map.of("toX", dark.x, "toY", dark.y), Set.of("toX", "toY", "x", "y")));

        assertEquals(false, answer.get("reachable"), answer::toString);
        assertTrue(String.valueOf(answer.get("blocked")).contains("not explored"), answer::toString);
    }

    // ------------------------------------------------------------ level_dig_path with bridges
    private static final int LANE = 3;

    /**
     * Row {@value #LANE} from column 2: our floor, two tiles of the liquid, a tile of dirt path; hard rock around it
     */
    private void lane(Terrain liquid, int goalOwner) {
        Terrain floor = source().level().getTerrain(tile(ownFloor(0)).getTerrainId());
        Terrain rock = terrain(t -> has(t, Terrain.TerrainFlag.SOLID) && !has(t, Terrain.TerrainFlag.TAGGABLE)
                && !has(t, Terrain.TerrainFlag.OWNABLE));
        for (int y = LANE - 1; y <= LANE + 1; y++) {
            for (int x = 1; x <= 6; x++) {
                map().alterTerrain(new Point(x, y), rock.getTerrainId(), (short) 0);
            }
        }
        map().alterTerrain(new Point(2, LANE), floor.getTerrainId(), KEEPER);
        map().alterTerrain(new Point(3, LANE), liquid.getTerrainId(), (short) 0);
        map().alterTerrain(new Point(4, LANE), liquid.getTerrainId(), (short) 0);
        map().alterTerrain(new Point(5, LANE), floor.getTerrainId(), (short) goalOwner);
    }

    /** Gives the keeper this bridge and no other */
    private Room onlyBridge(Terrain.TerrainFlag liquid) {
        Room.RoomFlag on = liquid == Terrain.TerrainFlag.WATER ? Room.RoomFlag.PLACEABLE_ON_WATER : Room.RoomFlag.PLACEABLE_ON_LAVA;
        Room bridge = null;
        for (Room room : source().buildableRooms()) {
            if (room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_WATER) || room.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_LAVA)) {
                keeper().getRoomControl().setTypeAvailable(room, false, false);
                if (bridge == null && room.getFlags().contains(on)) {
                    bridge = room;
                }
            }
        }
        assumeTrue(bridge != null, "no such bridge in the level");
        keeper().getRoomControl().setTypeAvailable(bridge, true, true);
        source().game().getLevelInfo().getPlayer(KEEPER).setGold(100000);
        return bridge;
    }

    private Map<String, Object> bridgePlan() {
        return ok("level_dig_path", "x", 2, "y", LANE, "toX", 5, "toY", LANE, "bridges", true);
    }

    @Test
    void thePlannedBridgeIsOneTheGameBuildsAndThePlanChangesNothing() {
        lane(terrain(t -> has(t, Terrain.TerrainFlag.WATER)), 0);
        Room bridge = onlyBridge(Terrain.TerrainFlag.WATER);
        short water = tile(new Point(3, LANE)).getTerrainId();

        Map<String, Object> answer = bridgePlan();

        assertEquals(true, answer.get("reachable"), answer::toString);
        assertEquals(List.of(Map.of("bridge", List.of(3, LANE, 4, LANE), "type", bridge.getName(), "gold", 2 * bridge.getCost()),
                Map.of("claim", List.of(5, LANE, 5, LANE))), answer.get("path"));
        assertNull(answer.get("enemyLand"), answer::toString);
        run(10);
        assertEquals(water, tile(new Point(3, LANE)).getTerrainId(), "planning builds nothing");

        ok("level_build_room", "type", bridge.getName(), "x1", 3, "y1", LANE, "x2", 4, "y2", LANE);
        run(40);

        assertEquals(0L, ((Number) bridgePlan().get("bridgeTiles")).longValue(), "our bridge is a way of its own");
    }

    @Test
    void aWoodenBridgeOnLavaIsWarnedOfAndWithoutOneLavaIsInTheWay() {
        lane(terrain(t -> has(t, Terrain.TerrainFlag.LAVA)), 0);
        Room given = onlyBridge(Terrain.TerrainFlag.WATER);
        keeper().getRoomControl().setTypeAvailable(given, false, false);
        Map<String, Object> none = ok("level_dig_path", "x", 2, "y", LANE, "toX", 5, "toY", LANE, "bridges", true);
        Room wooden = source().level().getRoomById((short) 8);
        keeper().getRoomControl().setTypeAvailable(wooden, true, true);

        Map<String, Object> burning = bridgePlan();

        assertEquals(false, none.get("reachable"), none::toString);
        assertTrue(String.valueOf(none.get("blocked")).contains("no bridge for it"), none::toString);
        assertEquals(true, burning.get("reachable"), burning::toString);
        assertTrue(String.valueOf(burning.get("warnings")).contains("burns after about"), burning::toString);
    }

    @Test
    void anotherKeepersLandAndABarricadeAreNamed() {
        lane(terrain(t -> has(t, Terrain.TerrainFlag.WATER)), DWARVES);
        onlyBridge(Terrain.TerrainFlag.WATER);

        assertEquals(List.of(List.of(5, LANE, 5, LANE)), bridgePlan().get("enemyLand"));

        Door barricade = source().level().getDoors().stream().filter(d -> d.getFlags().contains(Door.DoorFlag.IS_BARRICADE))
                .findFirst().orElse(null);
        assumeTrue(barricade != null, "no barricade in the level");
        map().alterTerrain(new Point(5, LANE), tile(new Point(2, LANE)).getTerrainId(), KEEPER);
        source().game().getGameWorldController().getDoorsController().addDoor(barricade.getDoorId(), new Point(5, LANE), KEEPER);
        run(10);

        // Our own Barricade stops us too
        Map<String, Object> blocked = bridgePlan();
        assertEquals(false, blocked.get("reachable"), blocked::toString);
        assertTrue(String.valueOf(blocked.get("blocked")).contains("a barricade"), blocked::toString);
    }
}

