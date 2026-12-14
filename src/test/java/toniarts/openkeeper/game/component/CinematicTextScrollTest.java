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
package toniarts.openkeeper.game.component;

import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CinematicTextScrollTest {

    @Test
    void shortTextDoesNotScroll() {
        CinematicTextScroll s = new CinematicTextScroll(7).measured(1000, 100, 120);
        assertEquals(0, s.overflowPx);
        assertEquals(0, s.offsetPx(60000));
    }

    @Test
    void longTextWaitsThenScrollsAndStops() {
        CinematicTextScroll s = new CinematicTextScroll(7).measured(1000, 150, 100);
        assertEquals(9000, s.startMs);
        assertEquals(50, s.overflowPx);
        assertEquals(0, s.offsetPx(1000));
        assertEquals(0, s.offsetPx(8999));
        assertEquals(0, s.offsetPx(9000));
        assertEquals(0, s.offsetPx(9199));
        assertEquals(1, s.offsetPx(9200));
        assertEquals(5, s.offsetPx(10000));
        assertEquals(50, s.offsetPx(19000));
        assertEquals(50, s.offsetPx(60000));
    }

    @Test
    void unmeasuredTextDoesNotMove() {
        assertEquals(0, new CinematicTextScroll(7).offsetPx(60000));
    }

    @Test
    void componentIsStoredOnAnEntity() {
        DefaultEntityData data = new DefaultEntityData();
        EntityId id = data.createEntity();
        data.setComponent(id, new CinematicTextScroll(7).measured(1000, 150, 100));
        assertEquals(9000, data.getComponent(id, CinematicTextScroll.class).startMs);
    }
}
