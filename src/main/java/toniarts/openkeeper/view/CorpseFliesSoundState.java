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
import java.util.function.Predicate;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.sound.GlobalCategory;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;

/** Positional corpse buzzing, audible only while the local keeper possesses a creature. */
public final class CorpseFliesSoundState extends AbstractAppState {

    private final EntityData entityData;
    private final EntitySet corpses;
    private final Map<EntityId, CorpseVoice> voices = new HashMap<>();
    private final Supplier<SoundEngine> soundEngine;
    private final Supplier<SoundCategory> category;
    private final Predicate<Point> visible;
    private final float requestInterval;
    private boolean possessed;
    private double elapsed;

    public CorpseFliesSoundState(IKwdFile level, EntityData entityData, IFogOfWarInformation fog) {
        this(entityData, 1f / Math.max(1, level.getGameLevel().getTicksPerSec()), SoundManager::getEngine,
                () -> SoundManager.loadCategory(GlobalCategory.OBJECT_FLIES), fog::isVisible);
    }

    CorpseFliesSoundState(EntityData entityData, float requestInterval, Supplier<SoundEngine> soundEngine,
            Supplier<SoundCategory> category, Predicate<Point> visible) {
        this.entityData = entityData;
        corpses = entityData.getEntities(Death.class, CreatureViewState.class, Position.class);
        this.requestInterval = requestInterval;
        this.soundEngine = soundEngine;
        this.category = category;
        this.visible = visible;
    }

    public void setPossessed(boolean possessed) {
        this.possessed = possessed;
        if (!possessed) {
            releaseVoices();
        }
    }

    @Override
    public void update(float tpf) {
        elapsed += tpf;
        corpses.applyChanges();
        if (!possessed || !isEnabled()) {
            releaseVoices();
            return;
        }
        voices.entrySet().removeIf(entry -> {
            if (corpses.containsId(entry.getKey())) {
                return false;
            }
            entry.getValue().release();
            return true;
        });
        for (Entity corpse : corpses) {
            voices.computeIfAbsent(corpse.getId(), CorpseVoice::new).update(corpse);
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
        corpses.release();
        super.cleanup();
    }

    private void releaseVoices() {
        voices.values().forEach(CorpseVoice::release);
        voices.clear();
    }

    private final class CorpseVoice {
        private final WatchedEntity exclusions;
        private SoundEngine engine;
        private int handle = SoundEngine.NO_HANDLE;
        private double nextRequest;

        CorpseVoice(EntityId id) {
            exclusions = entityData.watchEntity(id, InHand.class);
        }

        void update(Entity corpse) {
            exclusions.applyChanges();
            Point tile = WorldUtils.vectorToPoint(corpse.get(Position.class).position);
            if (exclusions.get(InHand.class) != null || !visible.test(tile)) {
                stop();
                return;
            }
            SoundEngine current = soundEngine.get();
            if (engine != current) {
                stop();
                engine = current;
                nextRequest = 0;
            }
            if (engine == null) {
                return;
            }
            // Keep the native retained voice and follow the body, including while it is hauled.
            // The sound metadata controls looping and variants.
            if (handle != SoundEngine.NO_HANDLE && engine.move(handle, tile)) {
                return;
            }
            handle = SoundEngine.NO_HANDLE;
            if (elapsed >= nextRequest) {
                nextRequest = elapsed + requestInterval;
                SoundCategory sounds = category.get();
                if (sounds != null) {
                    handle = engine.play(sounds, ThingSounds.CORPSE_FLIES, tile);
                }
            }
        }

        private void stop() {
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
