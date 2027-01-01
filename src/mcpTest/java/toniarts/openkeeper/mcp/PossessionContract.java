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
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.RemotePossession;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.entity.EntityController;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureSpell;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.utils.Point;

/**
 * level_possess, level_release, level_possessed and the commands of a possessed creature on a real game, run by the
 * headless world and by the running game (see the subclasses): level 1 of the user's Dungeon Keeper II files. The
 * creatures walk and fight in a room of their own, cut into the rock away from the dungeon.
 */
abstract class PossessionContract {

    private static final short KEEPER = 3;
    private static final short HEROES = 1;
    /** The room: columns 2 to 13, rows 2 to 9 */
    private static final int LEFT = 2;
    private static final int TOP = 2;

    final McpJsonMapper json = McpWorldServer.jsonMapper();

    abstract WorldTools tools();

    /** New tools on the same game, to start with other switches */
    abstract WorldTools newTools();

    private WorldTools current;

    abstract WorldSource source();

    abstract EntityData entities();

    abstract void run(int ticks);

    @AfterEach
    void clearSwitches() {
        System.clearProperty(LevelPossessionTools.FREE_PROPERTY);
        System.clearProperty(LevelPossessionTools.MANY_PROPERTY);
    }

    // ------------------------------------------------------------ helpers
    private McpSchema.CallToolResult raw(String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return (current == null ? tools() : current).call(name, arguments);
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

    private static String result(Map<String, Object> answer) {
        Map<String, Object> last = get(answer, "lastCommand");
        return last == null ? null : get(last, "result");
    }

    private KeeperSpell possession() {
        return Possession.possessionSpell(source());
    }

    private void unlock() {
        var control = source().game().getPlayerController(KEEPER).getSpellControl();
        control.setTypeAvailable(possession(), true, true);
        try {
            Field field = KeeperSpell.class.getDeclaredField("rechargeTime");
            field.setAccessible(true);
            field.set(possession(), 0f);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        mana(100000);
    }

    private void mana(int mana) {
        source().game().getLevelInfo().getPlayer(KEEPER).setMana(mana);
    }

    private int mana() {
        return source().game().getLevelInfo().getPlayer(KEEPER).getMana();
    }

    private void room() {
        var map = source().map();
        short terrain = 0;
        for (int y = 0; y < source().height() && terrain == 0; y++) {
            for (int x = 0; x < source().width(); x++) {
                var p = new Point(x, y);
                var tile = map.getMapData().getTile(p);
                if (tile.getOwnerId() == KEEPER && !map.isSolid(p) && source().level().getRoomByTerrain(tile.getTerrainId()) == null) {
                    terrain = tile.getTerrainId();
                    break;
                }
            }
        }
        for (int y = TOP; y < TOP + 8; y++) {
            for (int x = LEFT; x < LEFT + 12; x++) {
                map.alterTerrain(new Point(x, y), terrain, KEEPER);
            }
        }
        run(1);
    }

    /** A wall of rock in the room */
    private void wall(int x, int fromY, int toY) {
        var map = source().map();
        short rock = map.getMapData().getTile(new Point(1, 1)).getTerrainId();
        for (int y = fromY; y <= toY; y++) {
            map.alterTerrain(new Point(x, y), rock, (short) 0);
        }
        run(1);
        assertTrue(map.isSolid(new Point(x, fromY)));
    }

    private EntityId spawn(String type, short owner, int level, int x, int y) {
        Creature creature = source().level().getCreatureList().stream().filter(c -> c.getName().equals(type)).findFirst().orElseThrow();
        EntityId id = source().game().getGameWorldController().getCreaturesController().spawnCreature(creature.getCreatureId(), owner, level,
                new Vector2f(x, y), ICreaturesController.SpawnType.PLACE);
        run(1);
        return id;
    }

    /** A creature of the keeper, held still until it is possessed: it is possessed at once where it was put */
    private EntityId possessed(String type, int level, int x, int y, Object... more) {
        unlock();
        EntityId id = spawn(type, KEEPER, level, x, y);
        Object[] arguments = new Object[more.length + 2];
        arguments[0] = "id";
        arguments[1] = id.getId();
        System.arraycopy(more, 0, arguments, 2, more.length);
        Map<String, Object> answer = ok("level_possess", arguments);
        assertEquals("possessed", answer.get("state"), answer::toString);
        return id;
    }

    private Health health(EntityId id) {
        return entities().getComponent(id, Health.class);
    }

    private void percent(EntityId id, int percent) {
        int max = health(id).maxHealth;
        entities().setComponent(id, new Health(Math.max(1, max * percent / 100), max));
    }

    private Point tile(EntityId id) {
        return source().tileOf(id);
    }

    private Map<String, Object> only() {
        List<Map<String, Object>> all = get(ok("level_possessed"), "possessed");
        assertEquals(1, all.size(), all::toString);
        return all.get(0);
    }

    private void assertReleased(EntityId id) {
        assertNull(entities().getComponent(id, Possessed.class));
        assertNull(entities().getComponent(id, RemotePossession.class));
        assertNotNull(entities().getComponent(id, CreatureAi.class));
    }

    private int ticks(double seconds) {
        return (int) Math.ceil(seconds * source().ticksPerSecond());
    }

    // ------------------------------------------------------------ possess and release
    @Test
    void possessingCostsTheSpellAndReleasingGivesTheAiBack() {
        room();
        unlock();
        EntityId goblin = spawn("Goblin", KEEPER, 1, 4, 4);
        int before = mana();

        Map<String, Object> answer = ok("level_possess", "id", goblin.getId());

        assertEquals("possessed", answer.get("state"), answer::toString);
        assertTrue(((Number) answer.get("castCost")).intValue() > 0, answer::toString);
        assertTrue(((Number) answer.get("manaPerSecond")).intValue() > 0, answer::toString);
        assertTrue(mana() < before, answer::toString);
        assertNotNull(entities().getComponent(goblin, Possessed.class));
        assertNull(entities().getComponent(goblin, CreatureAi.class));
        assertFalse(source().game().getLevelInfo().getPlayer(KEEPER).isPossession(), "the player's view stays where it is");

        ok("level_release");

        assertReleased(goblin);
        assertTrue(error("level_possessed_walk", "x", 5, "y", 5).contains("released"));
    }

    @Test
    void onlyOwnCreaturesAndOnlyOneAtATime() {
        room();
        EntityId first = possessed("Goblin", 1, 4, 4);
        EntityId second = spawn("Goblin", KEEPER, 1, 6, 4);
        EntityId enemy = spawn("Dwarf", HEROES, 1, 12, 9);

        assertTrue(error("level_possess", "id", second.getId()).contains("only one at a time"));
        assertTrue(error("level_possess", "id", first.getId()).contains("possessed already"));
        ok("level_release");
        assertTrue(error("level_possess", "id", enemy.getId()).contains("not yours"));
    }

    @Test
    void theSpellMustBeResearched() {
        room();
        EntityId goblin = spawn("Goblin", KEEPER, 1, 4, 4);
        source().game().getPlayerController(KEEPER).getSpellControl().getTypes().remove(possession());

        assertTrue(error("level_possess", "id", goblin.getId()).contains("not researched"));
        assertNull(entities().getComponent(goblin, RemotePossession.class));
    }

    @Test
    void withoutManaPossessionEnds() {
        room();
        EntityId goblin = possessed("Goblin", 1, 4, 4);

        for (int i = 0; i < ticks(3); i++) {
            mana(0);
            run(1);
        }

        assertEquals("no mana", only().get("reason"));
        assertReleased(goblin);
    }

    @Test
    void aBadlyHurtCreatureIsReleased() {
        room();
        EntityId goblin = possessed("Goblin", 1, 4, 4, "minHealth", 50);

        percent(goblin, 40);
        run(2);

        assertTrue(String.valueOf(only().get("reason")).startsWith("low health"), only()::toString);
        assertReleased(goblin);
    }

    @Test
    void anAttackWithoutACommandReleases() {
        room();
        EntityId goblin = possessed("Goblin", 5, 4, 4, "minHealth", 0);

        spawn("Dwarf", HEROES, 1, 5, 4);
        run(ticks(5));

        assertEquals("attacked while idle", only().get("reason"));
        assertNull(entities().getComponent(goblin, Possessed.class));
    }

    @Test
    void silenceReleases() {
        room();
        EntityId goblin = possessed("Goblin", 1, 4, 4, "idleSeconds", 3);

        run(ticks(2));
        assertEquals("possessed", only().get("state"));
        run(ticks(2));

        assertTrue(String.valueOf(only().get("reason")).startsWith("no command for 3"), only()::toString);
        assertReleased(goblin);
    }

    @Test
    void aKnockedOutCreatureIsReleasedAndStaysKnockedOut() {
        room();
        EntityId goblin = possessed("Goblin", 1, 4, 4, "minHealth", 0);

        EntityController.setDamage(entities(), goblin, 100000);
        run(3);

        assertEquals("unconscious", only().get("reason"), only()::toString);
        assertNull(entities().getComponent(goblin, Possessed.class));
        CreatureAi ai = entities().getComponent(goblin, CreatureAi.class);
        assertTrue(ai == null || ai.getCreatureState() == CreatureState.UNCONSCIOUS);
    }

    @Test
    void theCastOfThePlayerTakesPrecedence() {
        room();
        EntityId goblin = possessed("Goblin", 1, 4, 4);
        EntityId other = spawn("Goblin", KEEPER, 1, 8, 4);
        Point at = tile(other);

        source().game().getGameWorldController().castKeeperSpell(possession().getKeeperSpellId(), other, at,
                new Vector2f(at.x, at.y), KEEPER);
        run(ticks(3));

        assertNotNull(entities().getComponent(other, Possessed.class));
        assertNull(entities().getComponent(other, RemotePossession.class));
        assertReleased(goblin);
        assertTrue(source().game().getLevelInfo().getPlayer(KEEPER).isPossession());
        EntityId third = spawn("Goblin", KEEPER, 1, 6, 6);
        assertTrue(error("level_possess", "id", third.getId()).contains("the player possesses"));
    }

    @Test
    void theSpellToolPointsAtLevelPossess() {
        room();
        unlock();
        EntityId goblin = spawn("Goblin", KEEPER, 1, 4, 4);

        assertTrue(error("level_cast_spell", "spell", possession().getName(), "id", goblin.getId()).contains("level_possess"));
    }

    @Test
    void anImpTeleportsToTheDungeonHeart() {
        room();
        EntityId imp = possessed("Imp", 10, 4, 4);
        String teleport = source().level().getCreatureList().stream().filter(c -> c.getName().equals("Imp"))
                .flatMap(c -> c.getSpells().stream())
                .map(s -> source().level().getCreatureSpellById(s.getCreatureSpellId()))
                .filter(s -> s.getFlags().contains(CreatureSpell.CreatureSpellFlag.IMP_TELEPORT))
                .findFirst().orElseThrow().getName();
        Point before = tile(imp);

        Map<String, Object> answer = ok("level_possessed_cast", "spell", teleport);

        assertEquals("cast", result(answer), answer::toString);
        Point heart = source().game().getLevelInfo().getPlayer(KEEPER).getDungeonHeartLocation();
        assertTrue(Math.abs(tile(imp).x - heart.x) <= 4 && Math.abs(tile(imp).y - heart.y) <= 4 && !tile(imp).equals(before),
                () -> "at " + tile(imp) + ", heart " + heart);
    }

    // ------------------------------------------------------------ switches
    @Test
    void theFreeSwitchCostsNothing() {
        room();
        System.setProperty(LevelPossessionTools.FREE_PROPERTY, "true");
        current = newTools();
        unlock();
        EntityId goblin = spawn("Goblin", KEEPER, 1, 4, 4);
        mana(0);

        Map<String, Object> answer = ok("level_possess", "id", goblin.getId());

        assertEquals("possessed", answer.get("state"), answer::toString);
        assertEquals(0, ((Number) answer.get("castCost")).intValue());
        assertEquals(0, ((Number) answer.get("manaPerSecond")).intValue());
        run(ticks(3));
        assertEquals("possessed", only().get("state"), only()::toString);
        ok("level_release");
        assertReleased(goblin);
    }

    @Test
    void theManySwitchAllowsASecondCreature() {
        room();
        System.setProperty(LevelPossessionTools.MANY_PROPERTY, "true");
        current = newTools();
        EntityId first = possessed("Goblin", 1, 4, 4);
        EntityId second = possessed("Goblin", 1, 6, 4);

        assertNotNull(entities().getComponent(first, Possessed.class));
        assertNotNull(entities().getComponent(second, Possessed.class));
        assertTrue(error("level_possessed_walk", "x", 5, "y", 5).contains("give id"));
        ok("level_possessed_walk", "id", second.getId(), "x", 6, "y", 7);
        assertEquals(new Point(6, 7), tile(second));
        ok("level_release");
        assertReleased(first);
        assertReleased(second);
    }

    // ------------------------------------------------------------ walking
    @Test
    void walkingFindsTheWayRoundAWall() {
        room();
        wall(7, TOP, TOP + 5);
        EntityId goblin = possessed("Goblin", 1, 4, 4);

        Map<String, Object> answer = ok("level_possessed_walk", "x", 10, "y", 4, "waitSeconds", 30);

        assertEquals("arrived", result(answer), answer::toString);
        assertEquals(new Point(10, 4), tile(goblin));
    }

    @Test
    void walkingAPathTakesExactlyItsTiles() {
        room();
        EntityId goblin = possessed("Goblin", 1, 4, 4);
        List<List<Integer>> path = List.of(List.of(5, 4), List.of(5, 5), List.of(5, 6), List.of(4, 6), List.of(3, 6), List.of(3, 5));

        Map<String, Object> answer = ok("level_possessed_walk", "path", path, "waitSeconds", 0);
        Set<Point> seen = new LinkedHashSet<>();
        for (int i = 0; i < ticks(30) && get(answer, "command") != null; i++) {
            run(1);
            seen.add(tile(goblin));
            answer = only();
        }

        assertEquals("arrived", result(answer), answer::toString);
        assertEquals(new Point(3, 5), tile(goblin));
        List<Point> expected = new java.util.ArrayList<>(List.of(new Point(4, 4)));
        path.forEach(p -> expected.add(new Point(p.get(0), p.get(1))));
        assertTrue(expected.containsAll(seen), seen::toString);
        assertTrue(seen.containsAll(expected.subList(1, expected.size())), seen::toString);
    }

    @Test
    void aBlockedPathStopsAndSaysWhere() {
        room();
        wall(6, 4, 4);
        EntityId goblin = possessed("Goblin", 1, 4, 4);

        Map<String, Object> answer = ok("level_possessed_walk", "path", List.of(List.of(5, 4), List.of(6, 4), List.of(7, 4)));

        assertEquals("blocked at [6, 4]", result(answer), answer::toString);
        assertEquals(new Point(5, 4), tile(goblin));
        assertEquals("possessed", answer.get("state"));
    }

    @Test
    void aPathMustBeAChain() {
        room();
        possessed("Goblin", 1, 4, 4);

        assertTrue(error("level_possessed_walk", "path", List.of(List.of(5, 5))).contains("not next to"));
        assertTrue(error("level_possessed_walk", "path", List.of(List.of(5, 4), List.of(7, 4))).contains("not next to"));
        assertTrue(error("level_possessed_walk", "x", 1, "y", 1).contains("no way"));
    }

    @Test
    void aNewCommandReplacesTheOld() {
        room();
        possessed("Goblin", 1, 4, 4);
        ok("level_possessed_walk", "x", 12, "y", 8, "waitSeconds", 0);

        Map<String, Object> answer = ok("level_possessed_walk", "x", 3, "y", 3, "waitSeconds", 30);

        assertEquals("arrived", result(answer), answer::toString);
    }

    // ------------------------------------------------------------ fighting
    @Test
    void anAttackGoesOnUntilTheEnemyIsDown() {
        room();
        EntityId goblin = possessed("Goblin", 10, 3, 3, "minHealth", 0);
        EntityId dwarf = spawn("Dwarf", HEROES, 1, 9, 7);
        percent(dwarf, 30);

        Map<String, Object> answer = ok("level_possessed_attack", "target", dwarf.getId(), "waitSeconds", 60);

        assertTrue(String.valueOf(result(answer)).startsWith("defeated"), answer::toString);
        assertTrue(health(dwarf) == null || health(dwarf).health == 0, answer::toString);
        assertNotNull(goblin);
    }

    @Test
    void ownCreaturesAreNotAttacked() {
        room();
        possessed("Goblin", 1, 4, 4);
        EntityId friend = spawn("Goblin", KEEPER, 1, 6, 4);

        assertTrue(error("level_possessed_attack", "target", friend.getId()).contains("is yours"));
    }

    // ------------------------------------------------------------ casting
    private String enemySpell() {
        List<Map<String, Object>> spells = get(only(), "spells");
        return spells.stream().filter(s -> "enemy".equals(s.get("aims"))).map(s -> (String) s.get("name")).findFirst()
                .orElseThrow(() -> new AssertionError("no spell for enemies in " + spells));
    }

    @Test
    void aSpellIsCastOnceAndThenRecharges() {
        room();
        possessed("Warlock", 10, 3, 5, "minHealth", 0);
        EntityId dwarf = spawn("Dwarf", HEROES, 10, 6, 5);
        String spell = enemySpell();
        int before = health(dwarf).health;
        int mana = mana();

        Map<String, Object> answer = ok("level_possessed_cast", "spell", spell, "target", dwarf.getId());

        assertEquals("cast", result(answer), answer::toString);
        assertTrue(error("level_possessed_cast", "spell", spell, "target", dwarf.getId()).contains("recharging"));
        run(ticks(3));
        assertTrue(health(dwarf).health < before, () -> spell + " should hurt: " + health(dwarf).health + " of " + before);
        // Only the drain of the possession itself, a creature spell costs no mana
        assertTrue(mana() >= mana - 1000, () -> mana + " -> " + mana());
    }

    @Test
    void aCastThatCannotHitIsRefused() {
        room();
        wall(5, TOP, TOP + 7);
        possessed("Warlock", 10, 3, 5, "minHealth", 0);
        EntityId hidden = spawn("Dwarf", HEROES, 1, 6, 5);
        EntityId friend = spawn("Goblin", KEEPER, 1, 3, 6);
        String spell = enemySpell();

        assertTrue(error("level_possessed_cast", "spell", spell, "target", hidden.getId()).contains("out of sight"));
        assertTrue(error("level_possessed_cast", "spell", spell, "target", friend.getId()).contains("enemy creatures"));
        assertTrue(error("level_possessed_cast", "spell", spell, "x", 60, "y", 60).contains("out of range"));
        assertTrue(error("level_possessed_cast", "spell", "Nonsense", "x", 3, "y", 7).contains("no spell"));
        Map<String, Object> answer = ok("level_possessed_cast", "spell", spell, "x", 3, "y", 7);
        assertEquals("cast", result(answer), answer::toString);
    }
}
