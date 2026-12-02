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
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.ShotViewState;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;

/** Positional shot loops, owned by the same replicated lifetime as the shot view. */
public final class ShotSoundState extends AbstractAppState {

    private final EntitySet shots;
    private final Map<EntityId, ShotVoice> voices = new HashMap<>();
    private final Supplier<SoundEngine> soundEngine;
    private final Function<Short, SoundCategory> category;
    private final Predicate<Point> visible;
    private final float requestInterval;
    private double elapsed;

    public ShotSoundState(IKwdFile level, EntityData entityData, IFogOfWarInformation fog) {
        this(entityData, 1f / Math.max(1, level.getGameLevel().getTicksPerSec()), SoundManager::getEngine,
                id -> {
                    var shot = level.getShotById(id);
                    String name = shot == null ? null : shot.getSoundCategory();
                    return name == null || name.isBlank() ? null : SoundManager.loadCategory(name);
                }, fog::isVisible);
    }

    ShotSoundState(EntityData entityData, float requestInterval, Supplier<SoundEngine> soundEngine,
            Function<Short, SoundCategory> category, Predicate<Point> visible) {
        shots = entityData.getEntities(Position.class, ShotViewState.class);
        this.requestInterval = requestInterval;
        this.soundEngine = soundEngine;
        this.category = category;
        this.visible = visible;
    }

    @Override
    public void update(float tpf) {
        elapsed += tpf;
        shots.applyChanges();
        voices.entrySet().removeIf(entry -> {
            if (shots.containsId(entry.getKey())) {
                return false;
            }
            entry.getValue().stop();
            return true;
        });
        for (Entity shot : shots) {
            voices.computeIfAbsent(shot.getId(), id -> new ShotVoice()).update(shot);
        }
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (!enabled) {
            stopVoices();
        }
    }

    @Override
    public void cleanup() {
        stopVoices();
        shots.release();
        super.cleanup();
    }

    private void stopVoices() {
        voices.values().forEach(ShotVoice::stop);
        voices.clear();
    }

    private final class ShotVoice {
        private SoundEngine engine;
        private int handle = SoundEngine.NO_HANDLE;
        private short shotId;
        private double nextRequest;

        void update(Entity shot) {
            Point tile = WorldUtils.vectorToPoint(shot.get(Position.class).position);
            if (!visible.test(tile)) {
                stop();
                return;
            }
            SoundEngine current = soundEngine.get();
            short currentShotId = shot.get(ShotViewState.class).shotId;
            if (engine != current || shotId != currentShotId) {
                stop();
                engine = current;
                shotId = currentShotId;
                nextRequest = 0;
            }
            if (engine == null) {
                return;
            }
            if (handle != SoundEngine.NO_HANDLE && engine.move(handle, tile)) {
                return;
            }
            handle = SoundEngine.NO_HANDLE;
            if (elapsed >= nextRequest) {
                nextRequest = elapsed + requestInterval;
                SoundCategory sounds = category.apply(shotId);
                if (sounds != null) {
                    // The shot's metadata owns repetition, including segmented loops.
                    handle = engine.play(sounds, ThingSounds.SHOT_LOOP, tile);
                }
            }
        }

        void stop() {
            if (engine != null && handle != SoundEngine.NO_HANDLE) {
                engine.stop(handle);
            }
            handle = SoundEngine.NO_HANDLE;
        }
    }
}
