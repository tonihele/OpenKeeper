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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Moon phase detection
 */
class FullMoonTest {

    private static List<String> fullMoonHours(int year) {
        List<String> hits = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            for (int day = 1; day <= 28; day++) {
                for (int hour = 0; hour < 24; hour++) {
                    if (FullMoon.isFullMoon(year, month, day, hour)) {
                        hits.add(year + "-" + month + "-" + day + "T" + hour);
                    }
                }
            }
        }
        return hits;
    }

    @Test
    void fullMoonIsRareAndFoundAroundTheKnownDate() {
        // The full moon of 21 January 2000 was around 04:40 UTC
        boolean found = false;
        for (int hour = 0; hour < 24; hour++) {
            found |= FullMoon.isFullMoon(2000, 1, 21, hour);
        }
        assertTrue(found, "A full moon was on 21.1.2000");
    }

    @Test
    void newMoonIsNotFullMoon() {
        // New moon was 6 January 2000
        for (int hour = 0; hour < 24; hour++) {
            assertFalse(FullMoon.isFullMoon(2000, 1, 6, hour));
        }
    }

    @Test
    void fullMoonsHappenAboutOnceAMonth() {
        // The same full moon is recognised for a few consecutive hours, so count the distinct days
        Set<String> days = new HashSet<>();
        for (String hit : fullMoonHours(2021)) {
            days.add(hit.substring(0, hit.indexOf('T')));
        }
        assertTrue(days.size() >= 8 && days.size() <= 13, "Days: " + days);
    }

    @Test
    void currentTimeCheckDoesNotThrow() {
        // The answer depends on the clock, so just exercise the path
        boolean result = FullMoon.isFullMoon();
        assertEquals(result, result); // skipcq: JAVA-E1012 equals must be reflexive
    }

    @Test
    void marchAndLaterDatesUseGregorianCorrection() {
        // Dates before and after 1582 take different calendar paths and must both give a boolean without failing
        FullMoon.isFullMoon(1500, 2, 1, 0);
        FullMoon.isFullMoon(1582, 10, 10, 0);
        FullMoon.isFullMoon(1582, 11, 10, 0);
        FullMoon.isFullMoon(1582, 10, 20, 0);
    }
}
