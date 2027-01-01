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
package toniarts.openkeeper.game.controller;

import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;

/**
 * What a client would hear of a game event, at the level of the event: the sound category and the sound event
 * that {@link GameEventSounds#getSounds} picks. Not the clip, volume or pitch. Pure, the world only stores what
 * this returns.
 */
public final class SoundLog {

    /** The event makes a sound, one entry for each sound */
    public static final String SOUND = "sound";
    /** The event makes no sound */
    public static final String SOUND_MISSING = "sound_missing";

    /** One log entry: its kind ({@link #SOUND} or {@link #SOUND_MISSING}) and its structured fields */
    public record Entry(String kind, Map<String, Object> fields) {

    }

    private SoundLog() {
        // Static helper
    }

    /**
     * @param tick the tick of the world
     * @param event the game event the server sent
     * @param player the audience, {@code null} for all players
     * @param level the level, for the sound categories
     * @return an entry for each sound of the event, or one {@link #SOUND_MISSING} entry if it makes none
     */
    public static List<Entry> describe(long tick, GameEvent event, Short player, IKwdFile level) {
        List<Entry> result = new ArrayList<>(2);
        String reason = "no sound";
        List<GameEventSounds.Sound> sounds = List.of();
        if (event.type == GameEventType.CASINO_DISCO_START) {
            reason = "the client's disco view state plays it";
        } else {
            try {
                sounds = GameEventSounds.getSounds(event, level);
            } catch (RuntimeException e) {
                reason = "getSounds failed: " + e;
            }
        }
        for (GameEventSounds.Sound sound : sounds) {
            Map<String, Object> fields = common(tick, event, player);
            fields.put("category", sound.category());
            fields.put("soundEvent", sound.eventId());
            fields.put("tile", tile(sound.position()));
            result.add(new Entry(SOUND, fields));
        }
        if (sounds.isEmpty()) {
            Map<String, Object> fields = common(tick, event, player);
            fields.put("tile", tile(event.position));
            fields.put("reason", reason);
            result.add(new Entry(SOUND_MISSING, fields));
        }
        return result;
    }

    private static Map<String, Object> common(long tick, GameEvent event, Short player) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("tick", tick);
        fields.put("event", event.type.name());
        fields.put("subject", thing(event.subjectKind, event.subjectId));
        fields.put("target", thing(event.targetKind, event.targetId));
        fields.put("player", player);
        EntityId entity = event.entity;
        fields.put("entity", entity == null ? null : entity.getId());
        return fields;
    }

    private static Map<String, Object> thing(ThingFlag kind, int id) {
        if (kind == null) {
            return null;
        }
        Map<String, Object> thing = new LinkedHashMap<>();
        thing.put("kind", kind.name());
        thing.put("id", id);
        return thing;
    }

    private static Map<String, Object> tile(Point point) {
        if (point == null) {
            return null;
        }
        Map<String, Object> tile = new LinkedHashMap<>();
        tile.put("x", point.x);
        tile.put("y", point.y);
        return tile;
    }
}
