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

import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Owner;
import com.simsilica.es.EntityData;
import com.jme3.math.Vector3f;
import toniarts.openkeeper.game.component.CreatureExperience;
import java.util.Set;
import java.util.HashSet;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.utils.Point;

/**
 * level_boxes and level_open_box on level 1, with boxes put on the map: what the keeper sees, the game's own click and
 * drop, and the refusals.
 */
abstract class BoxContract {

    private static final short KEEPER = 3;
    private static final short HEROES = 1;

    final McpJsonMapper json = McpWorldServer.jsonMapper();

    abstract WorldTools tools();

    abstract WorldSource source();

    @Test
    void onlySeenBoxesAreListedAndOnlyOwnLandIsUsable() throws IOException {
        EntityId own = box(ObjectsController.OBJECT_SPECIAL_MANA_BOOST_ID, ownFloor());
        EntityId foreign = box(ObjectsController.OBJECT_SPECIAL_HEAL_ALL_ID, seenForeign());
        EntityId hidden = box(ObjectsController.OBJECT_SPECIAL_REVEAL_MAP_ID, unseen());
        tick();

        Map<String, Object> answer = ok("level_boxes", Map.of());
        Map<String, Object> mine = listed(answer, own);
        assertEquals("Mana Boost", mine.get("kind"), answer::toString);
        assertEquals("gives you mana", mine.get("effect"));
        assertEquals(true, mine.get("usable"), answer::toString);
        assertNull(mine.get("why"));
        Map<String, Object> theirs = listed(answer, foreign);
        assertEquals(false, theirs.get("usable"), answer::toString);
        assertTrue(theirs.get("why").toString().contains("not yours"), answer::toString);
        assertNull(listed(answer, hidden), answer::toString);
        assertTrue(answer.get("note").toString().contains("out of sight"));
    }

    @Test
    void anInstantBoxOnOurLandIsOpenedAndGone() throws IOException {
        EntityId box = box(ObjectsController.OBJECT_SPECIAL_RECEIVE_IMPS_ID, ownFloor());
        tick();
        int creatures = source().creatures().size();

        Map<String, Object> answer = ok("level_open_box", Map.of("id", box.getId()));

        assertEquals("Receive Imps", answer.get("opened"), answer::toString);
        tick();
        assertTrue(source().creatures().size() > creatures, "no new imps");
        assertFalse(exists(box));
        assertNull(listed(ok("level_boxes", Map.of()), box));
    }

    @Test
    void refusalsDoNotTouchTheBoxNorGiveAHiddenOneAway() throws IOException {
        EntityId own = box(ObjectsController.OBJECT_SPECIAL_MANA_BOOST_ID, ownFloor());
        EntityId foreign = box(ObjectsController.OBJECT_SPECIAL_MANA_BOOST_ID, seenForeign());
        EntityId hidden = box(ObjectsController.OBJECT_SPECIAL_MANA_BOOST_ID, unseen());
        tick();

        String unknown = refused(Map.of("id", 999_999));
        assertEquals(unknown.replace("999999", String.valueOf(hidden.getId())), refused(Map.of("id", hidden.getId())));
        assertTrue(refused(Map.of("id", foreign.getId())).contains("not yours"));
        assertTrue(refused(Map.of("id", own.getId(), "target", source().creatures().get(0).getId())).contains("at once"));
        assertTrue(exists(own) && exists(foreign) && exists(hidden));
    }

    @Test
    void killCreaturesNeedsAnEnemyAsTargetAndKillsIt() throws IOException {
        Point home = ownFloor();
        EntityId box = box(ObjectsController.OBJECT_SPECIAL_KILL_CREATURES_ID, home);
        EntityId enemy = creature(home, HEROES);
        EntityId mine = creature(home, KEEPER);
        EntityId farAway = creature(unseen(), HEROES);
        tick();

        Map<String, Object> listed = listed(ok("level_boxes", Map.of()), box);
        assertEquals(true, listed.get("needsTarget"), listed::toString);
        assertTrue(refused(Map.of("id", box.getId())).contains("'target'"));
        assertTrue(refused(Map.of("id", box.getId(), "target", mine.getId())).contains("not yours"));
        assertTrue(refused(Map.of("id", box.getId(), "target", farAway.getId())).contains("that you can see"));
        assertTrue(exists(box) && source().entityData().getComponent(box, InHand.class) == null);

        Map<String, Object> answer = ok("level_open_box", Map.of("id", box.getId(), "target", enemy.getId()));

        assertEquals("Kill Creatures", answer.get("opened"), answer::toString);
        tick();
        assertFalse(exists(box));
        Health health = source().entityData().getComponent(enemy, Health.class);
        assertTrue(health == null || health.health <= 0, () -> "the enemy lives with " + health.health);
        assertNotNull(source().entityData().getComponent(mine, Health.class));
    }

    /** With a second human keeper the game would use the box up without effect, so it is refused */
    @Test
    void transferCreatureIsRefusedWhereTheGameWouldWasteIt() throws IOException {
        Point home = ownFloor();
        EntityId box = box(ObjectsController.OBJECT_SPECIAL_TRANSFER_CREATURE_ID, home);
        EntityId mine = creature(home, KEEPER);
        tick();
        Map<Short, Keeper> players = source().game().getLevelInfo().getPlayers();
        short other = KEEPER + 1;
        assertNull(players.put(other, new Keeper(false, other)));
        try {
            assertEquals(false, listed(ok("level_boxes", Map.of()), box).get("usable"));
            assertTrue(refused(Map.of("id", box.getId(), "target", mine.getId())).contains("without effect"));
        } finally {
            players.remove(other);
        }
        assertTrue(exists(box));
        assertTrue(source().creatures().contains(mine));
    }

    @Test
    void transferCreatureTakesOneOfOursWithASingleHumanPlayer() throws IOException {
        Point home = ownFloor();
        EntityId box = box(ObjectsController.OBJECT_SPECIAL_TRANSFER_CREATURE_ID, home);
        EntityId enemy = creature(home, HEROES);
        EntityId mine = creature(home, KEEPER);
        tick();
        Map<Short, Keeper> players = source().game().getLevelInfo().getPlayers();
        Map<Short, Keeper> before = new LinkedHashMap<>(players);
        before.keySet().stream().filter(id -> id != KEEPER).forEach(id -> players.put(id, new Keeper(true, id)));
        try {
            assertTrue(refused(Map.of("id", box.getId(), "target", enemy.getId())).contains("your own"));
            ok("level_open_box", Map.of("id", box.getId(), "target", mine.getId()));
        } finally {
            players.putAll(before);
        }

        assertFalse(exists(box));
        assertFalse(source().creatures().contains(mine));
    }

    /** What the next campaign level does with the record the box leaves */
    @Test
    void aTransferredCreatureArrivesAtTheDungeonHeart() {
        short goblin = source().level().getCreatureList().stream().filter(c -> c.getName().equals("Goblin"))
                .findFirst().orElseThrow().getCreatureId();
        EntityData entityData = source().entityData();
        Set<EntityId> before = new HashSet<>(entityData.findEntities(null, CreatureExperience.class));

        source().game().getGameWorldController().getCreaturesController().spawnCreatures(goblin, KEEPER, 4, 1);

        List<EntityId> arrived = entityData.findEntities(null, CreatureExperience.class).stream()
                .filter(id -> !before.contains(id)).toList();
        assertEquals(1, arrived.size());
        assertEquals(4, entityData.getComponent(arrived.get(0), CreatureExperience.class).level);
        assertEquals(KEEPER, entityData.getComponent(arrived.get(0), Owner.class).ownerId);
        Point heart = source().game().getLevelInfo().getPlayer(KEEPER).getDungeonHeartLocation();
        Vector3f position = entityData.getComponent(arrived.get(0), Position.class).position;
        assertTrue(Math.abs(position.x - heart.x) <= 3 && Math.abs(position.z - heart.y) <= 3, position::toString);
    }

    private void tick() {
        source().advance(1, () -> false, 30_000);
    }

    private boolean exists(EntityId box) {
        return source().entityData().getComponent(box, ObjectComponent.class) != null;
    }

    private EntityId box(short objectId, Point p) {
        return source().game().getGameWorldController().getObjectsController()
                .loadObject(objectId, Player.NEUTRAL_PLAYER_ID, p.x, p.y);
    }

    private EntityId creature(Point p, short owner) {
        short goblin = source().level().getCreatureList().stream().filter(c -> c.getName().equals("Goblin"))
                .findFirst().orElseThrow().getCreatureId();
        return source().game().getGameWorldController().getCreaturesController().spawnCreature(goblin, owner, 1,
                new Vector2f(p.x, p.y), ICreaturesController.SpawnType.PLACE);
    }

    private short ownerOfTile(Point p) {
        return source().map().getMapData().getTile(p).getOwnerId();
    }

    /** A tile of our claimed floor, outside of rooms */
    private Point ownFloor() {
        return find(p -> ownerOfTile(p) == KEEPER && !source().map().isSolid(p)
                && source().map().getRoomControllerByCoordinates(p) == null && new Vigil(source()).sees(p));
    }

    private Point seenForeign() {
        Vigil vigil = new Vigil(source());
        return find(p -> ownerOfTile(p) != KEEPER && vigil.sees(p));
    }

    private Point unseen() {
        Vigil vigil = new Vigil(source());
        return find(p -> !vigil.sees(p));
    }

    private Point find(java.util.function.Predicate<Point> wanted) {
        for (int y = 1; y < source().height() - 1; y++) {
            for (int x = 1; x < source().width() - 1; x++) {
                Point p = new Point(x, y);
                if (wanted.test(p)) {
                    return p;
                }
            }
        }
        throw new AssertionError("no such tile");
    }

    private Map<String, Object> ok(String tool, Map<String, Object> arguments) throws IOException {
        McpSchema.CallToolResult result = tools().call(tool, arguments);
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        assertFalse(result.isError(), text);
        System.out.println(tool + " " + arguments + " -> " + text);
        return json.readValue(text, new TypeRef<Map<String, Object>>() {
        });
    }

    private String refused(Map<String, Object> arguments) {
        McpSchema.CallToolResult result = tools().call("level_open_box", arguments);
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        assertTrue(result.isError(), text);
        System.out.println(arguments + " refused: " + text);
        return text;
    }

    private static Map<String, Object> listed(Map<String, Object> answer, EntityId box) {
        return LevelMapContract.<List<Map<String, Object>>>get(answer, "boxes").stream()
                .filter(b -> ((Number) b.get("id")).longValue() == box.getId()).findFirst().orElse(null);
    }
}
