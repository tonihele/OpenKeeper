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
package toniarts.openkeeper.game.controller;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.CLAIMED;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.NEUTRAL;
import static toniarts.openkeeper.game.controller.WorldHarness.RIVAL;
import static toniarts.openkeeper.game.controller.WorldHarness.WALL;

/**
 * Digging, mining and damaging the land
 */
class MapControllerDamageWorldTest {

    private static final short DIRT = 15;
    private static final short GOLD_SEAM = 16;
    private static final short GEMS = 17;
    private static final short ENEMY_FLOOR = 18;
    private static final short ENEMY_WALL = 19;

    private WorldHarness w;
    private MapController map;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.terrains.put(DIRT, WorldFixtures.terrain(DIRT, CLAIMED, 100, 0, TerrainFlag.SOLID, TerrainFlag.TAGGABLE));
        w.terrains.put(GOLD_SEAM, WorldFixtures.terrain(GOLD_SEAM, CLAIMED, 100, 1000, TerrainFlag.SOLID, TerrainFlag.TAGGABLE));
        w.terrains.put(GEMS, WorldFixtures.terrain(GEMS, GEMS, 100, 1000, TerrainFlag.SOLID, TerrainFlag.TAGGABLE, TerrainFlag.IMPENETRABLE));
        w.settings.put(MiscType.DIG_ROCK_HEALTH, VariableFixtures.miscVariable(MiscType.DIG_ROCK_HEALTH, -160));
        w.settings.put(MiscType.MINE_GOLD_HEALTH, VariableFixtures.miscVariable(MiscType.MINE_GOLD_HEALTH, -80));
        w.settings.put(MiscType.DIG_ENEMY_WALL_HEALTH, VariableFixtures.miscVariable(MiscType.DIG_ENEMY_WALL_HEALTH, -400));
        w.settings.put(MiscType.DIG_OWN_WALL_HEALTH, VariableFixtures.miscVariable(MiscType.DIG_OWN_WALL_HEALTH, -400));
        w.settings.put(MiscType.ATTACK_TILE_HEALTH, VariableFixtures.miscVariable(MiscType.ATTACK_TILE_HEALTH, -400));
        w.settings.put(MiscType.GOLD_MINED_FROM_GEMS, VariableFixtures.miscVariable(MiscType.GOLD_MINED_FROM_GEMS, 25));
        w.terrains.put(ENEMY_FLOOR, WorldFixtures.terrain(ENEMY_FLOOR, ENEMY_FLOOR, 500, 0, TerrainFlag.OWNABLE));
        w.terrains.put(ENEMY_WALL, WorldFixtures.terrain(ENEMY_WALL, CLAIMED, 900, 0, TerrainFlag.SOLID, TerrainFlag.OWNABLE, TerrainFlag.TAGGABLE));
        w.fill(7, 1, 7, 1, DIRT, NEUTRAL);
        w.fill(7, 2, 7, 2, GOLD_SEAM, NEUTRAL);
        w.fill(7, 3, 7, 3, GEMS, NEUTRAL);
        w.fill(1, 7, 1, 7, ENEMY_WALL, RIVAL);
        w.fill(2, 7, 2, 7, ENEMY_FLOOR, RIVAL);
        map = (MapController) w.start().getMapController();
    }

    @Test
    void digSwingsWearTheDirtDownUntilItIsGone() {
        Point dirt = new Point(7, 1);
        w.events.clear();

        int gold = 0;
        for (int swing = 0; swing < 10 && w.tile(7, 1).getTerrainId() == DIRT; swing++) {
            gold += map.damageTile(dirt, KEEPER, null);
        }

        assertEquals(CLAIMED, w.tile(7, 1).getTerrainId());
        assertEquals(0, gold, "Dirt holds no gold");
        assertTrue(w.events.stream().anyMatch(e -> e.length > 1 && e[1] == GameEventType.TERRAIN_DESTROYED));
    }

    @Test
    void miningReleasesTheGoldOfTheSeamInProportionAndExactly() {
        Point seam = new Point(7, 2);

        int total = 0;
        for (int swing = 0; swing < 50 && w.tile(7, 2).getTerrainId() == GOLD_SEAM; swing++) {
            total += map.damageTile(seam, KEEPER, null);
        }

        assertEquals(1000, total);
        assertEquals(CLAIMED, w.tile(7, 2).getTerrainId());
    }

    @Test
    void gemsNeverRunOutAndAlwaysGiveTheSameSmallAmount() {
        Point gems = new Point(7, 3);

        for (int swing = 0; swing < 5; swing++) {
            assertEquals(25, map.damageTile(gems, KEEPER, null));
        }
        assertEquals(GEMS, w.tile(7, 3).getTerrainId());
    }

    @Test
    void digsThatBreakThroughAnEnemyWallTellBothSides() {
        Point wall = new Point(1, 7);
        w.tile(1, 7).setHealth(1);

        map.damageTile(wall, KEEPER, null);

        assertEquals(List.of(KEEPER), w.enemyBreaches);
        assertEquals(CLAIMED, w.tile(1, 7).getTerrainId());
    }

    @Test
    void enemyFloorIsAttackedEveryTick() {
        Point floor = new Point(2, 7);
        int before = w.tile(2, 7).getHealth();

        map.damageTile(floor, KEEPER, null);

        assertTrue(w.tile(2, 7).getHealth() < before, "Health " + w.tile(2, 7).getHealth() + " of " + before);
    }

    @Test
    void ownFloorCanNotBeDamagedAndMissingTilesAreReported() {
        assertThrows(UnsupportedOperationException.class, () -> map.damageTile(new Point(4, 4), KEEPER, null));
        assertThrows(IllegalArgumentException.class, () -> map.damageTile(new Point(-4, 40), KEEPER, null));
    }

    @Test
    void terrainDamageFromElsewhereDestroysTheTileWhenItsHealthRunsOut() {
        map.applyTerrainDamage(new Point(7, 1), 40);
        assertEquals(DIRT, w.tile(7, 1).getTerrainId());

        map.applyTerrainDamage(new Point(7, 1), 1000);
        assertEquals(CLAIMED, w.tile(7, 1).getTerrainId());

        // No such tile, nothing happens
        map.applyTerrainDamage(new Point(-1, -1), 5);
    }
}
