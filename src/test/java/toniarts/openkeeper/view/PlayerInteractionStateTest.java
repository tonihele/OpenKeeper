/*
 * Copyright (C) 2026 OpenKeeper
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
package toniarts.openkeeper.view;

import com.jme3.collision.CollisionResults;
import com.jme3.math.Ray;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Box;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.base.DefaultEntityData;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.view.control.EntityViewControl;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerInteractionStateTest {

    @Test
    void resolvesGoldPileControlFromNestedMeshCollision() {
        var entityData = new DefaultEntityData();
        var control = new EntityViewControl<Void, Void>(entityData.createEntity(), entityData, null, null, null, null) {
            @Override
            protected ArtResource getAnimationData(Void state) {
                return null;
            }
        };
        var modelRoot = new Node("Root");
        var goldPile = new Node("Gold Pile");
        var meshGroup = new Node("Gold Pile_0");
        var mesh = new Geometry("Gold Pile_0:0", new Box(0.5f, 0.1f, 0.5f));
        modelRoot.addControl(control);
        modelRoot.attachChild(goldPile);
        goldPile.attachChild(meshGroup);
        meshGroup.attachChild(mesh);
        modelRoot.updateGeometricState();

        var results = new CollisionResults();
        modelRoot.collideWith(new Ray(new Vector3f(0, 1, 0), new Vector3f(0, -1, 0)), results);

        var collision = results.getClosestCollision();
        assertNotNull(collision);
        assertSame(control, PlayerInteractionState.findEntityViewControl(collision.getGeometry()));
    }

    @Test
    void ignoresGeometryWithoutAnEntityControl() {
        var root = new Node("Effects");
        var mesh = new Geometry("Effect");
        root.attachChild(mesh);

        assertNull(PlayerInteractionState.findEntityViewControl(mesh));
    }

    @Test
    void takesInChangesWhileDisabled() {
        List<EntitySet> entitySets = new ArrayList<>();
        var entityData = new DefaultEntityData() {
            @Override
            public EntitySet getEntities(Class... types) {
                EntitySet entitySet = super.getEntities(types);
                entitySets.add(entitySet);
                return entitySet;
            }
        };
        var state = new PlayerInteractionState(null, null, entityData, null, null) {
            @Override
            protected void onInteractionStateChange(InteractionState interactionState) {
            }
        };
        state.setEnabled(false);
        EntityId door = entityData.createEntity();
        entityData.setComponents(door, new DoorComponent(), new Position(0, new Vector3f(3, 0, 4)),
                new Owner((short) 3, (short) 3));

        state.updateConstructionBlockingTiles();

        assertTrue(entitySets.stream().anyMatch(entitySet -> entitySet.containsId(door)));
        entityData.close();
    }
}
