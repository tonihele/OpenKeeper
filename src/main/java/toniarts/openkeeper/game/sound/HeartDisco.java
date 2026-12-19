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
package toniarts.openkeeper.game.sound;

import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntitySet;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import javax.annotation.Nullable;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.DungeonHeart;
import toniarts.openkeeper.game.component.RoomComponent;

/** The local Saturday disco uses the Casino recordings even on maps without a Casino. */
public final class HeartDisco {

    private final EntityData entityData;
    private final Supplier<SoundCategory> casino;
    private int music = SoundEngine.NO_HANDLE;
    private EntitySet hearts;

    public HeartDisco(EntityData entityData) {
        this(entityData, () -> SoundManager.loadCategory("ROOM_CASINO"));
    }

    HeartDisco(EntityData entityData, Supplier<SoundCategory> casino) {
        this.entityData = entityData;
        this.casino = casino;
    }

    public boolean isPlaying(SoundEngine engine) {
        return music != SoundEngine.NO_HANDLE && engine.isPlaying(music);
    }

    public void update(SoundEngine engine, LocalDateTime now) {
        boolean active = now.getDayOfWeek() == DayOfWeek.SATURDAY && now.getHour() == 0 && now.getMinute() >= 58;
        if (hearts == null) {
            if (!active) {
                return;
            }
            hearts = entityData.getEntities(DungeonHeart.class, RoomComponent.class);
        }

        hearts.applyChanges();
        for (Entity entity : hearts) {
            RoomComponent room = entity.get(RoomComponent.class);
            if (room.destroyed || room.location == null) {
                continue;
            }

            // The music follows the listener, so all Hearts share a single track.
            if (active) {
                if (!isPlaying(engine)) {
                    music = engine.play(casino.get(), ThingSounds.ROOM_CASINO_DISCO_MUSIC);
                }
                return;
            }
            // Only the needle lifting is heard at the room itself.
            if (isPlaying(engine)) {
                engine.play(casino.get(), ThingSounds.ROOM_CASINO_DISCO_OVER, room.location);
            }
        }
        // The window closed or the last Heart disappeared.
        cleanup(engine);
    }

    public void cleanup(@Nullable SoundEngine engine) {
        if (engine != null && music != SoundEngine.NO_HANDLE) {
            engine.stop(music);
        }
        music = SoundEngine.NO_HANDLE;
        if (hearts != null) {
            hearts.release();
            hearts = null;
        }
    }
}
