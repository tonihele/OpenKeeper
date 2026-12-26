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
package toniarts.openkeeper.game.logic;

import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Spellbook;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.controller.player.PlayerResearchControl;
import toniarts.openkeeper.game.controller.player.PlayerSpellControl;
import toniarts.openkeeper.game.controller.player.PlayerStatsControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.ResearchableType;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.KeeperSpellFixtures;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerSpellbookSystemTest {

    private static final short PLAYER = 3;
    private static final short SPELL_ID = 7;

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final KeeperSpell spell = KeeperSpellFixtures.keeperSpell(SPELL_ID, 100, 0, (short) 0, 0);
    private final Keeper keeper = new Keeper(false, PLAYER);
    private final PlayerSpellControl spellControl = new PlayerSpellControl(keeper, List.of(spell));

    @Test
    void carriedInDuplicateBookIsDestroyedInsteadOfStored() {
        spellControl.setTypeAvailable(spell, true, true);
        PlayerSpellbookSystem system = createSystem();

        EntityId book = addBook();
        system.processTick(0);
        system.processTick(0);

        assertNull(entityData.getComponent(book, Spellbook.class));
        assertTrue(spellControl.isAvailable(spell));
    }

    @Test
    void newBookIsStoredAndGrantsTheSpell() {
        spellControl.setTypeAvailable(spell, true, false);
        PlayerSpellbookSystem system = createSystem();

        EntityId book = addBook();
        system.processTick(0);

        assertNotNull(entityData.getComponent(book, Spellbook.class));
        assertTrue(spellControl.isAvailable(spell));
    }

    @Test
    void bookStoredBeforeTheSystemStartsSurvives() {
        spellControl.setTypeAvailable(spell, true, true);
        EntityId book = addBook();
        PlayerSpellbookSystem system = createSystem();

        system.processTick(0);

        assertNotNull(entityData.getComponent(book, Spellbook.class));
        assertTrue(spellControl.isAvailable(spell));
    }

    private EntityId addBook() {
        EntityId book = entityData.createEntity();
        entityData.setComponents(book, new Spellbook(ResearchableType.SPELL, SPELL_ID), new Owner(PLAYER, PLAYER),
                new Stored(new EntityId(99), AbstractRoomController.ObjectType.SPELL_BOOK));
        return book;
    }

    private PlayerSpellbookSystem createSystem() {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> {
            if ("getKeeperSpellById".equals(method.getName())) {
                return spell;
            }
            throw new UnsupportedOperationException(method.getName());
        });
        PlayerResearchControl researchControl = new PlayerResearchControl(keeper, kwdFile, new PlayerStatsControl(keeper));
        IPlayerController player = (IPlayerController) Proxy.newProxyInstance(IPlayerController.class.getClassLoader(), new Class<?>[]{IPlayerController.class}, (proxy, method, args) -> {
            return switch (method.getName()) {
                case "getKeeper" -> keeper;
                case "getResearchControl" -> researchControl;
                case "getSpellControl" -> spellControl;
                default -> throw new UnsupportedOperationException(method.getName());
            };
        });
        IObjectsController objectsController = (IObjectsController) Proxy.newProxyInstance(IObjectsController.class.getClassLoader(), new Class<?>[]{IObjectsController.class}, (proxy, method, args) -> {
            if ("createController".equals(method.getName())) {
                EntityId id = (EntityId) args[0];
                return Proxy.newProxyInstance(IObjectController.class.getClassLoader(), new Class<?>[]{IObjectController.class}, (p, m, a) -> {
                    if ("remove".equals(m.getName())) {
                        entityData.removeEntity(id);
                        return null;
                    }
                    throw new UnsupportedOperationException(m.getName());
                });
            }
            throw new UnsupportedOperationException(method.getName());
        });
        return new PlayerSpellbookSystem(entityData, kwdFile, List.of(player), objectsController);
    }
}
