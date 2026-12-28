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
package toniarts.openkeeper.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.game.controller.EventLog;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.utils.Point;

/**
 * The event log on its own: the texts of a folder, and the limits of what it keeps.
 */
class EventLogTest {

    private static EventLog log() {
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(EventLogTest.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> null);
        return new EventLog(level, EventLog.Texts.load(null, null), () -> 1.0, () -> 1L);
    }

    @Test
    void aFolderWithoutTheTextFilesGivesNoTexts(@TempDir Path folder) {
        EventLog.Texts texts = EventLog.Texts.load(folder, "level1");
        assertTrue(texts.texts().isEmpty());
        assertTrue(texts.levelTexts().isEmpty());
    }

    @Test
    void theTextsAreReadFromTheFiles(@TempDir Path folder) throws IOException {
        Files.writeString(folder.resolve("Text.properties"), "1=hello\n");
        Files.writeString(folder.resolve("level1.properties"), "2=level text\n");
        EventLog.Texts texts = EventLog.Texts.load(folder, "level1");
        assertEquals("hello", texts.texts().getProperty("1"));
        assertEquals("level text", texts.levelTexts().getProperty("2"));
    }

    @Test
    void aFileThatCantBeReadIsALevelException(@TempDir Path folder) throws IOException {
        Path file = Files.writeString(folder.resolve("Text.properties"), "1=hello\n");
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.getFileStore(file).supportsFileAttributeView("posix"), "no such permissions here (Windows)");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("---------"));
        org.junit.jupiter.api.Assumptions.assumeFalse(Files.isReadable(file), "the files are readable whatever their permissions (root?)");
        assertThrows(LevelWorld.LevelException.class, () -> EventLog.Texts.load(folder, null));
    }

    @Test
    void theLogKeepsTheLastEventsAndTheLastSounds() {
        EventLog log = log();
        for (int i = 0; i < LevelWorld.MAX_EVENTS + 5; i++) {
            log.log("flag", "n" + i);
        }
        assertEquals(LevelWorld.MAX_EVENTS, log.events(0).size());
        assertEquals(LevelWorld.MAX_EVENTS + 5, log.lastEvent());

        GameEvent event = new GameEvent(GameEventType.CREATURE_HURT, GameEvent.ThingFlag.CREATURE, 1, null, 0, null, new Point(1, 1));
        for (int i = 0; i < LevelWorld.MAX_SOUNDS + 5; i++) {
            log.logSounds(event, null);
        }
        assertEquals(LevelWorld.MAX_SOUNDS, log.events(0, java.util.Set.of("sound", "sound_missing")).size());
    }

    @Test
    void flashedTilesAreLoggedAsRectanglesAndAFlashKindFindsThem() {
        EventLog log = log();
        // A 3x2 block, a lone tile, and a tile that joins the block's row but not its rows
        List<Point> points = new ArrayList<>();
        for (int y = 24; y <= 25; y++) {
            for (int x = 14; x <= 16; x++) {
                points.add(new Point(x, y));
            }
        }
        points.add(new Point(3, 3));
        points.add(new Point(18, 24));
        log.flash(points, true, (short) 3);
        log.flash(points, false, (short) 3);

        List<LevelWorld.Event> events = log.events(0, Set.of("flash"));
        assertEquals(2, events.size());
        assertEquals("flash", events.get(0).type());
        assertEquals("on for player 3: 8 tiles [(3,3), (14,24)-(16,25), (18,24)]", events.get(0).text());
        assertEquals("off for player 3: 8 tiles [(3,3), (14,24)-(16,25), (18,24)]", events.get(1).text());
        // Without a kind it is part of the plain log: it is the hint a player must not miss
        assertEquals(2, log.events(0).size());
        assertEquals(1, log.events(events.get(0).seq()).size());
    }

    @Test
    void aFlashingButtonIsLoggedWithItsTargetAndTime() {
        EventLog log = log();
        log.flashButton(TriggerAction.MakeType.ROOM, 5, null, true, 0);
        log.flashButton(TriggerAction.MakeType.MISC_BUTTON, 245, TriggerAction.ButtonType.MPD_TOOLBOX, false, 7);
        List<LevelWorld.Event> events = log.events(0, Set.of("flash_button"));
        assertEquals(2, events.size());
        assertEquals("on ROOM 5, time 0", events.get(0).text());
        assertEquals("off MISC_BUTTON 245 MPD_TOOLBOX, time 7", events.get(1).text());
        assertTrue(log.events(0, Set.of("flash")).isEmpty());
    }
}
