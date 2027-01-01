/*
 * Copyright (C) 2014-2015 OpenKeeper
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

import com.jme3.app.LegacyApplication;
import com.jme3.app.state.AppStateManager;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.game.sound.SilentAudioBackend;
import toniarts.openkeeper.game.sound.SoundArchive;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundEvent;
import toniarts.openkeeper.game.sound.SoundEventGroup;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.SoundSample;
import toniarts.openkeeper.game.state.lobby.ClientInfo;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.game.state.session.GameSessionListener;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A level is left while its speeches still wait their turn
 */
class LeaveLevelSpeechTest {

    private static final String LEVEL_SPEECH = "SPEECH_LEAVE_LEVEL_TEST";
    private static final int SPEECH_ID = 1;

    private final List<String> played = new ArrayList<>();
    private final IKwdFile level = stub(IKwdFile.class, "getGameLevel", SoundFixtures.level(LEVEL_SPEECH));
    private GameSessionListener server;
    private GameClientState client;
    private SoundState sounds;

    @BeforeEach
    void enterLevel() throws Exception {
        Main.getUserSettings().setSetting(Settings.Setting.VOICE_ENABLED, true);
        SoundManager.init(spec -> {
            played.add(spec.assetPath());
            return new SilentAudioBackend(spec);
        });
        addCategory("global:MUSIC", "MUSIC");
        addCategory("local:" + LEVEL_SPEECH, LEVEL_SPEECH);

        var constructor = Main.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        Main app = constructor.newInstance();
        var inputManager = LegacyApplication.class.getDeclaredField("inputManager");
        inputManager.setAccessible(true);
        inputManager.set(app, new InputManager(stub(MouseInput.class, "getInputTimeNanos", 0L),
                stub(KeyInput.class, "getInputTimeNanos", 0L), null, null));

        AppStateManager stateManager = new AppStateManager(app);
        sounds = new SoundState(true);
        stateManager.attach(sounds);
        sounds.initialize(stateManager, app);
        sounds.setKwdFile(level);

        ClientInfo player = new ClientInfo(0, null, 0);
        player.setKeeper(new Keeper(false, Player.KEEPER1_ID));
        var service = (GameSessionClientService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{GameSessionClientService.class}, (proxy, method, args) -> {
                    if (method.getName().equals("addGameSessionListener")) {
                        server = (GameSessionListener) args[0];
                    }
                    return null;
                });
        client = new GameClientState(level, Player.KEEPER1_ID, List.of(player), service, app, null, null);
        client.initialize(stateManager, app);
    }

    @AfterEach
    void shutdown() {
        SoundManager.shutdown();
    }

    @Test
    void waitingSpeechIsNotPlayedAfterLeavingTheLevel() {
        server.onPlaySpeech(SPEECH_ID, true, false, 0);

        client.detach();
        nextFrame();

        assertEquals(0, speechesPlayed());
    }

    /**
     * The game logic runs until the server state is gone, a frame later
     */
    @Test
    void speechThatComesRightAfterLeavingTheLevelHasNoScreenForItsText() {
        client.detach();
        server.onPlaySpeech(SPEECH_ID, true, false, 0);

        assertDoesNotThrow(this::nextFrame);
    }

    private void nextFrame() {
        sounds.update(0.1f);
        SoundManager.tick();
    }

    private long speechesPlayed() {
        return played.stream().filter(path -> path.contains(LEVEL_SPEECH)).count();
    }

    /**
     * Puts a category with one sound among the loaded ones, there are no sound
     * files here
     */
    @SuppressWarnings("unchecked")
    private static void addCategory(String key, String name) throws Exception {
        SoundArchive archive = new SoundArchive(name, Set.of(), null, List.of(name + ".wav"));
        SoundEventGroup group = new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, 20,
                List.of(new SoundSample(1, 100, 1000, 0, archive)), List.of());
        SoundEvent event = new SoundEvent(SPEECH_ID, 150, Set.of(), List.of(group));
        var constructor = SoundCategory.class.getDeclaredConstructor(String.class, int.class, Map.class);
        constructor.setAccessible(true);
        var cache = SoundCategory.class.getDeclaredField("CACHE");
        cache.setAccessible(true);
        ((Map<String, SoundCategory>) cache.get(null)).put(key, constructor.newInstance(name, 1, Map.of(SPEECH_ID, event)));
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, String method, Object result) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, called, args)
                -> called.getName().equals(method) ? result : null);
    }
}
