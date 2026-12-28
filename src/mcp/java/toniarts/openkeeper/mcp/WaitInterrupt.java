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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * The interrupt flag of level_wait: a file that something outside the MCP connection creates (the helper script
 * {@code interrupt.sh} of the playtest skill, or the button of the live page). A running level_wait looks for it
 * every {@link #CHECK_MILLIS} and ends with {@code interrupted: true}; the file is deleted when it is seen, so it
 * fires once. The path is {@value #ENVIRONMENT} or {@code ~/.OpenKeeper/mcp-interrupt}.
 */
final class WaitInterrupt {

    static final String ENVIRONMENT = "OPENKEEPER_MCP_INTERRUPT";
    static final long CHECK_MILLIS = 200;

    private final Path flag;
    private final LongSupplier nanos;

    WaitInterrupt(Path flag) {
        this(flag, System::nanoTime);
    }

    WaitInterrupt(Path flag, LongSupplier nanos) {
        this.flag = flag;
        this.nanos = nanos;
    }

    static WaitInterrupt fromEnvironment() {
        String path = System.getenv(ENVIRONMENT);
        if (path == null || path.isBlank()) {
            return new WaitInterrupt(Paths.get(System.getProperty("user.home"), ".OpenKeeper", "mcp-interrupt"));
        }
        return new WaitInterrupt(Paths.get(path));
    }

    Path flag() {
        return flag;
    }

    /** Takes the flag if it is set, which deletes it. Returns whether it was set. Never throws */
    boolean consume() {
        try {
            return Files.deleteIfExists(flag);
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** Starts a wait: a flag that was set earlier belongs to no wait, it is dropped */
    void clear() {
        consume();
    }

    /**
     * A condition for one wait that looks for the flag at most every {@link #CHECK_MILLIS}. Once it has seen the
     * flag it stays true, so that the repeated asks of the wait agree
     *
     * @param seen set to true when the flag was seen
     */
    BooleanSupplier watcher(boolean[] seen) {
        long[] last = {nanos.getAsLong() - CHECK_MILLIS * 1_000_000L};
        return () -> {
            if (seen[0]) {
                return true;
            }
            long now = nanos.getAsLong();
            if (now - last[0] >= CHECK_MILLIS * 1_000_000L) {
                last[0] = now;
                seen[0] = consume();
            }
            return seen[0];
        };
    }
}
