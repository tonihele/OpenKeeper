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
package toniarts.openkeeper.view;

import com.jme3.app.Application;
import com.jme3.app.state.AbstractAppState;
import com.jme3.app.state.AppStateManager;
import com.simsilica.es.EntityData;
import com.simsilica.event.EventBus;
import com.simsilica.event.EventListener;
import com.simsilica.event.EventType;
import toniarts.openkeeper.game.event.ClientEvents;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.sound.HeartDisco;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.SoundVoice;
import toniarts.openkeeper.game.state.SoundState;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Mixes Casino discos and the Saturday Dungeon Heart disco with the level music.
 */
public final class DiscoViewState extends AbstractAppState {

    private static final int DISCO_FADE_TILES = 45;

    private final IKwdFile kwdFile;
    private final Predicate<Point> explored;
    private final EventListener<GameEvent> discoListener = this::onDiscoEvent;

    /**
     * The disco music of each Casino that is in disco mode, by the Casino's centre. Render thread only
     */
    private final Map<Point, Integer> discoMusic = new HashMap<>();
    private final HeartDisco heartDisco;
    private float clockCheck;
    private Application app;
    private AppStateManager stateManager;

    /**
     * @param explored tells if the player has explored the tile, the disco is not heard from the fog
     */
    public DiscoViewState(EntityData entityData, IKwdFile kwdFile, Predicate<Point> explored) {
        this.kwdFile = kwdFile;
        this.explored = explored;

        heartDisco = new HeartDisco(entityData);
    }

    @Override
    public void initialize(AppStateManager stateManager, Application app) {
        super.initialize(stateManager, app);
        this.app = app;
        this.stateManager = stateManager;
        EventBus.addListener(ClientEvents.GAME_EVENT, discoListener);
    }

    @Override
    public void cleanup() {
        EventBus.removeListener(ClientEvents.GAME_EVENT, discoListener);
        discoMusic.values().forEach(SoundManager::stopSound);
        discoMusic.clear();
        heartDisco.cleanup(SoundManager.getEngine());
        setMusicVolumeFactor(1f);

        super.cleanup();
    }

    /**
     * Sets the volume of the disco music the closer the camera is to the room, as in DK II: it fades out over
     * {@link #DISCO_FADE_TILES} tiles of the larger of the x and y distances. The level music is turned down as much
     * as the loudest disco is heard.
     */
    @Override
    public void update(float tpf) {
        SoundEngine engine = SoundManager.getEngine();
        if (engine == null || engine.isPaused()) {
            clockCheck = 0;
            return;
        }

        // Check local time on load, on resume and once a second during play.
        clockCheck -= tpf;
        if (clockCheck <= 0) {
            heartDisco.update(engine, LocalDateTime.now());
            clockCheck = 1;
        }
        int loudest = discoMusic.isEmpty() ? 0 : updateCasinoVolumes(engine);
        setMusicVolumeFactor(heartDisco.isPlaying(engine) ? 0f : 1f - loudest / 100f);
    }

    private int updateCasinoVolumes(SoundEngine engine) {
        int loudest = 0;
        Point listener = engine.getListener();
        for (Iterator<Map.Entry<Point, Integer>> iter = discoMusic.entrySet().iterator(); iter.hasNext();) {
            Map.Entry<Point, Integer> disco = iter.next();
            SoundVoice voice = engine.getVoice(disco.getValue());
            if (voice == null) {
                iter.remove();
                continue;
            }
            Point centre = disco.getKey();
            int volume = 0;
            if (listener != null && explored.test(centre)) {
                int distance = Math.min(DISCO_FADE_TILES, Math.max(Math.abs(listener.x - centre.x), Math.abs(listener.y - centre.y)));
                volume = 100 - 100 * distance / DISCO_FADE_TILES;
            }
            voice.setVolume(volume);
            loudest = Math.max(loudest, volume);
        }
        return loudest;
    }

    private void onDiscoEvent(EventType<GameEvent> type, GameEvent event) {
        if (event.type == GameEventType.CASINO_DISCO_START) {
            app.enqueue(() -> startDisco(event));
        } else if (event.type == GameEventType.CASINO_DISCO_END) {
            app.enqueue(() -> stopDisco(event.position));
        }
    }

    private void startDisco(GameEvent event) {
        if (!isInitialized()) {
            return;
        }
        for (GameEventSounds.Sound sound : GameEventSounds.getSounds(event, kwdFile)) {
            int handle = SoundManager.playSound(sound.category(), sound.eventId());
            if (handle != SoundEngine.NO_HANDLE) {
                discoMusic.put(event.position, handle);
            }
        }
    }

    private void stopDisco(Point centre) {
        Integer music = discoMusic.remove(centre);
        if (music != null) {
            SoundManager.stopSound(music);
        }
    }

    private void setMusicVolumeFactor(float factor) {
        SoundState soundState = stateManager.getState(SoundState.class);
        if (soundState != null) {
            soundState.setMusicVolumeFactor(factor);
        }
    }
}
