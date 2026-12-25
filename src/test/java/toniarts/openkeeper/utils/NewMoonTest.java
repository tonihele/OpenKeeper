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

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewMoonTest {

    /**
     * Published new moons, the first two are solar eclipses
     */
    @ParameterizedTest
    @ValueSource(strings = {"1999-08-11T11:08:00Z", "2024-04-08T18:21:00Z", "2000-01-06T18:14:00Z",
        "2025-01-29T12:36:00Z"})
    void shownFor17HoursAroundANewMoonButNotFor19(String newMoon) {
        Instant time = Instant.parse(newMoon);

        assertTrue(NewMoon.isNewMoon(time));
        assertTrue(NewMoon.isNewMoon(time.minus(Duration.ofHours(17))));
        assertTrue(NewMoon.isNewMoon(time.plus(Duration.ofHours(17))));
        assertFalse(NewMoon.isNewMoon(time.minus(Duration.ofHours(19))));
        assertFalse(NewMoon.isNewMoon(time.plus(Duration.ofHours(19))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2000-01-21T04:40:00Z", "2024-04-23T23:49:00Z", "2025-01-13T22:27:00Z"})
    void notShownAtAFullMoon(String fullMoon) {
        assertFalse(NewMoon.isNewMoon(Instant.parse(fullMoon)));
    }

    @Test
    void shownForATwentiethOfTheTimeOverTheYears() {
        Instant start = Instant.parse("2000-01-01T00:00:00Z");
        int hours = 20 * 365 * 24;
        int shown = 0;
        for (int hour = 0; hour < hours; hour++) {
            if (NewMoon.isNewMoon(start.plus(Duration.ofHours(hour)))) {
                shown++;
            }
        }

        assertEquals(0.05, (double) shown / hours, 0.001);
    }

    @Test
    void theSameClockTimeInAnotherTimeZoneIsAnotherMoment() {
        // 16 hours after the new moon in UTC, but 26 hours after it at the same clock time ten hours behind UTC
        assertTrue(NewMoon.isNewMoon(OffsetDateTime.parse("2024-04-09T10:21:00Z").toInstant()));
        assertFalse(NewMoon.isNewMoon(OffsetDateTime.parse("2024-04-09T10:21:00-10:00").toInstant()));
    }
}
