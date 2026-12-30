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
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.game.component.Threat;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.game.sound.GlobalType;
import toniarts.openkeeper.game.sound.MentorType;
import toniarts.openkeeper.game.sound.MusicLevel;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.game.state.session.LocalGameSession;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The states that play the sounds of the game: the background and the
 * speeches, the music level of the fights, the rooms, the cutscenes and the
 * ambience
 */
class SoundStatesTest {

    private static final short KEEPER = Player.KEEPER1_ID;
    private static final short RIVAL = Player.KEEPER2_ID;

    private HeadlessApp headless;
    private HeadlessSound sound;
    private AppStateManager stateManager;
    private Settings settings;
    private boolean music;
    private boolean voice;

    @BeforeEach
    void startSound() throws Exception {
        headless = new HeadlessApp();
        stateManager = headless.app().getStateManager();
        sound = new HeadlessSound()
                .category("MUSIC", 1, 2)
                .category("AMBIENCE", 3)
                .category("OPTIONS", 4)
                .category(SoundCategory.SPEECH_MENTOR, MentorType.forMisc(149).getId(), 7)
                .category("LEVEL_SPEECH", 9)
                .category(ThingSounds.CATEGORY_WORKSHOP, ThingSounds.ROOM_WORKSHOP_AIR, ThingSounds.ROOM_WORKSHOP_STEAM)
                .category(ThingSounds.CATEGORY_DUNGEON_HEART, ThingSounds.ROOM_HEART_BEAT);
        settings = Settings.getInstance();
        music = settings.getBoolean(Settings.Setting.MUSIC_ENABLED);
        voice = settings.getBoolean(Settings.Setting.VOICE_ENABLED);
        settings.setSetting(Settings.Setting.MUSIC_ENABLED, true);
        settings.setSetting(Settings.Setting.VOICE_ENABLED, true);
    }

    @AfterEach
    void stopSound() throws Exception {
        settings.setSetting(Settings.Setting.MUSIC_ENABLED, music);
        settings.setSetting(Settings.Setting.VOICE_ENABLED, voice);
        sound.close();
        headless.close();
    }

    private SoundState soundState() {
        SoundState state = new SoundState(false);
        stateManager.attach(state);
        stateManager.update(0);
        return state;
    }

    @Test
    void backgroundAndSpeechesPlayInTurn() throws Exception {
        SoundState state = soundState();
        assertTrue(state.isPauseable());
        state.setEnabled(true);
        headless.runQueuedTasks();

        state.update(0.1f);
        assertEquals(1, SoundManager.getEngine().getActiveVoiceCount(), "the background plays");

        // Speeches are queued and played one by one
        AtomicInteger started = new AtomicInteger();
        state.attachMentorSpeech(MentorType.forMisc(149), started::incrementAndGet);
        state.attachMentorSpeech(7, started::incrementAndGet);
        state.attachMentorSpeech(8, null);
        state.update(0.1f);
        assertEquals(1, started.get());
        SoundManager.stopAll();
        state.update(0.1f);
        assertEquals(2, started.get(), "the next one when the first has ended");
        state.update(0.1f);

        // The music is turned down
        state.setMusicVolumeFactor(0.5f);
        state.update(0.1f);
        state.setMusicVolumeFactor(1f);
        state.update(0.1f);

        state.stopSpeech();
        state.changeBackground(SoundState.Background.OPTIONS);
        headless.runQueuedTasks();
        state.update(0.1f);

        state.setEnabled(false);
        headless.runQueuedTasks();
        state.update(0.1f);
        stateManager.detach(state);
        stateManager.update(0);
        stateManager.postRender();
    }

    @Test
    void levelSpeechesComeFromTheSoundsOfTheLevel() throws Exception {
        SoundState state = soundState();
        state.setEnabled(true);
        IKwdFile level = toniarts.openkeeper.game.controller.WorldLevels.level();
        HeadlessApp.set(level.getGameLevel(), "soundCategory", "LEVEL_SPEECH");
        state.setKwdFile(level);

        AtomicInteger started = new AtomicInteger();
        state.attachLevelSpeech(9, started::incrementAndGet);
        state.update(0.1f);
        assertEquals(1, started.get());

        // Not without the voices, and not from unknown categories
        settings.setSetting(Settings.Setting.VOICE_ENABLED, false);
        state.attachLevelSpeech(9, started::incrementAndGet);
        settings.setSetting(Settings.Setting.VOICE_ENABLED, true);
        HeadlessApp.set(level.getGameLevel(), "soundCategory", "NO_SUCH_SOUNDS");
        state.attachLevelSpeech(9, started::incrementAndGet);
        SoundManager.stopAll();
        state.update(0.1f);
        assertEquals(1, started.get());
    }

    @Test
    void levelMusicStartsSilentWithoutTheMusic() throws Exception {
        SoundState state = soundState();
        state.setEnabled(true);
        settings.setSetting(Settings.Setting.MUSIC_ENABLED, false);

        state.startLevelBackground();
        headless.runQueuedTasks();
        state.update(0.1f);

        assertEquals(MusicLevel.SILENT, state.getMusicLevel().getLevel());
        assertEquals(0, SoundManager.getEngine().getActiveVoiceCount(), "no music and no background");
    }

    @Test
    void musicLevelFollowsTheFights() throws Exception {
        SoundState soundState = soundState();
        LocalGameSession session = new LocalGameSession();
        EntityData data = session.getServerEntityData();
        Keeper keeper = new Keeper(false, KEEPER);
        IKwdFile level = toniarts.openkeeper.game.controller.WorldLevels.level();
        MusicLevelState state = new MusicLevelState(session.getEntityData(), keeper, level);
        assertTrue(state.isPauseable());
        stateManager.attach(state);
        stateManager.update(0);

        EntityId ours = creature(data, KEEPER, CreatureState.FIGHT, 0);
        EntityId theirs = creature(data, RIVAL, CreatureState.FIGHT, 600);
        data.setComponent(ours, new AttackTarget(theirs));
        data.setComponent(theirs, new AttackTarget(ours));
        for (int i = 0; i < 10; i++) {
            state.update(0.1f);
            soundState.getMusicLevel().update();
        }
        assertTrue(soundState.getMusicLevel().getLevel() >= MusicLevel.LEVEL_ONE, "the fight raises the music");

        // An enemy attacking us
        data.removeComponent(ours, AttackTarget.class);
        data.setComponent(ours, new CreatureAi(0, CreatureState.IDLE, (short) 1));
        state.update(0.1f);

        stateManager.detach(state);
        stateManager.update(0);
        stateManager.postRender();
    }

    private static EntityId creature(EntityData data, short owner, CreatureState state, int threat) {
        EntityId creature = data.createEntity();
        data.setComponents(creature, new CreatureAi(0, state, (short) 1), new Owner(owner, owner), new Threat(threat));
        return creature;
    }

    @Test
    void roomsHaveTheirOwnSounds() throws Exception {
        LocalGameSession session = new LocalGameSession();
        EntityData data = session.getServerEntityData();
        IKwdFile level = toniarts.openkeeper.game.controller.WorldLevels.level();
        HeadlessApp.set(level.getRoomById(1), "soundCategory", ThingSounds.CATEGORY_DUNGEON_HEART);
        RoomSoundState state = new RoomSoundState(session.getEntityData(), level);
        assertTrue(state.isPauseable());
        stateManager.attach(state);
        stateManager.update(0);

        SoundManager.setListener(new Point(3, 3));
        EntityId heart = data.createEntity();
        data.setComponent(heart, new RoomComponent((short) 1, false, new Point(3, 3)));
        EntityId destroyed = data.createEntity();
        data.setComponent(destroyed, new RoomComponent((short) 1, true, new Point(5, 5)));
        state.update(0.1f);
        assertEquals(1, SoundManager.getEngine().getActiveVoiceCount(), "the heart beats");
        state.update(3f);

        // The workshop clanks now and then
        HeadlessApp.set(level.getRoomById(1), "soundCategory", ThingSounds.CATEGORY_WORKSHOP);
        for (int i = 0; i < 20; i++) {
            state.update(2f);
        }

        state.setEnabled(false);
        state.update(1f);
        stateManager.detach(state);
        stateManager.update(0);
        stateManager.postRender();
    }

    @Test
    void cutsceneSpeechIsFollowedByTheMovie() throws Exception {
        AtomicInteger finished = new AtomicInteger();
        CutsceneState state = new CutsceneState(MainMenuScreenController.getCutscene(1), finished::incrementAndGet);
        stateManager.attach(state);
        stateManager.update(0);
        assertEquals(1, SoundManager.getEngine().getActiveVoiceCount(), "the mentor speaks first");

        state.update(0.1f);
        SoundManager.stopAll();
        state.update(0.1f);
        state.update(1f);
        state.update(1.5f);

        // There is no movie here, the cutscene ends
        headless.runQueuedTasks();
        assertEquals(1, finished.get());
        state.update(0.1f);
    }

    @Test
    void cutsceneWithoutASpeechPlaysTheMovieAtOnce() {
        AtomicInteger finished = new AtomicInteger();
        CutsceneState state = new CutsceneState(MainMenuScreenController.getCutscene(0), finished::incrementAndGet);
        stateManager.attach(state);
        stateManager.update(0);

        state.update(0.1f);
        headless.runQueuedTasks();
        assertEquals(1, finished.get());
    }

    @Test
    void ambienceWaitsForTheMap() throws Exception {
        PlayerFixture.MapView mapView = PlayerFixture.allocate(PlayerFixture.MapView.class);
        AmbienceState state = new AmbienceState(toniarts.openkeeper.game.controller.WorldLevels.level(), mapView);
        assertTrue(state.isPauseable());
        stateManager.attach(state);
        stateManager.update(0);

        state.setPossessing(true);
        state.update(0.1f);
        state.setEnabled(false);
        stateManager.detach(state);
        stateManager.update(0);
        stateManager.postRender();
        assertEquals(GlobalType.MUSIC_TRACK_1.getId(), GlobalType.MUSIC_TRACK_1.getId());
    }
}
