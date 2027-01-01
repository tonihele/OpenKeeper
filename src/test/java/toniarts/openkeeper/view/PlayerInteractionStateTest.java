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
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.view.control.CreatureViewControl;
import toniarts.openkeeper.view.control.EntityViewControl;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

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
    void looksPastCreaturesWhileOnlyObjectsArePickedUp() {
        var entityData = new DefaultEntityData();
        var gold = new EntityViewControl<Void, Void>(entityData.createEntity(), entityData, null, null, null, null) {
            @Override
            protected ArtResource getAnimationData(Void state) {
                return null;
            }
        };
        var creature = new CreatureViewControl(entityData.createEntity(), entityData, null, null, null, null, null);
        var root = new Node("Root");
        var goldPile = new Node("Gold Pile");
        goldPile.attachChild(new Geometry("Gold", new Box(0.5f, 0.1f, 0.5f)));
        goldPile.addControl(gold);
        var imp = new Node("Imp");
        imp.attachChild(new Geometry("Body", new Box(0.2f, 0.2f, 0.2f)));
        imp.setLocalTranslation(0, 0.5f, 0);
        imp.addControl(creature);
        root.attachChild(goldPile);
        root.attachChild(imp);
        root.updateGeometricState();

        // The Imp stands on the gold, the cursor is on the Imp
        var results = new CollisionResults();
        root.collideWith(new Ray(new Vector3f(0, 2, 0), new Vector3f(0, -1, 0)), results);

        assertSame(creature, PlayerInteractionState.findEntityViewControl(results, false));
        assertSame(gold, PlayerInteractionState.findEntityViewControl(results, true));

        // With only the Imp under the cursor the hand finds nothing
        results = new CollisionResults();
        imp.collideWith(new Ray(new Vector3f(0, 2, 0), new Vector3f(0, -1, 0)), results);

        assertSame(creature, PlayerInteractionState.findEntityViewControl(results, false));
        assertNull(PlayerInteractionState.findEntityViewControl(results, true));
    }

    @Test
    void ignoresGeometryWithoutAnEntityControl() {
        var root = new Node("Effects");
        var mesh = new Geometry("Effect");
        root.attachChild(mesh);

        assertNull(PlayerInteractionState.findEntityViewControl(mesh));
    }
}
