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
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * The wake on attack of level_wait, level_summary and the filters of level_creatures, the same for the headless world
 * and the running game (see the subclasses), on level 1 of the user's Dungeon Keeper II files. Most attackers are plain
 * entities with an attack target, so that the creature AI leaves them alone; the waits and looks are one tick long.
 */
abstract class SituationContract extends AttacksContract {

    /** level_wait of one tick, the headless world has it in its tools only through the game surface */
    private Map<String, Object> waitOne(Object... more) {
        List<Object> arguments = new ArrayList<>(List.of("ticks", 1));
        arguments.addAll(List.of(more));
        return ok("level_wait", arguments.toArray());
    }

    private String reason(Object... more) {
        return (String) waitOne(more).get("reason");
    }

    private IMapController map() {
        return game().getGameWorldController().getMapController();
    }

    private IMapTileController tile(Point p) {
        return map().getMapData().getTile(p);
    }

    /** A free floor tile of the keeper that is at least {@code far} tiles from the heart, or as far as there is */
    private Point ownFloor(int far) {
        Point heart = tileOf(heart());
        Point best = null;
        for (int y = 0; y < map().getMapData().getHeight(); y++) {
            for (int x = 0; x < map().getMapData().getWidth(); x++) {
                Point p = new Point(x, y);
                if (tile(p).getOwnerId() == KEEPER && !map().isSolid(p) && map().getRoomControllerByCoordinates(p) == null) {
                    if (Vigil.distance(p, heart) >= far) {
                        return p;
                    }
                    if (best == null || Vigil.distance(p, heart) > Vigil.distance(best, heart)) {
                        best = p;
                    }
                }
            }
        }
        return best;
    }

    private EntityId enemy(EntityId target) {
        return attacker(target);
    }

    /** A door of the keeper, only as far as the reading of attacks goes */
    private EntityId door(Point p) {
        EntityId door = entities().createEntity();
        entities().setComponents(door, new Owner(KEEPER, KEEPER), new Position(0, WorldUtils.pointToVector3f(p.x, p.y)),
                new DoorComponent((short) 1, false, false), new Health(77, 90));
        return door;
    }

    private Creature type(String name) {
        return level().getCreatureList().stream().filter(c -> c.getName().equals(name)).findFirst().orElseThrow();
    }

    private EntityId spawn(String name, short owner, Point p) {
        return game().getGameWorldController().getCreaturesController().spawnCreature(type(name).getCreatureId(), owner, 2,
                new Vector2f(p.x, p.y), ICreaturesController.SpawnType.PLACE);
    }

    private void calm() {
        for (EntityId id : entities().findEntities(null, AttackTarget.class)) {
            entities().removeComponent(id, AttackTarget.class);
        }
    }

    // ------------------------------------------------------------ wake
    @Test
    void anAttackOnTheHeartWakesOnceAndTellsWhatIsNeeded() {
        assertEquals("ticks", reason(), "nothing attacks yet");
        EntityId heart = heart();
        setHealth(heart, 700);
        enemy(heart);

        Map<String, Object> woken = waitOne();
        assertEquals("attack", woken.get("reason"), woken::toString);
        Map<String, Object> attack = get(woken, "attack");
        assertEquals("new fight", attack.get("why"));
        assertEquals(List.of(tileOf(heart).x, tileOf(heart).y), attack.get("where"));
        assertEquals("heart", get(((List<?>) attack.get("attacked")).get(0), "what"));
        assertTrue(((String) attack.get("heart")).startsWith("70"), attack::toString);
        assertEquals("ticks", reason(), "the same fight does not wake again");
        enemy(heart);
        assertEquals("ticks", reason(), "one more attacker of the same kind is no news");
    }

    @Test
    void theHeartWakesAgainWhenItLostAnotherQuarter() {
        EntityId heart = heart();
        enemy(heart);
        assertEquals("attack", reason());
        setHealth(heart, entities().getComponent(heart, Health.class).maxHealth / 2);
        Map<String, Object> woken = waitOne();
        assertEquals("attack", woken.get("reason"));
        assertEquals("the heart lost another quarter", get(woken.get("attack"), "why"));
    }

    @Test
    void theHeartLosingHealthWithoutAKnownAttackerWakes() {
        waitOne();
        setHealth(heart(), 500);
        assertEquals("attack", reason());
    }

    @Test
    void anAttackOnACreatureADoorOrARoomWakes() {
        Point floor = ownFloor(0);
        EntityId imp = spawn("Imp", KEEPER, floor);
        run(2);
        EntityId attacker = enemy(imp);
        Map<String, Object> woken = waitOne();
        assertEquals("attack", woken.get("reason"), woken::toString);
        assertEquals("creature Imp", get(((List<?>) get(woken.get("attack"), "attacked")).get(0), "what"));
    }

    @Test
    void anAttackOnADoorWakes() {
        EntityId door = door(ownFloor(0));
        enemy(door);
        Map<String, Object> woken = waitOne();
        assertEquals("attack", woken.get("reason"), woken::toString);
        assertEquals("door", get(((List<?>) get(woken.get("attack"), "attacked")).get(0), "what"));
    }

    @Test
    void aRoomTakenByAnEnemyWakes() {
        assertEquals("ticks", reason(), "nothing attacks yet");
        IRoomController room = map().getRoomControllers().stream()
                .filter(r -> tile(r.getRoomInstance().getCoordinates().iterator().next()).getOwnerId() == KEEPER)
                .findFirst().orElseThrow();
        Point p = room.getRoomInstance().getCoordinates().iterator().next();
        tile(p).setOwnerId(DWARVES);
        Map<String, Object> woken = waitOne();
        assertEquals("attack", woken.get("reason"), woken::toString);
        assertTrue(((String) get(((List<?>) get(woken.get("attack"), "attacked")).get(0), "what")).startsWith("room "), woken::toString);
    }

    @Test
    void anEnemyFighterOnOurLandWakesAndItsSideIsCounted() {
        spawn("Dwarf", DWARVES, ownFloor(0));
        Map<String, Object> woken = waitOne();
        assertEquals("attack", woken.get("reason"), woken::toString);
        List<Map<String, Object>> attackers = get(woken.get("attack"), "attackers");
        assertEquals("Dwarf", attackers.get(0).get("type"));
        assertEquals((int) DWARVES, ((Number) attackers.get(0).get("owner")).intValue());
    }

    @Test
    void aFightOnTheEnemysLandDoesNotWake() {
        Point floor = ownFloor(0);
        // No tick in between: the imp would walk off, maybe into the Heart's room
        EntityId imp = spawn("Imp", KEEPER, floor);
        Point at = tileOf(imp);
        tile(at).setOwnerId(DWARVES);
        enemy(imp);
        Map<String, Object> waited = waitOne();
        assertEquals("ticks", waited.get("reason"), waited::toString);
        assertNull(waited.get("attack"));
    }

    @Test
    void theWakeCanBeSwitchedOff() {
        enemy(heart());
        assertEquals("ticks", reason("wakeOnAttack", false));
        assertEquals("attack", reason(), "it was not told, so the next wait wakes");
    }

    /** A walkable tile far from the Heart that is given to the keeper: level 1 has no own floor that far */
    private Point farFloor() {
        Point heart = tileOf(heart());
        for (int y = 1; y < map().getMapData().getHeight() - 1; y++) {
            for (int x = 1; x < map().getMapData().getWidth() - 1; x++) {
                Point p = new Point(x, y);
                if (!map().isSolid(p) && map().getRoomControllerByCoordinates(p) == null
                        && Vigil.distance(p, heart) > 2 * Vigil.PLACE_RADIUS) {
                    tile(p).setOwnerId(KEEPER);
                    return p;
                }
            }
        }
        throw new AssertionError("level 1 has no floor far from the Heart");
    }

    @Test
    void anAttackAtAnotherPlaceWakesAgain() {
        Point far = farFloor();
        enemy(heart());
        assertEquals("attack", reason());
        enemy(door(far));
        Map<String, Object> woken = waitOne();
        assertEquals("attack", woken.get("reason"), woken::toString);
        assertEquals("new place", get(woken.get("attack"), "why"));
    }

    @Test
    void afterAQuietTimeTheNextAttackWakesAgain() {
        EntityId door = door(ownFloor(0));
        enemy(door);
        assertEquals("attack", reason());
        calm();
        run((int) ((Vigil.QUIET_SECONDS + Vigil.HOLD_SECONDS + 2) * level().getGameLevel().getTicksPerSec()));
        assertEquals("ticks", reason());
        enemy(door);
        assertEquals("attack", reason());
    }

    // ------------------------------------------------------------ summary
    @Test
    void theSummaryTellsTheSituationShortly() {
        Point floor = ownFloor(0);
        spawn("Goblin", KEEPER, floor);
        run(2);
        Map<String, Object> status = ok("level_status");
        Map<String, Object> player = ((List<Map<String, Object>>) status.get("players")).stream()
                .filter(p -> ((Number) p.get("id")).intValue() == KEEPER).findFirst().orElseThrow();
        Map<String, Object> summary = ok("level_summary");

        assertEquals(player.get("gold"), summary.get("gold"));
        assertEquals(player.get("mana"), summary.get("mana"));
        assertEquals(status.get("heartHealth") + "/" + status.get("heartMaxHealth"), summary.get("heart"));
        Map<String, Object> goblin = get(summary.get("creatures"), "Goblin");
        assertEquals(1, num(goblin, "n"));
        assertEquals("2x1", goblin.get("levels"));
        assertNotNull(get(summary.get("imps"), "Imp"));
        assertNotNull(summary.get("rooms"));
        Map<String, Object> ours = get(summary.get("strength"), "ourFighters");
        assertEquals(1, num(ours, "n"));
        assertTrue(num(ours, "health") > 0 && num(ours, "meleeDamage") > 0, ours::toString);
        assertEquals(2, num(ours, "levels"));
        assertNull(summary.get("attack"));
        assertNull(summary.get("result"));
    }

    @Test
    void theSummaryStaysSmallOnARealLevel() throws Exception {
        for (int i = 0; i < 6; i++) {
            spawn(i % 2 == 0 ? "Goblin" : "Warlock", KEEPER, ownFloor(i));
        }
        run(40);
        String text = json.writeValueAsString(ok("level_summary"));
        System.out.println("level_summary, " + text.length() + " characters: " + text);
        assertTrue(text.length() < 1800, () -> text.length() + " characters: " + text);
    }

    @Test
    void theSummaryShowsNoEnemyInTheFog() {
        Map<String, Object> before = ok("level_summary");
        Point dark = null;
        Vigil vigil = new Vigil(new FogProbe().source());
        for (int y = 1; y < map().getMapData().getHeight() - 1 && dark == null; y++) {
            for (int x = 1; x < map().getMapData().getWidth() - 1 && dark == null; x++) {
                Point p = new Point(x, y);
                if (!map().isSolid(p) && !vigil.sees(p) && Vigil.distance(p, tileOf(heart())) > 15) {
                    dark = p;
                }
            }
        }
        org.junit.jupiter.api.Assumptions.assumeTrue(dark != null, "level 1 has no unexplored floor");
        spawn("Dwarf", DWARVES, dark);
        Map<String, Object> summary = ok("level_summary");

        assertEquals(before.get("enemies"), summary.get("enemies"));
        assertEquals(knownEnemies(before), knownEnemies(summary));
        // The reading tools are no screen: level_creatures lists it, as before
        assertTrue(((List<Map<String, Object>>) ok("level_creatures", "owner", (int) DWARVES).get("creatures")).size() > 0);
    }

    private Object knownEnemies(Map<String, Object> summary) {
        Map<String, Object> strength = get(summary, "strength");
        return strength == null ? null : strength.get("knownEnemies");
    }

    /** The game read directly, for a second look through the fog that does not change the tools' own */
    private final class FogProbe {

        WorldSource source() {
            return (WorldSource) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{WorldSource.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "entityData" -> entities();
                        case "level" -> level();
                        case "map" -> map();
                        case "width" -> map().getMapData().getWidth();
                        case "height" -> map().getMapData().getHeight();
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
        }
    }

    @Test
    void theSummaryShowsAnEnemyOnOurLandAndTheAttackWhichThenWakesNoMore() {
        EntityId dwarf = spawn("Dwarf", DWARVES, ownFloor(0));
        // Without its AI: in the tick of the wait it may pick the Heart next to it, which is news and rightly wakes
        entities().removeComponent(dwarf, CreatureAi.class);
        Map<String, Object> summary = ok("level_summary");
        assertNotNull(get(summary.get("enemies"), "near"), summary::toString);
        assertNotNull(summary.get("attack"), summary::toString);
        assertEquals("ticks", reason(), "what the summary told wakes no wait");
    }

    // ------------------------------------------------------------ satisfaction
    private EntityId goblinInMood(int noFood, int noWork, int noPay) {
        EntityId goblin = spawn("Goblin", KEEPER, ownFloor(0));
        entities().setComponent(goblin, new CreatureMood(0, noFood, 0, noWork, noPay, 0));
        return goblin;
    }

    private Map<String, Object> listed(EntityId id, Object... filters) {
        return creatures(filters).stream().filter(c -> ((Number) c.get("id")).longValue() == id.getId()).findFirst().orElse(null);
    }

    @Test
    void theSatisfactionTellsTheStateAndItsReasons() {
        // A Goblin is unhappy at 16383 anger and angry over twice that
        EntityId content = goblinInMood(100, 0, 0);
        EntityId close = goblinInMood(0, 10000, 0);
        EntityId unhappy = goblinInMood(20000, 0, 25000);
        EntityId angry = goblinInMood(40000, 0, 0);
        spawn("Dwarf", DWARVES, ownFloor(0));

        Map<String, Object> moods = get(ok("level_summary"), "satisfaction");
        assertEquals(java.util.Set.of("angry", "unhappy", "close"), moods.keySet(), moods::toString);
        assertEquals("{n=1, hunger=1}", String.valueOf(moods.get("angry")));
        assertEquals("{n=1, pay=1, hunger=1}", String.valueOf(moods.get("unhappy")));
        assertEquals("{n=1, work=1}", String.valueOf(moods.get("close")));

        assertEquals("unhappy", listed(unhappy).get("satisfaction"));
        assertEquals("{pay=152, hunger=122}", String.valueOf(listed(unhappy).get("anger")), "the biggest first");
        assertEquals("normal", listed(close).get("satisfaction"));
        assertEquals("{work=61}", String.valueOf(listed(close).get("anger")));
        assertEquals("normal", listed(content).get("satisfaction"));
        assertNull(listed(content).get("anger"));
        for (Map<String, Object> enemy : creatures("owner", (int) DWARVES)) {
            assertNull(enemy.get("satisfaction"), "only our own creatures");
        }

        assertNotNull(listed(angry, "state", "angry"));
        assertNull(listed(unhappy, "state", "angry"));
        assertNotNull(listed(angry, "state", "unhappy"), "unhappy takes in the angry, as before");
        assertNotNull(listed(close, "state", "close"));
        assertNull(listed(unhappy, "state", "close"));
        assertNull(listed(content, "state", "close"));

        assertEquals("angry", listed(angry, "short", true).get("satisfaction"));
        assertEquals("{work=61}", String.valueOf(listed(close, "short", true).get("anger")));
        assertFalse(listed(content, "short", true).containsKey("satisfaction"), "the short form stays short");
    }

    @Test
    void aContentArmyAddsNothingToTheSummary() {
        goblinInMood(100, 0, 0);
        assertNull(ok("level_summary").get("satisfaction"));
    }

    // ------------------------------------------------------------ filters
    private List<Map<String, Object>> creatures(Object... filters) {
        return get(ok("level_creatures", filters), "creatures");
    }

    @Test
    void theCreaturesCanBeFiltered() {
        Point floor = ownFloor(0);
        EntityId goblin = spawn("Goblin", KEEPER, floor);
        run(2);
        int all = creatures().size();

        List<Map<String, Object>> goblins = creatures("type", "goblin", "owner", (int) KEEPER);
        assertEquals(List.of(goblin.getId()), goblins.stream().map(c -> ((Number) c.get("id")).longValue()).toList());
        Point at = tileOf(goblin);
        assertTrue(creatures("x1", at.x, "y1", at.y, "x2", at.x, "y2", at.y).size() >= 1);
        assertEquals(0, creatures("x1", 0, "y1", 0, "x2", 0, "y2", 0).size());
        assertTrue(creatures("idle", true).size() <= all);
        String state = (String) goblins.get(0).get("state");
        assertTrue(creatures("state", state.toLowerCase()).size() >= 1, state);
        assertEquals(0, creatures("state", "captive").size());

        Map<String, Object> brief = creatures("type", "Goblin", "short", true).get(0);
        assertEquals(java.util.Set.of("id", "type", "owner", "tile", "level", "state", "health"), brief.keySet());
        assertTrue(((String) brief.get("health")).contains("/"));
        // The default answer is as it was
        assertTrue(creatures("type", "Goblin").get(0).containsKey("maxHealth"));
        assertFalse(creatures("type", "Goblin").get(0).containsKey("short"));
    }
}
