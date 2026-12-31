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
package toniarts.openkeeper.game.data;

/**
 * The value of a skirmish or multiplayer game option that sets how much there
 * is of something, like the gold density and the mana regeneration
 */
public enum OptionLevel {

    LOW, NORMAL, HIGH;

    /**
     * Reads the option from a setting value
     *
     * @param value the value of the setting
     * @return the option, {@code NORMAL} if the value isn't one
     */
    public static OptionLevel fromSetting(Object value) {
        for (OptionLevel level : values()) {
            if (level.name().equalsIgnoreCase(String.valueOf(value))) {
                return level;
            }
        }
        return NORMAL;
    }

    /**
     * Scales an amount. Low halves it, rounding towards zero, and high doubles
     * it
     *
     * @param amount the normal amount
     * @return the amount with this option
     */
    public int apply(int amount) {
        return switch (this) {
            case LOW -> amount / 2;
            case NORMAL -> amount;
            case HIGH -> amount * 2;
        };
    }

}
