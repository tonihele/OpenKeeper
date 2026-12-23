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
package toniarts.openkeeper.game.sound;

import com.jme3.app.state.AbstractAppState;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.filter.FieldFilter;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/** Positional gem-holder ambience, owned by the active 3D menu view. */
public final class FrontEndGemHolderSoundState extends AbstractAppState {

    private static final short GEM_HOLDER_ID = 131;

    private final EntitySet holders;
    private final Map<EntityId, Integer> handles = new HashMap<>();
    private final Supplier<SoundEngine> soundEngine;
    private final Supplier<SoundCategory> category;
    private final float requestInterval;
    private SoundEngine engine;
    private double elapsed;
    private double nextRequest;

    public FrontEndGemHolderSoundState(IKwdFile level, EntityData entityData) {
        this(entityData, 1f / Math.max(1, level.getGameLevel().getTicksPerSec()), SoundManager::getEngine,
                () -> {
                    var holder = level.getObject(GEM_HOLDER_ID);
                    return holder == null ? null : SoundManager.loadCategory(holder.getSoundCategory());
                });
    }

    FrontEndGemHolderSoundState(EntityData entityData, float requestInterval, Supplier<SoundEngine> soundEngine,
            Supplier<SoundCategory> category) {
        holders = entityData.getEntities(FieldFilter.create(ObjectViewState.class, "objectId", GEM_HOLDER_ID),
                ObjectViewState.class, Position.class);
        this.requestInterval = requestInterval;
        this.soundEngine = soundEngine;
        this.category = category;
    }

    @Override
    public void update(float tpf) {
        if (!isEnabled()) {
            return;
        }
        elapsed += tpf;
        holders.applyChanges();
        SoundEngine current = soundEngine.get();
        if (engine != current) {
            stopVoices();
            engine = current;
            nextRequest = 0;
        }
        if (engine == null) {
            return;
        }
        handles.entrySet().removeIf(entry -> {
            Entity holder = holders.getEntity(entry.getKey());
            if (holder != null && holder.get(ObjectViewState.class).visible) {
                return false;
            }
            engine.stop(entry.getValue());
            return true;
        });
        boolean requestDue = elapsed >= nextRequest;
        if (requestDue) {
            nextRequest = elapsed + requestInterval;
        }
        for (Entity holder : holders) {
            if (!holder.get(ObjectViewState.class).visible) {
                continue;
            }
            Point tile = WorldUtils.vectorToPoint(holder.get(Position.class).position);
            int handle = handles.getOrDefault(holder.getId(), SoundEngine.NO_HANDLE);
            // DK II retains the object's voice instead of layering a new copy on each room tick.
            if (!engine.move(handle, tile) && requestDue) {
                handle = engine.play(category.get(), ThingSounds.AMBIENT_BED, tile);
                handles.put(holder.getId(), handle);
            }
        }
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (!enabled) {
            stopVoices();
        } else {
            nextRequest = 0;
        }
    }

    @Override
    public void cleanup() {
        stopVoices();
        holders.release();
        super.cleanup();
    }

    private void stopVoices() {
        if (engine != null) {
            handles.values().forEach(engine::stop);
        }
        handles.clear();
    }
}
