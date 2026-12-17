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
package toniarts.openkeeper.game.event;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;

import javax.annotation.Nullable;

/**
 * One finite effect emitted by the server; placement is chosen by the server. With an entity, the effect is at that
 * control point of the entity's model, and at the position when the model doesn't have the point.
 */
public record GeneratedEffect(int effectId, Vector3f position, float yaw, @Nullable EntityId entity, int controlPointId, boolean briefShotGeneralEffect) {

    public GeneratedEffect(int effectId, Vector3f position, float yaw, EntityId entity, int controlPointId) {
        this(effectId, position, yaw, entity, controlPointId, false);
    }

    public GeneratedEffect {
        position = position.clone();
    }

    /**
     * An effect at an exact world position
     *
     * @param effectId the effect
     * @param position where it is
     * @param yaw its turn round the vertical axis
     */
    public GeneratedEffect(int effectId, Vector3f position, float yaw) {
        this(effectId, position, yaw, null, 0);
    }
}
