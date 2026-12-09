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
package toniarts.openkeeper.utils;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Case insensitive file lookup and the other file path helpers
 */
class PathUtilsTest {

    @TempDir
    Path root;

    private String rootWithSeparator() throws IOException {
        return PathUtils.fixFilePath(root.toRealPath().toString());
    }

    @Test
    void fixFilePathAddsTheSeparatorOnlyOnce() {
        assertEquals("a" + File.separator, PathUtils.fixFilePath("a"));
        assertEquals("a" + File.separator, PathUtils.fixFilePath("a" + File.separator));
    }

    @Test
    void convertFileSeparatorsHandlesBothStyles() {
        assertEquals("a" + File.separator + "b" + File.separator + "c", PathUtils.convertFileSeparators("a/b\\c"));
    }

    @Test
    void stripFileNameReplacesIllegalCharacters() {
        assertEquals("abc_1_txt", PathUtils.stripFileName("abc 1.txt"));
        assertEquals("a_b_c", PathUtils.stripFileName("a/b:c"));
        assertEquals("Plain123", PathUtils.stripFileName("Plain123"));
    }

    @Test
    void filterMatchesSuffixCaseInsensitivelyAndSkipsDirectories() throws IOException {
        Files.createFile(root.resolve("Level.KWD"));
        Files.createFile(root.resolve("level.txt"));
        Files.createDirectory(root.resolve("folder.kwd"));

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(root, PathUtils.getFilterForFilesEndingWith(".kwd"))) {
            int count = 0;
            for (Path path : stream) {
                assertEquals("Level.KWD", path.getFileName().toString());
                count++;
            }
            assertEquals(1, count);
        }
    }

    @Test
    void readInputStreamReadsEverythingAndClosesTheStream() throws IOException {
        boolean[] closed = new boolean[1];
        byte[] data = "hello".getBytes(StandardCharsets.UTF_8);
        ByteArrayInputStream in = new ByteArrayInputStream(data) {

            @Override
            public void close() throws IOException {
                closed[0] = true;
                super.close();
            }
        };
        assertArrayEquals(data, PathUtils.readInputStream(in));
        assertTrue(closed[0]);
    }

    @Test
    void realFileNameIgnoresCaseOfDirectoriesAndFile() throws IOException {
        Path dir = Files.createDirectories(root.resolve("Data").resolve("Sound"));
        Path file = Files.writeString(dir.resolve("Music.WAV"), "x");
        String base = rootWithSeparator();

        assertEquals(file.toRealPath().toString(), PathUtils.getRealFileName(base, "data/sound/music.wav"));
        // Second lookup comes from the cache
        assertEquals(file.toRealPath().toString(), PathUtils.getRealFileName(base, "DATA\\SOUND\\MUSIC.wav"));
        // An exact match is found right away
        assertEquals(file.toRealPath().toString(), PathUtils.getRealFileName(base, "Data/Sound/Music.WAV"));
    }

    @Test
    void realFileNameFindsDirectories() throws IOException {
        Path dir = Files.createDirectories(root.resolve("Maps").resolve("Deep"));
        String base = rootWithSeparator();
        assertEquals(dir.toRealPath() + File.separator, PathUtils.getRealFileName(base, "maps/deep"));
    }

    @Test
    void realFileNameFindsFileInAlreadyKnownFolder() throws IOException {
        Path dir = Files.createDirectories(root.resolve("Alpha").resolve("Beta"));
        Files.writeString(dir.resolve("One.dat"), "1");
        Files.writeString(dir.resolve("Two.DAT"), "2");
        String base = rootWithSeparator();

        // First lookup caches the folder path, the second only needs to match the file name
        PathUtils.getRealFileName(base, "alpha/beta/one.dat");
        assertEquals(dir.resolve("Two.DAT").toRealPath().toString(), PathUtils.getRealFileName(base, "alpha/beta/two.dat"));
    }

    @Test
    void missingFileThrows() throws IOException {
        Files.createDirectories(root.resolve("Here"));
        String base = rootWithSeparator();
        assertThrows(IOException.class, () -> PathUtils.getRealFileName(base, "here/missing.bin"));
    }

    @Test
    void canonicalRelativePathIsRelativeToTheRootAndFallsBackToTheInput() throws IOException {
        Files.createDirectories(root.resolve("Models"));
        Files.writeString(root.resolve("Models").resolve("Thing.j3o"), "x");
        String base = rootWithSeparator();

        assertEquals("Models" + File.separator + "Thing.j3o", PathUtils.getCanonicalRelativePath(base, "models/thing.j3o"));
        assertEquals("nothing/here", PathUtils.getCanonicalRelativePath(base, "nothing/here"));
        assertEquals("nothing/here", PathUtils.getCanonicalRelativePath(base, "nothing/here", false));
    }

    @Test
    void deleteFolderRemovesFilesAndTrees() throws IOException {
        Path tree = Files.createDirectories(root.resolve("tree").resolve("sub"));
        Files.writeString(tree.resolve("a.txt"), "a");
        Files.writeString(root.resolve("tree").resolve("b.txt"), "b");
        Path single = Files.writeString(root.resolve("single.txt"), "s");

        assertTrue(PathUtils.deleteFolder(single));
        assertFalse(Files.exists(single));
        assertTrue(PathUtils.deleteFolder(root.resolve("tree")));
        assertFalse(Files.exists(root.resolve("tree")));
    }

    @Test
    void deleteFolderReportsNothingToDelete() {
        assertFalse(PathUtils.deleteFolder(null));
        assertFalse(PathUtils.deleteFolder(root.resolve("never-existed")));
    }

    @Test
    void checkDkFolderLooksForTheTestMap() throws IOException {
        assertFalse(PathUtils.checkDkFolder(null));
        assertFalse(PathUtils.checkDkFolder(""));
        assertFalse(PathUtils.checkDkFolder(root.toString()));

        Path maps = Files.createDirectories(root.resolve(PathUtils.DKII_MAPS_FOLDER));
        Files.writeString(maps.resolve("FrontEnd3DLevel.kwd"), "x");
        assertTrue(PathUtils.checkDkFolder(root.toString()));
    }

    @Test
    void dkFolderSettingIsStored() {
        String old = PathUtils.getDKIIFolder();
        try {
            PathUtils.setDKIIFolder("/some/folder");
            assertEquals("/some/folder", PathUtils.getDKIIFolder());
        } finally {
            PathUtils.setDKIIFolder(old);
        }
    }
}
