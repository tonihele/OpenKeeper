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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with OpenKeeper. If not, see <http://www.gnu.org/licenses/>.
 */
package toniarts.openkeeper.view;

import com.jme3.app.state.AbstractAppState;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.WatchedEntity;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.OnFire;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;

/** A fire voice that follows each visible burning creature until its fire ends. */
public final class BurningSoundState extends AbstractAppState {

    private final EntityData entityData;
    private final EntitySet burning;
    private final Map<EntityId, BurningCreature> voices = new HashMap<>();
    private final Supplier<SoundEngine> soundEngine;
    private final Function<Short, SoundCategory> category;
    private final Predicate<Point> visible;
    private final float requestInterval;
    private double elapsed;

    public BurningSoundState(IKwdFile level, EntityData entityData, IFogOfWarInformation fog) {
        this(entityData, 1f / Math.max(1, level.getGameLevel().getTicksPerSec()), SoundManager::getEngine,
                id -> SoundManager.loadCategory(level.getCreature(id).getSoundCategory()), fog::isVisible);
    }

    BurningSoundState(EntityData entityData, float requestInterval, Supplier<SoundEngine> soundEngine,
            Function<Short, SoundCategory> category, Predicate<Point> visible) {
        this.entityData = entityData;
        this.burning = entityData.getEntities(OnFire.class, Position.class, CreatureViewState.class);
        this.requestInterval = requestInterval;
        this.soundEngine = soundEngine;
        this.category = category;
        this.visible = visible;
    }

    @Override
    public void update(float tpf) {
        elapsed += tpf;
        burning.applyChanges();
        voices.entrySet().removeIf(entry -> {
            if (burning.containsId(entry.getKey())) {
                return false;
            }
            entry.getValue().release();
            return true;
        });
        for (Entity creature : burning) {
            voices.computeIfAbsent(creature.getId(), BurningCreature::new).update(creature);
        }
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (!enabled) {
            releaseVoices();
        }
    }

    @Override
    public void cleanup() {
        releaseVoices();
        burning.release();
        super.cleanup();
    }

    private void releaseVoices() {
        voices.values().forEach(BurningCreature::release);
        voices.clear();
    }

    private final class BurningCreature {
        private final WatchedEntity exclusions;
        private SoundEngine engine;
        private int handle = SoundEngine.NO_HANDLE;
        private short creatureId;
        private double nextRequest;

        BurningCreature(EntityId id) {
            exclusions = entityData.watchEntity(id, InHand.class, Death.class);
        }

        void update(Entity creature) {
            exclusions.applyChanges();
            Point tile = WorldUtils.vectorToPoint(creature.get(Position.class).position);
            if (exclusions.get(InHand.class) != null || exclusions.get(Death.class) != null
                    || !visible.test(tile)) {
                stop();
                return;
            }
            SoundEngine current = soundEngine.get();
            short currentCreatureId = creature.get(CreatureViewState.class).creatureId;
            if (engine != current || creatureId != currentCreatureId) {
                stop();
                engine = current;
                creatureId = currentCreatureId;
                nextRequest = 0;
            }
            if (engine == null) {
                return;
            }
            // Retain one voice across timer updates and refreshed fire durations.
            // Playback repetition comes from the creature's authored sound metadata.
            if (handle != SoundEngine.NO_HANDLE && engine.move(handle, tile)) {
                return;
            }
            handle = SoundEngine.NO_HANDLE;
            if (elapsed >= nextRequest) {
                nextRequest = elapsed + requestInterval;
                SoundCategory sounds = category.apply(creatureId);
                if (sounds != null) {
                    handle = engine.play(sounds, ThingSounds.CREATURE_ON_FIRE, tile);
                }
            }
        }

        void stop() {
            if (engine != null && handle != SoundEngine.NO_HANDLE) {
                engine.stop(handle);
            }
            handle = SoundEngine.NO_HANDLE;
        }

        void release() {
            stop();
            exclusions.release();
        }
    }
}
