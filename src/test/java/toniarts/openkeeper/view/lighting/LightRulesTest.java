/*
 * Copyright (C) 2014-2025 OpenKeeper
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
package toniarts.openkeeper.view.lighting;

import com.jme3.math.Vector3f;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for {@link LightRules}.
 */
class LightRulesTest {

    @Test
    void portalGlowSmoothlyDipsAndRecoversOnThePresentationClock() {
        LightRules rules = new LightRules();
        LightSource portal = rules.addPortalLight("portal", Vector3f.ZERO);
        int bright = portal.getRed();
        for (int cycle = 0; cycle < 4; cycle++) {
            rules.update(1.5f, null);
            assertEquals(bright, portal.getRed());
            rules.update(.25f, null);
            int midway = portal.getRed();
            assertTrue(midway < bright && midway > bright * .5f);
            rules.update(.25f, null);
            assertEquals(Math.round(bright * .5f), portal.getRed(), 1);
            rules.update(.25f, null);
            assertEquals(midway, portal.getRed());
            rules.update(.25f, null);
            assertEquals(bright, portal.getRed());
        }
        rules.update(1.5f, null);
        int previous = portal.getRed();
        int distinctSteps = 0;
        for (int frame = 0; frame < 30; frame++) {
            rules.update(1f / 60, null);
            if (portal.getRed() != previous) distinctSteps++;
            previous = portal.getRed();
        }
        assertTrue(distinctSteps > 10, "The fade must progress between simulation ticks");
    }

    @Test
    void rebuildingAndRemovingPortalStopsThePreviousLight() {
        LightRules rules = new LightRules();
        Object room = new Object();
        LightSource previous = rules.addPortalLight(room, Vector3f.ZERO);
        rules.update(2.25f, null);
        int previousRed = previous.getRed();
        LightSource replacement = rules.addPortalLight(room, Vector3f.UNIT_X);
        rules.update(2.25f, null);
        assertEquals(previousRed, previous.getRed());
        int replacementRed = replacement.getRed();
        rules.removeRoomLight(room);
        rules.update(.25f, null);
        assertEquals(replacementRed, replacement.getRed());
    }

    @Test
    void cheapLightingStopsAndRestoresFlickerOnAllCapableSources() {
        LightRules rules = new LightRules();
        LightSource torch = rules.addTorchLight(new Point(1, 1), Vector3f.ZERO, 300, 200, 100, 1.41f, 1.5f);
        LightSource slab = rules.addSlabLight(new Point(2, 2), Vector3f.ZERO, 100, 100, 100, 3f, false, true);
        LightSource steady = rules.addSlabLight(new Point(3, 3), Vector3f.ZERO, 100, 100, 100, 3f, false, false);
        assertTrue(torch.isFlickering());
        assertTrue(slab.isFlickering());
        assertFalse(steady.isFlickering());

        rules.setCheapLighting(true);
        assertFalse(torch.isFlickering());
        assertFalse(slab.isFlickering());

        rules.setCheapLighting(false);
        assertTrue(torch.isFlickering());
        assertTrue(slab.isFlickering());
        assertFalse(steady.isFlickering());
    }

    @Test
    void lightsCreatedWhileCheapDoNotFlickerButRecover() {
        LightRules rules = new LightRules();
        rules.setCheapLighting(true);
        LightSource torch = rules.addTorchLight(new Point(1, 1), Vector3f.ZERO, 300, 200, 100, 1.41f, 1.5f);
        assertFalse(torch.isFlickering());

        rules.setCheapLighting(false);
        assertTrue(torch.isFlickering());
    }

    @Test
    void slabLightRadiusIsNotScaledByTwoThirds() {
        LightRules rules = new LightRules();
        LightSource slab = rules.addSlabLight(new Point(1, 1), Vector3f.ZERO, 100, 100, 100, 1.5f, false, false);
        assertEquals(LightSource.Kind.SLAB, slab.getKind());
        assertEquals(Math.min(1.5f, LightConstants.MAX_LIGHT_RADIUS_TILES), slab.getRadius());
    }

    @Test
    void clearTileLightsRemovesSlabLights() {
        LightRules rules = new LightRules();
        Point tile = new Point(4, 4);
        rules.addSlabLight(tile, Vector3f.ZERO, 100, 100, 100, 3f, false, false);
        rules.clearTileLights(tile);
        // A second clear must be a harmless no-op
        rules.clearTileLights(tile);
    }

    @Test
    void cheapLightingStopsTheFlickerOfEveryLightAndOnlyOnce() {
        LightRules rules = new LightRules();
        LightSource torch = rules.addTorchLight(new Point(1, 1), new Vector3f(1, 1, 1), 255, 200, 100, 1f, 3f);
        LightSource thing = rules.addThingLight("candle", Vector3f.ZERO, Vector3f.ZERO, 200, 200, 200,
                false, false, false, false, null, 1f, 1f, false, true);
        LightSource portal = rules.addPortalLight("portal", Vector3f.ZERO);
        assertTrue(torch.isFlickering());
        assertTrue(thing.isFlickering());

        rules.setCheapLighting(true);
        assertFalse(torch.isFlickering());
        assertFalse(thing.isFlickering());
        assertFalse(portal.isFlickering());
        rules.setCheapLighting(true);

        rules.setCheapLighting(false);
        assertTrue(thing.isFlickering());
    }

    @Test
    void aSwitchedOffGroupLightsNothing() {
        LightRules rules = new LightRules();
        rules.addThingLight("imp", Vector3f.ZERO, Vector3f.ZERO, 255, 0, 0,
                false, false, false, false, null, 1f, 1f, false, false);
        LightSource lamp = rules.addThingLight("lamp", Vector3f.ZERO, Vector3f.ZERO, 0, 0, 255,
                false, false, false, false, null, 1f, 1f, false, false);
        lamp.setObjectLight(true);
        assertTrue(rules.computeFlatLight(Vector3f.ZERO).r > 0);
        assertEquals(0f, rules.computeFlatLight(Vector3f.ZERO, true).b);

        rules.setGroupEnabled(LightSource.Group.CREATURE, false);
        rules.setGroupEnabled(LightSource.Group.CREATURE, false);
        assertFalse(rules.isGroupEnabled(LightSource.Group.CREATURE));
        assertTrue(rules.isGroupEnabled(LightSource.Group.OBJECT));
        assertEquals(0f, rules.computeFlatLight(Vector3f.ZERO).r);
        assertTrue(rules.computeFlatLight(Vector3f.ZERO).b > 0, "The object lamp still shines");
        rules.update(0.05f, null);

        rules.setGroupEnabled(LightSource.Group.CREATURE, true);
        rules.setGroupEnabled(LightSource.Group.CREATURE, true);
        assertTrue(rules.computeFlatLight(Vector3f.ZERO).r > 0);
    }

    @Test
    void aThingHasOneLightAtATime() {
        LightRules rules = new LightRules();
        LightSource first = rules.addThingLight("imp", Vector3f.ZERO, Vector3f.ZERO, 255, 0, 0,
                false, false, false, false, null, 1f, 1f, false, false);
        LightSource second = rules.addThingLight("imp", Vector3f.ZERO, Vector3f.ZERO, 0, 255, 0,
                false, false, false, false, null, 1f, 1f, false, false);
        first.setPosition(new Vector3f(100, 0, 100));

        assertEquals(second, rules.getThingLight("imp"));
        assertEquals(0f, rules.computeFlatLight(Vector3f.ZERO).r, "The first light is gone");
        assertTrue(rules.computeFlatLight(Vector3f.ZERO).g > 0);
    }

    @Test
    void theCursorLightIsWhiteOverExploredGroundAndBlackOverTheFog() {
        LightRules rules = new LightRules();
        rules.updateCursorLight(true, Vector3f.ZERO, true);
        assertEquals(0f, rules.computeFlatLight(Vector3f.ZERO).r, "No cursor light yet");

        rules.createCursorLight();
        Vector3f under = new Vector3f(3, 0, 3);
        rules.updateCursorLight(true, under, true);
        assertTrue(rules.computeFlatLight(under).r > 0);

        rules.updateCursorLight(true, under, false);
        assertEquals(0f, rules.computeFlatLight(under).r);

        rules.updateCursorLight(true, under, true);
        rules.updateCursorLight(false, Vector3f.ZERO, true);
        assertEquals(0f, rules.computeFlatLight(under).r, "A hidden cursor doesn't light");
    }

    @Test
    void terrainLightsHaveTheirOwnIntensityByDefault() {
        LightRules rules = new LightRules();

        LightSource light = rules.addTerrainLight(new Point(2, 2), Vector3f.ZERO, 10, 20, 30);

        assertEquals(LightConstants.TERRAIN_LIGHT_INTENSITY, light.getIntensity());
        assertEquals(toniarts.openkeeper.view.fogofwar.IFogOfWarInformation.ALWAYS_VISIBLE, rules.getFogOfWar());
    }
}
