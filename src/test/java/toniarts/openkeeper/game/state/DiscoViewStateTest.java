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
import com.simsilica.event.EventBus;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.event.ClientEvents;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.SoundVoice;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomViewFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.DiscoViewState;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The disco music of the Casinos: a disco starts the music, it gets louder
 * the closer the camera is to the Casino, is not heard from the fog, and the
 * state rests again once the last disco is over
 */
class DiscoViewStateTest {

    private static final Point CASINO = new Point(5, 5);
    private static final Point HIDDEN_CASINO = new Point(30, 30);

    private HeadlessApp headless;
    private HeadlessSound sound;
    private AppStateManager stateManager;
    private DiscoViewState disco;

    @BeforeEach
    void setUp() throws Exception {
        headless = new HeadlessApp();
        stateManager = headless.app().getStateManager();
        sound = new HeadlessSound().category("CASINO", ThingSounds.ROOM_CASINO_DISCO_MUSIC);
        Room casino = RoomViewFixtures.room("Casino", Room.TileConstruction.NORMAL, "Casino");
        HeadlessApp.set(casino, "soundCategory", "CASINO");
        IKwdFile kwd = HeadlessApp.proxy(IKwdFile.class, (method, args) -> switch (method.getName()) {
            case "getRoomById" -> casino;
            default -> HeadlessApp.defaultValue(method.getReturnType());
        });
        disco = new DiscoViewState(kwd, p -> p.x < 10);
        stateManager.attach(disco);
        stateManager.update(0);
    }

    @AfterEach
    void tearDown() throws Exception {
        sound.close();
        headless.close();
    }

    private void event(GameEventType type, Point centre) {
        EventBus.publish(ClientEvents.GAME_EVENT, new GameEvent(type, GameEvent.ThingFlag.ROOM, 1, null, 0, null, centre));
        headless.runQueuedTasks();
    }

    @SuppressWarnings("unchecked")
    private Map<Point, Integer> music() throws ReflectiveOperationException {
        return (Map<Point, Integer>) HeadlessApp.get(disco, "discoMusic");
    }

    private SoundVoice voice(Point centre) throws ReflectiveOperationException {
        return SoundManager.getEngine().getVoice(music().get(centre));
    }

    @Test
    void theDiscoMusicIsLouderCloserToTheCasino() throws ReflectiveOperationException {
        assertFalse(disco.isEnabled(), "nothing to do without a disco");

        event(GameEventType.CASINO_DISCO_START, CASINO);
        event(GameEventType.CASINO_DISCO_START, HIDDEN_CASINO);
        assertTrue(disco.isEnabled());
        assertEquals(2, music().size());

        SoundManager.getEngine().setListener(new Point(5, 5));
        disco.update(0.1f);
        assertEquals(100, voice(CASINO).getVolume(), "right at the Casino");
        assertEquals(0, voice(HIDDEN_CASINO).getVolume(), "not heard from the fog");

        SoundManager.getEngine().setListener(new Point(5, 30));
        disco.update(0.1f);
        assertTrue(voice(CASINO).getVolume() < 100);

        SoundManager.getEngine().setListener(null);
        disco.update(0.1f);
        assertEquals(0, voice(CASINO).getVolume(), "no camera, no music");

        // The discos end, the state rests
        event(GameEventType.CASINO_DISCO_END, CASINO);
        event(GameEventType.CASINO_DISCO_END, HIDDEN_CASINO);
        event(GameEventType.CASINO_DISCO_END, CASINO);
        event(GameEventType.CASINO_FIREWORKS, CASINO);
        disco.update(0.1f);
        assertFalse(disco.isEnabled());
    }

    @Test
    void musicThatIsOverIsForgotten() throws Exception {
        event(GameEventType.CASINO_DISCO_START, CASINO);
        SoundManager.stopSound(music().get(CASINO));
        HeadlessSound.play(0.1f);

        disco.update(0.1f);

        assertTrue(music().isEmpty());
        assertFalse(disco.isEnabled());
    }

    @Test
    void leavingTheGameStopsTheMusic() throws ReflectiveOperationException {
        event(GameEventType.CASINO_DISCO_START, CASINO);

        stateManager.detach(disco);
        stateManager.update(0);

        assertTrue(music().isEmpty());

        // A disco that starts after leaving is not played
        event(GameEventType.CASINO_DISCO_START, CASINO);
        assertTrue(music().isEmpty());
    }
}
