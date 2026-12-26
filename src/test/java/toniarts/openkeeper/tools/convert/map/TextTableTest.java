package toniarts.openkeeper.tools.convert.map;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.ConversionUtils;
import toniarts.openkeeper.tools.convert.map.GameLevel.TextTable;

import static org.junit.jupiter.api.Assertions.*;

class TextTableTest {

    @Test
    void spiralRetainsOriginalTextTable() {
        assertTextTable(25, "MULTIPLAYER", "LEVELM1_BRIEFING");
    }

    @Test
    void multiplayerTextTablesMatchOriginalMapIds() {
        for (int map = 2; map <= 19; map++) {
            assertTextTable(map + 38, "MULTIPLAYER",
                    "LEVELM" + map + "_BRIEFING");
        }
    }

    @Test
    void finalMultiplayerTextTableFollowsSequence() {
        // Inferred from the preceding original multiplayer map IDs.
        assertTextTable(58, "MULTIPLAYER", "LEVELM20_BRIEFING");
    }

    @Test
    void myPetDungeonTextTablesRemainUnchanged() {
        assertTextTable(26, "MYPETDUNGEON", "LEVELMPD1_BRIEFING");

        for (int map = 2; map <= 6; map++) {
            assertTextTable(map + 33, "MYPETDUNGEON",
                    "LEVELMPD" + map + "_BRIEFING");
        }
    }

    @Test
    void textTableIdsAreUnique() {
        Set<Integer> ids = new HashSet<>();

        for (TextTable table : TextTable.values()) {
            assertTrue(ids.add(table.getValue()),
                    "Duplicate text table ID: " + table.getValue());
        }
    }

    private static void assertTextTable(int id, String dictionary,
            String briefingDictionary) {
        TextTable table = ConversionUtils.parseEnum(id, TextTable.class);

        assertNotNull(table, "Missing text table ID " + id);
        assertEquals(dictionary, table.getLevelDictFile(),
                "Main dictionary for ID " + id);
        assertEquals(briefingDictionary, table.getLevelBriefingDictFile(),
                "Briefing dictionary for ID " + id);
    }
}
