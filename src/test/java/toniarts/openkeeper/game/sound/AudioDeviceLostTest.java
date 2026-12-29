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
package toniarts.openkeeper.game.sound;

import com.jme3.asset.AssetManager;
import com.jme3.audio.AudioBuffer;
import com.jme3.audio.AudioContext;
import com.jme3.audio.AudioKey;
import com.jme3.audio.AudioNode;
import com.jme3.audio.AudioRenderer;
import com.jme3.audio.AudioSource;
import com.jme3.audio.AudioStream;
import com.jme3.util.BufferUtils;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.reflect.ReflectionFactory;
import toniarts.openkeeper.game.state.SoundState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The audio device is lost while sounds play, e.g. the headphones are
 * unplugged. jME opens another one, but forgets the sounds. Their nodes still
 * say that they play, on channels that belong to other sounds from then on.
 */
class AudioDeviceLostTest {

    private static final int SPEECH = 1;
    private static final int BED = 2;

    private final List<AudioSource> channels = new ArrayList<>();
    private final List<AudioNode> nodes = new ArrayList<>();
    private AudioRenderer previousRenderer;
    private SoundEngine engine;
    private SoundCategory category;

    @BeforeEach
    void setUp() {
        previousRenderer = AudioContext.getAudioRenderer();
        AudioContext.setAudioRenderer((AudioRenderer) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{AudioRenderer.class}, (proxy, method, args) -> {
                    if (method.getName().equals("playSource")) {
                        AudioSource source = (AudioSource) args[0];
                        source.setChannel(channels.size());
                        source.setStatus(AudioSource.Status.Playing);
                        channels.add(source);
                    } else if (args[0] instanceof AudioSource source) {
                        assertEquals(source, channels.get(source.getChannel()), "the channel of another sound");
                    }
                    return method.getReturnType() == float.class ? 0f : null;
                }));
        engine = new SoundEngine(spec -> {
            AudioBuffer clip = new AudioBuffer();
            clip.setupFormat(1, 16, 22050);
            clip.updateData(BufferUtils.createByteBuffer(44100));
            JmeAudioBackend backend = new JmeAudioBackend(assets(clip), spec);
            nodes.add(backend.getNode());
            return backend;
        });
        category = new SoundCategory("TEST", 1, Map.of(SPEECH, event(SPEECH, EnumSet.noneOf(SoundEventFlag.class)),
                BED, event(BED, EnumSet.of(SoundEventFlag.LOOP_EACH))));
    }

    @AfterEach
    void tearDown() {
        AudioContext.setAudioRenderer(previousRenderer);
    }

    @Test
    void speechThatWasPlayingIsOver() {
        int speech = engine.play(category, SPEECH);
        engine.tick();

        channels.clear();
        engine.restart();
        engine.tick();

        assertFalse(engine.isPlaying(speech), "the next speech can start");
        assertEquals(0, engine.getActiveVoiceCount());
        assertEquals(AudioSource.Status.Stopped, nodes.get(0).getStatus());
        assertEquals(-1, nodes.get(0).getChannel());
    }

    @Test
    void bedStartsAgain() {
        int bed = engine.play(category, BED);
        engine.tick();

        channels.clear();
        engine.restart();
        engine.tick();

        assertTrue(engine.isPlaying(bed));
        assertEquals(List.of(nodes.get(1)), channels);
    }

    @Test
    void musicContinuesOnNewBuffers() throws Exception {
        AudioNode music = playMusic();
        SoundState sounds = sounds(music, true);

        channels.clear();
        sounds.restartMusic();

        assertEquals(List.of(music), channels);
        assertTrue(music.getAudioData().isUpdateNeeded(), "the buffers are created again");
    }

    @Test
    void pausedMusicStaysPaused() throws Exception {
        AudioNode music = playMusic();
        SoundState sounds = sounds(music, false);

        channels.clear();
        sounds.restartMusic();

        assertTrue(channels.isEmpty());
        assertEquals(AudioSource.Status.Stopped, music.getStatus());
        assertEquals(-1, music.getChannel());
    }

    /**
     * There is no OpenAL context here, like on a computer without a sound device
     */
    @Test
    void gameWithoutAudioGoesOn() {
        assertFalse(AudioOutput.apply(AudioOutputMode.HEADPHONES).applied());
        assertFalse(AudioOutput.isDeviceReopened());
    }

    private static SoundEvent event(int id, Set<SoundEventFlag> flags) {
        SoundArchive archive = new SoundArchive("Test", Set.of(), null, List.of("clip1.mp2"));
        SoundSample sample = new SoundSample(1, 100, 1000, 0, archive);
        return new SoundEvent(id, 100, flags, List.of(new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, 24,
                List.of(sample), List.of())));
    }

    private static AssetManager assets(AudioBuffer clip) {
        return (AssetManager) Proxy.newProxyInstance(AudioDeviceLostTest.class.getClassLoader(),
                new Class<?>[]{AssetManager.class}, (proxy, method, args) -> clip);
    }

    private static AudioNode playMusic() {
        AudioStream stream = new AudioStream();
        stream.setupFormat(2, 16, 22050);
        stream.setIds(new int[]{1, 2, 3, 4, 5});
        stream.clearUpdateNeeded();
        AudioNode music = new AudioNode(stream, new AudioKey("music", true));
        music.setPositional(false);
        music.play();
        return music;
    }

    /**
     * An instance without running the constructor, it needs the sound files
     */
    private static SoundState sounds(AudioNode music, boolean enabled) throws Exception {
        Constructor<?> constructor = ReflectionFactory.getReflectionFactory()
                .newConstructorForSerialization(SoundState.class, Object.class.getDeclaredConstructor());
        SoundState sounds = (SoundState) constructor.newInstance();
        sounds.setEnabled(enabled);
        Field musicNode = SoundState.class.getDeclaredField("musicNode");
        musicNode.setAccessible(true);
        musicNode.set(sounds, music);
        return sounds;
    }
}
