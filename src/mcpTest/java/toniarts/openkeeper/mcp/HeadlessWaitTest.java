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
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.simsilica.es.EntityId;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.game.logic.IGameLogicUpdatable;

/**
 * level_wait on the headless world, which it steps itself: it stops on the exact tick, on attacks, at its limit and
 * when the level ends. On level 1 of the user's Dungeon Keeper II files, skipped without them.
 */
@ExtendWith(Dk2SettingGuard.class)
class HeadlessWaitTest {

    private static final short KEEPER = LevelWorld.KEEPER;
    private static final int SEAM_X = 14;
    private static final int SEAM_Y = 24;

    private final McpJsonMapper json = McpWorldServer.jsonMapper();
    private LevelWorld world;
    private WorldTools tools;

    @BeforeEach
    void setUp() {
        LevelConfig config = LevelConfig.fromEnvironment();
        LevelConfig.Source source = null;
        try {
            source = config.resolve("1");
        } catch (ToolException e) {
            assumeTrue(false, "SKIPPED, no Dungeon Keeper II data: " + e.getMessage());
        }
        world = new LevelWorld(source.dk2(), source.mapFile(), source.name(), source.textsFolder(), source.textsName(), 1, 4);
        tools = WorldTools.forGame(json, () -> world);
    }

    @AfterEach
    void tearDown() {
        if (world != null) {
            world.close();
        }
    }

    private Map<String, Object> ok(WorldTools on, String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        McpSchema.CallToolResult result = on.call(name, arguments);
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        assertFalse(result.isError(), () -> name + " failed: " + text);
        try {
            return json.readValue(text, new TypeRef<Map<String, Object>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Map<String, Object> wait(Object... keysAndValues) {
        return ok(tools, "level_wait", keysAndValues);
    }

    /** Runs {@code what} in the tick with this number, counted from the next one as 1 */
    private void atTick(int number, Runnable what) {
        int[] count = {0};
        world.eachTick(() -> {
            if (++count[0] == number) {
                what.run();
                return false;
            }
            return true;
        });
    }

    private static int number(Map<String, Object> answer, String key) {
        return ((Number) answer.get(key)).intValue();
    }

    private Map<String, Object> waitUntilUntagged(int ticks) {
        return wait("ticks", ticks, "untilUntagged", true, "x1", SEAM_X, "y1", SEAM_Y, "x2", SEAM_X, "y2", SEAM_Y,
                "wakeOnAttack", false);
    }

    @Test
    void theHeadlessServerHasLevelWait() {
        WorldTools server = new WorldTools(json);
        try {
            ok(server, "load_level", "level", "1");
            Map<String, Object> answer = ok(server, "level_wait", "ticks", 5);
            assertEquals(5, number(answer, "ticks"), answer::toString);
            assertEquals("ticks", answer.get("reason"));
        } finally {
            server.close();
        }
    }

    @Test
    void stopsOnTheTickTheConditionHolds() {
        ok(tools, "level_tag_tiles", "x1", SEAM_X, "y1", SEAM_Y, "x2", SEAM_X, "y2", SEAM_Y);
        long before = world.ticks();
        atTick(7, () -> world.tagTiles(SEAM_X, SEAM_Y, SEAM_X, SEAM_Y, false));

        Map<String, Object> answer = waitUntilUntagged(300);

        assertEquals("condition", answer.get("reason"), answer::toString);
        assertEquals(7, number(answer, "ticks"), answer::toString);
        assertEquals(before + 7, world.ticks());
    }

    @Test
    void waitsUntilTheImpsHaveDugTheSeam() {
        ok(tools, "level_tag_tiles", "x1", SEAM_X, "y1", SEAM_Y, "x2", SEAM_X, "y2", SEAM_Y);

        Map<String, Object> answer = waitUntilUntagged(2400);

        assertEquals("condition", answer.get("reason"), answer::toString);
        assertTrue(number(answer, "ticks") > 0 && number(answer, "ticks") < 2400, answer::toString);
        assertEquals(false, ok(tools, "level_tile", "x", SEAM_X, "y", SEAM_Y).get("tagged"));
    }

    @Test
    void theEventsOfTheTicksInBetweenAreReported() {
        ok(tools, "level_tag_tiles", "x1", SEAM_X, "y1", SEAM_Y, "x2", SEAM_X, "y2", SEAM_Y);
        atTick(3, () -> world.game().getLevelInfo().setFlag(100, 5));
        atTick(9, () -> world.tagTiles(SEAM_X, SEAM_Y, SEAM_X, SEAM_Y, false));

        Map<String, Object> answer = waitUntilUntagged(300);

        assertEquals(9, number(answer, "ticks"), answer::toString);
        assertTrue(answer.get("events").toString().contains("100 = 5"), answer::toString);
    }

    @Test
    void stopsAtTheLimitAndARealTimeTimeoutDoesNotCutItShort() {
        Map<String, Object> answer = wait("ticks", 300, "untilGold", 1000000, "timeoutSeconds", 1, "wakeOnAttack", false);

        assertEquals("ticks", answer.get("reason"), answer::toString);
        assertEquals(300, number(answer, "ticks"), answer::toString);
    }

    @Test
    void wakesOnAnAttackOnTheHeart() {
        atTick(5, () -> {
            EntityId heart = Attacks.heartOf(world, KEEPER);
            Point at = world.tileOf(heart);
            EntityId attacker = world.entityData().createEntity();
            world.entityData().setComponents(attacker, new Owner((short) 1, (short) 1),
                    new Position(0, WorldUtils.pointToVector3f(at.x, at.y)), new AttackTarget(heart));
        });

        Map<String, Object> answer = wait("ticks", 100);

        assertEquals("attack", answer.get("reason"), answer::toString);
        assertEquals(5, number(answer, "ticks"), answer::toString);
    }

    @Test
    void endsOnTheTickTheLevelEnds() {
        atTick(4, () -> world.game().endGame(KEEPER, true));

        Map<String, Object> answer = wait("ticks", 100);

        assertEquals("stopped", answer.get("reason"), answer::toString);
        assertEquals("won", answer.get("levelEnd"), answer::toString);
        assertEquals(4, number(answer, "ticks"), answer::toString);
        // Over is over, level_step is another tool and goes on as before
        Map<String, Object> again = wait("ticks", 100);
        assertEquals("stopped", again.get("reason"), again::toString);
        assertEquals(0, number(again, "ticks"), again::toString);
    }

    @Test
    void errorsOfTheGameLogicAreReportedWhenTheyAreNew() throws ReflectiveOperationException {
        var updatables = world.logicManager().getClass().getDeclaredField("updatables");
        updatables.setAccessible(true);
        ((IGameLogicUpdatable[]) updatables.get(world.logicManager()))[1] = (IGameLogicUpdatable) java.lang.reflect.Proxy.newProxyInstance(
                IGameLogicUpdatable.class.getClassLoader(), new Class<?>[]{IGameLogicUpdatable.class}, (proxy, method, args) -> {
                    if (method.getName().equals("processTick")) {
                        throw new IllegalStateException("broken on purpose");
                    }
                    return null;
                });
        // The logic manager takes the change on in its own tick
        Map<String, Object> first = wait("ticks", 3);
        assertTrue(String.valueOf(first.get("errors")).contains("broken on purpose"), first::toString);

        Map<String, Object> second = wait("ticks", 3);
        assertFalse(second.containsKey("errors"), second::toString);
    }

    @Test
    void theInterruptFileOfTheRunningGameIsLeftAlone(@TempDir Path dir) throws IOException {
        Path flag = Files.createFile(dir.resolve("mcp-interrupt"));
        LevelActionTools actions = new LevelActionTools(() -> world, new WaitInterrupt(flag, System::currentTimeMillis));

        Object answer = actions.waitFor(new ToolArgs(Map.of("ticks", 10), java.util.Set.of("ticks", "seconds", "untilEvent",
                "untilGold", "untilUntagged", "untilEnemyNearHeart", "heartDistance", "untilBuildable", "waitForGold",
                "x1", "y1", "x2", "y2", "wakeOnAttack", "timeoutSeconds")));

        assertTrue(Files.exists(flag), () -> String.valueOf(answer));
        assertFalse(((Map<?, ?>) answer).containsKey("interrupted"), () -> String.valueOf(answer));
    }
}
