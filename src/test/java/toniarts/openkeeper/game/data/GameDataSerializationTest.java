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
package toniarts.openkeeper.game.data;

import com.jme3.export.Savable;
import com.jme3.export.binary.BinaryExporter;
import com.jme3.export.binary.BinaryImporter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Saving and loading of the game data classes
 */
class GameDataSerializationTest {

    @SuppressWarnings("unchecked")
    private static <T extends Savable> T roundTrip(T value) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BinaryExporter.getInstance().save(value, out);
        return (T) BinaryImporter.getInstance().load(new ByteArrayInputStream(out.toByteArray()));
    }

    @Test
    void keeperKeepsItsStateThroughSaveAndLoad() throws IOException {
        Keeper keeper = new Keeper(true, (short) 4);
        keeper.setGold(1234);
        keeper.setGoldMined(77);
        keeper.setMana(500);
        keeper.setMaxMana(900);
        keeper.setManaGain(12);
        keeper.setManaLoose(3);
        keeper.setDungeonHeartLocation(new Point(6, 9));
        keeper.createAlliance((short) 5);
        keeper.getAvailableCreatures().add((short) 7);
        keeper.getAvailableRooms().add(new ResearchableEntity((short) 2, true, ResearchableType.ROOM));
        keeper.getAvailableSpells().add(new PlayerSpell((short) 3, true));
        keeper.setCurrentResearch(new ResearchableEntity((short) 2, ResearchableType.ROOM));

        Keeper loaded = roundTrip(keeper);

        assertEquals(keeper, loaded);
        assertEquals(4, loaded.getId());
        assertTrue(loaded.isAi());
        assertEquals(1234, loaded.getGold());
        assertEquals(77, loaded.getGoldMined());
        assertEquals(500, loaded.getMana());
        assertEquals(900, loaded.getMaxMana());
        assertEquals(12, loaded.getManaGain());
        assertEquals(3, loaded.getManaLoose());
        assertEquals(new Point(6, 9), loaded.getDungeonHeartLocation());
        assertTrue(loaded.isAlly((short) 5));
        assertEquals(List.of((short) 7), loaded.getAvailableCreatures());
        assertEquals(1, loaded.getAvailableRooms().size());
        assertTrue(loaded.getAvailableRooms().get(0).isDiscovered());
        assertEquals(1, loaded.getAvailableSpells().size());
        assertEquals(new ResearchableEntity((short) 2, ResearchableType.ROOM), loaded.getCurrentResearch());
    }

    @Test
    void keepersAreIdentifiedAndOrderedById() {
        Keeper a = new Keeper(false, (short) 3);
        Keeper b = new Keeper(false, (short) 4);
        assertEquals("3", a.toString());
        assertTrue(a.compareTo(b) < 0);
        assertEquals(a, new Keeper(true, (short) 3));
        assertEquals(a.hashCode(), new Keeper(true, (short) 3).hashCode());
        assertNotEquals(a, b);
        assertFalse(a.equals(null));
        assertNotEquals(a, "3");
    }

    @Test
    void researchableEntityKeepsItsResearchState() throws IOException {
        ResearchableEntity entity = new ResearchableEntity((short) 9, ResearchableType.SPELL);
        entity.setDiscovered(true);
        entity.setResearch(321);

        ResearchableEntity loaded = roundTrip(entity);

        assertEquals(9, loaded.getId());
        assertEquals(ResearchableType.SPELL, loaded.getResearchableType());
        assertTrue(loaded.isDiscovered());
        assertEquals(321, loaded.getResearch());
        assertFalse(loaded.isUpgradedable());
        assertTrue(entity.toString().contains("id=9"));
        assertEquals(entity, loaded);
        assertEquals(entity.hashCode(), loaded.hashCode());
        assertNotEquals(entity, new ResearchableEntity((short) 9, ResearchableType.ROOM));
        assertNotEquals(entity, new ResearchableEntity((short) 8, ResearchableType.SPELL));
        assertFalse(entity.equals(null));
    }

    @Test
    void playerSpellsCanBeUpgraded() throws IOException {
        PlayerSpell spell = new PlayerSpell((short) 4, true);
        spell.setUpgraded(true);

        PlayerSpell loaded = roundTrip(spell);

        assertTrue(loaded.isUpgradedable());
        assertTrue(loaded.isUpgraded());
        assertTrue(loaded.isDiscovered());
        assertTrue(spell.toString().contains("keeperSpellId=4"));
    }

    @Test
    void hiScoresKeepTheirEntriesInOrderThroughSaveAndLoad() throws IOException {
        HiScores hiScores = new HiScores();
        hiScores.addWithoutSaving(300, "Low", "Level 1");
        hiScores.addWithoutSaving(900, "High", "Level 2");
        hiScores.addWithoutSaving(600, "Mid", "Level 3");

        HiScores loaded = roundTrip(hiScores);

        List<HiScores.HiScoresEntry> entries = loaded.getEntries();
        assertEquals(3, entries.size());
        assertEquals("High", entries.get(0).getName());
        assertEquals(600, entries.get(1).getScore());
        assertEquals("Level 1", entries.get(2).getLevel());
        assertEquals("1: 900 - Level 2 - High\n2: 600 - Level 3 - Mid\n3: 300 - Level 1 - Low", loaded.toString());
    }

    @Test
    void hiScoreEntriesOrderHighestFirst() {
        HiScores.HiScoresEntry low = new HiScores.HiScoresEntry(1, "a", "l");
        HiScores.HiScoresEntry high = new HiScores.HiScoresEntry(2, "b", "l");
        assertTrue(high.compareTo(low) < 0);
        assertEquals("2 - l - b", high.toString());
    }

    @Test
    void fullHiScoreTableRejectsLowScores() {
        HiScores hiScores = new HiScores();
        for (int i = 1; i <= 10; i++) {
            assertTrue(hiScores.addWithoutSaving(i * 100, "p" + i, "l"));
        }
        assertFalse(hiScores.addWithoutSaving(50, "late", "l"));
        assertEquals(10, hiScores.getEntries().size());
    }
}
