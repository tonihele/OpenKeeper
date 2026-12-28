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

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.entity.EntityController;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * The health of things, the heart's health and the attacks (level_status, level_tile, level_attacks, the attack events of
 * level_events), the same for every source of a game: the headless world and the running game each run these tests (see
 * the subclasses). They play level 1 of the user's Dungeon Keeper II files. The attackers are plain entities with an owner,
 * a place and an attack target, so that the creature AI does not take them over.
 */
abstract class AttacksContract {

    static final short KEEPER = 3;
    static final short DWARVES = 1;

    final McpJsonMapper json = McpWorldServer.jsonMapper();

    abstract WorldTools tools();

    abstract IGameController game();

    abstract EntityData entities();

    abstract IKwdFile level();

    /** Lets the game run, without a tool: the headless world steps, the running game is ticked */
    abstract void run(int ticks);

    // ------------------------------------------------------------ helpers
    Map<String, Object> ok(String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        McpSchema.CallToolResult result = tools().call(name, arguments);
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        assertFalse(result.isError(), () -> name + " failed: " + text);
        try {
            return json.readValue(text, new TypeRef<Map<String, Object>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static int num(Object map, String key) {
        return ((Number) ((Map<?, ?>) map).get(key)).intValue();
    }

    @SuppressWarnings("unchecked")
    static <T> T get(Object map, String key) {
        return (T) ((Map<?, ?>) map).get(key);
    }

    /** The keeper's Dungeon Heart: the object entity with its health, found through level_tile of the heart's tile */
    EntityId heart() {
        for (EntityId id : entities().findEntities(null, Health.class, toniarts.openkeeper.game.component.ObjectComponent.class)) {
            if (entities().getComponent(id, toniarts.openkeeper.game.component.ObjectComponent.class).objectId
                    == toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController.OBJECT_HEART_ID
                    && entities().getComponent(id, Owner.class).ownerId == KEEPER) {
                return id;
            }
        }
        throw new AssertionError("the keeper has no Dungeon Heart on level 1");
    }

    Point tileOf(EntityId id) {
        return WorldUtils.vectorToPoint(entities().getComponent(id, Position.class).position);
    }

    /** A dwarf of the rival, as far as the attack reading goes: it attacks the target */
    EntityId attacker(EntityId target) {
        EntityId id = entities().createEntity();
        Point tile = tileOf(target);
        entities().setComponents(id, new Owner(DWARVES, DWARVES), new Position(0, WorldUtils.pointToVector3f(tile.x, tile.y)),
                new AttackTarget(target));
        return id;
    }

    void setHealth(EntityId id, int health) {
        Health old = entities().getComponent(id, Health.class);
        entities().setComponent(id, new Health(health, old.maxHealth));
    }

    List<Map<String, Object>> attackEvents() {
        return get(ok("level_events", "kind", "attack"), "events");
    }

    /** A new Goblin of the keeper next to its heart. A fighter: an imp leaves no body, so it is never knocked out */
    EntityId goblin() {
        short goblin = level().getCreatureList().stream().filter(c -> c.getName().equals("Goblin")).findFirst()
                .orElseThrow().getCreatureId();
        Point tile = tileOf(heart());
        EntityId id = game().getGameWorldController().getCreaturesController().spawnCreature(goblin, KEEPER, 1,
                new Vector2f(tile.x, tile.y + 3), ICreaturesController.SpawnType.PLACE);
        run(1);
        return id;
    }

    /** Hits the creature so hard that the game knocks it out */
    void knockOut(EntityId creature) {
        EntityController.setDamage(entities(), creature, 100000);
        run(1);
        assertNotNull(entities().getComponent(creature, Unconscious.class), "the game did not knock it out");
    }

    void getUp(EntityId creature) {
        entities().removeComponent(creature, Unconscious.class);
        setHealth(creature, entities().getComponent(creature, Health.class).maxHealth);
        run(1);
    }

    List<Map<String, Object>> knockOuts() {
        return get(ok("level_events", "kind", "knockout"), "events");
    }

    // ------------------------------------------------------------ the tools
    @Test
    void aKnockedOutCreatureOfTheKeeperIsOneEventWithTheEnemyOnIt() {
        EntityId goblin = goblin();
        EntityId dwarf = attacker(goblin);
        run(1);
        knockOut(goblin);

        List<Map<String, Object>> events = knockOuts();
        assertEquals(1, events.size(), events::toString);
        Map<String, Object> event = events.get(0);
        Map<String, Object> target = get(event, "target");
        assertEquals(goblin.getId(), ((Number) target.get("id")).longValue());
        assertEquals("Goblin", target.get("type"));
        assertEquals((int) KEEPER, num(target, "owner"));
        assertNotNull(target.get("tile"));
        assertNotNull(target.get("level"));
        assertNotNull(event.get("tick"));
        List<Map<String, Object>> attackers = get(event, "attackers");
        assertEquals(dwarf.getId(), ((Number) attackers.get(0).get("id")).longValue());
        assertTrue(((String) event.get("text")).contains("knocked out"), event::toString);

        // In the plain log, and found by both creatures
        assertTrue(((List<?>) get(ok("level_events"), "events")).contains(event));
        for (EntityId id : List.of(goblin, dwarf)) {
            assertTrue(((List<?>) get(ok("level_events", "ids", List.of(id.getId())), "events")).contains(event));
        }

        // No repeat while it lies there
        run(5);
        assertEquals(1, knockOuts().size());
    }

    @Test
    void aCreatureThatFallsAgainIsAnEventAgain() {
        EntityId goblin = goblin();
        knockOut(goblin);
        assertEquals(1, knockOuts().size());
        // Nobody was on it: no attackers are made up
        assertFalse(knockOuts().get(0).containsKey("attackers"), () -> knockOuts().toString());
        assertEquals(1, ((List<?>) get(ok("level_events", "ids", List.of(goblin.getId())), "events")).size());

        getUp(goblin);
        assertEquals(1, knockOuts().size());
        knockOut(goblin);
        assertEquals(2, knockOuts().size());
    }

    @Test
    void aKnockedOutEnemyIsNoEvent() {
        EntityId goblin = goblin();
        entities().setComponent(goblin, new Owner(DWARVES, DWARVES));
        knockOut(goblin);
        assertEquals(List.of(), knockOuts());
    }

    @Test
    void aWaitCanEndOnAKnockOut() {
        EntityController.setDamage(entities(), goblin(), 100000);
        Map<String, Object> waited = ok("level_wait", "ticks", 40, "untilEvent", "knockout", "wakeOnAttack", false);
        assertEquals("condition", waited.get("reason"), waited::toString);
    }

    @Test
    void theStatusTellsTheHealthOfTheHeartObject() {
        EntityId heart = heart();
        Health health = entities().getComponent(heart, Health.class);
        assertTrue(health.maxHealth > 0);
        Map<String, Object> status = ok("level_status");
        assertEquals(health.health, status.get("heartHealth"));
        assertEquals(health.maxHealth, status.get("heartMaxHealth"));

        setHealth(heart, 123);
        assertEquals(123, ok("level_status").get("heartHealth"));
        // It is not the 10000 of the heart tile
        Point tile = tileOf(heart);
        assertNotNull(ok("level_tile", "x", tile.x, "y", tile.y).get("health"));
    }

    @Test
    void theHeartObjectOnItsTileHasItsHealthAndIsMarked() {
        EntityId heart = heart();
        setHealth(heart, 321);
        Point tile = tileOf(heart);
        List<Map<String, Object>> things = get(ok("level_tile", "x", tile.x, "y", tile.y), "entities");
        Map<String, Object> found = things.stream().filter(e -> Boolean.TRUE.equals(e.get("heart"))).findFirst().orElseThrow();
        assertEquals(heart.getId(), ((Number) found.get("id")).longValue());
        assertEquals(321, found.get("health"));
        assertEquals(entities().getComponent(heart, Health.class).maxHealth, found.get("maxHealth"));
        assertEquals((int) KEEPER, found.get("owner"));
    }

    @Test
    void aDoorHasItsHealthOnItsTile() {
        EntityId heart = heart();
        Point tile = tileOf(heart);
        EntityId door = entities().createEntity();
        entities().setComponents(door, new Owner(KEEPER, KEEPER), new Position(0, WorldUtils.pointToVector3f(tile.x, tile.y)),
                new DoorComponent((short) 1, false, false), new Health(77, 90));
        // The lookup of the things on a tile takes a tick to see a new entity
        run(1);
        List<Map<String, Object>> things = get(ok("level_tile", "x", tile.x, "y", tile.y), "entities");
        Map<String, Object> found = things.stream().filter(e -> "door".equals(e.get("kind"))).findFirst().orElseThrow();
        assertEquals(77, found.get("health"));
        assertEquals(90, found.get("maxHealth"));
    }

    @Test
    void anAttackOnTheHeartIsListedWithBothSidesAndTheTargetHealth() {
        EntityId heart = heart();
        setHealth(heart, 555);
        EntityId dwarf = attacker(heart);

        Map<String, Object> attacks = ok("level_attacks");
        List<Map<String, Object>> list = get(attacks, "attacks");
        Map<String, Object> pair = list.stream().filter(a -> ((Number) get(a.get("attacker"), "id")).longValue() == dwarf.getId())
                .findFirst().orElseThrow();
        assertEquals(true, get(pair.get("target"), "heart"));
        assertEquals(555, num(pair.get("target"), "health"));
        assertEquals((int) KEEPER, num(pair.get("target"), "owner"));
        assertEquals((int) DWARVES, num(pair.get("attacker"), "owner"));
        assertEquals(List.of(tileOf(heart).x, tileOf(heart).y), get(pair.get("target"), "tile"));

        assertTrue(((List<?>) get(ok("level_attacks", "targetOwner", 3), "attacks")).size() >= 1);
        assertEquals(0, ((List<?>) get(ok("level_attacks", "targetOwner", 2), "attacks")).stream()
                .filter(a -> ((Number) get(get(a, "attacker"), "id")).longValue() == dwarf.getId()).count());
    }

    @Test
    void theAttackEventsOfACreatureAreStillFoundWhenItIsGone() {
        EntityId heart = heart();
        setHealth(heart, 700);
        EntityId dwarf = attacker(heart);
        run(1);
        List<Map<String, Object>> events = get(ok("level_events", "kind", "attack", "ids", List.of(dwarf.getId())), "events");
        assertEquals(1, events.size());
        assertEquals(events, get(ok("level_events", "ids", List.of(dwarf.getId())), "events"));

        entities().removeEntity(dwarf);
        run(1);
        assertEquals(events, get(ok("level_events", "ids", List.of(dwarf.getId())), "events"));
    }

    @Test
    void theAttackOnTheHeartIsAnEventAndIsDebounced() {
        EntityId heart = heart();
        setHealth(heart, 700);
        int before = attackEvents().size();
        attacker(heart);
        run(2);
        List<Map<String, Object>> events = attackEvents();
        assertEquals(before + 1, events.size(), events::toString);
        Map<String, Object> event = events.get(events.size() - 1);
        assertEquals("attack", event.get("type"));
        assertEquals(true, event.get("heart"));
        assertEquals(false, event.get("destroyed"));
        assertEquals(700, num(event.get("target"), "health"));
        assertTrue(((String) event.get("text")).contains("Dungeon Heart"), event::toString);

        // Within five seconds of game time there is no second one, however many ticks pass
        run(4);
        assertEquals(before + 1, attackEvents().size());
        // Later there is the next one, with the health at that time
        setHealth(heart, 400);
        run((int) (6 * level().getGameLevel().getTicksPerSec()));
        events = attackEvents();
        assertTrue(events.size() >= before + 2, events::toString);
        // The heart heals meanwhile, so it is between what it was set to and what it was before
        int health = num(events.get(events.size() - 1).get("target"), "health");
        assertTrue(health >= 400 && health < 700, () -> "health " + health);
    }
}
