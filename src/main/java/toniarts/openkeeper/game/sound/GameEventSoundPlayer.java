/*
 * Copyright (C) 2014-2025 OpenKeeper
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

import com.simsilica.es.EntityId;
import com.simsilica.event.EventBus;
import com.simsilica.event.EventListener;
import com.simsilica.event.EventType;
import toniarts.openkeeper.game.event.ClientEvents;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/**
 * Plays the sounds of the {@link GameEvent}s published on the {@link EventBus}.
 */
public final class GameEventSoundPlayer implements EventListener<GameEvent> {

    private static final Logger logger = System.getLogger(GameEventSoundPlayer.class.getName());

    private final IKwdFile kwdFile;
    private final IntConsumer mentorSpeech;
    private final Map<ExclusiveKey, Integer> exclusiveSounds = new HashMap<>();

    public GameEventSoundPlayer(IKwdFile kwdFile, IntConsumer mentorSpeech) {
        this.kwdFile = kwdFile;
        this.mentorSpeech = mentorSpeech;
    }

    public void register() {
        EventBus.addListener(ClientEvents.GAME_EVENT, this);
    }

    public void unregister() {
        EventBus.removeListener(ClientEvents.GAME_EVENT, this);
        exclusiveSounds.clear();
    }

    @Override
    public void newEvent(EventType<GameEvent> type, GameEvent event) {
        logger.log(Level.DEBUG, () -> "Audio GAME_EVENT type=" + event.type + " entity=" + event.entity
                + " subject=" + event.subjectKind + ":" + event.subjectId + " position=" + event.position);
        exclusiveSounds.values().removeIf(handle -> !SoundManager.isPlaying(handle));

        if (event.type == GameEventType.CASINO_DISCO_START) {
            return; // The disco music is played by the DiscoViewState
        }

        ExclusiveKey key = null;
        if (GameEventSounds.isExclusive(event.type) && event.entity != null) {
            key = new ExclusiveKey(event.entity, event.type);
            if (exclusiveSounds.containsKey(key)) {
                logger.log(Level.DEBUG, () -> "Audio BLOCKED reason=exclusive-voice-still-playing event=" + event.type
                        + " entity=" + event.entity);
                return; // Still playing
            }
        }

        List<GameEventSounds.Sound> sounds = GameEventSounds.getSounds(event, kwdFile);
        if (sounds.isEmpty()) {
            logger.log(Level.DEBUG, "Event {0} makes no sound (subject {1} {2})",
                    event.type, event.subjectKind, event.subjectId);
        }
        for (GameEventSounds.Sound sound : sounds) {
            if (SoundCategory.SPEECH_MENTOR.equals(sound.category())) {
                mentorSpeech.accept(sound.eventId());
                continue;
            }
            int handle = sound.position() != null
                    ? SoundManager.playSound(sound.category(), sound.eventId(), sound.position())
                    : SoundManager.playSound(sound.category(), sound.eventId());
            if (handle == SoundEngine.NO_HANDLE) {
                logger.log(Level.DEBUG, "Sound {0} 0x{1} of event {2} was not accepted by the sound engine",
                        sound.category(), Integer.toHexString(sound.eventId()), event.type);
            }
            logger.log(Level.DEBUG, () -> "Audio EVENT_RESULT type=" + event.type + " category=" + sound.category()
                    + " event=0x" + Integer.toHexString(sound.eventId()) + " handle=" + handle);
            if (key != null && handle != SoundEngine.NO_HANDLE) {
                exclusiveSounds.put(key, handle);
            }
        }
    }

    private record ExclusiveKey(EntityId entity, GameEventType type) {

    }
}
