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

import com.jme3.app.Application;
import com.jme3.asset.AssetManager;
import com.jme3.audio.AudioBuffer;
import com.jme3.audio.AudioContext;
import com.jme3.audio.AudioData;
import com.jme3.audio.AudioKey;
import com.jme3.audio.AudioNode;
import com.jme3.audio.AudioRenderer;
import com.jme3.audio.AudioSource;
import com.jme3.audio.Listener;
import com.jme3.math.Vector3f;
import com.jme3.util.BufferUtils;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The jME audio backend without a sound card: the clip is loaded through the asset manager and the play
 * controls are handed to the audio renderer, which only records them here.
 */
class JmeAudioBackendLifecycleTest {

    private final List<String> rendered = new ArrayList<>();
    private final List<String> loaded = new ArrayList<>();
    private AudioRenderer previous;

    @BeforeEach
    void setUp() {
        previous = AudioContext.getAudioRenderer();
        AudioContext.setAudioRenderer((AudioRenderer) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{AudioRenderer.class}, (proxy, method, args) -> {
                    rendered.add(method.getName());
                    return method.getReturnType() == float.class ? 0f : null;
                }));
    }

    @AfterEach
    void tearDown() {
        AudioContext.setAudioRenderer(previous);
    }

    private static AudioBuffer oneSecond() {
        AudioBuffer buffer = new AudioBuffer();
        buffer.setupFormat(1, 16, 22050);
        buffer.updateData(BufferUtils.createByteBuffer(44100));
        return buffer;
    }

    private AssetManager assets(boolean broken) {
        return (AssetManager) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AssetManager.class},
                (proxy, method, args) -> {
                    if (method.getName().startsWith("load")) {
                        Object key = args[0];
                        loaded.add(key instanceof AudioKey audioKey ? audioKey.getName() + (audioKey.isStream() ? " stream" : "") : String.valueOf(key));
                        if (broken) {
                            throw new IllegalStateException("no such clip");
                        }
                        return oneSecond();
                    }
                    return null;
                });
    }

    @Test
    void clipsAreLoadedFromTheAssets() {
        JmeAudioBackend buffered = new JmeAudioBackend(assets(false), AudioSpec.stereo("Sounds/a.mp2", 0.5f));
        JmeAudioBackend streamed = new JmeAudioBackend(assets(false), AudioSpec.stereo("Sounds/b.mp2", 0.5f, true, true));

        assertEquals(List.of("Sounds/a.mp2", "Sounds/b.mp2 stream"), loaded);
        assertEquals(1.0f, buffered.getDuration(), 0.001f);
        assertTrue(streamed.getNode().isLooping());
        assertEquals(0.5f, buffered.getNode().getVolume());
    }

    @Test
    void clipsThatCannotBeLoadedAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new JmeAudioBackend(assets(false), AudioSpec.stereo(null, 1)));
        assertThrows(IllegalArgumentException.class, () -> new JmeAudioBackend(assets(true), AudioSpec.stereo("Sounds/x.mp2", 1)));
    }

    @Test
    void theApplicationGivesTheAssetsAndTheListener() {
        Listener listener = new Listener();
        listener.setLocation(new Vector3f(2, 7, 0));
        AssetManager assets = assets(false);
        Application app = (Application) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Application.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getAssetManager" -> assets;
                    case "getListener" -> listener;
                    default -> null;
                });

        JmeAudioBackend backend = new JmeAudioBackend(app, AudioSpec.stereo("Sounds/a.mp2", 1).withPosition(2, 0, 0)
                .withQmixerDistance(20));

        assertEquals(7, backend.getNode().getLocalTranslation().y, "at the height of the listener");
        assertEquals(1.0f, backend.getNode().getVolume(), 0.001f);
    }

    @Test
    void playControlsGoToTheRenderer() {
        AudioNode node = new AudioNode();
        JmeAudioBackend backend = new JmeAudioBackend(node, AudioSpec.stereo("synthetic", 2.0f), Vector3f::new);

        assertEquals(1.0f, node.getVolume(), "the gain is clamped");
        backend.setGain(-1);
        assertEquals(0.0f, node.getVolume());

        backend.play();
        backend.pause();
        backend.stop();
        assertEquals(List.of("playSource", "pauseSource", "stopSource"), rendered);

        assertEquals(AudioBackend.Status.STOPPED, backend.getStatus());
        node.setStatus(AudioSource.Status.Playing);
        assertEquals(AudioBackend.Status.PLAYING, backend.getStatus());
        node.setStatus(AudioSource.Status.Paused);
        assertEquals(AudioBackend.Status.PAUSED, backend.getStatus());
        node.setStatus(AudioSource.Status.Stopped);

        backend.setPitch(5);
        assertEquals(AudioSpec.MAX_PITCH, node.getPitch());
        backend.setPitch(0.1f);
        assertEquals(AudioSpec.MIN_PITCH, node.getPitch());
        backend.setLooping(true);
        assertTrue(node.isLooping());
        backend.setTimeOffset(-3);
        assertEquals(0.0f, node.getTimeOffset());
        backend.setTimeOffset(1.5f);
        assertEquals(1.5f, node.getTimeOffset());
        assertEquals(0.0f, backend.getPlaybackTime());
        assertSame(node, backend.getNode());
        assertEquals(0.0f, backend.getDuration(), "no clip");
    }

    @Test
    void aClipWhoseLengthCannotBeReadHasNoDuration() {
        AudioNode node = new AudioNode() {
            @Override
            public AudioData getAudioData() {
                throw new IllegalStateException("gone");
            }
        };
        JmeAudioBackend backend = new JmeAudioBackend(node, AudioSpec.stereo("synthetic", 1), Vector3f::new);

        assertEquals(0.0f, backend.getDuration());
    }
}
