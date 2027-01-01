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
package toniarts.openkeeper.view.effect;

import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Variable;

/** The effects requested by DK II's room actions and gold collection. */
public final class RoomActionEffects {
    public static final int BLUEPRINT_EFFECT = 137;
    public static final int BUILD_EFFECT = 81;
    public static final int GOLD_VALUE_EFFECT = 22;

    private RoomActionEffects() {
    }

    public record Request(int effectId, float height, Integer goldValue) {
    }

    public static Request resolve(GameEvent event, IKwdFile level) {
        if (event.position == null) {
            return null;
        }
        if (event.type == GameEventType.GOLD_COLLECTED) {
            return event.subjectKind == null && event.subjectId > 0
                    ? new Request(GOLD_VALUE_EFFECT, 1f, event.subjectId) : null;
        }
        if (event.type == GameEventType.ROOM_TILE_MARKED) {
            return new Request(BLUEPRINT_EFFECT, 1.5f, null);
        }
        if (event.subjectKind != GameEvent.ThingFlag.ROOM) {
            return null;
        }
        return switch (event.type) {
            case ROOM_TILE_BUILT -> new Request(BUILD_EFFECT, 1.5f, null);
            case ROOM_SOLD -> {
                var room = level.getRoomById((short) event.subjectId);
                if (room == null) {
                    yield null;
                }
                float percentage = level.getVariables().get(
                        Variable.MiscVariable.MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST).getValue();
                yield new Request(GOLD_VALUE_EFFECT, 1f, (int) (room.getCost() * (percentage / 100)));
            }
            default -> null;
        };
    }
}
