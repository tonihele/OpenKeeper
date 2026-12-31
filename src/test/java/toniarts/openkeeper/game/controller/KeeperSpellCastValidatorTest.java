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
package toniarts.openkeeper.game.controller;

import com.simsilica.es.EntityData;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.KeeperSpellCast;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.FakeMapInformation;
import toniarts.openkeeper.game.map.FakeMapTile;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureFlagFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeeperSpellCastValidatorTest {

    private static final short PLAYER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final short ALLY_ID = 5;
    private static final short PORTAL_TERRAIN_ID = 20;

    private final EntityData entityData = new DefaultEntityData();
    private final Room portal = RoomFixtures.room((short) 3, 0);
    private final IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
            (proxy, method, args) -> method.getName().equals("getRoomByTerrain") && (short) args[0] == PORTAL_TERRAIN_ID ? portal : null);
    private final FakeMapInformation mapInformation = new FakeMapInformation(new FakeMapData(4, 4), Map.of());
    private final Creature creature = CreatureFlagFixtures.creature((short) 1, EnumSet.noneOf(Creature.CreatureFlag.class));
    private final KeeperSpell thunderbolt = ShotFixtures.keeperSpell(KeeperSpell.CastRule.OWN_LAND, KeeperSpell.TargetRule.ENEMY_CREATURES, 6000);
    private final KeeperSpell chicken = ShotFixtures.keeperSpell(KeeperSpell.CastRule.OWN_LAND, KeeperSpell.TargetRule.ALL_CREATURES, 0);
    private final KeeperSpell possession = ShotFixtures.keeperSpell(KeeperSpell.CastRule.OWN_LAND, KeeperSpell.TargetRule.POSESSION, 0);
    private final KeeperSpell heal = ShotFixtures.keeperSpell((short) 10, KeeperSpell.CastRule.OWN_LAND, KeeperSpell.TargetRule.OWN_CREATURES, 0);
    private final KeeperSpell otherOwnCreatureSpell = ShotFixtures.keeperSpell((short) 12, KeeperSpell.CastRule.OWN_LAND, KeeperSpell.TargetRule.OWN_CREATURES, 0);
    private final Keeper player = new Keeper(false, PLAYER_ID);
    private final FakeMapTile ownTile;

    KeeperSpellCastValidatorTest() {
        player.setMana(100000);
        ownTile = mapInformation.getMapData().getTile(1, 1);
        ownTile.ownerId = PLAYER_ID;
    }

    @Test
    void enemyCreatureCanBeStruck() {
        assertTrue(isValidCast(thunderbolt, creature, ENEMY_ID, false));
    }

    @Test
    void enemyThatIsNotACreatureCannotBeStruck() {
        assertFalse(isValidCast(thunderbolt, null, ENEMY_ID, false));
    }

    @Test
    void ownCreatureCannotBeStruck() {
        assertFalse(isValidCast(thunderbolt, creature, PLAYER_ID, false));
    }

    @Test
    void notEnoughManaCannotStrike() {
        player.setMana(5999);

        assertFalse(isValidCast(thunderbolt, creature, ENEMY_ID, false));
    }

    @Test
    void spellWithRechargeCannotBeCastAgainUntilItHasPassed() {
        KeeperSpell inferno = ShotFixtures.keeperSpell(KeeperSpell.CastRule.OWN_LAND, KeeperSpell.TargetRule.LAND, 0, 60f, (short) 2);
        KeeperSpell otherSpell = ShotFixtures.keeperSpell(KeeperSpell.CastRule.OWN_LAND, KeeperSpell.TargetRule.LAND, 0, 60f, (short) 3);
        assertTrue(KeeperSpellCastValidator.isRecharged(inferno, entityData, PLAYER_ID, 10));

        entityData.setComponent(entityData.createEntity(), new KeeperSpellCast(PLAYER_ID, inferno.getId(), 10));

        assertFalse(KeeperSpellCastValidator.isRecharged(inferno, entityData, PLAYER_ID, 69.5));
        assertTrue(KeeperSpellCastValidator.isRecharged(inferno, entityData, PLAYER_ID, 70));
        assertTrue(KeeperSpellCastValidator.isRecharged(inferno, entityData, ENEMY_ID, 11));
        assertTrue(KeeperSpellCastValidator.isRecharged(otherSpell, entityData, PLAYER_ID, 11));
    }

    @Test
    void spellWithoutRechargeCanBeCastAtOnce() {
        entityData.setComponent(entityData.createEntity(), new KeeperSpellCast(PLAYER_ID, thunderbolt.getId(), 10));

        assertTrue(KeeperSpellCastValidator.isRecharged(thunderbolt, entityData, PLAYER_ID, 10));
    }

    @Test
    void chickenCanBeCastOnAnyCreatureButNeutralOnes() {
        assertTrue(isValidCast(chicken, creature, ENEMY_ID, false));
        assertTrue(isValidCast(chicken, creature, PLAYER_ID, false));
        assertFalse(isValidCast(chicken, creature, Player.NEUTRAL_PLAYER_ID, false));
    }

    @Test
    void manaSpentThisSecondIsNotCountedTwice() {

        // The loss shows the 6000 just spent, the mana left still pays for another strike
        player.setMana(6000);
        player.setManaLoose(6000);

        assertTrue(isValidCast(thunderbolt, creature, ENEMY_ID, false));
    }

    @Test
    void ongoingUpkeepDoesNotRaiseTheManaNeededForASpell() {

        // Summon Horny costs 100000, whatever the upkeep takes every second (issue #2151)
        KeeperSpell summonHorny = ShotFixtures.keeperSpell((short) 5, KeeperSpell.CastRule.OWN_LAND, KeeperSpell.TargetRule.LAND, 100000);
        player.setManaLoose(500);

        player.setMana(99999);
        assertFalse(isValidCastOnGround(summonHorny, 1, 1));

        player.setMana(100000);
        assertTrue(isValidCastOnGround(summonHorny, 1, 1));
    }

    @Test
    void chickenCannotBePossessed() {
        assertTrue(isValidCast(possession, creature, PLAYER_ID, false));
        assertFalse(isValidCast(possession, creature, PLAYER_ID, true));
    }

    @Test
    void ownCreatureSpellCannotBeCastOnTheHornedReaper() {
        KeeperSpell heal = ShotFixtures.keeperSpell(KeeperSpell.CastRule.ANY_LAND, KeeperSpell.TargetRule.OWN_CREATURES, 0);
        Creature reaper = CreatureFlagFixtures.creature((short) 2, EnumSet.of(Creature.CreatureFlag.IS_HORNY));

        assertTrue(isValidCast(heal, creature, PLAYER_ID, false));
        assertFalse(isValidCast(heal, reaper, PLAYER_ID, false));
    }

    @Test
    void spellWithoutTargetCannotBeCastOnCreatures() {
        assertFalse(KeeperSpellCastValidator.isValidCast(chicken, kwdFile, mapInformation, ownTile, player, null, null, false, false, 0));
    }

    @Test
    void healCannotBeCastOnACreatureAtFullHealth() {
        assertTrue(isValidCast(heal, creature, PLAYER_ID, false, false));
        assertFalse(isValidCast(heal, creature, PLAYER_ID, false, true));
    }

    @Test
    void onlyHealIsRefusedAtFullHealth() {
        assertTrue(isValidCast(otherOwnCreatureSpell, creature, PLAYER_ID, false, true));
    }

    @Test
    void ownLandSpellCanBeCastOnAnAllysLandButNotOnNeutralLand() {
        KeeperSpell createGold = ShotFixtures.keeperSpell(KeeperSpell.CastRule.OWN_LAND, KeeperSpell.TargetRule.LAND, 0);
        player.createAlliance(ALLY_ID);

        assertTrue(isValidCastOnGround(createGold, 1, 1));
        ownTile.ownerId = ALLY_ID;
        assertTrue(isValidCastOnGround(createGold, 1, 1));
        ownTile.ownerId = ENEMY_ID;
        assertFalse(isValidCastOnGround(createGold, 1, 1));
        ownTile.ownerId = Player.NEUTRAL_PLAYER_ID;
        assertFalse(isValidCastOnGround(createGold, 1, 1));
    }

    @Test
    void ownAndNeutralLandSpellCanBeCastOnOwnAndNeutralLand() {
        KeeperSpell spell = ShotFixtures.keeperSpell(KeeperSpell.CastRule.OWN_AND_NEUTRAL_LAND, KeeperSpell.TargetRule.LAND, 0);

        assertTrue(isValidCastOnGround(spell, 1, 1));
        ownTile.ownerId = Player.NEUTRAL_PLAYER_ID;
        assertTrue(isValidCastOnGround(spell, 1, 1));
        ownTile.ownerId = ENEMY_ID;
        assertFalse(isValidCastOnGround(spell, 1, 1));
    }

    @Test
    void groundSpellCannotBeCastInsideAPortal() {
        KeeperSpell createImp = ShotFixtures.keeperSpell(KeeperSpell.CastRule.OWN_LAND, KeeperSpell.TargetRule.LAND, 0);
        portal(PLAYER_ID);

        assertFalse(isValidCastOnGround(createImp, 1, 1));
        assertTrue(isValidCastOnGround(createImp, 0, 1));
    }

    @Test
    void spellAimedAtTheGroundAnywhereIsKeptOutOfOwnPortalOnly() {
        KeeperSpell sightOfEvil = ShotFixtures.keeperSpell(KeeperSpell.CastRule.ANYWHERE, KeeperSpell.TargetRule.LAND, 0);
        portal(PLAYER_ID);
        assertFalse(isValidCastOnGround(sightOfEvil, 1, 1));

        portal(ENEMY_ID);
        assertTrue(isValidCastOnGround(sightOfEvil, 1, 1));
    }

    private void portal(short ownerId) {
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                FakeMapTile tile = mapInformation.getMapData().getTile(x, y);
                tile.terrainId = PORTAL_TERRAIN_ID;
                tile.ownerId = ownerId;
            }
        }
    }

    private boolean isValidCastOnGround(KeeperSpell keeperSpell, int x, int y) {
        return KeeperSpellCastValidator.isValidCast(keeperSpell, kwdFile, mapInformation, mapInformation.getMapData().getTile(x, y), player, null, null, false, false, keeperSpell.getManaCost());
    }

    private boolean isValidCast(KeeperSpell keeperSpell, Creature target, short owner, boolean isChicken) {
        return isValidCast(keeperSpell, target, owner, isChicken, false);
    }

    private boolean isValidCast(KeeperSpell keeperSpell, Creature target, short owner, boolean isChicken, boolean fullHealth) {
        return KeeperSpellCastValidator.isValidCast(keeperSpell, kwdFile, mapInformation, ownTile, player, target, owner, isChicken, fullHealth, keeperSpell.getManaCost());
    }

}
