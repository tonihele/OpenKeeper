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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.trigger.player.PlayerTriggerLogicController;
import toniarts.openkeeper.tools.convert.map.TriggerAction.ActionType;
import toniarts.openkeeper.tools.convert.map.TriggerFixtures;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.ComparisonType;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.TargetType;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_ROOM;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_TERRAIN;

/**
 * A keeper's level script in the test world: it watches the real rooms and the real gold of the keeper while the
 * keeper builds.
 */
class KeeperScriptWorldTest {

    private static final int SECOND_TREASURY_FLAG = 5;
    private static final int SPENT_GOLD_FLAG = 6;

    private WorldHarness w;
    private PlayerTriggerLogicController scripts;

    /** A two tile treasury with the dungeon heart, 1500 gold, and a script with two conditions */
    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.fill(1, 1, 2, 1, TREASURY_TERRAIN, KEEPER);
        w.keepers.get(KEEPER).setDungeonHeartLocation(new Point(1, 1));
        w.playersById.put(KEEPER, TriggerFixtures.withTrigger(WorldFixtures.player(KEEPER, 1500), 1));

        // Two treasuries: flag 5 = 1. Less than 1500 gold: flag 6 = 1
        w.triggers.put(1, TriggerFixtures.condition(1, TargetType.PLAYER_ROOMS, ComparisonType.GREATER_OR_EQUAL_TO, -1, 2, 255,
                "roomId", TREASURY_ROOM, "flag", (short) 1, "value", 2));
        w.triggers.put(-1, TriggerFixtures.action(-1, ActionType.FLAG, 0,
                "flagId", (short) SECOND_TREASURY_FLAG, "flag", (short) 0x0A, "value", 1));
        w.triggers.put(2, TriggerFixtures.condition(2, TargetType.PLAYER_GOLD, ComparisonType.LESS_THAN, -2, 0, 255,
                "flag", (short) 1, "value", 1500));
        w.triggers.put(-2, TriggerFixtures.action(-2, ActionType.FLAG, 0,
                "flagId", (short) SPENT_GOLD_FLAG, "flag", (short) 0x0A, "value", 1));

        GameWorldController world = w.start();
        scripts = new PlayerTriggerLogicController(w.gameController, w.levelInfo, () -> w.time[0], world.getMapController(),
                null, null);
    }

    private void ticks(int count) {
        for (int i = 0; i < count; i++) {
            w.time[0] += 0.1;
            scripts.processTick(0.1f);
        }
    }

    private int flag(int id) {
        return w.flags.getOrDefault(id, 0);
    }

    @Test
    void theScriptReactsToWhatTheKeeperBuilds() {
        ticks(6);
        assertEquals(0, flag(SECOND_TREASURY_FLAG), "one treasury");
        assertEquals(0, flag(SPENT_GOLD_FLAG), "the gold is untouched");

        w.build(4, 4, 5, 5, KEEPER, TREASURY_ROOM);
        ticks(6);

        assertEquals(1, flag(SECOND_TREASURY_FLAG));
        assertEquals(1, flag(SPENT_GOLD_FLAG));
        assertEquals(1100, w.keepers.get(KEEPER).getGold());
    }
}
