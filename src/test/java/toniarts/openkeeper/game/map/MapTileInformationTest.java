/* Copyright (C) 2026 OpenKeeper. SPDX-License-Identifier: GPL-3.0-or-later */
package toniarts.openkeeper.game.map;

import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Mana;
import toniarts.openkeeper.game.component.MapTile;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A map tile reads what the map shows of it from its entity: the texture, the
 * health as a percentage and the mana it gives. Two views of a tile are the
 * same tile when they are of the same entity
 */
class MapTileInformationTest {

    private final DefaultEntityData entityData = new DefaultEntityData();

    @Test
    void theTileShowsWhatItsEntityHolds() {
        EntityId entity = tile(new Point(2, 3), 2);
        entityData.setComponents(entity, new Health(150, 200), new Mana(7));
        MapTileController tile = new MapTileController(entity, entityData);

        assertEquals(2, tile.getRandomTextureIndex());
        assertEquals(75, tile.getHealthPercent());
        assertEquals(7, tile.getManaGain());

        // A third rounds to the nearest whole percent
        entityData.setComponent(entity, new Health(1, 3));
        assertEquals(33, tile.getHealthPercent());
        entityData.setComponent(entity, new Health(2, 3));
        assertEquals(67, tile.getHealthPercent());
    }

    @Test
    void twoViewsOfTheSameEntityAreTheSameTile() {
        EntityId entity = tile(new Point(1, 1), 0);
        EntityId other = tile(new Point(1, 2), 0);
        MapTileController one = new MapTileController(entity, entityData);
        MapTileController again = new MapTileController(entity, entityData);
        MapTileController elsewhere = new MapTileController(other, entityData);

        assertEquals(one, one); // skipcq: JAVA-E1012 equals must be reflexive
        assertEquals(one, again);
        assertEquals(one.hashCode(), again.hashCode());
        assertNotEquals(one, elsewhere);
        assertFalse(one.equals(null));
        assertNotEquals(one, "a tile");
        assertNotEquals(one, new FakeMapTile(new Point(1, 1)), "a tile of another kind is never the same");
    }

    private EntityId tile(Point p, int randomTextureIndex) {
        EntityId entity = entityData.createEntity();
        entityData.setComponent(entity, new MapTile(randomTextureIndex, (short) 1, null, p, p.x * 10 + p.y));
        return entity;
    }
}
