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
package toniarts.openkeeper.game.state;

import com.jme3.app.state.AppStateManager;
import com.jme3.audio.AudioContext;
import com.jme3.audio.AudioNode;
import com.jme3.audio.AudioRenderer;
import com.jme3.audio.AudioSource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.game.sound.GlobalType;
import toniarts.openkeeper.game.sound.MentorType;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The music of a level in the sound state: the track of the level streams
 * from its music, pauses with the game and stops for another background, a
 * missing track is no music, and the backgrounds that do not exist are
 * refused
 */
class SoundStateMusicTest {

    private HeadlessApp headless;
    private HeadlessSound sound;
    private AppStateManager stateManager;
    private Settings settings;
    private boolean music;
    private boolean voice;
    private AudioRenderer previousRenderer;
    private final List<String> rendered = new ArrayList<>();
    private SoundState state;

    @BeforeEach
    void startSound() throws Exception {
        headless = new HeadlessApp();
        stateManager = headless.app().getStateManager();
        sound = new HeadlessSound()
                .category("MUSIC", GlobalType.MUSIC_TRACK_1.getId(), GlobalType.MUSIC_TRACK_3.getId())
                .category("AMBIENCE", 3)
                .category("EMPTY")
                .category(SoundCategory.SPEECH_MENTOR, MentorType.forMisc(149).getId(), 7);
        settings = Settings.getInstance();
        music = settings.getBoolean(Settings.Setting.MUSIC_ENABLED);
        voice = settings.getBoolean(Settings.Setting.VOICE_ENABLED);
        settings.setSetting(Settings.Setting.MUSIC_ENABLED, true);
        settings.setSetting(Settings.Setting.VOICE_ENABLED, true);

        // The music streams to the audio renderer, here one that only listens
        previousRenderer = AudioContext.getAudioRenderer();
        AudioContext.setAudioRenderer(HeadlessApp.proxy(AudioRenderer.class, (method, args) -> {
            rendered.add(method.getName());
            return HeadlessApp.defaultValue(method.getReturnType());
        }));

        state = new SoundState(false);
        stateManager.attach(state);
        stateManager.update(0);
        state.setEnabled(true);
        headless.runQueuedTasks();
    }

    @AfterEach
    void stopSound() throws Exception {
        stateManager.detach(state);
        stateManager.update(0);
        AudioContext.setAudioRenderer(previousRenderer);
        settings.setSetting(Settings.Setting.MUSIC_ENABLED, music);
        settings.setSetting(Settings.Setting.VOICE_ENABLED, voice);
        sound.close();
        headless.close();
    }

    private IKwdFile level(int soundTrack) throws ReflectiveOperationException {
        IKwdFile level = toniarts.openkeeper.game.controller.WorldLevels.level();
        HeadlessApp.set(level.getGameLevel(), "soundTrack", (short) soundTrack);
        return level;
    }

    private AudioNode musicNode() throws ReflectiveOperationException {
        return (AudioNode) HeadlessApp.get(state, "musicNode");
    }

    @Test
    void theTrackOfTheLevelStreamsAndPausesWithTheGame() throws ReflectiveOperationException {
        state.setKwdFile(level(3));

        state.startLevelBackground();
        headless.runQueuedTasks();
        AudioNode node = musicNode();
        assertNotNull(node, "the third track plays");
        assertTrue(rendered.contains("playSource"));
        assertFalse(node.isPositional(), "the music is everywhere");

        node.setStatus(AudioSource.Status.Playing);
        state.update(0.1f);
        assertEquals(0, SoundManager.getEngine().getActiveVoiceCount(), "no background over the music");

        state.setEnabled(false);
        headless.runQueuedTasks();
        assertTrue(rendered.contains("pauseSource"));
        state.setEnabled(true);
        headless.runQueuedTasks();

        // Another background, the music stops
        state.changeBackground(SoundState.Background.AMBIENCE);
        headless.runQueuedTasks();
        assertNull(musicNode());
        assertTrue(rendered.contains("stopSource"));
    }

    @Test
    void aTrackThatIsNotThereIsNoMusic() throws ReflectiveOperationException {
        state.setKwdFile(level(2));
        state.startLevelBackground();
        headless.runQueuedTasks();
        assertNull(musicNode(), "the game refers to a track that does not exist");

        state.setKwdFile(level(9));
        state.startLevelBackground();
        headless.runQueuedTasks();
        assertNull(musicNode());
    }

    @Test
    void theSpeechStopsWhenTheSoundsArePaused() {
        AtomicInteger started = new AtomicInteger();
        state.attachMentorSpeech(7, started::incrementAndGet);
        state.attachMentorSpeech(7, started::incrementAndGet);
        state.update(0.1f);
        assertEquals(1, started.get(), "the same line waits only once");
        assertEquals(2, SoundManager.getEngine().getActiveVoiceCount(), "the speech and the background");

        state.setEnabled(false);
        headless.runQueuedTasks();
        SoundManager.tick();
        state.setEnabled(true);
        headless.runQueuedTasks();
        SoundManager.tick();
        assertEquals(0, SoundManager.getEngine().getActiveVoiceCount());
    }

    @Test
    void withoutTheMusicThereIsNoBackground() {
        settings.setSetting(Settings.Setting.MUSIC_ENABLED, false);

        state.update(0.1f);

        assertEquals(0, SoundManager.getEngine().getActiveVoiceCount());
    }

    @Test
    void backgroundsThatDoNotExistOrAreEmptyAreRefused() throws ReflectiveOperationException {
        java.lang.reflect.Constructor<?> background = Class.forName(SoundState.class.getName() + "$BackgroundState")
                .getDeclaredConstructor(String.class);
        background.setAccessible(true);

        for (String category : new String[]{"NO_SUCH_SOUNDS", "EMPTY"}) {
            java.lang.reflect.InvocationTargetException refused = assertThrows(java.lang.reflect.InvocationTargetException.class,
                    () -> background.newInstance(category));
            assertTrue(refused.getCause().getMessage().contains(category), refused.getCause().getMessage());
        }
    }
}
