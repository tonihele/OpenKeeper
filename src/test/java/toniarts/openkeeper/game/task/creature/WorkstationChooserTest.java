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

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.WorkstationUse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A creature going to work in the Workshop takes the nearest piece nobody
 * works at, and only then stands beside the nearest piece nobody stands
 * beside (DK II 0x4F5BE0)
 */
class WorkstationChooserTest {

    @Test
    void sharesPieceOnlyWhenAllPiecesAreTaken() {
        EntityData data = new DefaultEntityData();
        EntityId near = piece(data, 1);
        EntityId far = piece(data, 5);
        List<EntityId> pieces = List.of(near, far);
        EntityId c1 = data.createEntity();
        EntityId c2 = data.createEntity();
        EntityId c3 = data.createEntity();
        EntityId c4 = data.createEntity();
        EntityId c5 = data.createEntity();
        Vector2f from = new Vector2f(0, 0);

        // The nearest piece is worked at, so the far free one is taken
        data.setComponent(c1, new WorkstationUse(near, false));
        assertEquals(new WorkstationChooser.Choice(far, false), WorkstationChooser.choose(from, pieces, data, c2));

        // Every piece is worked at, so the nearest one is shared
        data.setComponent(c3, new WorkstationUse(far, false));
        assertEquals(new WorkstationChooser.Choice(near, true), WorkstationChooser.choose(from, pieces, data, c2));

        // Nobody works beside the far piece
        data.setComponent(c4, new WorkstationUse(near, true));
        assertEquals(new WorkstationChooser.Choice(far, true), WorkstationChooser.choose(from, pieces, data, c2));

        // Every place is taken, but a creature never counts its own place as taken
        data.setComponent(c5, new WorkstationUse(far, true));
        assertNull(WorkstationChooser.choose(from, pieces, data, c2));
        assertEquals(new WorkstationChooser.Choice(far, true), WorkstationChooser.choose(from, pieces, data, c5));
    }

    @Test
    void noPiecesGiveNothing() {
        assertNull(WorkstationChooser.choose(new Vector2f(), List.of(), new DefaultEntityData(), new EntityId(1)));
    }

    private static EntityId piece(EntityData data, float x) {
        EntityId piece = data.createEntity();
        data.setComponent(piece, new Position(0, new Vector3f(x, 0, 0)));
        return piece;
    }

}
