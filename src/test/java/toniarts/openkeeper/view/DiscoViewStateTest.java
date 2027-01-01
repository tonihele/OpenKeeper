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
import com.jme3.app.state.AppStateManager;
import com.simsilica.event.EventBus;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.event.ClientEvents;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.sound.GameEventSoundPlayer;
import toniarts.openkeeper.game.sound.SoundArchive;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundEvent;
import toniarts.openkeeper.game.sound.SoundEventGroup;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.SoundSample;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The end of a Casino's disco is heard like its music: wherever the camera is,
 * but not from the fog of war
 */
class DiscoViewStateTest {

    private static final String CATEGORY = "global:DISCO_CASINO";
    private static final Point CASINO = new Point(50, 50);

    private final IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> switch (method.getName()) {
                case "getRoomById" -> SoundFixtures.room("DISCO_CASINO");
                default -> throw new UnsupportedOperationException(method.getName());
            });
    private final Application app = (Application) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{Application.class}, (proxy, method, args) -> switch (method.getName()) {
                case "enqueue" -> {
                    if (args[0] instanceof Callable<?> callable) {
                        callable.call();
                    } else {
                        ((Runnable) args[0]).run();
                    }
                    yield null;
                }
                default -> throw new UnsupportedOperationException(method.getName());
            });
    private final GameEventSoundPlayer eventSounds = new GameEventSoundPlayer(kwdFile, speech -> {
    });
    private Map<String, SoundCategory> categories;
    private boolean explored = true;
    private final DiscoViewState disco = new DiscoViewState(kwdFile, tile -> explored);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        SoundSample sample = new SoundSample(1, 100, 1000, 0, new SoundArchive("Global/Synthetic", Set.of(), null, List.of("needle.wav")));
        SoundEventGroup group = new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, 20, List.of(sample), List.of());
        var constructor = SoundCategory.class.getDeclaredConstructor(String.class, int.class, Map.class);
        constructor.setAccessible(true);
        var cache = SoundCategory.class.getDeclaredField("CACHE");
        cache.setAccessible(true);
        categories = (Map<String, SoundCategory>) cache.get(null);
        categories.put(CATEGORY, constructor.newInstance("DISCO_CASINO", 1, Map.of(ThingSounds.ROOM_CASINO_DISCO_OVER,
                new SoundEvent(ThingSounds.ROOM_CASINO_DISCO_OVER, 100, Set.of(), List.of(group)))));
        SoundManager.init(spec -> null);
        SoundManager.setListener(new Point(1, 1));
        disco.initialize(new AppStateManager(app), app);
        eventSounds.register();
    }

    @AfterEach
    void close() {
        eventSounds.unregister();
        disco.cleanup();
        SoundManager.shutdown();
        categories.remove(CATEGORY);
    }

    @Test
    void recordStopsWhereverTheCameraIs() {
        endDisco();

        assertEquals(1, SoundManager.getEngine().getActiveVoiceCount());
    }

    @Test
    void discoInTheFogOfWarEndsUnheard() {
        explored = false;
        SoundManager.setListener(CASINO);

        endDisco();

        assertEquals(0, SoundManager.getEngine().getActiveVoiceCount());
    }

    private static void endDisco() {
        EventBus.publish(ClientEvents.GAME_EVENT, new GameEvent(GameEventType.CASINO_DISCO_END,
                GameEvent.ThingFlag.ROOM, 1, null, 0, null, CASINO));
    }

}
