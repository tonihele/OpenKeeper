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
package toniarts.openkeeper.tools.convert;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.tools.convert.bf4.Bf4File;
import toniarts.openkeeper.tools.convert.bf4.Bf4FontBuilder;

import static org.junit.jupiter.api.Assertions.*;

class FontCreatorTest {

    private static FontCreator creator(Path dir, byte[]... glyphs) throws IOException {
        return new FontCreator(new Bf4File(Bf4FontBuilder.write(dir.resolve("f.bf4"), glyphs)), 12, "Test12.png");
    }

    @Test
    void describesTheGlyphsInBmFontFormat(@TempDir Path dir) throws IOException {
        FontCreator fc = creator(dir, Bf4FontBuilder.glyph('A', 4, 8, 3), Bf4FontBuilder.glyph('B', 6, 8, 5),
                Bf4FontBuilder.glyph(' ', 0, 0, 0));
        String d = fc.getDescription();
        assertTrue(d.startsWith("info face=\"Test12\" size=12 "));
        assertTrue(d.contains("common lineHeight=8 "), d);
        // The sheet is as small as possible, so this needs two pages of 8x8
        assertEquals(2, fc.getFontImages().size());
        assertTrue(d.contains("pages=2 "), d);
        assertTrue(d.contains("scaleW=8 scaleH=8 "), d);
        assertTrue(d.contains("page id=0 file=\"Test12_0.png\""), d);
        assertTrue(d.contains("page id=1 file=\"Test12_1.png\""), d);
        assertTrue(d.contains("chars count=" + (int) 'B'), d);
        assertTrue(d.contains("char id=65    x=0    y=0    width=4    height=8    xoffset=0    yoffset=1    xadvance=5    page=0    chnl=0"), d);
        assertTrue(d.contains("char id=66    x=0    y=0    width=6    height=8    xoffset=0    yoffset=1    xadvance=7    page=1    chnl=0"), d);
        assertTrue(d.contains("char id=32    x=0    y=0    width=0"), "glyphs without an image are only described");
        FontCreator.FontImage first = fc.getFontImages().get(0);
        assertEquals("Test12_0.png", first.fileName());
        assertEquals(0, first.page());
        assertTrue(first.toString().contains("Test12_0.png"));
        // The glyph pixels are drawn to the sheets at their positions
        assertEquals(3, first.fontImage().getRaster().getSample(1, 1, 0));
        assertEquals(0, first.fontImage().getRaster().getSample(6, 1, 0));
        assertEquals(5, fc.getFontImages().get(1).fontImage().getRaster().getSample(5, 1, 0));
    }

    @Test
    void glyphsWrapToTheNextRowAndDuplicatesAreSkipped(@TempDir Path dir) throws IOException {
        List<byte[]> glyphs = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            glyphs.add(Bf4FontBuilder.glyph((char) ('a' + (i % 26)), 8, 8, 1));
        }
        FontCreator fc = creator(dir, glyphs.toArray(new byte[0][]));
        String d = fc.getDescription();
        assertEquals(26, d.lines().filter(l -> l.startsWith("char id=")).count(), "each character once");
        int side = fc.getFontImages().get(0).fontImage().getWidth();
        assertEquals(side, fc.getFontImages().get(0).fontImage().getHeight());
        assertTrue(d.contains("scaleW=" + side));
        assertTrue(d.lines().anyMatch(l -> l.startsWith("char id=") && !l.contains("y=0 ")), "some glyph starts on a later row");
    }

    @Test
    void pagesAreAddedWhenTheSheetIsFull(@TempDir Path dir) throws IOException {
        List<byte[]> glyphs = new ArrayList<>();
        // 3 x 64 x 64 glyphs of 64x64 pixels cannot fit one sheet that stays within the page limit
        for (int i = 0; i < 400; i++) {
            glyphs.add(Bf4FontBuilder.glyph((char) (0x100 + i), 64, 64, 2));
        }
        FontCreator fc = creator(dir, glyphs.toArray(new byte[0][]));
        assertTrue(fc.getFontImages().size() > 1);
        assertEquals("Test12.png".replace(".png", "_1.png"), fc.getFontImages().get(1).fileName());
        assertTrue(fc.getDescription().contains("page id=1 file=\"Test12_1.png\""));
    }
}
