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
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/**
 * Plays the sounds of the {@link GameEvent}s published on the {@link EventBus}.
 */
public final class GameEventSoundPlayer implements EventListener<GameEvent> {

    private static final Logger logger = System.getLogger(GameEventSoundPlayer.class.getName());

    private final IKwdFile kwdFile;
    private final IntConsumer mentorSpeech;
    private final BooleanSupplier systemMessagesEnabled;
    private final Map<ExclusiveKey, Integer> exclusiveSounds = new HashMap<>();

    /**
     * @param kwdFile the level data
     * @param mentorSpeech takes the mentor's lines, by speech id
     * @param systemMessagesEnabled whether the level script has the system
     * messages on, the mentor keeps silent while they are off
     */
    public GameEventSoundPlayer(IKwdFile kwdFile, IntConsumer mentorSpeech, BooleanSupplier systemMessagesEnabled) {
        this.kwdFile = kwdFile;
        this.mentorSpeech = mentorSpeech;
        this.systemMessagesEnabled = systemMessagesEnabled;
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
        exclusiveSounds.values().removeIf(handle -> !SoundManager.isPlaying(handle));

        if (event.type == GameEventType.CASINO_DISCO_START) {
            return; // The disco music is played by the DiscoViewState
        }

        ExclusiveKey key = null;
        if (GameEventSounds.isExclusive(event.type) && event.entity != null) {
            key = new ExclusiveKey(event.entity, event.type);
            if (exclusiveSounds.containsKey(key)) {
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

                // Dropped, not kept for later. DK II still says the level's own speeches, which don't come through
                // here, and the lines about specials, which we don't have (0x4C4600)
                if (systemMessagesEnabled.getAsBoolean()) {
                    mentorSpeech.accept(sound.eventId());
                }
                continue;
            }
            int handle = sound.position() != null
                    ? SoundManager.playSound(sound.category(), sound.eventId(), sound.position())
                    : SoundManager.playSound(sound.category(), sound.eventId());
            if (handle == SoundEngine.NO_HANDLE) {
                logger.log(Level.DEBUG, "Sound {0} 0x{1} of event {2} was not accepted by the sound engine",
                        sound.category(), Integer.toHexString(sound.eventId()), event.type);
            }
            if (key != null && handle != SoundEngine.NO_HANDLE) {
                exclusiveSounds.put(key, handle);
            }
        }
    }

    private record ExclusiveKey(EntityId entity, GameEventType type) {

    }
}
