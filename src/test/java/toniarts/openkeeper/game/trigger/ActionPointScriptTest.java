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
package toniarts.openkeeper.game.trigger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.data.ActionPoint;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.trigger.actionpoint.ActionPointTriggerControl;
import toniarts.openkeeper.tools.convert.map.APTagAllOfTriggerFixtures;
import toniarts.openkeeper.tools.convert.map.ActionPointFixtures;
import toniarts.openkeeper.tools.convert.map.TriggerFixtures;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.ComparisonType;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.TargetType;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.trigger.TriggerControlTest.condition;

/**
 * The script of an action point: conditions about the tiles inside the action point, who owns them, what
 * they are, who tagged them and who stands on them.
 */
class ActionPointScriptTest {

    private static final short ME = 3;
    private static final short RIVAL = 4;

    private ScriptKit kit;
    /** The action point covers x 2..3, y 5..6 */
    private final ActionPoint ap = new ActionPoint(ActionPointFixtures.actionPoint(1, 2, 5, 3, 6));
    private final Map<Point, short[]> tiles = new HashMap<>(); // owner, terrain, tagged by ME (1/0)
    private final Map<Point, List<ICreatureController>> standing = new HashMap<>();
    private TriggerControl script;

    @BeforeEach
    void setUp() {
        kit = new ScriptKit();
        kit.add(TriggerFixtures.condition(1, TargetType.FLAG, ComparisonType.NONE, 0, 0, 0));
        for (Point p : ap.getPoints()) {
            tiles.put(p, new short[]{ME, 7, 1});
        }
        IMapDataInformation<IMapTileInformation> map = ScriptKit.stub(IMapDataInformation.class, (m, a) -> {
            if (m.getName().equals("getWidth") || m.getName().equals("getHeight")) {
                return 10;
            }
            if (m.getName().equals("getTile") && a.length == 2) {
                short[] tile = tiles.get(new Point((Integer) a[0], (Integer) a[1]));
                return ScriptKit.stub(IMapTileInformation.class, (tm, ta) -> switch (tm.getName()) {
                    case "getOwnerId" -> tile[0];
                    case "getTerrainId" -> tile[1];
                    case "isSelected" -> tile[2] == 1 && (Short) ta[0] == ME;
                    default -> ScriptKit.NOTHING;
                });
            }
            return ScriptKit.NOTHING;
        });
        kit.answers.put("getMapData", a -> map);
        IEntityPositionLookup lookup = ScriptKit.stub(IEntityPositionLookup.class, (m, a) -> {
            if (m.getName().equals("getEntityTypesInLocation") && a.length == 3) {
                Class<?> wanted = (Class<?>) a[2];
                return standing.getOrDefault(new Point((Integer) a[0], (Integer) a[1]), List.of()).stream()
                        .filter(wanted::isInstance).toList();
            }
            return ScriptKit.NOTHING;
        });
        script = new ActionPointTriggerControl(kit.game, kit.level, kit.timer, kit.map, kit.creaturesController, 1, ap, lookup);
    }

    private boolean active(TargetType type, ComparisonType comparison, Object... userData) {
        return script.isActive(condition(type, comparison, userData));
    }

    @Test
    void claimPartOf() {
        tiles.get(new Point(2, 5))[0] = RIVAL;

        assertTrue(active(TargetType.AP_CLAIM_PART_OF, ComparisonType.EQUAL_TO, "playerId", ME, "value", 3));
        assertTrue(active(TargetType.AP_CLAIM_PART_OF, ComparisonType.EQUAL_TO, "playerId", RIVAL, "value", 1));
        assertFalse(active(TargetType.AP_CLAIM_PART_OF, ComparisonType.GREATER_THAN, "playerId", ME, "value", 3));
        assertFalse(active(TargetType.AP_CLAIM_PART_OF, ComparisonType.NONE, "playerId", ME, "value", 3));
    }

    @Test
    void claimAllOf() {
        assertTrue(active(TargetType.AP_CLAIM_ALL_OF, ComparisonType.NONE, "playerId", ME));
        tiles.get(new Point(3, 6))[0] = RIVAL;
        assertFalse(active(TargetType.AP_CLAIM_ALL_OF, ComparisonType.NONE, "playerId", ME));
    }

    @Test
    void slabTypesOfAPlayerOrOfAnyone() {
        tiles.get(new Point(2, 5))[0] = RIVAL;
        tiles.get(new Point(2, 6))[1] = 8;

        assertTrue(active(TargetType.AP_SLAB_TYPES, ComparisonType.EQUAL_TO, "playerId", ME, "terrainId", (short) 7, "value", 2));
        assertTrue(active(TargetType.AP_SLAB_TYPES, ComparisonType.EQUAL_TO, "playerId", (short) 0, "terrainId", (short) 7, "value", 3));
        assertTrue(active(TargetType.AP_SLAB_TYPES, ComparisonType.EQUAL_TO, "playerId", (short) 0, "terrainId", (short) 8, "value", 1));
    }

    @Test
    void tagPartAndAllOf() {
        // DK II compares the tagged tiles with the taggable ones (#1157), every tile here can be tagged
        kit.answers.put("getTerrain", a -> APTagAllOfTriggerFixtures.terrain(true));
        assertTrue(active(TargetType.AP_TAG_ALL_OF, ComparisonType.NONE, "playerId", ME));
        assertTrue(active(TargetType.AP_TAG_PART_OF, ComparisonType.EQUAL_TO, "playerId", ME, "value", 4));

        tiles.get(new Point(3, 5))[2] = 0;
        assertFalse(active(TargetType.AP_TAG_ALL_OF, ComparisonType.NONE, "playerId", ME));
        assertTrue(active(TargetType.AP_TAG_PART_OF, ComparisonType.EQUAL_TO, "playerId", ME, "value", 3));
        assertTrue(active(TargetType.AP_TAG_PART_OF, ComparisonType.EQUAL_TO, "playerId", RIVAL, "value", 0));
    }

    private void twoOfMyTrollsAndARivalTroll() {
        standing.put(new Point(2, 5), List.of(creature(ME, 5), creature(RIVAL, 5)));
        standing.put(new Point(3, 6), new ArrayList<>(List.of(creature(ME, 5), creature(ME, 6))));
    }

    private static ICreatureController creature(short owner, int creatureId) {
        return ScriptKit.stub(ICreatureController.class, (m, a) -> switch (m.getName()) {
            case "getOwnerId" -> owner;
            case "getCreature" -> WorldFixtures.creature((short) creatureId);
            default -> ScriptKit.NOTHING;
        });
    }

    @Test
    void congregationWithoutAComparisonIsNeverMet() {
        twoOfMyTrollsAndARivalTroll();

        assertFalse(active(TargetType.AP_CONGREGATE_IN, ComparisonType.NONE,
                "playerId", (short) 0, "targetId", (short) 0, "value", 0, "targetType", (short) 3));
    }

    @ParameterizedTest
    @ValueSource(shorts = {3, 6, 9})
    void possessedCreatureEnteringIsNotFollowedYet(short targetType) {
        assertFalse(active(TargetType.AP_POSESSED_CREATURE_ENTERS, ComparisonType.GREATER_OR_EQUAL_TO,
                "playerId", ME, "targetId", (short) 5, "value", 0, "targetType", targetType));
    }

    @Test
    void levelConditionsStillWork() {
        kit.flags.put(2, 1);
        assertTrue(active(TargetType.FLAG, ComparisonType.EQUAL_TO, "targetId", (short) 2, "flag", (short) 1, "value", 1));
    }
}
