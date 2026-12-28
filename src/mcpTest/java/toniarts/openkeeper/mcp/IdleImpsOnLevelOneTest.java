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

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.EventLog;

/**
 * Level 1 with the tags of a live check (the tiles 12..16, 20..23 and the gold at 14,24), ticked at the
 * plain tick of the level (no substeps, like the game at 5x speed). It needs the Dungeon Keeper II files and is
 * skipped without them, nothing of the game data is part of the repository.
 */
@ExtendWith(Dk2SettingGuard.class)
class IdleImpsOnLevelOneTest {

    @Test
    void impsTakeTheOpenDiggingInsteadOfStandingIdle() {
        try (GameFixture game = GameFixture.level1(true, 1)) {
            EventLog log = RunningGameSource.newLog(game.loop, EventLog.Texts.load(null, null));
            game.session.addGameSessionListener(McpBridgeState.listener(log));
            RunningGameSource source = new RunningGameSource(game.loop, log, game.session, (latch, millis) -> game.ticks.pump(latch, 4));
            WorldTools tools = WorldTools.forGame(McpWorldServer.jsonMapper(), () -> source);
            game.ticks.tick(8);
            tools.call("level_tag_tiles", Map.<String, Object>of("x1", 12, "y1", 20, "x2", 16, "y2", 23));
            tools.call("level_tag_tiles", Map.<String, Object>of("x1", 14, "y1", 24, "x2", 14, "y2", 24));

            // From 8 to 38 s of game time (4 ticks a second) there are over twenty tiles to dig, and no imp may
            // go for 20 s on end without a task
            EntityData data = game.loop.getServerEntityData();
            Map<EntityId, Integer> idleSince = new HashMap<>();
            int workers = 0;
            for (int tick = 8; tick < 152; tick++) {
                game.ticks.tick();
                final int now = tick;
                workers = 0;
                for (EntityId id : data.findEntities(null, CreatureComponent.class, Position.class)) {
                    CreatureComponent creature = data.getComponent(id, CreatureComponent.class);
                    Owner owner = data.getComponent(id, Owner.class);
                    if (creature.worker && owner != null && owner.ownerId == 3) {
                        workers++;
                        if (data.getComponent(id, TaskComponent.class) != null) {
                            idleSince.remove(id);
                        } else {
                            int since = idleSince.computeIfAbsent(id, k -> now);
                            assertTrue(tick - since < 80, "imp " + id.getId() + " has had no task for " + (tick - since) / 4
                                    + " s while tiles are tagged");
                        }
                    }
                }
            }
            assertTrue(workers >= 4, "the keeper has its four imps");
        }
    }
}
