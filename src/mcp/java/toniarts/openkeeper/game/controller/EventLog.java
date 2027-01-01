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
package toniarts.openkeeper.game.controller;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.DoubleSupplier;
import java.util.function.LongSupplier;
import java.util.stream.Stream;
import toniarts.openkeeper.game.controller.LevelWorld.Event;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.utils.Point;

/**
 * The log of what a game told its player: messages and speech with their text, flag changes, the end of the game
 * and the sound log. It is fed by the headless {@link LevelWorld} from its proxy service and by the MCP bridge
 * from a game session listener of the running game. Thread safe.
 */
public final class EventLog {

    /**
     * The interface texts and the texts of one level
     *
     * @param texts the interface texts, by id
     * @param levelTexts the texts of the level, by id
     */
    public record Texts(Properties texts, Properties levelTexts) {

        /**
         * Loads the texts
         *
         * @param folder the converted interface texts, may be {@code null} for none
         * @param textsName the name of the level's text file without its extension, may be {@code null}
         * @return the texts
         */
        public static Texts load(Path folder, String textsName) {
            Properties texts = new Properties();
            Properties levelTexts = new Properties();
            if (folder != null) {
                load(texts, folder.resolve("Text.properties"));
                if (textsName != null) {
                    load(levelTexts, folder.resolve(textsName + ".properties"));
                }
            }
            return new Texts(texts, levelTexts);
        }

        private static void load(Properties target, Path file) {
            if (!Files.isRegularFile(file)) {
                return;
            }
            try (InputStream in = Files.newInputStream(file); Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                target.load(reader);
            } catch (IOException e) {
                throw new LevelWorld.LevelException("can't read the texts " + file.getFileName() + ": " + e, e);
            }
        }
    }

    private final Deque<Event> events = new ArrayDeque<>();
    private final Deque<Event> sounds = new ArrayDeque<>();
    private final IKwdFile level;
    private final Texts texts;
    private final DoubleSupplier time;
    private final LongSupplier ticks;
    private long eventCount;

    /**
     * @param level the level, for the sound categories
     * @param texts the texts
     * @param time the game time in seconds, for the time of an event
     * @param ticks the logic ticks so far, for the sound entries
     */
    public EventLog(IKwdFile level, Texts texts, DoubleSupplier time, LongSupplier ticks) {
        this.level = level;
        this.texts = texts;
        this.time = time;
        this.ticks = ticks;
    }

    private static String text(Properties properties, Object id) {
        String text = properties.getProperty(String.valueOf(id));
        return text == null ? null : text.trim();
    }

    /**
     * Logs an event of any type
     *
     * @param type the type of the event
     * @param text its text
     */
    public synchronized void log(String type, String text) {
        events.addLast(new Event(++eventCount, time.getAsDouble(), type, text));
        while (events.size() > LevelWorld.MAX_EVENTS) {
            events.removeFirst();
        }
    }

    /**
     * Logs an event of any type with structured fields, which level_events lists with the event. The fields must hold the
     * {@code tick} of the event, like the sound entries do
     *
     * @param type the type of the event
     * @param text its text
     * @param fields the fields
     */
    public synchronized void log(String type, String text, Map<String, Object> fields) {
        events.addLast(new Event(++eventCount, time.getAsDouble(), type, text, fields));
        while (events.size() > LevelWorld.MAX_EVENTS) {
            events.removeFirst();
        }
    }

    public void message(int textId, Object player) {
        log("message", "text " + textId + " for player " + player + ": " + text(texts.texts(), textId));
    }

    public void speech(int speechId, boolean showText) {
        log("speech", "speech " + speechId + (showText ? "" : " (no text)") + ": " + text(texts.levelTexts(), speechId - 1));
    }

    public void end(boolean won, Object player) {
        log("end", (won ? "won" : "lost") + " by player " + player,
                Map.<String, Object>of("tick", ticks.getAsLong(), "result", won ? "won" : "lost"));
    }

    public void widescreen(boolean enable) {
        log("widescreen", String.valueOf(enable));
    }

    /**
     * Logs that the level lets tiles flash or stops it, a block of tiles is one rectangle in the text
     *
     * @param points the tiles
     * @param enabled {@code true} when they start flashing
     * @param player the player they flash for
     */
    public void flash(List<Point> points, boolean enabled, Object player) {
        log("flash", (enabled ? "on" : "off") + " for player " + player + ": " + points.size() + " tiles " + rectangles(points));
    }

    /**
     * Logs that the level lets a button of the interface flash or stops it
     *
     * @param buttonType the kind of the button
     * @param targetId the id of the room, creature, door, trap or spell, or the button
     * @param targetButtonType the button, when it is a plain button of the interface
     * @param enabled {@code true} when it starts flashing
     * @param time how long it flashes in seconds, 0 for until it is stopped
     */
    public void flashButton(TriggerAction.MakeType buttonType, int targetId, TriggerAction.ButtonType targetButtonType,
            boolean enabled, int time) {
        log("flash_button", (enabled ? "on" : "off") + " " + (buttonType == null ? null : buttonType.name()) + " " + targetId
                + (targetButtonType == null ? "" : " " + targetButtonType.name()) + ", time " + time);
    }

    /**
     * The tiles as rectangles, sorted by their top left corner: {@code [(14,24)-(16,26), (3,3)]}
     *
     * @param points the tiles, in any order
     * @return the text
     */
    static String rectangles(List<Point> points) {
        List<Point> sorted = points.stream().distinct().sorted(Comparator.<Point>comparingInt(p -> p.y).thenComparingInt(p -> p.x)).toList();
        // The runs of a row, then the equal runs of the following rows are one rectangle
        List<int[]> runs = new ArrayList<>();
        for (Point p : sorted) {
            int[] last = runs.isEmpty() ? null : runs.get(runs.size() - 1);
            if (last != null && last[0] == p.y && last[2] == p.x - 1) {
                last[2] = p.x;
            } else {
                runs.add(new int[]{p.y, p.x, p.x});
            }
        }
        List<int[]> rectangles = new ArrayList<>();
        boolean[] used = new boolean[runs.size()];
        for (int i = 0; i < runs.size(); i++) {
            if (used[i]) {
                continue;
            }
            int[] run = runs.get(i);
            int[] rectangle = {run[1], run[0], run[2], run[0]};
            for (int j = i + 1; j < runs.size(); j++) {
                int[] next = runs.get(j);
                if (!used[j] && next[0] == rectangle[3] + 1 && next[1] == rectangle[0] && next[2] == rectangle[2]) {
                    used[j] = true;
                    rectangle[3] = next[0];
                }
            }
            rectangles.add(rectangle);
        }
        rectangles.sort(Comparator.<int[]>comparingInt(r -> r[1]).thenComparingInt(r -> r[0]));
        StringBuilder text = new StringBuilder("[");
        for (int[] r : rectangles) {
            if (text.length() > 1) {
                text.append(", ");
            }
            text.append('(').append(r[0]).append(',').append(r[1]).append(')');
            if (r[0] != r[2] || r[1] != r[3]) {
                text.append("-(").append(r[2]).append(',').append(r[3]).append(')');
            }
        }
        return text.append(']').toString();
    }

    /**
     * Logs the sound of a game event, see {@link SoundLog}
     *
     * @param event the game event
     * @param player the audience, {@code null} for all players
     */
    public synchronized void logSounds(GameEvent event, Short player) {
        long tick = ticks.getAsLong();
        for (SoundLog.Entry entry : SoundLog.describe(tick, event, player, level)) {
            Map<String, Object> fields = entry.fields();
            String text = entry.kind().equals(SoundLog.SOUND)
                    ? event.type + " -> " + fields.get("category") + " " + fields.get("soundEvent")
                    : event.type + " -> no sound";
            sounds.addLast(new Event(++eventCount, time.getAsDouble(), entry.kind(), text, fields));
            while (sounds.size() > LevelWorld.MAX_SOUNDS) {
                sounds.removeFirst();
            }
        }
    }

    /** The events with a number above {@code after}, oldest first, without the sound entries */
    public synchronized List<Event> events(long after) {
        return events.stream().filter(e -> e.seq() > after).toList();
    }

    /**
     * The events and sound entries with a number above {@code after}, oldest first
     *
     * @param after the number of the last event the caller knows
     * @param kinds the event types to keep, {@code null} for all but the sound entries
     * @return the events
     */
    public synchronized List<Event> events(long after, Set<String> kinds) {
        if (kinds == null) {
            return events(after);
        }
        return Stream.concat(events.stream(), sounds.stream())
                .filter(e -> e.seq() > after && kinds.contains(e.type()))
                .sorted(Comparator.comparingLong(Event::seq)).toList();
    }

    /** The number of the last event, 0 if there was none */
    public synchronized long lastEvent() {
        return eventCount;
    }
}
