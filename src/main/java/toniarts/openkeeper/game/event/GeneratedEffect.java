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

/** A server effect event. Brief shots publish their general effect independently of the view entity. */
public record GeneratedEffect(int effectId, Vector3f position, float yaw, boolean briefShotGeneralEffect) {
    public GeneratedEffect(int effectId, Vector3f position, float yaw) {
        this(effectId, position, yaw, false);
    }

    public GeneratedEffect {
        position = position.clone();
    }
}
