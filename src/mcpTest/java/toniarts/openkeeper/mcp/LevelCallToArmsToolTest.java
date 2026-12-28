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

import com.simsilica.es.base.DefaultEntityData;
import io.modelcontextprotocol.spec.McpSchema;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

/**
 * level_call_to_arms and level_cancel_call_to_arms on a game that is a {@link Proxy}: how the tools pass the arguments
 * on and report what the game refuses. No level, no data files.
 */
class LevelCallToArmsToolTest {

    private final List<String> calls = new ArrayList<>();
    private String refusal;
    private String failure;
    private final DefaultEntityData data = new DefaultEntityData();

    private WorldTools tools() {
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> null);
        InvocationHandler handler = (proxy, method, args) -> {
            switch (method.getName()) {
                case "read":
                    return ((Supplier<?>) args[0]).get();
                case "refusal":
                    return refusal;
                case "width":
                case "height":
                    return 100;
                case "level":
                    return level;
                case "entityData":
                    return data;
                case "callToArms":
                    calls.add("cast " + args[0] + "," + args[1]);
                    return failure;
                case "cancelCallToArms":
                    calls.add("cancel");
                    return failure;
                default:
                    if (method.isDefault()) {
                        return InvocationHandler.invokeDefault(proxy, method, args);
                    }
                    throw new UnsupportedOperationException(method.getName());
            }
        };
        WorldSource source = (WorldSource) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{WorldSource.class}, handler);
        return WorldTools.forGame(McpWorldServer.jsonMapper(), () -> source);
    }

    private static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    private McpSchema.CallToolResult call(String name, Map<String, Object> args) {
        return tools().call(name, new HashMap<>(args));
    }

    @Test
    void whatTheGameRefusesIsAToolErrorWithItsReason() {
        failure = "not enough mana: Call to Arms costs 5000, the keeper has 12";

        McpSchema.CallToolResult cast = call("level_call_to_arms", Map.of("x", 5, "y", 6));
        assertTrue(cast.isError());
        assertEquals(failure, text(cast));
        assertEquals(List.of("cast 5,6"), calls);

        failure = "no Call to Arms is up";
        McpSchema.CallToolResult cancel = call("level_cancel_call_to_arms", Map.of());
        assertTrue(cancel.isError());
        assertEquals(failure, text(cancel));
    }

    @Test
    void aTileOutsideTheMapAndMissingArgumentsNeverReachTheGame() {
        assertTrue(call("level_call_to_arms", Map.of("x", 100, "y", 0)).isError());
        assertTrue(call("level_call_to_arms", Map.of("x", 1)).isError());
        assertTrue(call("level_cancel_call_to_arms", Map.of("x", 1)).isError());
        assertTrue(calls.isEmpty(), calls::toString);
    }

    @Test
    void aPausedGameRefusesBothAndNamesLevelResume() {
        refusal = "the game is paused: call level_resume first";

        assertEquals(refusal, text(call("level_call_to_arms", Map.of("x", 1, "y", 1))));
        assertEquals(refusal, text(call("level_cancel_call_to_arms", Map.of())));
        assertTrue(calls.isEmpty(), calls::toString);
    }

    @Test
    void theHeadlessWorldServerHasTheToolsAndNeedsALevel() {
        WorldTools headless = new WorldTools(McpWorldServer.jsonMapper());
        assertTrue(headless.definitions().stream().anyMatch(t -> t.name().equals("level_call_to_arms")));
        assertTrue(headless.definitions().stream().anyMatch(t -> t.name().equals("level_cancel_call_to_arms")));
        McpSchema.CallToolResult result = headless.call("level_call_to_arms", new HashMap<>(Map.of("x", 1, "y", 1)));
        assertTrue(result.isError());
        assertFalse(text(result).isEmpty());
        assertTrue(text(result).contains("no level is loaded"), text(result));
    }
}
