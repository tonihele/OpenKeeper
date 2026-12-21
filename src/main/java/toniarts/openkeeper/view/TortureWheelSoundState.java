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
import com.simsilica.es.filter.FieldFilter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;

/** Plays the device sound while a wall-mounted Torture Wheel is occupied. */
final class TortureWheelSoundState extends AbstractAppState {

    private static final short WHEEL_ID = 8;
    private static final short COALS_TROUGH_ID = 62;

    private final EntitySet victims;
    private final EntitySet wheels;
    private final EntitySet coals;
    private final Supplier<SoundEngine> soundEngine;
    private final Function<Short, SoundCategory> category;
    private final Predicate<Point> visible;
    private final float tickInterval;
    private final Map<EntityId, WheelVoice> voices = new HashMap<>();
    private SoundEngine engine;
    private float untilNextTick;

    TortureWheelSoundState(IKwdFile level, EntityData entityData, IFogOfWarInformation fog) {
        this(entityData, 1f / Math.max(1, level.getGameLevel().getTicksPerSec()), SoundManager::getEngine,
                id -> SoundManager.loadCategory(level.getObject(id).getSoundCategory()), fog::isVisible);
    }

    TortureWheelSoundState(EntityData entityData, float tickInterval, Supplier<SoundEngine> soundEngine,
            Function<Short, SoundCategory> category, Predicate<Point> visible) {
        this.tickInterval = tickInterval;
        this.soundEngine = soundEngine;
        this.category = category;
        this.visible = visible;
        victims = entityData.getEntities(CreatureTortured.class, Position.class);
        wheels = entityData.getEntities(new FieldFilter<>(ObjectViewState.class, "objectId", WHEEL_ID),
                ObjectViewState.class, Position.class);
        coals = entityData.getEntities(new FieldFilter<>(ObjectViewState.class, "objectId", COALS_TROUGH_ID),
                ObjectViewState.class, Position.class);
    }

    @Override
    public void update(float tpf) {
        // Keep entity sets current even between sound ticks and while audio is unavailable.
        victims.applyChanges();
        wheels.applyChanges();
        coals.applyChanges();

        untilNextTick -= tpf;
        if (untilNextTick > 0) {
            return;
        }
        untilNextTick = tickInterval;

        SoundEngine current = soundEngine.get();
        if (current != engine) {
            stopVoices();
            engine = current;
        }
        if (engine == null) {
            return;
        }

        Set<Point> coalsTiles = new HashSet<>();
        for (Entity trough : coals) {
            coalsTiles.add(WorldUtils.vectorToPoint(trough.get(Position.class).position));
        }
        Set<EntityId> occupied = new HashSet<>();
        for (Entity victim : victims) {
            EntityId wheel = victim.get(CreatureTortured.class).device;
            if (wheel != null && !occupied.contains(wheel) && updateWheel(wheel, victim.get(Position.class), coalsTiles)) {
                occupied.add(wheel);
            }
        }
        voices.entrySet().removeIf(entry -> {
            if (occupied.contains(entry.getKey())) {
                return false;
            }
            engine.stop(entry.getValue().handle());
            return true;
        });
    }

    private boolean updateWheel(EntityId wheel, Position victimPosition, Set<Point> coalsTiles) {
        Entity entity = wheels.getEntity(wheel);
        if (entity == null) {
            return false;
        }
        ObjectViewState object = entity.get(ObjectViewState.class);
        Position position = entity.get(Position.class);
        // DK II's device requests are in the wall-wheel branch of 0x499300.
        if (!object.visible || object.state != GameObject.State.TORTURE_WHEEL_SPIN
                || position.position.y <= WorldUtils.FLOOR_HEIGHT) {
            return false;
        }
        Point tile = WorldUtils.vectorToPoint(position.position);
        if (!tile.equals(WorldUtils.vectorToPoint(victimPosition.position)) || !visible.test(tile)) {
            return false;
        }

        int event = coalsTiles.contains(tile) ? ThingSounds.TORTURE_WHEEL_COALS : ThingSounds.TORTURE_WHEEL;
        WheelVoice voice = voices.get(wheel);
        if (voice != null) {
            if (voice.event() == event && engine.move(voice.handle(), tile)) {
                return true;
            }
            engine.stop(voice.handle());
            voices.remove(wheel);
        }
        int handle = engine.play(category.apply(WHEEL_ID), event, tile);
        if (handle != SoundEngine.NO_HANDLE) {
            voices.put(wheel, new WheelVoice(event, handle));
        }
        return true;
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (!enabled) {
            stopVoices();
            untilNextTick = 0;
        }
    }

    @Override
    public void cleanup() {
        stopVoices();
        victims.release();
        wheels.release();
        coals.release();
        super.cleanup();
    }

    private void stopVoices() {
        if (engine != null) {
            voices.values().forEach(voice -> engine.stop(voice.handle()));
            voices.clear();
        }
    }

    private record WheelVoice(int event, int handle) {
    }
}
