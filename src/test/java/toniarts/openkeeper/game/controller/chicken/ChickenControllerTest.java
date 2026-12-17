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
package toniarts.openkeeper.game.controller.chicken;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.map.IMapData;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An egg that hatches off its keeper's land produces no chicken (0x4A1CF0)
 */
class ChickenControllerTest {

    private static final short OWNER = 3;
    private static final short OTHER = 4;

    @Test
    void eggOnOwnLandHatches() {
        assertTrue(hatches(tile(OWNER), false));
    }

    @Test
    void eggOffOwnLandIsRemovedWithoutChicken() {
        assertFalse(hatches(tile(OTHER), false));
        assertFalse(hatches(tile(Player.NEUTRAL_PLAYER_ID), false));
        assertFalse(hatches(tile(OWNER), true));
        assertFalse(hatches(null, false));
    }

    /**
     * Hatches an egg on the given tile
     *
     * @return true if the egg turned into a chicken, false if it was removed
     */
    private static boolean hatches(IMapTileInformation tile, boolean solid) {
        EntityData entityData = new DefaultEntityData();
        EntityId egg = entityData.createEntity();
        entityData.setComponent(egg, new Position(0, new Vector3f(2.5f, 0, 2.5f)));
        entityData.setComponent(egg, new Owner(OWNER, OWNER));
        List<EntityId> transformed = new ArrayList<>();
        IMapData mapData = proxy(IMapData.class, (method, args) -> "getTile".equals(method) ? tile : null);
        IMapController mapController = proxy(IMapController.class, (method, args) -> switch (method) {
            case "getMapData" -> mapData;
            case "isSolid" -> solid;
            default -> null;
        });
        IObjectsController objectsController = proxy(IObjectsController.class, (method, args) -> {
            if (method.equals("transformToChicken")) {
                transformed.add((EntityId) args[0]);
            }
            return null;
        });

        new ChickenController(egg, entityData, null, null, null, null, objectsController, mapController, null).growIntoChicken();

        boolean hatched = transformed.contains(egg);
        assertEquals(hatched, entityData.getComponent(egg, Position.class) != null);
        return hatched;
    }

    private static IMapTileInformation tile(short ownerId) {
        return proxy(IMapTileInformation.class, (method, args) -> method.equals("getOwnerId") ? ownerId : null);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Handler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.invoke(method.getName(), args));
    }

    @FunctionalInterface
    private interface Handler {

        Object invoke(String method, Object[] args);
    }

}
