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
package toniarts.openkeeper.view.text;

import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.utils.TextParameter;

import static org.junit.jupiter.api.Assertions.*;

class MapTileTextParserTest {

    private final MapTileTextParser parser = new MapTileTextParser();

    private static IMapTileInformation tile() {
        return (IMapTileInformation) Proxy.newProxyInstance(IMapTileInformation.class.getClassLoader(),
                new Class<?>[]{IMapTileInformation.class}, (p, m, a) -> switch (m.getName()) {
                    case "getHealthPercent" -> 40;
                    case "getManaGain" -> 5;
                    case "getGold" -> 250;
                    default -> null;
                });
    }

    @Test
    void theTileFillsItsHealthManaAndGold() {
        assertEquals("40", parser.getReplacement(TextParameter.HEALTH_PERCENTAGE, tile()));
        assertEquals("5", parser.getReplacement(TextParameter.MANA_GAIN, tile()));
        assertEquals("250", parser.getReplacement(TextParameter.GOLD, tile()));
        assertTrue(parser.getReplacement(TextParameter.NAME, tile()).contains("not implemented"));
    }

    @Test
    void textsAreParsedWithTheTileValues() {
        assertEquals("Gold: 250, health 40%, 100% sure", parser.parseText("Gold: %67, health %37%, 100%% sure", tile()));
        assertNotNull(parser.parseText("Nothing to fill", tile()));
    }
}
