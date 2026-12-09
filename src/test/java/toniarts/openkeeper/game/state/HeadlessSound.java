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

import java.io.File;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.sound.SilentAudioBackend;
import toniarts.openkeeper.game.sound.SoundArchive;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundEvent;
import toniarts.openkeeper.game.sound.SoundEventFlag;
import toniarts.openkeeper.game.sound.SoundEventGroup;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.SoundSample;
import toniarts.openkeeper.tools.convert.sound.BankMapFileEntry.BankFlag;

/**
 * The sound of the game without the sound files and without a sound device:
 * the sound categories are synthetic ones put to the cache of the categories,
 * and the sound engine plays on silent backends whose clips last a moment.
 */
public final class HeadlessSound implements AutoCloseable {

    /** How long a clip plays, in seconds */
    public static final float CLIP_LENGTH = 0.2f;

    private final List<String> keys = new ArrayList<>();

    public HeadlessSound() {
        SoundManager.init(spec -> new SilentAudioBackend(spec, CLIP_LENGTH));
    }

    /**
     * Adds a category with the given events, both as a global and as a local
     * one
     *
     * @param name the category name
     * @param eventIds the events
     * @return this
     */
    public HeadlessSound category(String name, int... eventIds) throws ReflectiveOperationException {
        Map<Integer, SoundEvent> events = new HashMap<>();
        for (int eventId : eventIds) {
            events.put(eventId, new SoundEvent(eventId, 100, EnumSet.noneOf(SoundEventFlag.class), List.of(group())));
        }
        Constructor<SoundCategory> constructor = SoundCategory.class.getDeclaredConstructor(String.class, int.class, Map.class);
        constructor.setAccessible(true);
        SoundCategory category = constructor.newInstance(name, 0b11, events);
        for (String prefix : new String[]{"global:", "local:"}) {
            String key = prefix + name.toUpperCase(Locale.ROOT);
            cache().put(key, category);
            keys.add(key);
        }
        return this;
    }

    private static SoundEventGroup group() {
        SoundArchive archive = new SoundArchive("Global" + File.separator + "Test", EnumSet.of(BankFlag.RESIDENT), null,
                List.of("clip1.mp2"));
        SoundSample sample = new SoundSample(1, 100, (int) (CLIP_LENGTH * 1000), 0, archive);
        return new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, 0.0f, List.of(sample), List.of());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, SoundCategory> cache() throws ReflectiveOperationException {
        return (Map<String, SoundCategory>) HeadlessApp.get(SoundCategory.class, null, "CACHE");
    }

    /**
     * Lets the clips play for the given time
     *
     * @param seconds the time
     */
    public static void play(float seconds) throws InterruptedException {
        long end = System.nanoTime() + (long) (seconds * 1_000_000_000L);
        while (System.nanoTime() < end) {
            SoundManager.tick();
            Thread.sleep(20);
        }
        SoundManager.tick();
    }

    @Override
    public void close() throws ReflectiveOperationException {
        SoundManager.shutdown();
        synchronized (SoundCategory.class) {
            for (String key : keys) {
                cache().remove(key);
            }
        }
    }
}
