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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureEfficiency;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Regeneration;
import toniarts.openkeeper.game.component.Slapped;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;

/**
 * What a slap does and how often it can be done, the same for every source of a game: the headless world and the
 * running game each run these tests (see the subclasses). They play level 1 of the user's Dungeon Keeper II files
 * and compare with the values the game takes from the creature (the KWD): the slap damage, the slap anger, the work
 * bonus of a slap.
 */
abstract class SlapEffectContract {

    static final short KEEPER = 3;
    /** A slap makes the creature work 10 percent faster (SlapSystem.EFFICIENCY_BONUS) */
    static final int WORK_BONUS = 10;

    final McpJsonMapper json = McpWorldServer.jsonMapper();

    abstract WorldTools tools();

    abstract IGameController game();

    abstract EntityData entities();

    abstract IKwdFile level();

    /** Lets the game run, without a tool: the headless world steps, the running game is ticked */
    abstract void run(int ticks);

    // ------------------------------------------------------------ helpers
    McpSchema.CallToolResult raw(String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return tools().call(name, arguments);
    }

    static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    Map<String, Object> ok(String name, Object... keysAndValues) {
        McpSchema.CallToolResult result = raw(name, keysAndValues);
        assertFalse(result.isError(), () -> name + " failed: " + text(result));
        try {
            return json.readValue(text(result), new TypeRef<Map<String, Object>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    String error(String name, Object... keysAndValues) {
        McpSchema.CallToolResult result = raw(name, keysAndValues);
        assertTrue(result.isError(), () -> name + " should fail: " + text(result));
        return text(result);
    }

    IMapController map() {
        return game().getGameWorldController().getMapController();
    }

    /** The keeper's own floor that is no room, where a creature can be put */
    Point ownFloor() {
        for (int y = 0; y < map().getMapData().getHeight(); y++) {
            for (int x = 0; x < map().getMapData().getWidth(); x++) {
                Point p = new Point(x, y);
                var tile = map().getMapData().getTile(p);
                if (tile != null && tile.getOwnerId() == KEEPER && !map().isSolid(p)
                        && level().getRoomByTerrain(tile.getTerrainId()) == null) {
                    return p;
                }
            }
        }
        throw new IllegalStateException("the keeper has no free floor");
    }

    Creature type(String name) {
        return level().getCreatureList().stream().filter(c -> c.getName().equals(name)).findFirst().orElseThrow();
    }

    /** A creature of the keeper on its own floor, level 1, that has had a moment to settle */
    EntityId spawn(String name) {
        Point p = ownFloor();
        EntityId id = game().getGameWorldController().getCreaturesController().spawnCreature(type(name).getCreatureId(), KEEPER, 1,
                new Vector2f(p.x, p.y), ICreaturesController.SpawnType.PLACE);
        run(4);
        return id;
    }

    int health(EntityId id) {
        return entities().getComponent(id, Health.class).health;
    }

    int anger(EntityId id) {
        return entities().getComponent(id, CreatureMood.class).other;
    }

    // ------------------------------------------------------------ the effect
    @Test
    void aSlapHurtsAndAngersTheCreatureByTheValuesOfItsType() {
        // The types differ in what a slap does, so more than one is checked
        for (String name : List.of("Imp", "Goblin", "Warlock", "Troll")) {
            Creature type = type(name);
            int damage = type.getAttributes().getSlapDamage();
            int angerSlap = type.getAttributes().getAngerSlap();
            assertTrue(damage > 0 && angerSlap > 0, name + " must be hurt and angered by a slap for this test");
            EntityId id = spawn(name);
            // Nothing but the slap should change the health, so the regeneration is taken away
            entities().removeComponent(id, Regeneration.class);
            int healthBefore = health(id);
            int angerBefore = anger(id);

            Map<String, Object> answer = ok("level_slap", "id", id.getId());
            assertEquals(name, answer.get("type"));
            run(1);

            String values = name + ": slap damage " + damage + ", anger " + angerSlap + ", health " + healthBefore + " -> " + health(id)
                    + ", anger " + angerBefore + " -> " + anger(id);
            assertEquals(healthBefore - damage, health(id), values);
            assertEquals(Math.min(CreatureMood.MAX_ANGER, angerBefore + angerSlap), anger(id), values);
            assertNotNull(entities().getComponent(id, Slapped.class), values);
        }
    }

    @Test
    void aSlapMakesTheCreatureWorkFasterAndFasterToMoveForAWhile() {
        EntityId id = spawn("Imp");
        run(2);
        int efficiency = entities().getComponent(id, CreatureEfficiency.class).efficiencyPercentage;
        float speed = entities().getComponent(id, Mobile.class).maxSpeed;

        ok("level_slap", "id", id.getId());
        run(2);
        assertEquals(efficiency + WORK_BONUS, entities().getComponent(id, CreatureEfficiency.class).efficiencyPercentage);
        assertEquals(speed * 1.5f, entities().getComponent(id, Mobile.class).maxSpeed, 0.001f);

        // The work bonus lasts 100 ticks, then it is gone
        run(150);
        assertEquals(efficiency, entities().getComponent(id, CreatureEfficiency.class).efficiencyPercentage);
    }

}
