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
package toniarts.openkeeper.game.controller.player;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.base.DefaultEntityData;
import com.simsilica.es.filter.FieldFilter;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.KeeperComponent;
import toniarts.openkeeper.game.component.PlayerMana;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.OptionLevel;
import toniarts.openkeeper.tools.convert.map.ChickenSpawnFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerManaControlTest {

    private static final short PLAYER_ID = 3;
    private static final short OTHER_PLAYER_ID = 4;
    private static final int MAXIMUM_MANA = 1000;

    private final EntityData entityData = new DefaultEntityData();
    private final EntityId playerEntity = createKeeperEntity(PLAYER_ID);
    private final EntityId otherPlayerEntity = createKeeperEntity(OTHER_PLAYER_ID);
    private final PlayerManaControl manaControl = new PlayerManaControl(new Keeper(false, PLAYER_ID), entityData,
            Map.of(MiscType.MAXIMUM_MANA_THRESHOLD, ChickenSpawnFixtures.miscVariable(MiscType.MAXIMUM_MANA_THRESHOLD, MAXIMUM_MANA)));

    @Test
    void theMaximumComesFromTheLevelSettings() {
        PlayerMana mana = entityData.getComponent(playerEntity, PlayerMana.class);

        assertEquals(0, mana.mana);
        assertEquals(MAXIMUM_MANA, mana.maxMana);
    }

    @Test
    void addedManaIsCappedByTheMaximum() {
        manaControl.addMana(1500);

        assertEquals(MAXIMUM_MANA, entityData.getComponent(playerEntity, PlayerMana.class).mana);
        assertEquals(MAXIMUM_MANA, manaControl.getMana());
    }

    @Test
    void manaDoesNotGoBelowZero() {
        manaControl.addMana(300);
        manaControl.addMana(-500);

        assertEquals(0, manaControl.getMana());
    }

    @Test
    void updateAddsTheGainAndTakesTheLoose() {
        manaControl.addMana(500);
        manaControl.updateMana(100, 30, OptionLevel.NORMAL);

        PlayerMana mana = entityData.getComponent(playerEntity, PlayerMana.class);
        assertEquals(570, mana.mana);
        assertEquals(100, mana.manaGain);
        assertEquals(30, mana.manaLoose);
        assertEquals(540, manaControl.getAvailableMana());
        assertTrue(manaControl.hasEnoughMana(600));
        assertFalse(manaControl.hasEnoughMana(640));
    }

    @Test
    void onlyThePlayersOwnEntityChanges() {
        manaControl.addMana(500);

        PlayerMana otherMana = entityData.getComponent(otherPlayerEntity, PlayerMana.class);
        assertNull(otherMana);
        assertEquals(500, entityData.getComponent(playerEntity, PlayerMana.class).mana);
    }

    @Test
    void clientWatchingThePlayerEntitySeesTheMana() {
        EntitySet keeperEntity = entityData.getEntities(new FieldFilter(KeeperComponent.class, "playerId", PLAYER_ID), KeeperComponent.class, PlayerMana.class);
        manaControl.updateMana(50, 20, OptionLevel.NORMAL);

        assertTrue(keeperEntity.applyChanges());
        assertEquals(1, keeperEntity.size());
        PlayerMana mana = keeperEntity.iterator().next().get(PlayerMana.class);
        assertEquals(30, mana.mana);
        assertEquals(50, mana.manaGain);
        assertEquals(20, mana.manaLoose);
        keeperEntity.release();
    }

    private EntityId createKeeperEntity(short playerId) {
        EntityId entityId = entityData.createEntity();
        entityData.setComponent(entityId, new KeeperComponent(playerId));
        return entityId;
    }

}
