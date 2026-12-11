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
package toniarts.openkeeper.tools.convert.kmf;

/**
 * What DK II uses a KMF control point for, by its id. DK II never stores a
 * type: it classifies the raw id by range when it draws a thing (DKII.EXE
 * 0x5A3AA0) or looks up a single id (0x59D260). The raw id stays on
 * {@link AnimControl} and {@link MeshControl}, since the trails need the
 * consecutive ids and some ids have more than one use.
 */
public enum ControlPointType {

    /**
     * Attack trail, drawn while a creature attacks. Each run of consecutive
     * ids is one ribbon. Id 0 is also the melee strike point, where the hit
     * effects appear (0x498E30). The hit sound plays at the attacker.
     */
    ATTACK_TRAIL(0, 999),
    /**
     * Speed blur ribbons, drawn while a creature is hasted. Each run of
     * consecutive ids is one ribbon.
     */
    SPEED_BLUR(1000, 1999),
    /**
     * Fire effect emitters, while a creature is on fire or the rolling boulder
     * is on lava.
     */
    FIRE(2000, 2999),
    /**
     * Where a ranged or casting creature launches from. DK II never reads it
     * and uses the shot offset instead. The Elven Archer has its head on 3001.
     */
    LAUNCH_POINT(3000, 3999),
    /**
     * Electric arcs between the points, on the Electric Chair while it
     * tortures. The Lightning Trap has these points too, but DK II doesn't
     * seem to draw arcs on it.
     */
    ELECTRIC_ARC(4000, 4999),
    /**
     * The head. The dazed stars follow it (0x4810E0) and the blood pool of a
     * dead creature goes under it (0x487C70).
     */
    HEAD(5000, 5000),
    /**
     * The Horned Reaper's fiery feet, which leave burning steps.
     */
    FIERY_FEET(6000, 6999),
    /**
     * The Horned Reaper's head. DK II never reads it.
     */
    REAPER_HEAD(7000, 7000),
    /**
     * Where the Horned Reaper's end of level effect starts when it picks up
     * the gem (0x4744F0).
     */
    GEM_PICKUP(8000, 8000),
    /**
     * The tip of the Horned Reaper's scythe. DK II never reads it.
     */
    SCYTHE_TIP(10000, 10000),
    /**
     * The gem dust sparkles of a creature carrying the Portal Gem.
     */
    PORTAL_GEM(10001, 10001),
    /**
     * Where the Workshop Steel Bucket pours its lava spill (0x470560,
     * 0x4F4B20).
     */
    LAVA_SPILL(10002, 10002),
    /**
     * The Imp's pick hand in the claim start and end animations. DK II never
     * reads it.
     */
    PICK_HAND(10016, 10016),
    /**
     * The sparkles round the rim of the HUD tablet (0x42F040).
     */
    TABLET_SPARKLE(11000, 11015),
    /**
     * Any other id.
     */
    UNKNOWN(Integer.MIN_VALUE, Integer.MAX_VALUE);

    private final int firstId;
    private final int lastId;

    private ControlPointType(int firstId, int lastId) {
        this.firstId = firstId;
        this.lastId = lastId;
    }

    /**
     * Get the first control point id of this type
     *
     * @return the first id
     */
    public int getFirstId() {
        return firstId;
    }

    /**
     * Get the last control point id of this type
     *
     * @return the last id
     */
    public int getLastId() {
        return lastId;
    }

    /**
     * Get the type of a control point id
     *
     * @param id the control point id
     * @return the type, {@link #UNKNOWN} if no other type has the id
     */
    public static ControlPointType of(int id) {
        for (ControlPointType type : values()) {
            if (id >= type.firstId && id <= type.lastId) {
                return type;
            }
        }
        return UNKNOWN;
    }
}
