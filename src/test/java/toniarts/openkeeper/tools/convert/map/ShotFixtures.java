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
package toniarts.openkeeper.tools.convert.map;

import java.util.EnumSet;
import java.util.List;

public final class ShotFixtures {

    /**
     * Shot 21 as it ships in the original data
     */
    public static final short THUNDERBOLT_ID = 21;

    /**
     * Shot 15 as it ships in the original data
     */
    public static final short INFERNO_ID = 15;

    /**
     * Shot 1 as it ships in the original data, the Warlock's and the Wizard's
     * fireball
     */
    public static final short FIREBALL_ID = 1;
    public static final short GUIDED_BOLT_ID = 35;

    /**
     * The Vampire's Raise Dead
     */
    public static final short RAISE_DEAD_ID = 40;

    /**
     * The Cyclone of the Wind spell
     */
    public static final short CYCLONE_ID = 41;

    /**
     * Create Creature, the shot a Skeleton Army shot dies into
     */
    public static final short CREATE_CREATURE_ID = 2;

    /**
     * The fireball's effect when it hits a thing, "Spot Hit 4"
     */
    public static final int FIREBALL_HIT_EFFECT_ID = 234;

    /**
     * The Boulder Trap's shot in the original data
     */
    public static final short BOULDER_ID = 26;

    /**
     * Shot 61 as it ships in the original data, the Maiden's web
     */
    public static final short WEB_ID = 61;

    /**
     * Shot 3 as it ships in the original data, the Bile Demon's Gas Cloud
     */
    public static final short GAS_CLOUD_ID = 3;

    /**
     * Shot 23 as it ships in the original data, the Bile Demon's Gas Missile
     */
    public static final short GAS_MISSILE_ID = 23;

    /**
     * Shot 55 as it ships in the original data, the cloud the Gas Missile
     * leaves
     */
    public static final short GAS_MISSILE_CLOUD_ID = 55;

    /**
     * Shot 18 as it ships in the original data, the Elven Archer's Grenade
     */
    public static final short GRENADE_ID = 18;

    /**
     * Shot 19 as it ships in the original data, the Grenade's explosion
     */
    public static final short GRENADE_EXPLOSION_ID = 19;

    /**
     * Shot 37 as it ships in the original data, the Mistress's and the Dark
     * Angel's Hail Storm
     */
    public static final short HAIL_STORM_ID = 37;

    /**
     * Shot 17 as it ships in the original data, the storm Hail Storm leaves
     */
    public static final short HAIL_STORM_CLOUD_ID = 17;

    private ShotFixtures() {
    }

    public static Shot shot(short shotId, Shot.ProcessType processType, int health, EnumSet<Shot.ShotProcessFlag> processFlags) {
        Shot shot = new Shot();
        shot.setShotId(shotId);
        shot.setName("Shot " + shotId);
        shot.setProcessType(processType);
        shot.setHealth(health);
        shot.setShotProcessFlags(processFlags);
        shot.setFlags(EnumSet.noneOf(Shot.ShotFlag.class));
        return shot;
    }

    /**
     * The fireball, with the values of the original data
     */
    public static Shot fireball() {
        return fireball(Shot.AttackCategory.FIRE);
    }

    /**
     * The fireball with another attack category
     *
     * @param attackCategory the attack category
     * @return the shot
     */
    public static Shot fireball(Shot.AttackCategory attackCategory) {
        Shot shot = shot(FIREBALL_ID, Shot.ProcessType.NONE, 60, EnumSet.noneOf(Shot.ShotProcessFlag.class));
        shot.setSpeed(0.9f);
        shot.setRadius(0.2f);
        shot.setCollideType(Shot.CollideType.ENEMY_CREATURES);
        shot.setDamageType(Shot.DamageType.HIT_THING);
        shot.setAttackCategory(attackCategory);
        shot.setHitThingEffectId(FIREBALL_HIT_EFFECT_ID);
        shot.setFlags(EnumSet.of(Shot.ShotFlag.DIE_WHEN_HIT_SOLID, Shot.ShotFlag.DIE_WHEN_HIT_THING, Shot.ShotFlag.DIE_OVER_TIME,
                Shot.ShotFlag.MOVE_TOWARDS_TARGET, Shot.ShotFlag.RECOIL));
        return shot;
    }

    /**
     * The Boulder Trap's shot, with the values of the original data
     */
    public static Shot boulder() {
        Shot shot = shot(BOULDER_ID, Shot.ProcessType.BOULDER, 1, EnumSet.of(Shot.ShotProcessFlag.AT_START));
        shot.setSpeed(0.5f);
        shot.setRadius(0.2f);
        shot.setCollideType(Shot.CollideType.ALL_CREATURES);
        shot.setDamageType(Shot.DamageType.NONE);
        shot.setFlags(EnumSet.of(Shot.ShotFlag.DIE_OVER_TIME, Shot.ShotFlag.MOVE_TOWARDS_TARGET));
        return shot;
    }

    /**
     * The Maiden's web, with the values of the original data
     */
    public static Shot web() {
        Shot shot = shot(WEB_ID, Shot.ProcessType.WEB_AREA_EFFECT, 16, EnumSet.of(Shot.ShotProcessFlag.HIT_COLLIDE_THING));
        shot.setSpeed(0.5f);
        shot.setRadius(0.2f);
        shot.setCollideType(Shot.CollideType.ENEMY_CREATURES);
        shot.setFlags(EnumSet.of(Shot.ShotFlag.DIE_WHEN_HIT_SOLID, Shot.ShotFlag.DIE_WHEN_HIT_THING, Shot.ShotFlag.MOVE_TOWARDS_TARGET));
        return shot;
    }

    /**
     * The Vampire's Raise Dead, with the values of the original data
     */
    public static Shot raiseDead() {
        Shot shot = shot(RAISE_DEAD_ID, Shot.ProcessType.RAISE_DEAD, 1, EnumSet.of(Shot.ShotProcessFlag.HIT_COLLIDE_THING));
        shot.setSpeed(0.5f);
        shot.setRadius(0.2f);
        shot.setCollideType(Shot.CollideType.DEAD_BODIES);
        shot.setFlags(EnumSet.of(Shot.ShotFlag.DIE_WHEN_HIT_SOLID, Shot.ShotFlag.DIE_WHEN_HIT_THING, Shot.ShotFlag.MOVE_TOWARDS_TARGET));
        return shot;
    }

    /**
     * The Cyclone of the Wind spell, with the values of the original data
     */
    public static Shot cyclone() {
        Shot shot = shot(CYCLONE_ID, Shot.ProcessType.WIND, 128, EnumSet.of(Shot.ShotProcessFlag.CONSTANT));
        shot.setSpeed(0.25f);
        shot.setRadius(0.2f);
        shot.setCollideType(Shot.CollideType.NONE);
        shot.setFlags(EnumSet.of(Shot.ShotFlag.DIE_WHEN_HIT_SOLID, Shot.ShotFlag.DIE_OVER_TIME, Shot.ShotFlag.MOVE_TOWARDS_TARGET));
        return shot;
    }

    /**
     * The Gas Cloud or the Gas Missile's cloud, with the values of the
     * original data
     *
     * @param shotId {@link #GAS_CLOUD_ID} or {@link #GAS_MISSILE_CLOUD_ID}
     */
    public static Shot gasCloud(short shotId) {
        Shot shot = shot(shotId, Shot.ProcessType.GAS, 5, EnumSet.noneOf(Shot.ShotProcessFlag.class));
        shot.setAttackCategory(Shot.AttackCategory.GAS);
        shot.setSpeed(1f);
        shot.setRadius(0.2f);
        shot.setCollideType(Shot.CollideType.ENEMY_CREATURES);
        shot.setDamageType(Shot.DamageType.RANGE_FROM_ORIGIN);
        shot.setFlags(EnumSet.of(Shot.ShotFlag.DIE_OVER_TIME));
        return shot;
    }

    /**
     * The Gas Missile, with the values of the original data
     */
    public static Shot gasMissile() {
        Shot shot = shot(GAS_MISSILE_ID, Shot.ProcessType.NONE, 16, EnumSet.noneOf(Shot.ShotProcessFlag.class));
        shot.setSpeed(0.5f);
        shot.setRadius(0.2f);
        shot.setCollideType(Shot.CollideType.ENEMY_CREATURES);
        shot.setDamageType(Shot.DamageType.NONE);
        shot.setHitSolidShotId(GAS_MISSILE_CLOUD_ID);
        shot.setHitThingShotId(GAS_MISSILE_CLOUD_ID);
        shot.setFlags(EnumSet.of(Shot.ShotFlag.DIE_WHEN_HIT_SOLID, Shot.ShotFlag.DIE_WHEN_HIT_THING, Shot.ShotFlag.MOVE_TOWARDS_TARGET,
                Shot.ShotFlag.RECOIL));
        return shot;
    }

    /**
     * The Grenade, with the values of the original data
     */
    public static Shot grenade() {
        Shot shot = shot(GRENADE_ID, Shot.ProcessType.NONE, 16, EnumSet.noneOf(Shot.ShotProcessFlag.class));
        shot.setSpeed(0.3f);
        shot.setRadius(0.2f);
        shot.setCollideType(Shot.CollideType.NONE);
        shot.setDamageType(Shot.DamageType.NONE);
        shot.setDeathShotId(GRENADE_EXPLOSION_ID);
        shot.setFlags(EnumSet.of(Shot.ShotFlag.DIE_OVER_TIME, Shot.ShotFlag.BOUNCE, Shot.ShotFlag.THROWN_PROJECTILE,
                Shot.ShotFlag.MOVE_TOWARDS_TARGET, Shot.ShotFlag.RECOIL));
        return shot;
    }

    /**
     * Hail Storm, with the values of the original data
     */
    public static Shot hailStorm() {
        Shot shot = shot(HAIL_STORM_ID, Shot.ProcessType.INSTANTANEOUS_HIT, 1, EnumSet.of(Shot.ShotProcessFlag.CONSTANT));
        shot.setCollideType(Shot.CollideType.ENEMY_CREATURES);
        shot.setDamageType(Shot.DamageType.NONE);
        shot.setDeathShotId(HAIL_STORM_CLOUD_ID);
        shot.setFlags(EnumSet.of(Shot.ShotFlag.DIE_WHEN_HIT_THING));
        return shot;
    }

    public static CreatureSpell creatureSpell(short creatureSpellId, EnumSet<CreatureSpell.CreatureSpellFlag> flags, CreatureSpell.AlternativeShot alternativeShot,
            short shotTypeId, int shotData1) {
        CreatureSpell creatureSpell = new CreatureSpell();
        creatureSpell.setCreatureSpellId(creatureSpellId);
        creatureSpell.setName("Creature spell " + creatureSpellId);
        creatureSpell.setFlags(flags);
        creatureSpell.setAlternativeShot(alternativeShot);
        creatureSpell.setShotTypeId(shotTypeId);
        creatureSpell.setShotData1(shotData1);
        return creatureSpell;
    }

    /**
     * The Guided Bolt of the Dark Elf and the Elven Archer, with the values of
     * the original data
     *
     * @return the shot
     */
    public static Shot guidedBolt() {
        Shot shot = fireball();
        shot.setShotId(GUIDED_BOLT_ID);
        shot.setProcessType(Shot.ProcessType.GUIDED);
        shot.setSpeed(0.7f);

        return shot;
    }

    public static Shot briefFlyingShot(short shotId, int effectId) {
        Shot shot = shot(shotId, Shot.ProcessType.NONE, 1, EnumSet.noneOf(Shot.ShotProcessFlag.class));
        shot.setFlags(EnumSet.of(Shot.ShotFlag.DIE_OVER_TIME, Shot.ShotFlag.MOVE_TOWARDS_TARGET));
        shot.setSpeed(0.5f);
        shot.setGeneralEffectId(effectId);
        return shot;
    }

    public static void setGeneralEffect(Shot shot, int effectId) {
        shot.setGeneralEffectId(effectId);
    }

    public static CreatureSpell withSoundEvent(CreatureSpell spell, int event) {
        spell.setSoundEvent(event);
        return spell;
    }

    public static Shot withSoundCategory(Shot shot, String category) {
        shot.setSoundCategory(category);
        return shot;
    }

    public static Creature withShotOffset(Creature creature, float forward, float up) {
        creature.getSpells().getFirst().setShotOffset(0, -forward, up);
        return creature;
    }

    /**
     * Shot 2, Create Creature, with the values of the original data: it does
     * what it does when its one turn is over
     */
    public static Shot createCreature() {
        Shot shot = shot(CREATE_CREATURE_ID, Shot.ProcessType.CREATE_CREATURE, 1, EnumSet.of(Shot.ShotProcessFlag.AT_END));
        shot.setCollideType(Shot.CollideType.NONE);
        shot.setDamageType(Shot.DamageType.NONE);
        shot.setFlags(EnumSet.of(Shot.ShotFlag.DIE_OVER_TIME));
        return shot;
    }

    /**
     * The Guided Bolt of the Dark Elf and the Elven Archer, with the values of
     * the original data
     *
     * @return the shot
     */
    public static Shot guidedBolt() {
        Shot shot = fireball();
        shot.setShotId(GUIDED_BOLT_ID);
        shot.setProcessType(Shot.ProcessType.GUIDED);
        shot.setSpeed(0.7f);

        return shot;
    }

    public static GameLevel gameLevel(int ticksPerSecond) {
        GameLevel gameLevel = new GameLevel();
        gameLevel.setTicksPerSec(ticksPerSecond);
        return gameLevel;
    }

    public static void setSize(Creature creature, float width, float height) {
        creature.getAttributes().setWidth(width);
        creature.getAttributes().setHeight(height);
    }

    public static void setHealth(Creature creature, int health) {
        creature.getAttributes().setHp(health);
    }

    /**
     * The keeper's Thunderbolt, with the values of the original data
     */
    public static Shot thunderbolt() {
        return shot(THUNDERBOLT_ID, Shot.ProcessType.LIGHTNING, 8, EnumSet.of(Shot.ShotProcessFlag.AT_START));
    }

    /**
     * The keeper's Inferno, with the values of the original data
     */
    public static Shot inferno() {
        return shot(INFERNO_ID, Shot.ProcessType.INFERNO, 30, EnumSet.of(Shot.ShotProcessFlag.CONSTANT));
    }

    /**
     * Shot 53, Heal Instant Shot, as it ships in the original data: it is cast
     * on own creatures and dies into the given shot
     */
    public static Shot healInstantShot(short shotId, short deathShotId) {
        Shot shot = shot(shotId, Shot.ProcessType.INSTANTANEOUS_HIT, 1, EnumSet.of(Shot.ShotProcessFlag.CONSTANT));
        shot.setCollideType(Shot.CollideType.OWN_CREATURES);
        shot.setDeathShotId(deathShotId);
        shot.setFlags(EnumSet.of(Shot.ShotFlag.DIE_WHEN_HIT_THING));
        return shot;
    }

    /**
     * Shot 54, Skeleton Army Shot, as it ships in the original data: it is cast
     * on an enemy and dies into the given shot
     */
    public static Shot skeletonArmyShot(short shotId, short deathShotId) {
        Shot shot = healInstantShot(shotId, deathShotId);
        shot.setCollideType(Shot.CollideType.ENEMY_CREATURES);
        shot.setAttackCategory(Shot.AttackCategory.GENERATION);
        return shot;
    }

    /**
     * A shot that flies to one of our own creatures, as the shots of Armour,
     * Invulnerability, Invisibility and Haste do in the original data
     */
    public static Shot flyingSupportShot(short shotId, Shot.ProcessType processType) {
        Shot shot = shot(shotId, processType, 1, EnumSet.of(Shot.ShotProcessFlag.HIT_COLLIDE_THING));
        shot.setSpeed(0.5f);
        shot.setRadius(0.2f);
        shot.setCollideType(Shot.CollideType.OWN_CREATURES);
        shot.setFlags(EnumSet.of(Shot.ShotFlag.DIE_WHEN_HIT_THING, Shot.ShotFlag.MOVE_TOWARDS_TARGET));
        return shot;
    }

    /**
     * A creature with one spell, whose shot leaves the given time into a cast
     * that lasts a second
     */
    public static Creature caster(short creatureSpellId, float shotDelay) {
        Creature creature = CasinoVariableFixtures.creatureWithAnimations((short) 1, Creature.AnimationType.CAST_SPELL);
        Creature.Spell spell = new Creature.Spell();
        spell.setCreatureSpellId(creatureSpellId);
        spell.setShotDelay(shotDelay);
        spell.setShotOffset(0, 0, 0);
        creature.setSpells(List.of(spell));
        return creature;
    }

    public static Creature creature(short creatureId, EnumSet<Creature.CreatureFlag> flags, EnumSet<Creature.CreatureFlag3> flags3) {
        Creature creature = new Creature();
        creature.setCreatureId(creatureId);
        creature.setName("Creature " + creatureId);
        creature.setFlags(flags);
        creature.setFlags3(flags3);
        return creature;
    }

    public static KeeperSpell keeperSpell(KeeperSpell.CastRule castRule, KeeperSpell.TargetRule targetRule, int manaCost) {
        return keeperSpell(castRule, targetRule, manaCost, 0, (short) 1);
    }

    public static KeeperSpell keeperSpell(short keeperSpellId, KeeperSpell.CastRule castRule, KeeperSpell.TargetRule targetRule, int manaCost) {
        return keeperSpell(castRule, targetRule, manaCost, 0, keeperSpellId);
    }

    public static KeeperSpell keeperSpell(KeeperSpell.CastRule castRule, KeeperSpell.TargetRule targetRule, int manaCost, float rechargeTime, short keeperSpellId) {
        KeeperSpell keeperSpell = new KeeperSpell();
        keeperSpell.setKeeperSpellId(keeperSpellId);
        keeperSpell.setRechargeTime(rechargeTime);
        keeperSpell.setName("Spell");
        keeperSpell.setCastRule(castRule);
        keeperSpell.setTargetRule(targetRule);
        keeperSpell.setManaCost(manaCost);
        return keeperSpell;
    }

}
