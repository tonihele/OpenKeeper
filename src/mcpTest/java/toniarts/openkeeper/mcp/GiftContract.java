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

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureHunger;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.CreaturePay;
import toniarts.openkeeper.game.component.Food;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * level_drop_gold and level_drop_chicken on level 1, the same for the headless world and the running game (see the
 * subclasses)
 */
abstract class GiftContract {

    private static final short KEEPER = 3;
    private static final short HEROES = 1;
    private static final int HUNGER = 3;

    final McpJsonMapper json = McpWorldServer.jsonMapper();

    abstract WorldTools tools();

    abstract WorldSource source();

    @Test
    void aCreatureIsPaidWhereItStandsAndOwesNothingMore() throws IOException {
        EntityId goblin = owed(floor(), KEEPER);
        tick(1);
        int pay = pay(goblin);
        int before = gold();
        Map<String, Object> answer = ok("level_drop_gold", Map.of("id", goblin.getId()));

        assertEquals(pay, number(answer, "cost"), answer::toString);
        assertEquals(before - pay, gold());
        assertNull(data().getComponent(goblin, CreaturePay.class));
        assertEquals(0, data().getComponent(goblin, CreatureMood.class).get(CreatureMood.REASON_NO_PAY));
        assertEquals(List.of(), answer.get("stillOwed"), answer::toString);
        assertEquals(0, handCount());
    }

    @Test
    void allPaysOnlyTheOwedOnesAndSaysWhoIsStillOpen() throws IOException {
        Point home = floor();
        EntityId first = owed(home, KEEPER);
        EntityId second = owed(home, KEEPER);
        EntityId content = creature("Goblin", KEEPER, home);
        EntityId held = owed(home, KEEPER);
        Point away = carved(1);
        source().map().alterTerrain(away, floorTerrain(), HEROES);
        EntityId abroad = owed(away, KEEPER);
        tick(1);
        ok("level_pick_up", Map.of("id", held.getId()));
        int before = gold();

        Map<String, Object> answer = ok("level_drop_gold", Map.of("all", true));

        assertEquals(List.of(first.getId(), second.getId()), sorted(ids(answer, "paid")), answer::toString);
        assertEquals(List.of(abroad.getId()), ids(answer, "skipped").stream().filter(id -> id != held.getId()).toList(), answer::toString);
        assertEquals(sorted(List.of(held.getId(), abroad.getId())), sorted(ids(answer, "stillOwed")), answer::toString);
        assertEquals(before - pay(first) - pay(second), gold());
        assertEquals(1, handCount());
        assertTrue(source().inHand(held));
        assertNull(data().getComponent(content, CreaturePay.class));
    }

    @Test
    void aChosenAmountPaysToo() throws IOException {
        EntityId goblin = owed(floor(), KEEPER);
        tick(1);
        int before = gold();

        ok("level_drop_gold", Map.of("id", goblin.getId(), "amount", 7));

        assertEquals(before - 7, gold());
        assertNull(data().getComponent(goblin, CreaturePay.class));
    }

    @Test
    void refusedGoldLeavesTreasuryAndHandAlone() throws IOException {
        Point home = floor();
        EntityId goblin = owed(home, KEEPER);
        EntityId imp = creature("Imp", KEEPER, home);
        EntityId enemy = creature("Goblin", HEROES, home);
        Point foreign = carved(1);
        source().map().alterTerrain(foreign, floorTerrain(), HEROES);
        EntityId abroad = owed(foreign, KEEPER);
        Point water = carved(3);
        source().map().alterTerrain(water, terrain(Terrain.TerrainFlag.WATER), KEEPER);
        EntityId swimmer = owed(water, KEEPER);
        Point lava = carved(4);
        source().map().alterTerrain(lava, terrain(Terrain.TerrainFlag.LAVA), KEEPER);
        EntityId bather = owed(lava, KEEPER);
        tick(1);

        refusedGold(Map.of("id", imp.getId()), "takes no pay");
        refusedGold(Map.of("id", enemy.getId()), "your own");
        refusedGold(Map.of("id", abroad.getId()), "nothing can be dropped");
        refusedGold(Map.of("id", swimmer.getId()), "nothing can be dropped");
        refusedGold(Map.of("id", bather.getId()), "nothing can be dropped");
        refusedGold(Map.of("id", 999_999), "no creature");
        refusedGold(Map.of("id", goblin.getId(), "amount", 1_000_000), "at once");
        refusedGold(Map.of("x", home.x, "y", home.y), "amount");
        refusedGold(Map.of("x", foreign.x, "y", foreign.y, "amount", 5), "drop");
        refusedGold(Map.of("x", water.x, "y", water.y, "amount", 5), "drop");
        refusedGold(Map.of("id", goblin.getId(), "all", true), "exactly one");

        int rich = gold();
        keeper().setGold(3);
        refusedGold(Map.of("id", goblin.getId()), "not enough gold");
        refusedGold(Map.of("id", goblin.getId()), "not enough gold");
        rich();

        while (!source().game().getPlayerController(KEEPER).getHandControl().isFull()) {
            EntityId carried = creature("Goblin", KEEPER, home);
            tick(1);
            ok("level_pick_up", Map.of("id", carried.getId()));
        }
        refusedGold(Map.of("id", goblin.getId()), "hand is full");
        assertNotNull(data().getComponent(goblin, CreaturePay.class));
    }

    @Test
    void goldOnTheFloorLiesLooseAndOnTheHeartIsStored() throws IOException {
        rich();
        Point home = floor();
        int before = gold();

        Map<String, Object> loose = ok("level_drop_gold", Map.of("x", home.x, "y", home.y, "amount", 100));

        assertEquals(0, number(loose, "stored"), loose::toString);
        assertEquals(before - 100, gold());
        tick(1);
        assertEquals(100, looseGold(home));

        Point heart = keeper().getDungeonHeartLocation();
        Map<String, Object> stored = ok("level_drop_gold", Map.of("x", heart.x, "y", heart.y, "amount", 100));

        assertEquals(100, number(stored, "stored"), stored::toString);
        assertEquals(before - 100, gold());
        assertEquals(0, handCount());
    }

    @Test
    void aHungryCreatureIsFedFromTheHatchery() throws IOException {
        Point home = floor();
        EntityId goblin = hungryCreature(home, KEEPER);
        tick(1);
        refusedChicken(Map.of("id", goblin.getId()), "no chicken");
        hatchery();
        EntityId imp = creature("Imp", KEEPER, home);
        EntityId content = creature("Goblin", KEEPER, home);
        hunger(content, 0);
        hunger(goblin, HUNGER);
        tick(1);
        int chickens = chickens();
        assertTrue(chickens > 2, "no chickens: " + chickens);

        refusedChicken(Map.of("id", imp.getId()), "eats no chickens");
        refusedChicken(Map.of("id", content.getId()), "not hungry");

        Map<String, Object> one = ok("level_drop_chicken", Map.of("id", goblin.getId()));
        assertEquals(List.of(goblin.getId()), ids(one, "fed"), one::toString);
        assertEquals(chickens - 1, number(one, "chickens"), one::toString);

        EntityId second = hungryCreature(home, KEEPER);
        tick(1);
        Map<String, Object> all = ok("level_drop_chicken", Map.of("all", true));
        assertTrue(ids(all, "fed").contains(second.getId()), all::toString);
        assertFalse(ids(all, "fed").contains(content.getId()), all::toString);
        assertEquals(0, handCount());
        tick(40);
        assertTrue(meals(second) < HUNGER, "not sated: " + meals(second));
    }

    @Test
    void aChickenOnTheFloorStaysAliveUntilAHungryCreatureFetchesIt() throws IOException {
        hatchery();
        Point far = carved(1);
        tick(1);

        Map<String, Object> answer = ok("level_drop_chicken", Map.of("x", far.x, "y", far.y, "count", 2));

        assertEquals(2, number(answer, "dropped"), answer::toString);
        assertEquals(0, handCount());
        tick(200);
        assertEquals(2, foodOn(far), "chickens on the tile");

        EntityId goblin = hungryCreature(far, KEEPER);
        for (int i = 0; i < 400 && foodOn(far) == 2; i++) {
            tick(1);
        }
        tick(40);
        assertTrue(meals(goblin) < HUNGER, "it did not eat");
    }

    @Test
    void refusedChickensStayInTheHatchery() throws IOException {
        hatchery();
        Point water = carved(1);
        source().map().alterTerrain(water, terrain(Terrain.TerrainFlag.WATER), KEEPER);
        EntityId swimmer = hungryCreature(water, KEEPER);
        EntityId enemy = hungryCreature(floor(), HEROES);
        tick(1);
        int chickens = chickens();

        refusedChicken(Map.of("x", water.x, "y", water.y), "water or lava");
        refusedChicken(Map.of("id", swimmer.getId()), "nothing can be dropped");
        refusedChicken(Map.of("id", enemy.getId()), "your own");

        assertEquals(chickens, chickens());
        assertEquals(0, handCount());
    }

    @Test
    void aPrisonerIsFedInThePrison() throws IOException {
        hatchery();
        Point prison = room("Prison", new Point(9, 2));
        EntityId prisoner = creature("Goblin", HEROES, floor());
        tick(1);
        data().setComponent(prisoner, new Owner(HEROES, KEEPER));
        data().setComponent(prisoner, new CreatureImprisoned(0, 0));
        data().setComponent(prisoner, new Position(0, WorldUtils.pointToVector3f(prison)));
        hunger(prisoner, HUNGER);
        tick(1);
        int chickens = chickens();

        Map<String, Object> answer = ok("level_drop_chicken", Map.of("id", prisoner.getId()));

        assertEquals(List.of(prisoner.getId()), ids(answer, "fed"), answer::toString);
        assertEquals(chickens - 1, number(answer, "chickens"), answer::toString);
        tick(40);
        assertTrue(meals(prisoner) < HUNGER, "not sated: " + meals(prisoner));
    }

    // ---------------------------------------------------------------- helpers
    /** Gold in the treasury, so that the keeper can pay */
    private void rich() {
        if (gold() < 5000) {
            source().game().getGameWorldController().addGold(KEEPER, 5000 - gold());
        }
    }

    private EntityData data() {
        return source().entityData();
    }

    private Keeper keeper() {
        return source().game().getLevelInfo().getPlayer(KEEPER);
    }

    private int gold() {
        return keeper().getGold();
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

    private short floorTerrain() {
        return source().map().getMapData().getTile(floor()).getTerrainId();
    }

    /** A tile of the keeper's floor of its own, away from the dungeon */
    private Point carved(int n) {
        short terrain = floorTerrain();
        Point p = new Point(2 + 2 * n, 9);
        source().map().alterTerrain(p, terrain, KEEPER);
        return p;
    }

    private short terrain(Terrain.TerrainFlag flag) {
        return source().level().getTerrainList().stream()
                .filter(t -> t.getFlags().contains(flag) && !t.getFlags().contains(Terrain.TerrainFlag.SOLID))
                .findFirst().orElseThrow().getTerrainId();
    }

    /** A 5x5 room of the keeper, returns its middle */
    private Point room(String name, Point corner) {
        short terrain = floorTerrain();
        for (int y = corner.y; y < corner.y + 5; y++) {
            for (int x = corner.x; x < corner.x + 5; x++) {
                source().map().alterTerrain(new Point(x, y), terrain, KEEPER);
            }
        }
        int gold = gold();
        keeper().setGold(100000);
        short room = source().level().getRooms().stream().filter(r -> r.getName().equals(name)).findFirst().orElseThrow().getRoomId();
        source().game().getGameWorldController().build(new Vector2f(corner.x, corner.y), new Vector2f(corner.x + 4, corner.y + 4), KEEPER, room);
        tick(2);
        keeper().setGold(gold);
        return new Point(corner.x + 2, corner.y + 2);
    }

    /** A Hatchery that has bred some chickens */
    private void hatchery() {
        room("Hatchery", new Point(2, 2));
        for (int i = 0; i < 2000 && chickens() < 6; i++) {
            tick(1);
        }
        tick(40);
        assertTrue(chickens() > 2, "no chickens were bred");
    }

    /** The chickens of the Hatcheries */
    private int chickens() {
        return (int) data().findEntities(null, ObjectComponent.class, Stored.class, Position.class).stream()
                .filter(id -> data().getComponent(id, ObjectComponent.class).objectId == ObjectsController.OBJECT_CHICKEN_ID)
                .count();
    }

    private long foodOn(Point p) {
        return data().findEntities(null, Food.class, Position.class).stream()
                .filter(id -> WorldUtils.vectorToPoint(data().getComponent(id, Position.class).position).equals(p)).count();
    }

    private EntityId creature(String type, short owner, Point p) {
        short id = source().level().getCreatureList().stream().filter(c -> c.getName().equals(type))
                .findFirst().orElseThrow().getCreatureId();
        return source().game().getGameWorldController().getCreaturesController().spawnCreature(id, owner, 1,
                new Vector2f(p.x, p.y), ICreaturesController.SpawnType.PLACE);
    }

    private EntityId owed(Point p, short owner) {
        rich();
        EntityId id = creature("Goblin", owner, p);
        data().setComponent(id, new CreaturePay(pay(id), CreaturePay.MAX_COLLECTION_ATTEMPTS, 0, false));
        data().setComponent(id, data().getComponent(id, CreatureMood.class).add(CreatureMood.REASON_NO_PAY, 100));
        return id;
    }

    private EntityId hungryCreature(Point p, short owner) {
        EntityId id = creature("Goblin", owner, p);
        hunger(id, HUNGER);
        return id;
    }

    /** Sets the meals that are due, the hunger clock is far ahead so that none is added */
    private void hunger(EntityId id, int meals) {
        data().setComponent(id, new CreatureHunger(1_000_000, meals));
    }

    private int meals(EntityId id) {
        return data().getComponent(id, CreatureHunger.class).amountNeeded;
    }

    private int pay(EntityId id) {
        return data().getComponent(id, CreatureComponent.class).pay;
    }

    private int looseGold(Point p) {
        return data().findEntities(null, Gold.class, ObjectComponent.class, Position.class).stream()
                .filter(id -> data().getComponent(id, InHand.class) == null
                && WorldUtils.vectorToPoint(data().getComponent(id, Position.class).position).equals(p))
                .mapToInt(id -> data().getComponent(id, Gold.class).gold).sum();
    }

    private Map<String, Object> ok(String tool, Map<String, Object> arguments) throws IOException {
        McpSchema.CallToolResult result = tools().call(tool, arguments);
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        System.out.println(tool + " " + arguments + " -> " + text);
        assertFalse(result.isError(), text);
        return json.readValue(text, new TypeRef<Map<String, Object>>() {
        });
    }

    private void refusedGold(Map<String, Object> arguments, String why) {
        refused("level_drop_gold", arguments, why);
    }

    private void refusedChicken(Map<String, Object> arguments, String why) {
        refused("level_drop_chicken", arguments, why);
    }

    private void refused(String tool, Map<String, Object> arguments, String why) {
        int gold = gold();
        int hand = handCount();
        McpSchema.CallToolResult result = tools().call(tool, arguments);
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        System.out.println(tool + " " + arguments + " refused: " + text);
        assertTrue(result.isError() && text.contains(why), text);
        assertEquals(gold, gold(), text);
        assertEquals(hand, handCount(), text);
    }

    private static int number(Map<String, Object> answer, String key) {
        return ((Number) answer.get(key)).intValue();
    }

    private static List<Long> sorted(List<Long> ids) {
        return ids.stream().sorted().toList();
    }

    @SuppressWarnings("unchecked")
    private static List<Long> ids(Map<String, Object> answer, String key) {
        return ((List<Map<String, Object>>) answer.get(key)).stream().map(e -> ((Number) e.get("id")).longValue()).toList();
    }
}
