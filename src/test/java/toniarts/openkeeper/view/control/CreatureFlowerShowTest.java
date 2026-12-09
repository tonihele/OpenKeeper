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
package toniarts.openkeeper.view.control;

import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.CreatureHungerFixtures;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The flower over a creature, drawn with the real material and placeholder textures: when it shows, what it
 * shows and when it goes away
 */
class CreatureFlowerShowTest {

    private HeadlessApp headless;
    private DefaultEntityData data;
    private EntityId id;
    private Node creature;
    private CreatureFlowerControl flower;

    @BeforeEach
    void setUp() {
        headless = new HeadlessApp().withPlaceholderTextures();
        data = new DefaultEntityData();
        id = data.createEntity();
        data.setComponents(id, new Health(300, 500), new Owner(Player.KEEPER1_ID, Player.KEEPER1_ID));
        creature = new Node("creature");
        flower = new CreatureFlowerControl(id, data, CreatureHungerFixtures.creature((short) 0), headless.app().getAssetManager());
    }

    @AfterEach
    void tearDown() {
        flower.cleanup();
        data.close();
        headless.close();
    }

    private CreatureFlowerControl newFlower() {
        flower.cleanup();
        return new CreatureFlowerControl(id, data, CreatureHungerFixtures.creature((short) 0), headless.app().getAssetManager());
    }

    private void attach() {
        creature.addControl(flower);
    }

    private Spatial flowerSpatial() {
        return creature.getChild("Health indicator");
    }

    private void advance(float seconds) {
        int steps = Math.round(seconds / 0.05f);
        for (int i = 0; i < steps; i++) {
            creature.updateLogicalState(0.05f);
        }
    }

    @Test
    void aCreatureWithHealthShowsTheFlowerAtOnceAndLosesItAfterAWhile() {
        attach();

        assertNotNull(flowerSpatial());
        assertTrue(flower.isEnabled());
        assertTrue(flowerSpatial() instanceof Geometry);

        advance(20f);

        assertNull(flowerSpatial());
        assertFalse(flower.isEnabled());
    }

    @Test
    void aCreatureWithoutHealthShowsNothing() {
        data.removeComponent(id, Health.class);
        flower = newFlower();

        attach();

        assertNull(flowerSpatial());
        assertFalse(flower.isEnabled());
    }

    @Test
    void showingAgainExtendsTheTimeAndHidingRemovesTheFlower() {
        attach();
        advance(2f);

        flower.show(30f);
        advance(20f);
        assertNotNull(flowerSpatial());

        flower.hide();
        assertNull(flowerSpatial());
        flower.show();
        assertNotNull(flowerSpatial());
        flower.show(0.1f);
        assertEquals(flowerSpatial(), flower.getFlower());
    }

    @Test
    void theFlowerAboveTheCreatureUsesItsHeightAndOwnerColour() {
        CreatureComponent component = new CreatureComponent();
        component.height = 1.5f;
        data.setComponent(id, component);
        flower = newFlower();
        attach();

        Geometry geometry = (Geometry) flowerSpatial();
        assertEquals(1.5f, geometry.getMesh().getBound().getCenter().y, 1e-4f);
        assertNotNull(geometry.getMaterial().getParam("Color"));
    }

    @Test
    void theCenterIconIsTheLevelOfTheCreatureOrNothing() {
        attach();
        assertNull(flower.getCenterIcon());

        data.setComponent(id, new CreatureExperience(7, 0, 100, 0, 0));
        flower.update(0f);

        assertEquals("Textures/GUI/moods/SL-07.png", flower.getCenterIcon());
    }

    @Test
    void theCenterIconShowsWhatTheCreatureIsDoing() {
        attach();
        data.setComponent(id, new CreatureExperience(1, 0, 100, 0, 0));
        // The icon changes to the activity when the status comes round to it
        data.setComponent(id, new CreatureAi(0, CreatureState.FIGHT, (short) 0));
        flower.update(0f);
        advance(0.6f);
        assertEquals("Textures/GUI/moods/SJ-Fighting.png", flower.getCenterIcon());

        for (Object[] row : new Object[][]{{CreatureState.FLEE, "ST-Fear"}, {CreatureState.UNCONSCIOUS, "SJ-Unconscious"},
        {CreatureState.STUNNED, "SJ-Stunned"}, {CreatureState.SLEEPING, "SJ-Rest"}, {CreatureState.TORTURED, "SJ-Torture"},
        {CreatureState.IMPRISONED, "SJ-Prison"}}) {
            data.setComponent(id, new CreatureAi(0, (CreatureState) row[0], (short) 0));
            flower.update(0f);
            advance(0.6f);
            String icon = flower.getCenterIcon();
            assertTrue(icon.endsWith(row[1] + ".png") || icon.contains("SL-"), row[0] + " " + icon);
        }
    }

    @Test
    void theWorkOfACreatureHasItsOwnIcon() {
        attach();
        for (Object[] row : new Object[][]{{TaskType.DIG_TILE, "SJ-Dig"}, {TaskType.CARRY_GOLD_TO_TREASURY, "SJ-Take_Gold"},
        {TaskType.CLAIM_TILE, "SJ-Claim"}, {TaskType.REPAIR_WALL, "SJ-Reinforce"}, {TaskType.GO_TO_SLEEP, "SJ-Rest"},
        {TaskType.CARRY_CREATURE_TO_LAIR, "SJ-Take_Crate"}}) {
            data.setComponents(id, new CreatureAi(0, CreatureState.WORK, (short) 0),
                    new TaskComponent(1, null, null, (TaskType) row[0], 1f, true));
            flower.update(0f);
            int guard = 0;
            String icon = flower.getCenterIcon();
            while (icon == null || !icon.endsWith(row[1] + ".png")) {
                advance(0.5f);
                icon = flower.getCenterIcon();
                assertTrue(++guard < 8, row[0] + " " + icon);
            }
        }
    }

    @Test
    void anUnhappyCreatureKeepsItsFlowerForGood() {
        data.setComponent(id, new CreatureMood(0, 20000, 10000, 0, 0, 0));
        attach();

        advance(30f);

        assertNotNull(flowerSpatial());
        assertTrue(flower.isEnabled());
        assertEquals(1, ((Node) creature).getChildren().size());
    }

    @Test
    void thePersistentFlowerComesBackWhenItWasHidden() {
        data.setComponent(id, new CreatureMood(0, 20000, 10000, 0, 0, 0));
        attach();
        flower.hide();
        assertNull(flowerSpatial());

        flower.update(0.05f);

        assertNotNull(flowerSpatial());
    }

    @Test
    void theFlowerIsRebuiltWhenTheHealthRingChanges() {
        attach();
        advance(0.1f);
        data.setComponent(id, new Health(100, 500));

        flower.update(0.05f);
        advance(0.1f);

        assertNotNull(flowerSpatial());
        assertEquals(1, ((Node) creature).getChildren().size());
    }
}
