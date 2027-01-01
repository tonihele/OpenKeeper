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
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureSleep;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.utils.Point;

/**
 * level_heal_fighters, level_thunderbolt and level_orders on a real game, run by the headless world and by the
 * running game (see the subclasses): level 1 of the user's Dungeon Keeper II files with creatures put into it.
 */
abstract class OrderToolsContract {

    private static final short KEEPER = 3;
    private static final short HEROES = 1;

    final McpJsonMapper json = McpWorldServer.jsonMapper();

    abstract WorldTools tools();

    abstract WorldSource source();

    abstract EntityData entities();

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

    private static long number(Object map, String key) {
        return ((Number) get(map, key)).longValue();
    }

    private static List<Long> ids(Object answer, String list) {
        List<Map<String, Object>> entries = get(answer, list);
        return entries.stream().map(e -> number(e, "id")).toList();
    }

    private static List<Long> ids(List<EntityId> ids) {
        return ids.stream().map(EntityId::getId).toList();
    }

    private KeeperSpell spell(String name) {
        return source().level().getKeeperSpells().stream().filter(s -> s.getName().equals(name)).findFirst().orElseThrow();
    }

    private void unlock(String name, int mana) {
        var control = source().game().getPlayerController(KEEPER).getSpellControl();
        control.setTypeAvailable(spell(name), true, true);
        mana(mana);
    }

    private void mana(int mana) {
        source().game().getLevelInfo().getPlayer(KEEPER).setMana(mana);
    }

    private int mana() {
        return source().game().getLevelInfo().getPlayer(KEEPER).getMana();
    }

    private List<Point> floor() {
        List<Point> floor = new ArrayList<>();
        var map = source().map();
        for (int y = 0; y < source().height(); y++) {
            for (int x = 0; x < source().width(); x++) {
                var p = new Point(x, y);
                var tile = map.getMapData().getTile(p);
                if (tile.getOwnerId() == KEEPER && !map.isSolid(p) && source().level().getRoomByTerrain(tile.getTerrainId()) == null) {
                    floor.add(p);
                }
            }
        }
        return floor;
    }

    private EntityId spawn(String type, short owner, int level, Point p) {
        Creature creature = source().level().getCreatureList().stream().filter(c -> c.getName().equals(type)).findFirst().orElseThrow();
        return source().game().getGameWorldController().getCreaturesController().spawnCreature(creature.getCreatureId(), owner, level,
                new Vector2f(p.x, p.y), ICreaturesController.SpawnType.PLACE);
    }

    private Health health(EntityId id) {
        return entities().getComponent(id, Health.class);
    }

    private void percent(EntityId id, int percent) {
        int max = health(id).maxHealth;
        entities().setComponent(id, new Health(Math.max(1, max * percent / 100), max));
    }

    private List<EntityId> goblins(int... percents) {
        List<Point> floor = floor();
        List<EntityId> result = new ArrayList<>();
        for (int i = 0; i < percents.length; i++) {
            result.add(spawn("Goblin", KEEPER, 1, floor.get(i % floor.size())));
        }
        run(1);
        for (int i = 0; i < percents.length; i++) {
            percent(result.get(i), percents[i]);
        }
        return result;
    }

    private static void recharge(KeeperSpell spell, float seconds) {
        try {
            Field field = KeeperSpell.class.getDeclaredField("rechargeTime");
            field.setAccessible(true);
            field.set(spell, seconds);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    // ------------------------------------------------------------ level_heal_fighters
    @Test
    void theMostHurtAreHealedFirstAndNeverOverTheManaLimit() {
        unlock("Heal", 100000);
        List<EntityId> goblins = goblins(50, 10, 30, 90);
        int cost = spell("Heal").getManaCost();
        int before = mana();

        Map<String, Object> answer = ok("level_heal_fighters", "maxMana", 2 * cost + 1, "lair", false);

        assertEquals("done", answer.get("state"), answer::toString);
        assertEquals(ids(List.of(goblins.get(1), goblins.get(2))), ids(answer, "healed"), answer::toString);
        List<Map<String, Object>> healed = get(answer, "healed");
        for (Map<String, Object> entry : healed) {
            assertTrue(number(entry, "healthAfter") > number(entry, "healthBefore"), answer::toString);
        }
        assertEquals(health(goblins.get(1)).maxHealth, health(goblins.get(1)).health);
        assertEquals(2 * cost, number(answer, "manaSpent"), answer::toString);
        assertTrue(mana() < before && mana() >= before - 2 * cost, answer::toString);
        assertEquals(List.of(goblins.get(0).getId()), ids(answer, "remaining"), answer::toString);
        assertTrue(answer.get("remaining").toString().contains("maxMana"), answer::toString);
        // Above the limit, and imps: nothing to do with them
        assertFalse(answer.toString().contains("Imp"), answer::toString);
    }

    @Test
    void anUnconsciousFighterIsListedAndNotHealed() {
        unlock("Heal", 100000);
        List<EntityId> goblins = goblins(20, 20);
        entities().setComponent(goblins.get(0), new Unconscious(source().time()));

        Map<String, Object> answer = ok("level_heal_fighters");

        assertEquals(List.of(goblins.get(1).getId()), ids(answer, "healed"), answer::toString);
        assertEquals(1, ((List<?>) answer.get("unconscious")).size(), answer::toString);
        assertTrue(ids(answer, "remaining").isEmpty(), answer::toString);
    }

    @Test
    void withoutTheSpellAndWithoutALairTheHurtStayAndAreNamed() {
        source().game().getPlayerController(KEEPER).getSpellControl().getTypes().remove(spell("Heal"));
        mana(100000);
        List<EntityId> goblins = goblins(20);

        Map<String, Object> answer = ok("level_heal_fighters");

        assertEquals("done", answer.get("state"), answer::toString);
        assertEquals(0, number(answer, "manaSpent"));
        assertTrue(answer.get("stopped").toString().contains("no Heal spell"), answer::toString);
        assertTrue(ids(answer, "sentToLair").isEmpty(), answer::toString);
        assertTrue(answer.get("remaining").toString().contains("no bed in a Lair"), answer::toString);
        assertFalse(source().inHand(goblins.get(0)));
    }

    /** A 5x5 Lair of the keeper away from the dungeon */
    private Point lair() {
        var corner = new Point(2, 2);
        short terrain = source().map().getMapData().getTile(floor().get(0)).getTerrainId();
        for (int y = corner.y; y < corner.y + 5; y++) {
            for (int x = corner.x; x < corner.x + 5; x++) {
                source().map().alterTerrain(new Point(x, y), terrain, KEEPER);
            }
        }
        source().game().getLevelInfo().getPlayer(KEEPER).setGold(100000);
        short lair = source().level().getRooms().stream().filter(r -> r.getName().equals("Lair")).findFirst().orElseThrow().getRoomId();
        source().game().getGameWorldController().build(new Vector2f(corner.x, corner.y), new Vector2f(corner.x + 4, corner.y + 4), KEEPER, lair);
        run(2);
        return new Point(corner.x + 2, corner.y + 2);
    }

    private boolean hasBed(EntityId id) {
        CreatureSleep sleep = entities().getComponent(id, CreatureSleep.class);
        return sleep != null && sleep.lairObjectId != null;
    }

    @Test
    void withoutManaTheHurtAreCarriedToTheirBedsAndSleepBackHealth() {
        unlock("Heal", 0);
        Point lair = lair();
        EntityId goblin = spawn("Goblin", KEEPER, 1, lair);
        for (int i = 0; i < 400 && !hasBed(goblin); i++) {
            run(1);
        }
        assertTrue(hasBed(goblin), "the goblin has no bed");
        // Away from the bed, onto the claimed floor in front of the Heart
        Point away = floor().stream().filter(p -> p.x > 7).findFirst().orElseThrow();
        ok("level_pick_up", "id", goblin.getId());
        ok("level_drop", "id", goblin.getId(), "x", away.x, "y", away.y);
        run(40);
        mana(0);
        percent(goblin, 20);
        int before = health(goblin).health;

        Map<String, Object> answer = ok("level_heal_fighters");

        assertEquals(List.of(goblin.getId()), ids(answer, "sentToLair"), answer::toString);
        assertEquals(0, number(answer, "casts"), answer::toString);
        assertTrue(answer.get("stopped").toString().contains("not enough mana"), answer::toString);
        int cured = before;
        List<CreatureState> states = new ArrayList<>();
        for (int i = 0; i < 1200 && cured < health(goblin).maxHealth; i++) {
            run(1);
            cured = health(goblin).health;
            CreatureState state = entities().getComponent(goblin, CreatureAi.class).getCreatureState();
            if (states.isEmpty() || states.get(states.size() - 1) != state) {
                states.add(state);
            }
        }
        int after = cured;
        assertTrue(states.contains(CreatureState.SLEEPING), () -> "the goblin slept: " + states);
        assertEquals(health(goblin).maxHealth, after, () -> before + " -> " + after + " " + states);
    }

    @Test
    void theRechargeSpreadsTheCastsAndASecondOrderIsRefused() {
        unlock("Heal", 100000);
        recharge(spell("Heal"), 5);
        List<EntityId> goblins = goblins(20, 30);

        Map<String, Object> started = ok("level_heal_fighters", "waitSeconds", 0);
        assertEquals("running", started.get("state"), started::toString);
        assertTrue(error("level_heal_fighters").contains("runs already"));
        run(6);
        Map<String, Object> waiting = get(ok("level_orders"), "heal");
        assertEquals(List.of(goblins.get(0).getId()), ids(waiting, "healed"), waiting::toString);
        assertTrue(waiting.get("waiting").toString().contains("recharging"), waiting::toString);
        assertEquals(List.of(goblins.get(1).getId()), ids(waiting, "remaining"), waiting::toString);
        run(30);
        Map<String, Object> done = get(ok("level_orders"), "heal");
        assertEquals("done", done.get("state"), done::toString);
        assertEquals(2, number(done, "casts"), done::toString);
    }

    @Test
    void aCancelledOrderCastsNoMore() {
        unlock("Heal", 100000);
        recharge(spell("Heal"), 5);
        goblins(20, 30);
        ok("level_heal_fighters", "waitSeconds", 0);
        run(2);
        Map<String, Object> cancelled = get(ok("level_orders", "cancel", "heal"), "heal");
        assertEquals("cancelled", cancelled.get("stopped"), cancelled::toString);
        int left = mana();
        run(40);
        assertTrue(mana() >= left, "a cancelled order spends nothing");
        assertEquals(1, number(get(ok("level_orders"), "heal"), "casts"));
        assertTrue(error("level_orders", "cancel", "thunderbolt").contains("no thunderbolt order"));
    }

    // ------------------------------------------------------------ level_heal_fighters guardSeconds
    private void runSeconds(double seconds) {
        run((int) Math.ceil(seconds * source().ticksPerSecond()));
    }

    private Map<String, Object> healOrder() {
        return get(ok("level_orders"), "heal");
    }

    @Test
    void aGuardHealsAFighterHurtAfterTheStartAndBelowFiftyOnly() {
        unlock("Heal", 100000);
        List<EntityId> goblins = goblins(100, 55);

        Map<String, Object> started = ok("level_heal_fighters", "guardSeconds", 30);

        assertEquals("running", started.get("state"), started::toString);
        assertEquals(Boolean.TRUE, started.get("guarding"), started::toString);
        assertEquals(30, number(started, "secondsLeft"), started::toString);
        runSeconds(3);
        assertEquals(0, number(healOrder(), "casts"));
        percent(goblins.get(0), 20);
        run(3);
        Map<String, Object> guard = healOrder();
        assertEquals(List.of(goblins.get(0).getId()), ids(guard, "healed"), guard::toString);
        assertEquals("running", guard.get("state"), guard::toString);
        assertTrue(number(guard, "secondsLeft") < 30, guard::toString);
    }

    @Test
    void aGuardEndsAfterItsSeconds() {
        unlock("Heal", 100000);
        List<EntityId> goblins = goblins(100);
        ok("level_heal_fighters", "guardSeconds", 2);

        runSeconds(3);

        Map<String, Object> guard = healOrder();
        assertEquals("done", guard.get("state"), guard::toString);
        assertEquals(Boolean.FALSE, guard.get("guarding"), guard::toString);
        assertTrue(guard.get("stopped").toString().contains("guardSeconds"), guard::toString);
        percent(goblins.get(0), 20);
        run(4);
        assertEquals(0, number(healOrder(), "casts"));
    }

    @Test
    void aGuardOutlastsTheTimeLimitOfAPlainOrder() {
        unlock("Heal", 100000);
        goblins(100);
        ok("level_heal_fighters", "guardSeconds", 200);

        runSeconds(HealOrder.MAX_SECONDS + 5);
        // A fresh one: the heroes of the level may have got the first by now
        percent(goblins(100).get(0), 20);
        run(3);

        Map<String, Object> guard = healOrder();
        assertEquals("running", guard.get("state"), guard::toString);
        assertEquals(1, number(guard, "casts"), guard::toString);
    }

    @Test
    void aGuardEndsWhenItsManaIsSpent() {
        unlock("Heal", 100000);
        int cost = spell("Heal").getManaCost();
        goblins(20, 30, 40);

        ok("level_heal_fighters", "guardSeconds", 60, "maxMana", 2 * cost);
        run(12);

        Map<String, Object> guard = healOrder();
        assertEquals("done", guard.get("state"), guard::toString);
        assertTrue(guard.get("stopped").toString().startsWith("maxMana"), guard::toString);
        assertEquals(2, number(guard, "casts"), guard::toString);
        assertEquals(2 * cost, number(guard, "manaSpent"), guard::toString);
    }

    @Test
    void aGuardWaitsForManaAndHealsWhenItIsThere() {
        unlock("Heal", 0);
        List<EntityId> goblins = goblins(20);

        ok("level_heal_fighters", "guardSeconds", 60);
        run(3);
        Map<String, Object> waiting = healOrder();
        assertEquals("running", waiting.get("state"), waiting::toString);
        assertTrue(String.valueOf(waiting.get("waiting")).contains("not enough mana"), waiting::toString);
        assertEquals(0, number(waiting, "casts"), waiting::toString);
        assertTrue(ids(waiting, "sentToLair").isEmpty(), waiting::toString);
        mana(100000);
        run(3);

        Map<String, Object> guard = healOrder();
        assertEquals(List.of(goblins.get(0).getId()), ids(guard, "healed"), guard::toString);
        assertEquals("running", guard.get("state"), guard::toString);
    }

    @Test
    void aGuardIsCancelledAndASecondOrderSaysHowToStopIt() {
        unlock("Heal", 100000);
        List<EntityId> goblins = goblins(100);
        ok("level_heal_fighters", "guardSeconds", 60);

        String refusal = error("level_heal_fighters");
        assertTrue(refusal.contains("runs already") && refusal.contains("guard")
                && refusal.contains("level_orders {\"cancel\":\"heal\"}"), refusal);
        Map<String, Object> cancelled = get(ok("level_orders", "cancel", "heal"), "heal");
        assertEquals("cancelled", cancelled.get("stopped"), cancelled::toString);
        assertEquals(Boolean.FALSE, cancelled.get("guarding"), cancelled::toString);
        percent(goblins.get(0), 20);
        run(8);
        assertEquals(0, number(healOrder(), "casts"));
    }

    @Test
    void withoutGuardSecondsTheOrderEndsAtOnce() {
        unlock("Heal", 100000);
        goblins(100);

        Map<String, Object> answer = ok("level_heal_fighters");

        assertEquals("done", answer.get("state"), answer::toString);
        assertEquals("nothing more to do", answer.get("stopped"), answer::toString);
        assertFalse(answer.containsKey("guarding"), answer::toString);
    }

    // ------------------------------------------------------------ orders and connections
    /** The tools of a connection that comes after the one of {@link #tools} */
    private WorldTools nextConnection() {
        return WorldTools.forGame(json, () -> source());
    }

    @Test
    void theNextConnectionSeesRefusesAndCancelsAnOrder() {
        unlock("Heal", 100000);
        List<EntityId> goblins = goblins(100);
        ok("level_heal_fighters", "guardSeconds", 60);
        WorldTools next = nextConnection();

        McpSchema.CallToolResult second = next.call("level_heal_fighters", Map.of("guardSeconds", 60));
        assertTrue(second.isError(), () -> "a second guard was started: " + text(second));
        assertTrue(text(second).contains("runs already"), text(second));
        McpSchema.CallToolResult cancelled = next.call("level_orders", Map.of("cancel", "heal"));
        assertFalse(cancelled.isError(), () -> text(cancelled));
        assertTrue(text(cancelled).contains("cancelled"), text(cancelled));
        percent(goblins.get(0), 20);
        run(8);

        assertEquals("cancelled", healOrder().get("stopped"));
        assertEquals(0, number(healOrder(), "casts"));
    }

    // ------------------------------------------------------------ level_thunderbolt
    private EntityId enemy(String type, int level, int floorTile) {
        EntityId id = spawn(type, HEROES, level, floor().get(floorTile % floor().size()));
        run(1);
        return id;
    }

    @Test
    void spamBoltsEveryTickUntilTheLimit() {
        unlock("Thunderbolt", 200000);
        EntityId knight = enemy("Knight", 10, 0);
        int cost = spell("Thunderbolt").getManaCost();

        Map<String, Object> answer = ok("level_thunderbolt", "id", knight.getId(), "maxBolts", 4, "waitSeconds", 10);

        assertEquals("done", answer.get("state"), answer::toString);
        assertEquals(4, number(answer, "bolts"), answer::toString);
        assertEquals(4 * cost, number(answer, "manaSpent"), answer::toString);
        assertTrue(number(answer, "seconds") <= 2, answer::toString);
        List<Map<String, Object>> targets = get(answer, "targets");
        assertTrue(number(targets.get(0), "healthNow") < number(targets.get(0), "healthBefore"), answer::toString);
    }

    @Test
    void stunKeepsTheLordDownWithFewBolts() {
        unlock("Thunderbolt", 1000000);
        EntityId lord = enemy("Lord Of The Land", 10, 0);

        ok("level_thunderbolt", "id", lord.getId(), "mode", "stun", "maxBolts", 100, "maxMana", 1000000, "maxSeconds", 20);
        run(2);
        List<CreatureState> up = new ArrayList<>();
        int ticks = (int) (15 * source().ticksPerSecond());
        for (int i = 0; i < ticks; i++) {
            run(1);
            CreatureState state = entities().getComponent(lord, CreatureAi.class).getCreatureState();
            if (state != CreatureState.FALLEN && state != CreatureState.GETTING_UP) {
                up.add(state);
            }
        }
        Map<String, Object> answer = get(ok("level_orders"), "thunderbolt");

        assertTrue(up.isEmpty(), () -> "the Lord was up: " + up + " " + answer);
        long bolts = number(answer, "bolts");
        double seconds = ((Number) answer.get("seconds")).doubleValue();
        System.out.println("STUN bolts " + bolts + " seconds " + seconds + " mana/s " + number(answer, "manaSpent") / seconds);
        // A bolt every 2 seconds at the most often: the Lord lies 2 s and gets up for 0.7 s
        assertTrue(bolts <= seconds / 2 + 2, answer::toString);
    }

    @Test
    void theOrderGoesOnToTheNextTargetAndStopsWhenNoneIsLeft() {
        unlock("Thunderbolt", 200000);
        EntityId first = enemy("Knight", 1, 0);
        EntityId second = enemy("Knight", 1, 4);
        entities().setComponent(first, new Health(1, health(first).maxHealth));
        entities().setComponent(second, new Health(1, health(second).maxHealth));

        Map<String, Object> answer = ok("level_thunderbolt", "ids", List.of(first.getId(), second.getId()), "waitSeconds", 10);

        assertEquals("no target left", answer.get("stopped"), answer::toString);
        assertEquals(2, number(answer, "bolts"), answer::toString);
        List<Map<String, Object>> targets = get(answer, "targets");
        for (Map<String, Object> target : targets) {
            assertTrue(List.of("unconscious", "dead", "gone").contains(target.get("outcome")), answer::toString);
        }
    }

    @Test
    void aTargetOffTheKeepersLandIsWaitedForAndNothingIsPaid() {
        unlock("Thunderbolt", 100000);
        Point p = floor().get(0);
        var tile = source().map().getMapData().getTile(p);
        source().map().alterTerrain(p, tile.getTerrainId(), HEROES);
        EntityId knight = spawn("Knight", HEROES, 10, p);

        Map<String, Object> answer = ok("level_thunderbolt", "id", knight.getId(), "maxSeconds", 1);
        assertEquals("running", answer.get("state"), answer::toString);
        run(1);
        Map<String, Object> waiting = get(ok("level_orders"), "thunderbolt");
        assertTrue(String.valueOf(waiting.get("waiting")).contains("rules"), waiting::toString);
        run(8);
        Map<String, Object> done = get(ok("level_orders"), "thunderbolt");
        assertTrue(done.get("stopped").toString().startsWith("time limit"), done::toString);
        assertEquals(0, number(done, "manaSpent"), done::toString);
    }

    @Test
    void anImmuneOrFriendlyTargetAndTheManaLimitAreRefused() {
        unlock("Thunderbolt", 100000);
        EntityId king = enemy("King Reginald", 1, 0);
        assertTrue(error("level_thunderbolt", "id", king.getId(), "mode", "stun").contains("immune to lightning"));
        EntityId goblin = goblins(100).get(0);
        assertTrue(error("level_thunderbolt", "id", goblin.getId()).contains("no enemy"));
        assertTrue(error("level_thunderbolt").contains("give the target"));
        EntityId knight = enemy("Knight", 10, 6);

        Map<String, Object> answer = ok("level_thunderbolt", "id", knight.getId(), "maxMana", 100, "waitSeconds", 2);

        assertTrue(answer.get("stopped").toString().startsWith("maxMana"), answer::toString);
        assertEquals(0, number(answer, "bolts"), answer::toString);
    }

    // ------------------------------------------------------------ level_lightning_guard
    /** An own tile the guards watch, another own tile far from it, and a tile of the heroes */
    private Point wire;
    private Point inside;
    private Point abroad;

    private void places() {
        // Own floor of its own: the level has only a few free tiles
        short terrain = source().map().getMapData().getTile(floor().get(0)).getTerrainId();
        for (int y = 2; y < 7; y++) {
            for (int x = 2; x < 7; x++) {
                source().map().alterTerrain(new Point(x, y), terrain, KEEPER);
            }
        }
        wire = new Point(3, 3);
        inside = new Point(5, 3);
        abroad = new Point(5, 5);
        giveToHeroes();
    }

    /** Our imps claim it back, so it is given again and again */
    private void giveToHeroes() {
        var tile = source().map().getMapData().getTile(abroad);
        if (tile.getOwnerId() != HEROES) {
            source().map().alterTerrain(abroad, tile.getTerrainId(), HEROES);
        }
    }

    private static List<Integer> at(Point p) {
        return List.of(p.x, p.y);
    }

    private void place(EntityId id, Point p) {
        Position position = entities().getComponent(id, Position.class);
        entities().removeComponent(id, Navigation.class);
        entities().setComponent(id, new Position(position.rotation, new Vector3f(p.x, position.position.y, p.y)));
    }

    /** Runs the ticks with the creatures held where they are put, unhurt, so that only the guard decides */
    private void hold(int ticks, Map<EntityId, Point> where) {
        for (int i = 0; i < ticks; i++) {
            giveToHeroes();
            where.forEach((id, p) -> {
                place(id, p);
                Health health = health(id);
                entities().setComponent(id, new Health(health.maxHealth, health.maxHealth));
            });
            run(1);
        }
    }

    private EntityId knight(Point p) {
        EntityId id = spawn("Knight", HEROES, 10, p);
        run(1);
        place(id, p);
        return id;
    }

    private Map<String, Object> guard() {
        return get(ok("level_orders"), "lightning_guard");
    }

    private Map<String, Object> target(EntityId id) {
        List<Map<String, Object>> targets = get(guard(), "targets");
        return targets.stream().filter(t -> number(t, "id") == id.getId()).findFirst()
                .orElseThrow(() -> new AssertionError("not a target: " + id + " " + guard()));
    }

    private long bolts(EntityId id) {
        return number(target(id), "bolts");
    }

    private Map<String, Object> lightningGuard(Object... more) {
        List<Object> arguments = new ArrayList<>(List.of("area", List.of(at(wire)), "guardSeconds", 600));
        arguments.addAll(List.of(more));
        return ok("level_lightning_guard", arguments.toArray());
    }

    @Test
    void anEnemyThatTripsTheWireIsStruckWhereverItWalksOnOurLand() {
        unlock("Thunderbolt", 1000000);
        places();
        EntityId knight = knight(inside);
        lightningGuard("maxMana", 1000000);
        hold(4, Map.of(knight, inside));
        assertEquals(Boolean.FALSE, guard().get("tripped"), () -> guard().toString());
        assertEquals(0, number(guard(), "bolts"));

        hold(3, Map.of(knight, wire));
        long first = bolts(knight);
        assertTrue(first > 0, () -> guard().toString());
        // further in
        hold(3, Map.of(knight, inside));
        long further = bolts(knight);
        assertTrue(further > first, () -> guard().toString());
        // and round again, past the wire to the other side
        hold(3, Map.of(knight, new Point(3, 5)));
        assertTrue(bolts(knight) > further, () -> guard().toString());
    }

    @Test
    void offOurLandTheMarkRestsAndTheNextOneIsStruck() {
        unlock("Thunderbolt", 1000000);
        places();
        EntityId first = knight(wire);
        EntityId second = knight(wire);
        lightningGuard("maxMana", 1000000);
        hold(2, Map.of(first, wire, second, wire));

        // The first is off our land: it must not hold up the second
        hold(2, Map.of(first, abroad, second, inside));
        long resting = bolts(first);
        long other = bolts(second);
        hold(4, Map.of(first, abroad, second, inside));
        assertEquals(resting, bolts(first), () -> guard().toString());
        assertTrue(bolts(second) >= other + 3, () -> guard().toString());
        assertEquals(Boolean.TRUE, target(first).get("marked"));
        assertTrue(target(first).get("status").toString().contains("off our land"), () -> guard().toString());

        // Back again, on a tile the wire is not on
        hold(3, Map.of(first, inside, second, abroad));
        assertTrue(bolts(first) > resting, () -> guard().toString());
    }

    @Test
    void theMarkIsDroppedAfterAMinuteOffOurLandAndTheWireCanBeTrippedAgain() {
        unlock("Thunderbolt", 1000000);
        places();
        EntityId knight = knight(wire);
        lightningGuard("maxMana", 1000000);
        hold(2, Map.of(knight, wire));
        int second = (int) source().ticksPerSecond();

        hold(55 * second, Map.of(knight, abroad));
        assertEquals(Boolean.TRUE, target(knight).get("marked"), () -> guard().toString());
        hold(8 * second, Map.of(knight, abroad));
        assertEquals(Boolean.FALSE, target(knight).get("marked"), () -> guard().toString());
        long before = bolts(knight);
        hold(4, Map.of(knight, inside));
        assertEquals(before, bolts(knight), () -> guard().toString());

        hold(3, Map.of(knight, wire));
        assertEquals(Boolean.TRUE, target(knight).get("marked"), () -> guard().toString());
        assertTrue(bolts(knight) > before, () -> guard().toString());
    }

    @Test
    void thoseOnTheirFeetAreStruckBeforeThoseKnockedDown() {
        unlock("Thunderbolt", 0);
        places();
        EntityId first = knight(wire);
        EntityId second = knight(wire);
        lightningGuard("maxMana", 1000000);
        hold(2, Map.of(first, wire, second, wire));
        assertEquals(0, number(guard(), "bolts"));
        var type = entities().getComponent(first, CreatureComponent.class).creatureId;
        entities().setComponent(first, new CreatureAi(source().time(), CreatureState.FALLEN, type));

        mana(100000);
        hold(1, Map.of(first, wire, second, wire));

        assertEquals(0, bolts(first), () -> guard().toString());
        assertEquals(1, bolts(second), () -> guard().toString());
    }

    @Test
    void inStunModeATargetThatIsDownDoesNotHoldUpTheOther() {
        unlock("Thunderbolt", 1000000);
        places();
        EntityId first = knight(wire);
        lightningGuard("mode", "stun", "maxMana", 1000000);
        hold(3, Map.of(first, wire));
        assertEquals(1, bolts(first), () -> guard().toString());

        EntityId second = knight(wire);
        hold(3, Map.of(first, wire, second, wire));

        assertEquals(1, bolts(first), () -> guard().toString());
        assertEquals(1, bolts(second), () -> guard().toString());
    }

    @Test
    void withOnlyInsideNothingIsStruckOutsideTheArea() {
        unlock("Thunderbolt", 1000000);
        places();
        EntityId knight = knight(wire);
        lightningGuard("onlyInside", true, "maxMana", 1000000);
        hold(3, Map.of(knight, wire));
        long before = bolts(knight);
        assertTrue(before > 0, () -> guard().toString());
        hold(1, Map.of(knight, inside));
        long left = bolts(knight);
        hold(5, Map.of(knight, inside));
        assertEquals(left, bolts(knight), () -> guard().toString());
        assertTrue(target(knight).get("status").toString().contains("onlyInside"), () -> guard().toString());
        hold(2, Map.of(knight, wire));
        assertTrue(bolts(knight) > left, () -> guard().toString());
    }

    @Test
    void tilesAndRectanglesTogetherMakeTheAreaAndATripIsAnEvent() {
        unlock("Thunderbolt", 0);
        places();
        EntityId tile = knight(abroad);
        EntityId rectangle = knight(abroad);
        ok("level_lightning_guard", "area", List.of(at(wire), List.of(inside.x + 1, inside.y + 1, inside.x - 1, inside.y - 1)),
                "guardSeconds", 60);
        hold(2, Map.of(tile, abroad, rectangle, abroad));
        assertEquals(Boolean.FALSE, guard().get("tripped"), () -> guard().toString());

        place(tile, wire);
        place(rectangle, new Point(inside.x, inside.y));
        Map<String, Object> waited = ok("level_wait", "seconds", 5, "untilEvent", "tripwire", "wakeOnAttack", false);

        assertTrue(waited.get("events").toString().contains("entered the area"), waited::toString);
        assertEquals(Boolean.TRUE, target(tile).get("marked"));
        assertEquals(Boolean.TRUE, target(rectangle).get("marked"));
    }

    @Test
    void unconsciousAndImmuneEnemiesAreLeftAlone() {
        unlock("Thunderbolt", 0);
        places();
        EntityId knight = knight(wire);
        EntityId king = spawn("King Reginald", HEROES, 1, wire);
        run(1);
        lightningGuard();
        hold(2, Map.of(knight, wire, king, wire));
        entities().setComponent(knight, new Unconscious(source().time()));
        mana(100000);
        run(4);

        assertEquals(0, number(guard(), "bolts"), () -> guard().toString());
        assertEquals("unconscious", target(knight).get("status"));
        assertTrue(guard().get("ignored").toString().contains("immune"), () -> guard().toString());
    }

    @Test
    void theReserveStaysAndTheGuardGoesOnWhenManaIsBack() {
        unlock("Thunderbolt", 40000);
        int cost = spell("Thunderbolt").getManaCost();
        // The price the tool's description gives for constant bolts
        assertEquals(24000, cost * (int) source().ticksPerSecond());
        places();
        EntityId knight = knight(wire);
        Map<String, Object> started = lightningGuard("reserve", 150000);
        assertFalse(started.containsKey("maxMana"), started::toString);
        hold(3, Map.of(knight, wire));
        assertEquals(0, number(guard(), "bolts"), () -> guard().toString());
        assertTrue(guard().get("waiting").toString().startsWith("reserve reached"), () -> guard().toString());

        mana(150000 + 2 * cost + cost / 2);
        hold(6, Map.of(knight, wire));
        long bolts = number(guard(), "bolts");
        assertTrue(bolts >= 2 && mana() >= 150000, () -> mana() + " " + guard());
        assertEquals("running", guard().get("state"));

        mana(190000);
        hold(3, Map.of(knight, wire));
        assertTrue(number(guard(), "bolts") > bolts, () -> guard().toString());
    }

    // ------------------------------------------------------------ mana limits
    /** A guard that heals the goblin again and again, the mana it has left when it has stopped or waits */
    private Map<String, Object> healFor(EntityId goblin, int casts, Object... limits) {
        List<Object> arguments = new ArrayList<>(List.of("guardSeconds", 600));
        arguments.addAll(List.of(limits));
        ok("level_heal_fighters", arguments.toArray());
        for (int i = 0; i < casts; i++) {
            percent(goblin, 20);
            run(4);
        }
        Map<String, Object> order = healOrder();
        ok("level_orders", "cancel", "heal");
        return order;
    }

    @Test
    void theManaLimitsOfTheHealGuardAreIndependent() {
        unlock("Heal", 100000);
        int cost = spell("Heal").getManaCost();
        EntityId goblin = goblins(100).get(0);
        int casts = LevelOrderTools.DEFAULT_HEAL_MANA / cost + 3;

        // Neither: today's default
        mana(200000);
        Map<String, Object> neither = healFor(goblin, casts);
        assertEquals("done", neither.get("state"), neither::toString);
        assertEquals(LevelOrderTools.DEFAULT_HEAL_MANA / cost, number(neither, "casts"), neither::toString);

        // Only a reserve: the default maxMana does not apply
        mana(200000);
        Map<String, Object> reserve = healFor(goblin, casts, "reserve", 1000);
        assertEquals("running", reserve.get("state"), reserve::toString);
        assertTrue(number(reserve, "manaSpent") > LevelOrderTools.DEFAULT_HEAL_MANA, reserve::toString);

        // Only maxMana: the mana may run down to nothing
        mana(3 * cost);
        Map<String, Object> max = healFor(goblin, 5, "maxMana", 2 * cost);
        assertEquals("done", max.get("state"), max::toString);
        assertEquals(2, number(max, "casts"), max::toString);

        // Both, maxMana first
        mana(200000);
        Map<String, Object> maxFirst = healFor(goblin, 5, "maxMana", 2 * cost, "reserve", 1000);
        assertEquals("done", maxFirst.get("state"), maxFirst::toString);
        assertTrue(maxFirst.get("stopped").toString().startsWith("maxMana"), maxFirst::toString);
        assertEquals(2, number(maxFirst, "casts"), maxFirst::toString);

        // Both, the reserve first: it waits
        mana(100000 + cost + cost / 2);
        Map<String, Object> reserveFirst = healFor(goblin, 3, "maxMana", 20 * cost, "reserve", 100000);
        assertEquals("running", reserveFirst.get("state"), reserveFirst::toString);
        assertEquals(1, number(reserveFirst, "casts"), reserveFirst::toString);
        assertTrue(reserveFirst.get("waiting").toString().startsWith("reserve reached"), reserveFirst::toString);
    }

    /** A lightning guard on a knight held in the wire, its state after the ticks */
    private Map<String, Object> strikeFor(EntityId knight, int ticks, Object... limits) {
        lightningGuard(limits);
        hold(ticks, Map.of(knight, wire));
        Map<String, Object> order = guard();
        ok("level_orders", "cancel", "lightning_guard");
        return order;
    }

    @Test
    void theManaLimitsOfTheLightningGuardAreIndependent() {
        unlock("Thunderbolt", 100000);
        int cost = spell("Thunderbolt").getManaCost();
        places();
        EntityId knight = knight(wire);
        int ticks = LevelOrderTools.DEFAULT_BOLT_MANA / cost + 6;

        // Neither: the default
        mana(200000);
        Map<String, Object> neither = strikeFor(knight, ticks);
        assertEquals("done", neither.get("state"), neither::toString);
        assertEquals(LevelOrderTools.DEFAULT_BOLT_MANA / cost, number(neither, "bolts"), neither::toString);

        // Only a reserve: the default maxMana does not apply
        mana(200000);
        Map<String, Object> reserve = strikeFor(knight, ticks, "reserve", 1000);
        assertEquals("running", reserve.get("state"), reserve::toString);
        assertTrue(number(reserve, "manaSpent") > LevelOrderTools.DEFAULT_BOLT_MANA, reserve::toString);

        // Only maxMana
        mana(3 * cost);
        Map<String, Object> max = strikeFor(knight, 6, "maxMana", 2 * cost);
        assertEquals("done", max.get("state"), max::toString);
        assertEquals(2, number(max, "bolts"), max::toString);

        // Both, maxMana first
        mana(200000);
        Map<String, Object> maxFirst = strikeFor(knight, 6, "maxMana", 2 * cost, "reserve", 1000);
        assertEquals("done", maxFirst.get("state"), maxFirst::toString);
        assertTrue(maxFirst.get("stopped").toString().startsWith("maxMana"), maxFirst::toString);
        assertEquals(2, number(maxFirst, "bolts"), maxFirst::toString);

        // Both, the reserve first: it waits
        mana(100000 + cost + cost / 2);
        Map<String, Object> reserveFirst = strikeFor(knight, 4, "maxMana", 20 * cost, "reserve", 100000);
        assertEquals("running", reserveFirst.get("state"), reserveFirst::toString);
        assertEquals(1, number(reserveFirst, "bolts"), reserveFirst::toString);
        assertTrue(reserveFirst.get("waiting").toString().startsWith("reserve reached"), reserveFirst::toString);
    }

    @Test
    void withoutLimitsAGuardSpendsNoMoreThanTheDefault() {
        unlock("Thunderbolt", 200000);
        places();
        EntityId knight = knight(wire);
        Map<String, Object> started = lightningGuard();
        assertEquals(LevelOrderTools.DEFAULT_BOLT_MANA, number(started, "maxMana"), started::toString);
        hold(40, Map.of(knight, wire));

        assertEquals("done", guard().get("state"), () -> guard().toString());
        assertTrue(guard().get("stopped").toString().startsWith("maxMana"), () -> guard().toString());
        assertTrue(number(guard(), "manaSpent") <= LevelOrderTools.DEFAULT_BOLT_MANA);
    }

    @Test
    void theHealGuardKeepsItsReserveToo() {
        unlock("Heal", 1000);
        List<EntityId> goblins = goblins(20);
        ok("level_heal_fighters", "guardSeconds", 60, "reserve", 100000);
        mana(100000 + spell("Heal").getManaCost() - 2000);
        run(3);
        assertEquals(0, number(healOrder(), "casts"), () -> healOrder().toString());
        assertTrue(healOrder().get("waiting").toString().startsWith("reserve reached"), () -> healOrder().toString());

        mana(150000);
        run(3);

        assertEquals(List.of(goblins.get(0).getId()), ids(healOrder(), "healed"), () -> healOrder().toString());
        assertEquals("running", healOrder().get("state"));
    }

    @Test
    void bothGuardsShareTheManaInOneTick() {
        unlock("Heal", 0);
        unlock("Thunderbolt", 0);
        places();
        int bolt = spell("Thunderbolt").getManaCost();
        int heal = spell("Heal").getManaCost();
        EntityId knight = knight(wire);
        EntityId goblin = goblins(20).get(0);
        lightningGuard("reserve", 100000);
        ok("level_heal_fighters", "guardSeconds", 60);

        // Below the reserve of the lightning guard: only the heal is paid
        mana(100000);
        run(1);
        assertEquals(0, number(guard(), "bolts"), () -> guard().toString());
        assertEquals(1, number(healOrder(), "casts"), () -> healOrder().toString());

        // Enough for one of the two: the one given first casts, the other sees what is left
        ok("level_orders", "cancel", "all");
        lightningGuard("maxMana", 1000000);
        ok("level_heal_fighters", "guardSeconds", 60);
        percent(goblin, 20);
        mana(bolt + heal - 1000);
        hold(1, Map.of(knight, wire));
        assertEquals(1, number(guard(), "bolts"), () -> guard().toString());
        assertEquals(0, number(healOrder(), "casts"), () -> healOrder().toString());
        assertTrue(mana() >= 0 && mana() < heal, () -> "mana " + mana());
    }

    @Test
    void aGuardEndsIsCancelledAndRefusesASecondOne() {
        unlock("Thunderbolt", 100000);
        places();
        lightningGuard();
        String refusal = error("level_lightning_guard", "area", List.of(at(wire)), "guardSeconds", 5);
        assertTrue(refusal.contains("runs already with 600"), refusal);
        Map<String, Object> cancelled = get(ok("level_orders", "cancel", "lightning_guard"), "lightning_guard");
        assertEquals("cancelled", cancelled.get("stopped"), cancelled::toString);

        ok("level_lightning_guard", "area", List.of(at(wire)), "guardSeconds", 1);
        runSeconds(2);

        assertTrue(guard().get("stopped").toString().startsWith("guardSeconds"), () -> guard().toString());
        assertEquals(0, number(guard(), "secondsLeft"));
    }

    @Test
    void theLongestGuardTimeIsHalfAnHour() {
        unlock("Heal", 100000);
        unlock("Thunderbolt", 100000);
        places();
        List<Object> area = List.of(at(wire));

        assertTrue(error("level_heal_fighters", "guardSeconds", 1801).contains("guardSeconds"));
        assertTrue(error("level_lightning_guard", "area", area, "guardSeconds", 1801).contains("guardSeconds"));
        assertEquals(1800, number(ok("level_heal_fighters", "guardSeconds", 1800), "secondsLeft"));
        assertEquals(1800, number(ok("level_lightning_guard", "area", area, "guardSeconds", 1800), "secondsLeft"));
    }

    @Test
    void badArgumentsOfTheLightningGuardAreRefused() {
        unlock("Thunderbolt", 100000);
        places();
        List<Object> good = List.of(at(wire));
        for (Object area : List.of(List.of(), List.of(List.of(1)), List.of(List.of(1, 2, 3)), List.of(List.of(-1, 2)),
                List.of(List.of(1, 100000)), List.of(List.of("a", "b")), List.of(5), "1,2")) {
            assertTrue(error("level_lightning_guard", "area", area, "guardSeconds", 5).contains("area"), area::toString);
        }
        assertTrue(error("level_lightning_guard", "area", good).contains("guardSeconds"));
        assertTrue(error("level_lightning_guard", "guardSeconds", 5).contains("area"));
        assertTrue(error("level_lightning_guard", "area", good, "guardSeconds", 0).contains("guardSeconds"));
        assertTrue(error("level_lightning_guard", "area", good, "guardSeconds", 5, "mode", "x").contains("mode"));
        assertTrue(error("level_lightning_guard", "area", good, "guardSeconds", 5, "reserve", -1).contains("reserve"));
        assertTrue(error("level_heal_fighters", "reserve", -1).contains("reserve"));
        assertTrue(ok("level_orders").isEmpty());
        source().game().getPlayerController(KEEPER).getSpellControl().getTypes().remove(spell("Thunderbolt"));
        assertTrue(error("level_lightning_guard", "area", good, "guardSeconds", 5).contains("not available"));
    }
}
