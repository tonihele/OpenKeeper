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
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import io.modelcontextprotocol.spec.McpSchema;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;

/**
 * level_slap on a game that is a {@link Proxy}: no level, no loops. The game records the slap it is asked for and
 * answers with the refusal it is told to give (null when the slap went through).
 */
class LevelSlapToolTest {

    private final List<Long> slapped = new ArrayList<>();
    /** What the game answers to a slap, null when it went through */
    private String refusal;
    /** Whether the creature exists in the game */
    private boolean hasCreature = true;

    private WorldTools tools() {
        InvocationHandler handler = (proxy, method, args) -> {
            switch (method.getName()) {
                case "read":
                    return ((Supplier<?>) args[0]).get();
                case "entityData":
                    return entityData();
                case "slap":
                    slapped.add(((EntityId) args[0]).getId());
                    return refusal;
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

    private EntityData entityData() {
        InvocationHandler handler = (proxy, method, args) -> {
            if (!method.getName().equals("getComponent")) {
                throw new UnsupportedOperationException(method.getName());
            }
            return hasCreature && args[1] == CreatureComponent.class ? new CreatureComponent() : null;
        };
        return (EntityData) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{EntityData.class}, handler);
    }

    private static McpSchema.CallToolResult call(WorldTools tools, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return tools.call("level_slap", arguments);
    }

    private static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    @Test
    void theToolIsThereWithTheIdOfTheCreature() {
        McpSchema.Tool slap = tools().definitions().stream().filter(t -> t.name().equals("level_slap")).findFirst().orElseThrow();
        assertEquals(List.of("id"), slap.inputSchema().get("required"));
        assertEquals(false, slap.inputSchema().get("additionalProperties"));
        assertTrue(text(call(tools(), "id", -1)).contains("'id' must be from 0"));
    }

    @Test
    void theSlapGoesThroughTheGameAndItsRefusalIsAToolError() {
        refusal = "only the keeper's own creatures can be slapped, or a prisoner it holds";
        McpSchema.CallToolResult result = call(tools(), "id", 7);

        assertTrue(result.isError(), text(result));
        assertTrue(text(result).contains("only the keeper's own creatures can be slapped"), text(result));
        assertEquals(List.of(7L), slapped);
    }

    @Test
    void aCreatureThatDoesNotExistIsAToolErrorAndNothingIsSlapped() {
        hasCreature = false;
        McpSchema.CallToolResult result = call(tools(), "id", 7);

        assertTrue(result.isError(), text(result));
        assertTrue(text(result).contains("no creature with id 7"), text(result));
        assertTrue(slapped.isEmpty());
    }
}
