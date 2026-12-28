/*
 * Copyright (C) 2026 OpenKeeper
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
package toniarts.openkeeper.game.state;

import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.filter.FieldFilter;
import java.util.HashMap;
import java.util.Map;
import java.util.random.RandomGenerator;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.SummonedReaper;
import toniarts.openkeeper.game.sound.GlobalType;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

/** The winning keeper's Horned Reapers can call out during the end sequence. */
final class ReaperVictorySounds implements AutoCloseable {

    private final IKwdFile level;
    private final EntitySet creatures;
    private final Map<EntityId, Integer> voices = new HashMap<>();
    private double ticks;

    ReaperVictorySounds(EntityData entityData, IKwdFile level, short keeperId) {
        this.level = level;
        creatures = entityData.getEntities(new FieldFilter<>(Owner.class, "ownerId", keeperId),
                Owner.class, CreatureComponent.class, Health.class, Position.class);
    }

    void update(float tpf, EntitySet reapers, RandomGenerator random) {
        ticks += tpf * level.getGameLevel().getTicksPerSec();
        int elapsed = (int) ticks;
        if (elapsed == 0) {
            return;
        }
        ticks -= elapsed;
        if (creatures.applyChanges()) {
            for (Entity removed : creatures.getRemovedEntities()) {
                stop(removed.getId());
            }
        }
        for (Entity entity : creatures) {
            EntityId id = entity.getId();
            Creature creature = level.getCreature(entity.get(CreatureComponent.class).creatureId);
            if (creature == null || !creature.getFlags().contains(Creature.CreatureFlag.IS_HORNY)) {
                stop(id);
                continue;
            }
            Entity summoned = reapers.getEntity(id);
            if (entity.get(Health.class).health <= 0 || (summoned != null && !canReact(summoned.get(SummonedReaper.class)))) {
                stop(id);
                continue;
            }
            if (SoundManager.isPlaying(voices.getOrDefault(id, SoundEngine.NO_HANDLE))) {
                continue;
            }
            int event = selectEvent(elapsed, random);
            if (event != 0) {
                int handle = ThingSounds.play(creature.getSoundCategory(), event, entity.get(Position.class).position);
                if (handle != SoundEngine.NO_HANDLE) {
                    voices.put(id, handle);
                }
            }
        }
    }

    static boolean canReact(SummonedReaper reaper) {
        // DK II skips state 0xE9 (0x488EEE), the Portal Gem hold (0x4744F0).
        // The dispatcher at 0x477290 reads 0x6DA8B0 + 25 * state. The walk is 0xEA.
        return !reaper.isLeaving() && !reaper.complete
                && reaper.gemTime == SummonedReaper.NOT_YET;
    }

    static int selectEvent(int elapsed, RandomGenerator random) {
        // One roll per game tick (0x488F11). Only the first call can start in a frame.
        for (int i = 0; i < elapsed; i++) {
            switch (random.nextInt(20)) {
                case 0 -> { return ThingSounds.CREATURE_ANGRY; }
                case 10 -> { return GlobalType.CREATURE_CHARGE.getId(); }
            }
        }
        return 0;
    }

    private void stop(EntityId id) {
        Integer handle = voices.remove(id);
        if (handle != null) {
            SoundManager.stopSound(handle);
        }
    }

    @Override
    public void close() {
        creatures.release();
        voices.values().forEach(SoundManager::stopSound);
        voices.clear();
    }
}
