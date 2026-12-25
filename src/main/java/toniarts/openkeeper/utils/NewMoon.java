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

import java.time.Instant;

/**
 * Tells when the moon is new. The time of a new moon comes from the formula in Jean Meeus, Astronomical
 * Formulae for Calculators, with its two largest corrections.
 */
public final class NewMoon {

    private static final double SECONDS_PER_DAY = 86400;
    private static final double JULIAN_DAY_OF_EPOCH = 2440587.5;
    /**
     * Julian day of the first mean new moon of 1900, the new moons are counted from it
     */
    private static final double FIRST_NEW_MOON = 2415020.75933;
    private static final double DAYS_BETWEEN_NEW_MOONS = 29.53058868;
    private static final double NEW_MOONS_PER_CENTURY = 1236.85;
    /**
     * How near a new moon has to be, as a part of the time between the two new moons around the moment
     */
    private static final double DEVIATION = 0.025;

    private NewMoon() {
    }

    /**
     * Checks if the moon is new at the given moment, or within about 18 hours of it
     *
     * @param time the moment to check
     * @return true if it is new moon
     */
    public static boolean isNewMoon(Instant time) {
        double day = JULIAN_DAY_OF_EPOCH + time.getEpochSecond() / SECONDS_PER_DAY;

        // The real new moon is up to 14 hours off the mean one, so the mean one may be a new moon off
        int last = (int) Math.floor((day - FIRST_NEW_MOON) / DAYS_BETWEEN_NEW_MOONS);
        if (getNewMoon(last) > day) {
            last--;
        } else if (getNewMoon(last + 1) <= day) {
            last++;
        }

        double lastNewMoon = getNewMoon(last);
        double age = (day - lastNewMoon) / (getNewMoon(last + 1) - lastNewMoon);
        return age <= DEVIATION || age >= 1 - DEVIATION;
    }

    /**
     * Calculates the time of a new moon
     *
     * @param number number of the new moon, 0 is the first one of 1900
     * @return the time as a julian day
     */
    private static double getNewMoon(int number) {
        double centuries = number / NEW_MOONS_PER_CENTURY;
        double centuries2 = centuries * centuries;
        double mean = FIRST_NEW_MOON + DAYS_BETWEEN_NEW_MOONS * number
                + 0.0001178 * centuries2 - 0.000000155 * centuries2 * centuries;
        double sunAnomaly = Math.toRadians(359.2242 + 29.10535608 * number);
        double moonAnomaly = Math.toRadians(306.0253 + 385.81691806 * number + 0.0107306 * centuries2);
        return mean + (0.1734 - 0.000393 * centuries) * Math.sin(sunAnomaly) - 0.4068 * Math.sin(moonAnomaly);
    }
}
