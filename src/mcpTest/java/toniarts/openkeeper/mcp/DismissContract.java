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

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;

/**
 * No creature is lost by a drop, and level_dismiss loses one on purpose: level 1 with its Portal claimed and a Temple
 * built, the same for the headless world and the running game (see the subclasses)
 */
abstract class DismissContract {

    private static final short KEEPER = 3;
    private static final short HEROES = 1;

    final McpJsonMapper json = McpWorldServer.jsonMapper();

    abstract WorldTools tools();

    abstract WorldSource source();

    // ------------------------------------------------------------ level_drop and the tools that drop
    @Test
    void theMiddleOfThePortalIsRefusedForAFighterAndKeptOpenForAnImp() throws IOException {
        Point middle = claimPortal();
        EntityId goblin = creature("Goblin", KEEPER, floor());
        EntityId imp = creature("Imp", KEEPER, floor());
        tick(1);
        ok("level_pick_up", Map.of("id", goblin.getId()));

        String text = refused("level_drop", at(goblin, middle), "level_dismiss");

        assertTrue(text.contains("Portal") && text.contains("Nearest tile where it works"), text);
        assertTrue(source().inHand(goblin));
        ok("level_drop", at(goblin, new Point(middle.x + 1, middle.y + 1)));
        ok("level_pick_up", Map.of("id", imp.getId()));
        ok("level_drop", at(imp, middle));
        tick(100);
        assertTrue(alive(goblin) && alive(imp));
    }

    @Test
    void thePoolOfATempleIsRefusedForEverybodyAndItsEdgeIsNot() throws IOException {
        Point middle = temple();
        EntityId goblin = creature("Goblin", KEEPER, floor());
        EntityId imp = creature("Imp", KEEPER, floor());
        tick(1);
        for (EntityId id : List.of(goblin, imp)) {
            ok("level_pick_up", Map.of("id", id.getId()));
            String text = refused("level_drop", at(id, middle), "level_dismiss");
            assertTrue(text.contains("Temple") && text.contains("Nearest tile where it works"), text);
            assertTrue(source().inHand(id));
            ok("level_drop", at(id, new Point(middle.x - 2, middle.y - 2)));
        }
        tick(20);
        assertTrue(alive(goblin) && alive(imp));
    }

    @Test
    void gatheringOnThePortalMiddlePutsTheFightersBesideIt() throws IOException {
        Point middle = claimPortal();
        List<EntityId> fighters = List.of(creature("Goblin", KEEPER, floor()), creature("Goblin", KEEPER, floor()));
        tick(1);

        Map<String, Object> answer = ok("level_gather_fighters", Map.of("x", middle.x, "y", middle.y));

        assertTrue(((String) answer.get("note")).contains("Portal"), answer::toString);
        assertEquals(List.of(), answer.get("refused"), answer::toString);
        assertEquals(0, handCount());
        tick(100);
        fighters.forEach(f -> assertTrue(alive(f), answer::toString));
    }

    @Test
    void droppingTheWholeHandOnAPoolPutsItBeside() throws IOException {
        Point middle = temple();
        List<EntityId> creatures = List.of(creature("Goblin", KEEPER, floor()), creature("Imp", KEEPER, floor()));
        tick(1);
        for (EntityId id : creatures) {
            ok("level_pick_up", Map.of("id", id.getId()));
        }

        Map<String, Object> answer = ok("level_drop_all", Map.of("x", middle.x, "y", middle.y));

        assertTrue(((String) answer.get("note")).contains("Temple"), answer::toString);
        assertEquals(0, handCount(), answer::toString);
        tick(20);
        creatures.forEach(f -> assertTrue(alive(f), answer::toString));
    }

    // ------------------------------------------------------------ level_dismiss
    @Test
    void dismissedThroughThePortalTheCreatureIsGone() throws IOException {
        claimPortal();
        EntityId standing = creature("Goblin", KEEPER, floor());
        EntityId held = creature("Goblin", KEEPER, floor());
        tick(1);
        ok("level_pick_up", Map.of("id", held.getId()));

        ok("level_dismiss", Map.of("id", held.getId()));
        Map<String, Object> answer = ok("level_dismiss", Map.of("id", standing.getId(), "where", "portal"));

        assertEquals("portal", answer.get("where"), answer::toString);
        assertEquals(0, handCount());
        tick(200);
        assertFalse(alive(standing));
        assertFalse(alive(held));
    }

    @Test
    void dismissedIntoTheTempleTheCreatureIsSacrificed() throws IOException {
        temple();
        EntityId goblin = creature("Goblin", KEEPER, floor());
        EntityId imp = creature("Imp", KEEPER, floor());
        EntityId prisoner = creature("Goblin", HEROES, floor());
        tick(1);
        data().setComponent(prisoner, new Owner(HEROES, KEEPER));
        data().setComponent(prisoner, new CreatureImprisoned(0, 0));
        tick(1);

        for (EntityId id : List.of(goblin, imp, prisoner)) {
            ok("level_dismiss", Map.of("id", id.getId(), "where", "temple"));
            tick(2);
            assertFalse(alive(id));
        }
        assertEquals(0, handCount());
    }

    @Test
    void theAnswerNamesWhatASacrificeGave() throws IOException {
        temple();
        Variable.Sacrifice recipe = source().level().getSacrifices().stream()
                .filter(r -> r.getRewardType() == Variable.SacrificeRewardType.CREATURE
                || r.getRewardType() == Variable.SacrificeRewardType.GOLD)
                .filter(r -> ingredients(r).size() > 0 && ingredients(r).size() == items(r))
                .findFirst().orElse(null);
        assumeTrue(recipe != null, "SKIPPED, the level has no recipe of creatures for a creature or gold");
        Map<String, Object> answer = null;
        for (short type : ingredients(recipe)) {
            EntityId id = source().game().getGameWorldController().getCreaturesController().spawnCreature(type, KEEPER, 1,
                    new Vector2f(floor().x, floor().y), ICreaturesController.SpawnType.PLACE);
            tick(1);
            answer = ok("level_dismiss", Map.of("id", id.getId(), "where", "temple"));
        }
        assertFalse(((Map<?, ?>) answer.get("got")).isEmpty(), answer::toString);
    }

    @Test
    void refusalsLeaveHandAndCreatureAlone() throws IOException {
        EntityId goblin = creature("Goblin", KEEPER, floor());
        EntityId other = creature("Goblin", KEEPER, floor());
        EntityId imp = creature("Imp", KEEPER, floor());
        EntityId enemy = creature("Goblin", HEROES, floor());
        tick(1);

        // Level 1 starts with a Portal that is not claimed and without a Temple
        untouched(goblin, Map.of("id", goblin.getId()), "no Portal");
        untouched(goblin, Map.of("id", goblin.getId(), "where", "temple"), "no Temple");
        claimPortal();
        untouched(imp, Map.of("id", imp.getId()), "imp");
        untouched(enemy, Map.of("id", enemy.getId()), "your own");
        untouched(goblin, Map.of("id", goblin.getId(), "where", "heart"), "portal or temple");
        ok("level_pick_up", Map.of("id", goblin.getId()));
        ok("level_pick_up", Map.of("id", other.getId()));
        refused("level_dismiss", Map.of("id", goblin.getId()), "top");
        int size = (int) source().level().getVariables().get(Variable.MiscVariable.MiscType.MAX_NUMBER_OF_THINGS_IN_HAND).getValue();
        while (handCount() < size) {
            EntityId filler = creature("Goblin", KEEPER, floor());
            tick(1);
            ok("level_pick_up", Map.of("id", filler.getId()));
        }
        temple();
        untouched(imp, Map.of("id", imp.getId(), "where", "temple"), "hand is full");
    }

    // ---------------------------------------------------------------- helpers
    private void untouched(EntityId id, Map<String, Object> arguments, String why) {
        refused("level_dismiss", arguments, why);
        assertTrue(alive(id));
        assertFalse(source().inHand(id));
    }

    private static List<Short> ingredients(Variable.Sacrifice recipe) {
        List<Short> result = new ArrayList<>();
        if (recipe.getType1() == Variable.SacrificeType.CREATURE) {
            result.add(recipe.getId1());
        }
        if (recipe.getType2() == Variable.SacrificeType.CREATURE) {
            result.add(recipe.getId2());
        }
        if (recipe.getType3() == Variable.SacrificeType.CREATURE) {
            result.add(recipe.getId3());
        }
        return result;
    }

    private static int items(Variable.Sacrifice recipe) {
        int count = 0;
        for (Variable.SacrificeType type : new Variable.SacrificeType[]{recipe.getType1(), recipe.getType2(), recipe.getType3()}) {
            if (type != null && type != Variable.SacrificeType.NONE) {
                count++;
            }
        }
        return count;
    }

    private static Map<String, Object> at(EntityId id, Point p) {
        return Map.of("id", id.getId(), "x", p.x, "y", p.y);
    }

    private EntityData data() {
        return source().entityData();
    }

    private Keeper keeper() {
        return source().game().getLevelInfo().getPlayer(KEEPER);
    }

    private boolean alive(EntityId id) {
        return data().getComponent(id, CreatureComponent.class) != null;
    }

    private void tick(int ticks) {
        for (int i = 0; i < ticks; i++) {
            source().advance(1, () -> false, 30_000);
        }
    }

    private int handCount() {
        return source().game().getPlayerController(KEEPER).getHandControl().getCount();
    }

    private Point floor() {
        for (int y = 1; y < source().height() - 1; y++) {
            for (int x = 1; x < source().width() - 1; x++) {
                Point p = new Point(x, y);
                if (source().map().getMapData().getTile(p).getOwnerId() == KEEPER && !source().map().isSolid(p)
                        && source().map().getRoomControllerByCoordinates(p) == null) {
                    return p;
                }
            }
        }
        throw new AssertionError("no floor");
    }

    /** Claims the Portal of the level, returns its middle */
    private Point claimPortal() {
        for (int y = 0; y < source().height(); y++) {
            for (int x = 0; x < source().width(); x++) {
                IRoomController room = source().map().getRoomControllerByCoordinates(new Point(x, y));
                if (room != null && room.getRoom().getRoomId() == source().level().getPortal().getRoomId()) {
                    source().map().changeRoomOwner(new Point(x, y), KEEPER);
                    // The script of level 1 closes the Portals
                    source().game().getPlayerController(KEEPER).getRoomControl().setPortalsOpen(false);
                    return source().map().getRoomControllerByCoordinates(new Point(x, y)).getRoomInstance().getCenter();
                }
            }
        }
        throw new AssertionError("level 1 has a Portal");
    }

    /** A 5x5 Temple of the keeper, returns its middle, in the pool */
    private Point temple() {
        Point corner = new Point(2, 2);
        short terrain = source().map().getMapData().getTile(floor()).getTerrainId();
        for (int y = corner.y; y < corner.y + 5; y++) {
            for (int x = corner.x; x < corner.x + 5; x++) {
                source().map().alterTerrain(new Point(x, y), terrain, KEEPER);
            }
        }
        int gold = keeper().getGold();
        keeper().setGold(100000);
        Room room = source().level().getRooms().stream().filter(r -> r.getName().equals("Temple")).findFirst().orElseThrow();
        source().game().getPlayerController(KEEPER).getRoomControl().setTypeAvailable(room, true);
        source().game().getGameWorldController().build(new Vector2f(corner.x, corner.y), new Vector2f(corner.x + 4, corner.y + 4), KEEPER,
                room.getRoomId());
        tick(40);
        keeper().setGold(gold);
        assertNotNull(source().map().getRoomControllerByCoordinates(corner), "no Temple was built");
        return new Point(corner.x + 2, corner.y + 2);
    }

    private EntityId creature(String type, short owner, Point p) {
        short id = source().level().getCreatureList().stream().filter(c -> c.getName().equals(type))
                .findFirst().orElseThrow().getCreatureId();
        return source().game().getGameWorldController().getCreaturesController().spawnCreature(id, owner, 1,
                new Vector2f(p.x, p.y), ICreaturesController.SpawnType.PLACE);
    }

    private Map<String, Object> ok(String tool, Map<String, Object> arguments) throws IOException {
        McpSchema.CallToolResult result = tools().call(tool, arguments);
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        System.out.println(tool + " " + arguments + " -> " + text);
        assertFalse(result.isError(), text);
        return json.readValue(text, new TypeRef<Map<String, Object>>() {
        });
    }

    private String refused(String tool, Map<String, Object> arguments, String why) {
        int hand = handCount();
        McpSchema.CallToolResult result = tools().call(tool, arguments);
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        System.out.println(tool + " " + arguments + " refused: " + text);
        assertTrue(result.isError() && text.contains(why), text);
        assertEquals(hand, handCount(), text);
        return text;
    }
}
