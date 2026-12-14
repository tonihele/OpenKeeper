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
package toniarts.openkeeper.tools.convert.kmf;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static toniarts.openkeeper.tools.convert.kmf.ControlPointType.*;

class ControlPointTypeTest {

    @Test
    void rangesKeepTheirBoundaries() {
        assertEquals(ATTACK_TRAIL, ControlPointType.of(0));
        assertEquals(ATTACK_TRAIL, ControlPointType.of(999));
        assertEquals(SPEED_BLUR, ControlPointType.of(1000));
        assertEquals(SPEED_BLUR, ControlPointType.of(1999));
        assertEquals(FIRE, ControlPointType.of(2000));
        assertEquals(FIRE, ControlPointType.of(2999));
        assertEquals(LAUNCH_POINT, ControlPointType.of(3000));
        assertEquals(LAUNCH_POINT, ControlPointType.of(3001));
        assertEquals(ELECTRIC_ARC, ControlPointType.of(4000));
        assertEquals(ELECTRIC_ARC, ControlPointType.of(4999));
        assertEquals(FIERY_FEET, ControlPointType.of(6005));
        assertEquals(TABLET_SPARKLE, ControlPointType.of(11000));
        assertEquals(TABLET_SPARKLE, ControlPointType.of(11015));
    }

    @Test
    void singleIdsMatchOnlyThemselves() {
        assertEquals(HEAD, ControlPointType.of(5000));
        assertEquals(UNKNOWN, ControlPointType.of(5001));
        assertEquals(REAPER_HEAD, ControlPointType.of(7000));
        assertEquals(GEM_PICKUP, ControlPointType.of(8000));
        assertEquals(SCYTHE_TIP, ControlPointType.of(10000));
        assertEquals(PORTAL_GEM, ControlPointType.of(10001));
        assertEquals(LAVA_SPILL, ControlPointType.of(10002));
        assertEquals(UNKNOWN, ControlPointType.of(10003));
        assertEquals(PICK_HAND, ControlPointType.of(10016));
    }

    @Test
    void otherIdsAreUnknown() {
        assertEquals(UNKNOWN, ControlPointType.of(-1));
        assertEquals(UNKNOWN, ControlPointType.of(9000));
        assertEquals(UNKNOWN, ControlPointType.of(11016));
        assertEquals(UNKNOWN, ControlPointType.of(Integer.MAX_VALUE));
    }

    @Test
    void controlsKeepTheRawId() {
        MeshControl control = new MeshControl();
        control.setControlPointId(3001);

        assertEquals(3001, control.getControlPointId());
        assertEquals(LAUNCH_POINT, control.getControlPointType());
    }
}
