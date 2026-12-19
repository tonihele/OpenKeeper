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
package toniarts.openkeeper.game.task.creature;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.player.PlayerResearchControl;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.storage.IRoomObjectControl;
import toniarts.openkeeper.game.controller.room.storage.RoomSpellBookControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.PlayerSpell;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.data.ResearchableType;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.ResearchOrderFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.ResearchOrder.ResearchOrderType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResearchTest {

    @Test
    void researchInSoldLibraryIsNoLongerValid() {
        EntityData entityData = new DefaultEntityData();
        EntityId roomEntity = entityData.createEntity();
        EntityId bookcase = entityData.createEntity();
        entityData.setComponent(bookcase, new Position(0, new Vector3f(1, 0, 1)));
        boolean[] removed = {false};
        RoomSpellBookControl[] spellBooks = new RoomSpellBookControl[1];
        IRoomController library = (IRoomController) Proxy.newProxyInstance(
                IRoomController.class.getClassLoader(), new Class<?>[]{IRoomController.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getEntityId" -> roomEntity;
                    case "getOwnerId" -> (short) 1;
                    case "isRemoved" -> removed[0];
                    case "isDestroyed" -> false;
                    case "getObjectControl" -> spellBooks[0];
                    case "getFloorFurniture" -> Set.of(bookcase);
                    case "getFloorFurnitureCount" -> 1;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        spellBooks[0] = new RoomSpellBookControl(null, library, entityData, () -> 0) {
            @Override
            protected int getNumberOfAccessibleTiles() {
                return 1;
            }
        };
        Keeper keeper = new Keeper();
        keeper.setCurrentResearch(new ResearchableEntity((short) 1, ResearchableType.SPELL));
        Research research = new Research(null, null, new Point(1, 1), (short) 1, library, null,
                new PlayerResearchControl(keeper, null), null);

        assertTrue(research.isValid(null));

        // Selling the library destroys its spell book storage with it
        spellBooks[0].destroy();
        removed[0] = true;

        assertFalse(research.isValid(null));
        assertTrue(research.isRemovable());
    }

    /**
     * DK II marks the spell upgraded when its upgrade is researched and puts
     * no second book on the shelf (0x4E0F00), so the upgrades take no Library
     * space
     */
    @Test
    void spellUpgradeMakesNoBook() {
        short spellId = 4;
        Keeper keeper = new Keeper(false, (short) 3);
        PlayerSpell spell = new PlayerSpell(spellId, true);
        keeper.getAvailableSpells().add(spell);
        PlayerResearchControl researchControl = new PlayerResearchControl(keeper, proxy(IKwdFile.class, "getResearchOrder",
                List.of(ResearchOrderFixtures.researchOrder(ResearchOrderType.SPELL, spellId, 1000))));
        researchControl.initialize();
        IRoomController library = proxy(IRoomController.class, "getObjectControl", proxy(IRoomObjectControl.class, "isFullCapacity", false));

        // Any call to the objects controller would be a book being made
        Research research = new Research(null, null, new Point(1, 1), keeper.getId(), library, null,
                researchControl, proxy(IObjectsController.class, null, null));
        research.executeTask(proxy(ICreatureController.class, "getResearchPerTick", 1000), 0);

        assertTrue(spell.isUpgraded());
        assertEquals(0, spell.getResearch());
        assertNull(keeper.getCurrentResearch());
    }

    private static <T> T proxy(Class<T> type, String methodName, Object value) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getName().equals(methodName)) {
                return value;
            }
            if (type == IRoomController.class || type == ICreatureController.class) {
                switch (method.getName()) {
                    case "getOwnerId": return (short) 3;
                    case "isRemoved", "isDestroyed": return false;
                    case "getFloorFurniture", "getWallFurniture": return Set.of();
                }
            }
            throw new UnsupportedOperationException(method.getName());
        }));
    }
}
