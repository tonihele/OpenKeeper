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
package toniarts.openkeeper.tools.convert.conversion.task;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.tools.convert.bf4.Bf4FontBuilder;
import toniarts.openkeeper.utils.PathUtils;

import static org.junit.jupiter.api.Assertions.*;

class ConvertFontsTest {

    private static String prepare(Path root, String... fontNames) throws IOException {
        Path fonts = root.resolve(PathUtils.DKII_TEXT_DEFAULT_FOLDER);
        for (String name : fontNames) {
            Bf4FontBuilder.write(fonts.resolve(name), Bf4FontBuilder.glyph('A', 4, 8, 3), Bf4FontBuilder.glyph('B', 4, 8, 4));
        }
        Files.createDirectories(fonts);
        return root.toString() + File.separator;
    }

    @Test
    void convertsFontsToImagesAndDescriptions(@TempDir Path root) throws Exception {
        String dk = prepare(root, "FONT_MENU16.bf4", "font_small10.BF4");
        Path out = root.resolve("fonts");
        ConvertFonts task = new ConvertFonts(dk, out.toString() + File.separator, true);
        task.executeTask();

        assertTrue(Files.size(out.resolve("Menu16.png")) > 0);
        assertTrue(Files.readString(out.resolve("Menu16.fnt")).contains("info face=\"Menu16\" size=16"));
        assertTrue(Files.exists(out.resolve("Small10.png")));
        assertEquals(toniarts.openkeeper.tools.convert.AssetsConverter.ConvertProcess.FONTS, task.getConvertProcess());
    }

    @Test
    void unrecognizedFontNamesFailTheTask(@TempDir Path root) throws IOException {
        String dk = prepare(root, "strange.bf4");
        ConvertFonts task = new ConvertFonts(dk, root.resolve("fonts").toString() + File.separator, true);
        assertThrows(RuntimeException.class, task::executeTask);
    }

    @Test
    void missingTextFolderFails(@TempDir Path root) {
        ConvertFonts task = new ConvertFonts(root.toString() + File.separator, root.resolve("f").toString() + File.separator, true);
        assertThrows(RuntimeException.class, task::executeTask);
    }
}
