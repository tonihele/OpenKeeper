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
package toniarts.openkeeper.game.event;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.event.EventBus;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.Trigger;

/** A scripted creature's anger increased. The mood is already visible to script conditions. */
public record CreatureAnger(EntityData data, EntityId entityId, CreatureMood previous, CreatureMood updated) {

    /** Apply a gameplay mood change. Initial moods and direct resets do not raise events. */
    public static void set(EntityData data, EntityId id, CreatureMood previous, CreatureMood updated) {
        data.setComponent(id, updated);
        if (data.getComponent(id, Trigger.class) != null && updated.getMaximum() > previous.getMaximum()) {
            EventBus.publish(ServerEvents.CREATURE_ANGER_INCREASED, new CreatureAnger(data, id, previous, updated));
        }
    }
}
