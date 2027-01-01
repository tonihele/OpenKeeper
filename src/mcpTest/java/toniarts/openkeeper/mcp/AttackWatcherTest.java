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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.EventLog;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * The attack reading ({@link Attacks}), the {@code attack} events ({@link AttackWatcher}) and the level_attacks tool on a
 * world of fakes: real entities, no game and no Dungeon Keeper II files needed.
 */
class AttackWatcherTest {

    private static final short KEEPER = LevelWorld.KEEPER;
    private static final short DWARVES = 1;

    private final EntityData data = new DefaultEntityData();
    private double time;
    private final EventLog log = new EventLog((IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> null), EventLog.Texts.load(null, null), () -> time, () -> (long) (time * 4));
    private final WorldSource world = world();
    private final AttackWatcher watcher = new AttackWatcher(world, log, KEEPER);

    private WorldSource world() {
        InvocationHandler handler = (proxy, method, args) -> switch (method.getName()) {
            case "entityData" -> data;
            case "time" -> time;
            case "ticks" -> (long) (time * 4);
            case "level" -> Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class}, (p, m, a) -> null);
            case "read" -> ((Supplier<?>) args[0]).get();
            default -> method.isDefault() ? InvocationHandler.invokeDefault(proxy, method, args) : null;
        };
        return (WorldSource) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{WorldSource.class}, handler);
    }

    private EntityId thing(short owner, int x, int y, int health, int maxHealth) {
        EntityId id = data.createEntity();
        data.setComponents(id, new Owner(owner, owner), new Position(0, WorldUtils.pointToVector3f(x, y)), new Health(health, maxHealth));
        return id;
    }

    private EntityId heart(short owner, int health) {
        EntityId id = thing(owner, 10, 12, health, 1000);
        data.setComponent(id, new ObjectComponent(FiveByFiveRotatedController.OBJECT_HEART_ID, null));
        return id;
    }

    private EntityId attacker(short owner, EntityId target) {
        EntityId id = data.createEntity();
        data.setComponents(id, new Owner(owner, owner), new Position(0, WorldUtils.pointToVector3f(9, 12)), new AttackTarget(target));
        return id;
    }

    private List<LevelWorld.Event> attackEvents() {
        return log.events(0, java.util.Set.of("attack"));
    }

    @Test
    void theHeartIsFoundByItsOwnerAndItsHealthIsTheHeartObjects() {
        EntityId mine = heart(KEEPER, 800);
        EntityId rivals = heart(DWARVES, 300);
        assertEquals(mine, Attacks.heartOf(world, KEEPER));
        assertEquals(rivals, Attacks.heartOf(world, DWARVES));
        assertNull(Attacks.heartOf(world, (short) 2));

        Map<String, Object> status = new java.util.LinkedHashMap<>();
        LevelReadTools.heart(world, status);
        assertEquals(Map.of("heartHealth", 800, "heartMaxHealth", 1000), status);
    }

    @Test
    void withoutAHeartTheHealthIsNull() {
        Map<String, Object> status = new java.util.LinkedHashMap<>();
        LevelReadTools.heart(world, status);
        assertTrue(status.containsKey("heartHealth") && status.get("heartHealth") == null);
        assertTrue(status.containsKey("heartMaxHealth") && status.get("heartMaxHealth") == null);
    }

    @Test
    void withoutAPortalLimitTheKeeperHasCapacityZero() {
        Map<String, Object> portal = LevelReadTools.portal(world);
        assertEquals(Map.of("attracted", 0, "capacity", 0, "full", true), portal);
    }

    @Test
    void belowTheLimitThePortalIsNotFull() {
        limit(KEEPER, 3, 7);
        limit(DWARVES, 9, 9);
        assertEquals(Map.of("attracted", 3, "capacity", 7, "full", false), LevelReadTools.portal(world));
    }

    @Test
    void atTheLimitThePortalIsFullAndOnlyTheKeepersLimitCounts() {
        limit(DWARVES, 1, 50);
        limit(KEEPER, 7, 7);
        assertEquals(Map.of("attracted", 7, "capacity", 7, "full", true), LevelReadTools.portal(world));
    }

    private void limit(short owner, int attracted, int capacity) {
        EntityId id = data.createEntity();
        data.setComponents(id, new Owner(owner, owner), new toniarts.openkeeper.game.component.PortalCreatureLimit(attracted, capacity));
    }

    @Test
    void doorsAndTrapsAreDescribedWithTheirHealth() {
        EntityId door = thing(KEEPER, 4, 5, 250, 400);
        data.setComponent(door, new DoorComponent((short) 1, false, false));
        Map<String, Object> described = LevelReadTools.describeEntity(world, door);
        assertEquals("door", described.get("kind"));
        assertEquals(250, described.get("health"));
        assertEquals(400, described.get("maxHealth"));
        assertFalse(described.containsKey("heart"));

        Map<String, Object> heart = LevelReadTools.describeEntity(world, heart(KEEPER, 900));
        assertEquals(true, heart.get("heart"));
        assertEquals(900, heart.get("health"));
    }

    @Test
    void anAttackListsAttackerAndTargetWithOwnersTilesAndTargetHealth() {
        EntityId heart = heart(KEEPER, 640);
        EntityId dwarf = attacker(DWARVES, heart);

        List<Attacks.Pair> pairs = Attacks.current(world);
        assertEquals(List.of(new Attacks.Pair(dwarf, heart)), pairs);
        Map<String, Object> target = Attacks.describe(world, heart);
        assertEquals(true, target.get("heart"));
        assertEquals(KEEPER, target.get("owner"));
        assertEquals(List.of(10, 12), target.get("tile"));
        assertEquals(640, target.get("health"));
        assertEquals(1000, target.get("maxHealth"));
        assertEquals(DWARVES, Attacks.describe(world, dwarf).get("owner"));
    }

    @Test
    void anAttackOnSomethingThatIsGoneIsNoAttack() {
        EntityId heart = heart(KEEPER, 640);
        attacker(DWARVES, heart);
        data.removeComponent(heart, Health.class);
        assertTrue(Attacks.current(world).isEmpty());
    }

    @Test
    void theToolListsTheAttacksAndFiltersByTargetOwner() {
        EntityId heart = heart(KEEPER, 640);
        attacker(DWARVES, heart);
        EntityId rivalDoor = thing(DWARVES, 2, 2, 100, 100);
        attacker(KEEPER, rivalDoor);
        WorldTools tools = WorldTools.forSource(McpWorldServer.jsonMapper(), () -> world);

        Map<String, Object> all = call(tools, Map.of());
        assertEquals(2, all.get("count"));
        Map<String, Object> mine = call(tools, Map.of("targetOwner", (int) KEEPER));
        assertEquals(1, mine.get("count"));
        Map<?, ?> attack = (Map<?, ?>) ((List<?>) mine.get("attacks")).get(0);
        assertEquals(true, ((Map<?, ?>) attack.get("target")).get("heart"));
        assertEquals(640, ((Map<?, ?>) attack.get("target")).get("health"));
        assertEquals(DWARVES, ((Number) ((Map<?, ?>) attack.get("attacker")).get("owner")).shortValue());
    }

    private static Map<String, Object> call(WorldTools tools, Map<String, Object> arguments) {
        var result = tools.call("level_attacks", arguments);
        try {
            return McpWorldServer.jsonMapper().readValue(((io.modelcontextprotocol.spec.McpSchema.TextContent) result.content().get(0)).text(),
                    new io.modelcontextprotocol.json.TypeRef<Map<String, Object>>() {
            });
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @Test
    void theFirstAttackOnTheHeartIsAnEventThatSaysSo() {
        EntityId heart = heart(KEEPER, 640);
        attacker(DWARVES, heart);
        watcher.poll();

        List<LevelWorld.Event> events = attackEvents();
        assertEquals(1, events.size());
        Map<String, Object> fields = events.get(0).fields();
        assertEquals(true, fields.get("heart"));
        assertEquals(false, fields.get("destroyed"));
        assertEquals(640, ((Map<?, ?>) fields.get("target")).get("health"));
        assertEquals(1, ((List<?>) fields.get("attackers")).size());
        assertTrue(events.get(0).text().startsWith("Dungeon Heart of player 3"), events.get(0).text());
    }

    @Test
    void anAttackIsReportedOncePerFiveSecondsHoweverOftenItIsSeen() {
        EntityId heart = heart(KEEPER, 640);
        attacker(DWARVES, heart);
        for (time = 0; time < 5; time += 0.25) {
            watcher.poll();
        }
        assertEquals(1, attackEvents().size());
        time = 5;
        watcher.poll();
        assertEquals(2, attackEvents().size());
        // A second attacker is no new event, the target is the same
        attacker(DWARVES, heart);
        time = 6;
        watcher.poll();
        assertEquals(2, attackEvents().size());
    }

    @Test
    void eachTargetHasItsOwnDebounce() {
        EntityId heart = heart(KEEPER, 640);
        EntityId door = thing(KEEPER, 3, 3, 100, 100);
        attacker(DWARVES, heart);
        watcher.poll();
        attacker(DWARVES, door);
        time = 1;
        watcher.poll();
        assertEquals(2, attackEvents().size());
    }

    @Test
    void onlyAttacksOnTheKeepersThingsByOthersAreEvents() {
        EntityId rivalHeart = heart(DWARVES, 640);
        attacker(KEEPER, rivalHeart);
        EntityId own = thing(KEEPER, 3, 3, 100, 100);
        attacker(KEEPER, own);
        watcher.poll();
        assertTrue(attackEvents().isEmpty());
    }

    @Test
    void whatIsDestroyedWhileAttackedIsReportedOnceAtOnce() {
        EntityId heart = heart(KEEPER, 100);
        attacker(DWARVES, heart);
        watcher.poll();
        assertEquals(1, attackEvents().size());

        data.removeComponent(heart, Health.class);
        time = 1;
        watcher.poll();
        watcher.poll();
        List<LevelWorld.Event> events = attackEvents();
        assertEquals(2, events.size());
        assertEquals(true, events.get(1).fields().get("destroyed"));
        assertEquals(true, events.get(1).fields().get("heart"));
        assertEquals(0, ((Map<?, ?>) events.get(1).fields().get("target")).get("health"));
    }

    @Test
    void anAttackThatStopsIsNotADestruction() {
        EntityId heart = heart(KEEPER, 100);
        EntityId dwarf = attacker(DWARVES, heart);
        watcher.poll();
        data.removeComponent(dwarf, AttackTarget.class);
        time = 10;
        watcher.poll();
        assertEquals(1, attackEvents().size());
    }
}
