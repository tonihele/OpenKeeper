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
package toniarts.openkeeper.game.controller.creature;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import java.util.Set;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;

/**
 * The rules of a melee fight between creatures, as the original game has them
 */
public final class CombatRules {

    /**
     * How many creatures can attack the same creature at once in melee, and
     * how many with spells. DK II keeps a list of 8 of each (creature +0x514
     * and +0x504, filled in 0x45A9A0)
     */
    public static final int MAX_MELEE_ATTACKERS = 8;
    public static final int MAX_RANGED_ATTACKERS = 8;

    /**
     * The original measures angles in 2048 steps per full circle
     */
    private static final int HALF_CIRCLE_STEPS = 1024;
    private static final int STEPS_PER_BONUS_PERCENT = 20;
    private static final int MIN_REAR_ATTACK_BONUS_PERCENT = 16;

    /**
     * Closer than this, in tiles, a creature that is not a support fighter
     * stops casting and fights in melee (0x45CB00 compares the squared
     * distance to 0x1000, one tile in the original's fixed point)
     */
    private static final float MELEE_SWITCH_DISTANCE = 1f;

    private CombatRules() {
        // Nope
    }

    /**
     * Adds the bonus for hitting a creature from its side or back. The bonus
     * grows with the angle between the target's facing and the direction of
     * the attacker, from 16 % at about 56 degrees off the front up to 51 % at
     * the back. Attacks from the front get no bonus.
     *
     * @param damage the damage of the hit
     * @param attackerPosition where the attacker stands
     * @param targetPosition where the target stands
     * @param targetRotation the target's rotation around the y-axis
     * @return the damage with the bonus added
     */
    public static int addRearAttackBonus(int damage, Vector3f attackerPosition, Vector3f targetPosition, float targetRotation) {
        float dx = attackerPosition.x - targetPosition.x;
        float dz = attackerPosition.z - targetPosition.z;
        float length = FastMath.sqrt(dx * dx + dz * dz);
        if (length == 0) {
            return damage;
        }

        // Facing of the target, the same way the view turns the model
        float facingX = FastMath.sin(targetRotation);
        float facingZ = FastMath.cos(targetRotation);
        float cos = FastMath.clamp((facingX * dx + facingZ * dz) / length, -1f, 1f);
        int steps = Math.min(HALF_CIRCLE_STEPS - 1, (int) (FastMath.acos(cos) / FastMath.PI * HALF_CIRCLE_STEPS));
        int bonusPercent = steps / STEPS_PER_BONUS_PERCENT;
        if (bonusPercent < MIN_REAR_ATTACK_BONUS_PERCENT) {
            return damage;
        }

        return damage + damage * bonusPercent / 100;
    }

    /**
     * Does the creature fight in melee instead of casting an attack spell. It
     * does when no attack spell is usable, and when the target is closer than
     * a tile, except for the support fight style, which keeps casting up close
     * (0x45CB00).
     *
     * @param hasUsableAttackSpell is there an attack spell ready and in range
     * @param spellOnlyOnCreaturesButTargetIsNot the spell only works on creatures and the target is not one (a door
     * or an object), which also means melee (0x45CB00)
     * @param distanceTiles the distance to the target on the ground plane
     * @param style the creature's fight style
     * @return true if the creature should use its melee attack
     */
    public static boolean shouldMelee(boolean hasUsableAttackSpell, boolean spellOnlyOnCreaturesButTargetIsNot, float distanceTiles, Creature.FightStyle style) {
        return !hasUsableAttackSpell || spellOnlyOnCreaturesButTargetIsNot
                || distanceTiles < MELEE_SWITCH_DISTANCE && style != Creature.FightStyle.SUPPORT;
    }

    /**
     * How many turns a melee swing takes. It plays its start part, the swing
     * and its end part one after another at the animation's frame rate, a part
     * carrying the time left over from the one before it into the next
     * (0x4B3C10, 0x4B41E0). It ends on the turn after the turn its last frame
     * is reached (0x496AA0). A Knight's 9 + 30 + 11 frames at 18 fps take 11.1
     * turns at 4 turns a second, so it swings every 13 turns.
     *
     * @param swing the melee animation
     * @param ticksPerSec the level's turns per second
     * @return the turns from one swing to the next
     */
    public static int getSwingTurns(ArtResource swing, int ticksPerSec) {
        int fps = swing.<Number>getData(ArtResource.KEY_FPS).intValue();
        int frames = swing.<Number>getData(ArtResource.KEY_FRAMES).intValue();
        if (swing.getFlags().contains(ArtResource.ArtResourceFlag.HAS_START_ANIMATION)) {
            frames += swing.<Number>getData(ArtResource.KEY_START_AF).intValue();
        }
        if (swing.getFlags().contains(ArtResource.ArtResourceFlag.HAS_END_ANIMATION)) {
            frames += swing.<Number>getData(ArtResource.KEY_END_AF).intValue();
        }
        return (frames * ticksPerSec + fps - 1) / fps + 1;
    }

    /**
     * How long into a swing its blow lands: the creature's shot delay
     * (0x498E30, and 0x498CA0 at a Training Dummy), counted in whole turns
     * rounded down (0x492320)
     *
     * @param creature the creature
     * @param ticksPerSec the level's turns per second
     * @return the time in seconds
     */
    public static double getHitDelay(Creature creature, int ticksPerSec) {
        return (int) (creature.getShotDelay() * ticksPerSec) / (double) ticksPerSec;
    }

    /**
     * Can the attacker hurt the target at all. Horned Reapers take no damage,
     * and creatures only attackable by the Horned Reaper take damage only from
     * it.
     *
     * @param attackerFlags the attacker's creature flags
     * @param targetFlags the target's creature flags
     * @return true if the target takes damage from the attacker
     */
    public static boolean canBeHurtBy(Set<Creature.CreatureFlag> attackerFlags, Set<Creature.CreatureFlag> targetFlags) {
        if (targetFlags.contains(Creature.CreatureFlag.IS_HORNY)) {
            return false;
        }

        return !targetFlags.contains(Creature.CreatureFlag.ONLY_ATTACKABLE_BY_HORNY)
                || attackerFlags.contains(Creature.CreatureFlag.IS_HORNY);
    }

}
