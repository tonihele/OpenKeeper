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
package toniarts.openkeeper.view.minimap;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.awt.image.BufferedImage;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Battle;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.game.component.ViewType;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.map.FakeFogOfWarInformation;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinimapMarkerPainterTest {

    private static final short VIEWER_ID = 3;
    private static final short GUARD_POST_ID = 11;
    private static final short ALARM_ID = 13;

    private EntityData entityData;
    private FakeMapData mapData;
    private MinimapMarkerPainter painter;

    @BeforeEach
    void setUp() {
        entityData = new DefaultEntityData();
        mapData = new FakeMapData(16, 16);
        BufferedImage paletteImage = new BufferedImage(64, 16, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 64; x++) {
                paletteImage.setRGB(x, y, 0x00FF00);
            }
        }
        painter = new MinimapMarkerPainter(entityData, MinimapPalette.load(paletteImage), VIEWER_ID,
                Set.of(GUARD_POST_ID), 7, mapData, 2);
    }

    @AfterEach
    void tearDown() {
        painter.dispose();
        entityData.close();
    }

    @Test
    void ownCreatureInHandIsNotPainted() {
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature,
                new Position(0, new Vector3f(5, 0, 5)),
                new Owner(VIEWER_ID, VIEWER_ID),
                new CreatureComponent());

        painter.update();
        assertTrue(paintsAnything());

        entityData.setComponent(creature, new InHand(0, VIEWER_ID, ViewType.CREATURE, (short) 1, 0));
        painter.update();
        assertFalse(paintsAnything());

        entityData.removeComponent(creature, InHand.class);
        painter.update();
        assertTrue(paintsAnything());
    }

    @Test
    void hiddenEnemyTrapIsNotPaintedUntilRevealed() {
        short enemyId = 4;
        EntityId trap = entityData.createEntity();
        entityData.setComponents(trap,
                new Position(0, new Vector3f(5, 0, 5)),
                new Owner(enemyId, enemyId),
                new TrapViewState((short) 1, false, true));
        FakeFogOfWarInformation fogOfWar = new FakeFogOfWarInformation();
        fogOfWar.explored.add(new Point(5, 5));

        painter.update();
        assertFalse(paintsAnything(fogOfWar));

        entityData.setComponent(trap, new TrapViewState((short) 1, false, false));
        painter.update();
        assertTrue(paintsAnything(fogOfWar));
    }

    @Test
    void ownHiddenTrapIsPainted() {
        EntityId trap = entityData.createEntity();
        entityData.setComponents(trap,
                new Position(0, new Vector3f(5, 0, 5)),
                new Owner(VIEWER_ID, VIEWER_ID),
                new TrapViewState((short) 1, false, true));

        painter.update();
        assertTrue(paintsAnything());
    }

    private boolean paintsAnything() {
        return paintsAnything(new FakeFogOfWarInformation());
    }

    @Test
    void ownGuardPostGetsItsReportingDistanceRing() {
        EntityId trap = entityData.createEntity();
        entityData.setComponents(trap,
                new Position(0, new Vector3f(8, 0, 8)),
                new Owner(VIEWER_ID, VIEWER_ID),
                new TrapViewState(ALARM_ID, false));
        FakeFogOfWarInformation fogOfWar = new FakeFogOfWarInformation();
        painter.update();
        int trapDotOnly = paintedBytes(fogOfWar);

        entityData.setComponent(trap, new TrapViewState(GUARD_POST_ID, true));
        painter.update();
        assertEquals(trapDotOnly, paintedBytes(fogOfWar)); // a blueprint doesn't report yet

        entityData.setComponent(trap, new TrapViewState(GUARD_POST_ID, false));
        painter.update();
        assertTrue(paintedBytes(fogOfWar) > trapDotOnly);

        fogOfWar.explored.add(new Point(8, 8));
        entityData.setComponent(trap, new Owner((short) (VIEWER_ID + 1), (short) (VIEWER_ID + 1)));
        painter.update();
        assertEquals(trapDotOnly, paintedBytes(fogOfWar)); // another keeper's guard post, only its dot
    }

    @Test
    void ownGuardRoomGetsItsBoundsWidenedByTheReportingDistance() {
        EntityId room = entityData.createEntity();
        mapData.getTile(8, 8).roomId = room;
        mapData.getTile(9, 8).roomId = room;
        entityData.setComponents(room,
                new RoomComponent((short) 9, false, ObjectType.TRAINEE, new Point(8, 8)),
                new Owner(VIEWER_ID, VIEWER_ID));
        painter.update();
        assertFalse(paintsAnything()); // not a Guard Room

        entityData.setComponent(room, new RoomComponent((short) 9, false, ObjectType.GUARD, new Point(8, 8)));
        painter.update();
        byte[] raster = paint(new FakeFogOfWarInformation());
        assertTrue(isPainted(raster, 6, 6)); // tiles 8..9 x 8, two tiles further out each way
        assertTrue(isPainted(raster, 11, 6));
        assertTrue(isPainted(raster, 6, 10));
        assertTrue(isPainted(raster, 11, 10));
        assertFalse(isPainted(raster, 8, 8));
        assertFalse(isPainted(raster, 5, 6));
        assertFalse(isPainted(raster, 12, 10));

        entityData.setComponent(room, new Owner((short) (VIEWER_ID + 1), (short) (VIEWER_ID + 1)));
        painter.update();
        assertFalse(paintsAnything()); // another keeper's Guard Room
    }

    @Test
    void guardRoomOutlineStopsOneTileInsideTheMapEdge() {
        EntityId room = entityData.createEntity();
        mapData.getTile(1, 14).roomId = room;
        entityData.setComponents(room,
                new RoomComponent((short) 9, false, ObjectType.GUARD, new Point(1, 14)),
                new Owner(VIEWER_ID, VIEWER_ID));
        painter.update();

        byte[] raster = paint(new FakeFogOfWarInformation());
        assertTrue(isPainted(raster, 1, 12));
        assertTrue(isPainted(raster, 3, 15));
        assertFalse(isPainted(raster, 0, 12));
    }

    @Test
    void newBattleOfTheViewerGetsAGrowingCircle() {
        EntityId battle = entityData.createEntity();
        Vector3f position = new Vector3f(8, 0, 8);
        entityData.setComponent(battle, new Battle(position, Set.of(VIEWER_ID), 3));
        painter.update();
        int small = paintedBytes(new FakeFogOfWarInformation());
        assertTrue(small > 0);

        entityData.setComponent(battle, new Battle(position, Set.of(VIEWER_ID), 20));
        painter.update();
        assertTrue(paintedBytes(new FakeFogOfWarInformation()) > small);

        entityData.setComponent(battle, new Battle(position, Set.of(VIEWER_ID), 32 + 3));
        painter.update();
        assertEquals(small, paintedBytes(new FakeFogOfWarInformation())); // starts over

        entityData.setComponent(battle, new Battle(position, Set.of(VIEWER_ID), 128 + 3));
        painter.update();
        assertFalse(paintsAnything()); // only shown for the first 128 ticks
    }

    @Test
    void battleOfOtherPlayersIsNotPainted() {
        entityData.setComponent(entityData.createEntity(), new Battle(new Vector3f(8, 0, 8), Set.of((short) 4), 3));

        painter.update();
        assertFalse(paintsAnything());
    }

    private boolean isPainted(byte[] raster, int tileX, int tileY) {
        MinimapRasteriser.FitGeometry geometry = MinimapRasteriser.FitGeometry.of(16, 16);
        int index = (Math.round(geometry.pixelY(tileY)) * MinimapRasteriser.RASTER_SIZE
                + Math.round(geometry.pixelX(tileX))) * 3;
        return raster[index] != 0 || raster[index + 1] != 0 || raster[index + 2] != 0;
    }

    private boolean paintsAnything(FakeFogOfWarInformation fogOfWar) {
        return paintedBytes(fogOfWar) > 0;
    }

    private byte[] paint(FakeFogOfWarInformation fogOfWar) {
        byte[] raster = new byte[MinimapRasteriser.RASTER_SIZE * MinimapRasteriser.RASTER_SIZE * 3];
        painter.paint(raster, 16, 16, -1, 0, 0, fogOfWar, true, 0, 0, null, 0, null);
        return raster;
    }

    private int paintedBytes(FakeFogOfWarInformation fogOfWar) {
        byte[] raster = paint(fogOfWar);
        int painted = 0;
        for (byte b : raster) {
            if (b != 0) {
                painted++;
            }
        }
        return painted;
    }
    @Test
    void theOwnDungeonHeartGetsItsRingAndALineWhenOutOfView() {
        FakeFogOfWarInformation fogOfWar = new FakeFogOfWarInformation();
        assertEquals(0, paintedBytes(fogOfWar));

        // The whole map: the ring around the heart, no line
        int ring = paint(-1, 0, 0, fogOfWar, new Point(8, 8), null);
        assertTrue(ring > 0);

        // Zoomed in on the heart, the ring is bigger and still no line
        int zoomedRing = paint(4, 8, 8, fogOfWar, new Point(8, 8), null);
        assertTrue(zoomedRing > ring);

        // Zoomed in far from the heart, a dotted line points to it
        assertTrue(paint(4, 60, 60, fogOfWar, new Point(8, 8), null) > 0);
        assertTrue(paint(4, -60, 8, fogOfWar, new Point(8, 8), null) > 0);
    }

    @Test
    void thePossessedCreatureBlinksWhiteWithAPulse() {
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature,
                new Position(0, new Vector3f(8, 0, 8)),
                new Owner(VIEWER_ID, VIEWER_ID),
                new CreatureComponent());
        painter.update();
        FakeFogOfWarInformation fogOfWar = new FakeFogOfWarInformation();
        int dot = paint(2, 8, 8, fogOfWar, null, null);

        assertTrue(paint(2, 8, 8, fogOfWar, null, creature) > dot, "the pulse circle");
    }

    @Test
    void doorsArePaintedAcrossOrAlongTheCorridor() {
        short enemyId = 4;
        EntityId own = entityData.createEntity();
        entityData.setComponents(own,
                new Position(0, new Vector3f(5, 0, 5)),
                new Owner(VIEWER_ID, VIEWER_ID),
                new DoorComponent((short) 1, false, false));
        EntityId turned = entityData.createEntity();
        entityData.setComponents(turned,
                new Position(-FastMath.HALF_PI, new Vector3f(10, 0, 5)),
                new Owner(VIEWER_ID, VIEWER_ID),
                new DoorComponent((short) 1, false, false));
        EntityId enemy = entityData.createEntity();
        entityData.setComponents(enemy,
                new Position(0, new Vector3f(12, 0, 12)),
                new Owner(enemyId, enemyId),
                new DoorComponent((short) 1, false, false));
        painter.update();
        FakeFogOfWarInformation fogOfWar = new FakeFogOfWarInformation();
        // Doors blink between black and the colour of their keeper
        assertEquals(0, paintedBytes(fogOfWar));
        int ownDoors = paint(-1, 0, 0, fogOfWar, null, null, false);
        assertTrue(ownDoors > 0);

        // The enemy door only once its tile is explored
        fogOfWar.explored.add(new Point(12, 12));
        assertTrue(paint(-1, 0, 0, fogOfWar, null, null, false) > ownDoors);
    }

    @Test
    void creaturesOfOthersOnlyWhereExploredAndNeutralOnesToo() {
        EntityId enemy = entityData.createEntity();
        entityData.setComponents(enemy,
                new Position(0, new Vector3f(5, 0, 5)),
                new Owner((short) 4, (short) 4),
                new CreatureComponent());
        EntityId neutral = entityData.createEntity();
        entityData.setComponents(neutral,
                new Position(0, new Vector3f(10, 0, 10)),
                new Owner(toniarts.openkeeper.tools.convert.map.Player.NEUTRAL_PLAYER_ID,
                        toniarts.openkeeper.tools.convert.map.Player.NEUTRAL_PLAYER_ID),
                new CreatureComponent());
        painter.update();
        FakeFogOfWarInformation fogOfWar = new FakeFogOfWarInformation();
        assertFalse(paintsAnything(fogOfWar));

        fogOfWar.explored.add(new Point(5, 5));
        int one = paintedBytes(fogOfWar);
        assertTrue(one > 0);
        fogOfWar.explored.add(new Point(10, 10));
        assertTrue(paintedBytes(fogOfWar) > one);
    }

    private int paint(int zoom, float cameraX, float cameraY, FakeFogOfWarInformation fogOfWar, Point heart,
            EntityId possessed) {
        return paint(zoom, cameraX, cameraY, fogOfWar, heart, possessed, true);
    }

    private int paint(int zoom, float cameraX, float cameraY, FakeFogOfWarInformation fogOfWar, Point heart,
            EntityId possessed, boolean blinkParity) {
        byte[] raster = new byte[MinimapRasteriser.RASTER_SIZE * MinimapRasteriser.RASTER_SIZE * 3];
        painter.paint(raster, 16, 16, zoom, cameraX, cameraY, fogOfWar, blinkParity, 0, 3, heart, 3, possessed);
        int painted = 0;
        for (byte b : raster) {
            if (b != 0) {
                painted++;
            }
        }
        return painted;
    }
}
