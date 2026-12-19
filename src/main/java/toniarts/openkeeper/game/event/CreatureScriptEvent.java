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

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.event.EventBus;
import toniarts.openkeeper.game.component.Trigger;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.TargetType;

/** A creature script event delivered synchronously on the game logic thread. */
public record CreatureScriptEvent(EntityData data, EntityId entityId, TargetType type) {

    public static void publish(EntityData data, EntityId entityId, TargetType type) {
        if (data.getComponent(entityId, Trigger.class) != null) {
            EventBus.publish(ServerEvents.CREATURE_SCRIPT_EVENT, new CreatureScriptEvent(data, entityId, type));
        }
    }
}
