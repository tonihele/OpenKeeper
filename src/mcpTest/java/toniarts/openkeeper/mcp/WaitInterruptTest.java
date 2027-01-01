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

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The interrupt flag of level_wait: the wait ends at once when the flag file is set, the flag is consumed, and
 * the other ways to end a wait are unchanged. The world is a java.lang.reflect.Proxy that ticks every few ms.
 */
class WaitInterruptTest {

    @TempDir
    Path folder;

    /** A source that runs one tick per few milliseconds and ends when the condition holds or the ticks are used up */
    private static WorldSource slowSource(int[] ticksRun) {
        return (WorldSource) Proxy.newProxyInstance(WorldSource.class.getClassLoader(), new Class<?>[]{WorldSource.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "refusal" ->
                        null;
                    case "read" ->
                        ((Supplier<?>) args[0]).get();
                    case "lastEvent" ->
                        0L;
                    case "time" ->
                        1.0;
                    case "events" ->
                        List.of();
                    case "errors" ->
                        Map.of();
                    case "advance" -> {
                        long ticks = (Long) args[0];
                        BooleanSupplier until = (BooleanSupplier) args[1];
                        long done = 0;
                        String reason = WorldSource.Advanced.TICKS;
                        while (done < ticks) {
                            if (until.getAsBoolean()) {
                                reason = WorldSource.Advanced.CONDITION;
                                break;
                            }
                            Thread.sleep(5);
                            done++;
                            ticksRun[0]++;
                        }
                        yield new WorldSource.Advanced(done, reason);
                    }
                    default ->
                        throw new UnsupportedOperationException(method.getName());
                });
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> wait(WaitInterrupt interrupt, int[] ticksRun, Object... keysAndValues) {
        Map<String, Object> values = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            values.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        WorldSource source = slowSource(ticksRun);
        return (Map<String, Object>) new LevelActionTools(() -> source, interrupt)
                .waitFor(new ToolArgs(values, Set.of("ticks", "seconds", "untilEvent", "untilGold", "untilUntagged", "x1", "y1", "x2", "y2", "timeoutSeconds", "wakeOnAttack",
                        "untilBuildable", "waitForGold")));
    }

    @Test
    void theFlagEndsTheWaitAtOnceAndIsConsumed() throws Exception {
        Path flag = folder.resolve("flag");
        int[] ran = {0};
        Thread setter = new Thread(() -> {
            try {
                Thread.sleep(300);
                Files.createFile(flag);
            } catch (IOException | InterruptedException e) {
                throw new IllegalStateException(e);
            }
        });
        setter.start();
        long start = System.nanoTime();
        Map<String, Object> result = wait(new WaitInterrupt(flag), ran, "ticks", 2000);
        long millis = (System.nanoTime() - start) / 1_000_000;
        setter.join();
        assertEquals(true, result.get("interrupted"), result.toString());
        assertEquals("condition", result.get("reason"));
        assertTrue(((Number) result.get("ticks")).intValue() < 2000, "it ran to the end: " + result);
        assertTrue(millis < 1500, "took " + millis + " ms, the full wait is about 10000");
        assertFalse(Files.exists(flag), "the flag must be consumed");
    }

    @Test
    void aFlagFromBeforeTheWaitIsDroppedAndTheWaitRunsOn() throws Exception {
        Path flag = folder.resolve("flag");
        Files.createFile(flag);
        Map<String, Object> result = wait(new WaitInterrupt(flag), new int[1], "ticks", 10);
        assertFalse(result.containsKey("interrupted"), result.toString());
        assertEquals("ticks", result.get("reason"));
        assertEquals(10L, ((Number) result.get("ticks")).longValue());
        assertFalse(Files.exists(flag));
    }

    @Test
    void withoutAFlagTheWaitIsUnchanged() {
        Map<String, Object> result = wait(new WaitInterrupt(folder.resolve("none")), new int[1], "ticks", 7);
        assertFalse(result.containsKey("interrupted"), result.toString());
        assertEquals("ticks", result.get("reason"));
        assertEquals(7L, ((Number) result.get("ticks")).longValue());
    }

    @Test
    void theFlagIsOnlyLookedForEveryCheckInterval() throws Exception {
        Path flag = folder.resolve("flag");
        long[] now = {0};
        WaitInterrupt interrupt = new WaitInterrupt(flag, () -> now[0]);
        boolean[] seen = {false};
        BooleanSupplier watch = interrupt.watcher(seen);
        assertFalse(watch.getAsBoolean());
        Files.createFile(flag);
        now[0] += 50_000_000L;
        assertFalse(watch.getAsBoolean(), "50 ms are less than the interval");
        assertTrue(Files.exists(flag));
        now[0] += 200_000_000L;
        assertTrue(watch.getAsBoolean());
        assertTrue(seen[0]);
        assertTrue(watch.getAsBoolean(), "once seen it stays true");
        assertFalse(Files.exists(flag));
    }

    @Test
    void anotherConditionStillEndsTheWait() {
        // untilGold with no keeper in the proxy is not usable, untilEvent with no events never holds: the ticks end it
        Map<String, Object> result = wait(new WaitInterrupt(folder.resolve("none")), new int[1], "ticks", 3, "untilEvent", "attack");
        assertEquals("ticks", result.get("reason"));
        assertFalse(result.containsKey("interrupted"));
    }
}
