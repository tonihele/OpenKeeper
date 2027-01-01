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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.PortalGem;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A Portal Gem carried by a creature is dropped on the floor in the middle of
 * the carrier's tile, owned by the carrier's keeper. Every Portal Gem object
 * has the PortalGem component, so it is quick to find.
 */
class ObjectsControllerPortalGemTest {

    private static final short GEM_ID = 28;
    private static final short CARRIER_OWNER = 4;

    private final EntityData entityData = new DefaultEntityData();
    private final GameObject gem = GameObjectFixtures.gameObject("Portal Gem", GEM_ID, 0, GameObject.ObjectFlag.OBJECT_TYPE_LEVEL_GEM);
    private List<GameObject> objects = List.of(GameObjectFixtures.gameObject("Object", (short) 1, 0), gem);

    @Test
    void droppedGemIsOnTheFloorInTheMiddleOfTheCarriersTileAndOwnedByTheCarrierOwner() {
        EntityId carrier = addCarrier(new Vector3f(7.3f, 2.5f, 8.8f), CARRIER_OWNER);

        EntityId dropped = controller().dropPortalGem(carrier);

        assertNotNull(dropped);
        assertEquals(GEM_ID, entityData.getComponent(dropped, ObjectComponent.class).objectId);
        assertEquals(CARRIER_OWNER, entityData.getComponent(dropped, Owner.class).ownerId);
        assertEquals(new Vector3f(7, WorldUtils.FLOOR_HEIGHT, 9), entityData.getComponent(dropped, Position.class).position);
        assertNotNull(entityData.getComponent(dropped, PortalGem.class));
        assertNull(entityData.getComponent(carrier, PortalGem.class));
    }

    @Test
    void onlyPortalGemObjectsHaveThePortalGemComponent() {
        ObjectsController controller = controller();

        assertNotNull(entityData.getComponent(controller.loadObject(GEM_ID, CARRIER_OWNER, 3, 4), PortalGem.class));
        assertNull(entityData.getComponent(controller.loadObject((short) 1, CARRIER_OWNER, 3, 4), PortalGem.class));
    }

    @Test
    void droppedGemDoesNotShareThePositionOfTheCarrier() {
        EntityId carrier = addCarrier(new Vector3f(7.5f, 1, 9.5f), CARRIER_OWNER);
        Vector3f carrierPosition = entityData.getComponent(carrier, Position.class).position;

        EntityId dropped = controller().dropPortalGem(carrier);

        assertNotSame(carrierPosition, entityData.getComponent(dropped, Position.class).position);
        assertEquals(1, carrierPosition.y);
    }

    @Test
    void gemDroppedByACarrierWithoutOwnerBelongsToNobody() {
        EntityId carrier = addCarrier(new Vector3f(2.5f, 0, 3.5f), null);

        EntityId dropped = controller().dropPortalGem(carrier);

        assertEquals(0, entityData.getComponent(dropped, Owner.class).ownerId);
    }

    @Test
    void carrierWithoutPositionKeepsTheGem() {
        EntityId carrier = entityData.createEntity();
        entityData.setComponent(carrier, new PortalGem());

        assertNull(controller().dropPortalGem(carrier));
        assertNotNull(entityData.getComponent(carrier, PortalGem.class));
    }

    @Test
    void nothingIsDroppedWhenTheLevelHasNoPortalGem() {
        objects = List.of(GameObjectFixtures.gameObject("Object", (short) 1, 0));
        EntityId carrier = addCarrier(new Vector3f(7.5f, 0, 9.5f), CARRIER_OWNER);

        assertNull(controller().dropPortalGem(carrier));

        // The carrier is relieved of it all the same
        assertNull(entityData.getComponent(carrier, PortalGem.class));
    }

    private EntityId addCarrier(Vector3f position, Short ownerId) {
        EntityId carrier = entityData.createEntity();
        entityData.setComponent(carrier, new PortalGem());
        entityData.setComponent(carrier, new Position(0, position));
        if (ownerId != null) {
            entityData.setComponent(carrier, new Owner(ownerId, ownerId));
        }
        return carrier;
    }

    private ObjectsController controller() {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getThings" -> List.of();
                    case "getLevelGem" -> objects.contains(gem) ? gem : null;
                    case "getObject" -> objects.stream().filter(o -> o.getObjectId() == (int) args[0]).findFirst().orElse(null);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        return new ObjectsController(kwdFile, entityData, Map.of(), null, null, null, null);
    }

}
