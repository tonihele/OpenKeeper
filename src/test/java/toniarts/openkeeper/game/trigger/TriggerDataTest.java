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
package toniarts.openkeeper.game.trigger;

import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.tools.convert.map.TriggerFixtures;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The script tree the level scripts are run from: the user data of the records and how the conditions hold
 * their children.
 */
class TriggerDataTest {

    @Test
    void userDataIsStoredRemovedAndListed() {
        TriggerActionData data = new TriggerActionData(4);

        assertNull(data.getUserData("value"));
        assertFalse(data.hasUserDataKey("value"));
        assertEquals(Set.of(), Set.copyOf(data.getUserDataKeys()));

        data.setUserData("value", 12);
        data.setUserData("flag", (short) 3);

        assertEquals(12, data.<Integer>getUserData("value"));
        assertEquals((short) 3, data.getUserData("flag", short.class));
        assertTrue(data.hasUserDataKey("flag"));
        assertEquals(Set.of("value", "flag"), Set.copyOf(data.getUserDataKeys()));

        // Setting null removes the key
        data.setUserData("flag", null);
        assertFalse(data.hasUserDataKey("flag"));
        assertNull(data.getUserData("unknown"));
    }

    @Test
    void recordsNameThemselves() {
        TriggerActionData action = new TriggerActionData(7, null, TriggerAction.ActionType.WIN_GAME);
        TriggerGenericData condition = new TriggerGenericData(8);
        condition.setType(TriggerGeneric.TargetType.FLAG);

        assertEquals("TriggerActionData { id=7, action=" + TriggerAction.ActionType.WIN_GAME + " }", action.toString());
        assertEquals("TriggerGenericData { id=8, target=" + TriggerGeneric.TargetType.FLAG + " }", condition.toString());
        assertEquals(0, new TriggerActionData().getId());
        assertEquals(0, new TriggerGenericData().getId());
        assertEquals("5 (Probe)", new Probe(5).toString());
    }

    @Test
    void recordsAreEqualByIdAndKind() {
        assertEquals(new TriggerActionData(3), new TriggerActionData(3, null, TriggerAction.ActionType.FLAG));
        assertEquals(new TriggerActionData(3).hashCode(), new TriggerActionData(3).hashCode());
        assertNotEquals(new TriggerActionData(3), new TriggerActionData(4));
        assertFalse(new TriggerActionData(3).equals(null));
        assertNotEquals(new TriggerActionData(3), (Object) new TriggerGenericData(3));

        assertEquals(new TriggerGenericData(3), new TriggerGenericData(3, (short) 9));
        assertEquals(new TriggerGenericData(3).hashCode(), new TriggerGenericData(3).hashCode());
        assertNotEquals(new TriggerGenericData(3), new TriggerGenericData(4));
        assertFalse(new TriggerGenericData(3).equals(null));
        assertNotEquals(new TriggerGenericData(3), (Object) new TriggerActionData(3));
    }

    @Test
    void repeatCountsDownToNotRepeatableButAlwaysStaysAlways() {
        TriggerGenericData twice = new TriggerGenericData(1, (short) 2);
        assertTrue(twice.isRepeateable());
        twice.subRepeatTimes();
        assertTrue(twice.isRepeateable());
        twice.subRepeatTimes();
        assertFalse(twice.isRepeateable());
        twice.subRepeatTimes();
        assertFalse(twice.isRepeateable());

        TriggerGenericData always = new TriggerGenericData(2);
        always.setRepeatTimes((short) 255);
        for (int i = 0; i < 300; i++) {
            always.subRepeatTimes();
        }
        assertTrue(always.isRepeateable());
    }

    @Test
    void childrenAreAttachedInOrderAndMovedBetweenParents() {
        TriggerGenericData root = new TriggerGenericData(1);
        TriggerGenericData branch = new TriggerGenericData(2);
        TriggerActionData first = new TriggerActionData(-1);
        TriggerActionData second = new TriggerActionData(-2);

        assertEquals(1, root.attachChild(branch));
        assertEquals(2, root.attachChild(first));
        assertEquals(3, root.attachChildAt(second, 0));
        assertSame(second, root.getChild(0));
        assertEquals(1, root.getChildIndex(branch));
        assertSame(root, branch.getParent());
        assertEquals(3, root.getQuantity());
        assertEquals(3, root.getChildren().size());

        // Attaching again to the same parent, or to itself, changes nothing
        assertEquals(3, root.attachChild(first));
        assertEquals(3, root.attachChild(root));
        assertEquals(3, root.attachChildAt(first, 0));

        // Attaching to another parent moves the child
        assertEquals(1, branch.attachChild(first));
        assertEquals(2, root.getQuantity());
        assertSame(branch, first.getParent());
        assertEquals(1, branch.attachChildAt(first, 0));
        TriggerActionData third = new TriggerActionData(-3);
        root.attachChildAt(third, 0);
        branch.attachChildAt(third, 1);
        assertSame(branch, third.getParent());
        assertEquals(2, root.getQuantity());

        assertTrue(root.hasChild(branch));
        assertTrue(root.hasChild(first), "found in a nested condition");
        assertFalse(branch.hasChild(second));
        assertTrue(first.hasAncestor(root));
        assertTrue(first.hasAncestor(branch));
        assertFalse(root.hasAncestor(branch));
        assertFalse(branch.hasAncestor(new TriggerGenericData(99)));
    }

    @Test
    void attachingNothingIsRefused() {
        TriggerGenericData root = new TriggerGenericData(1);

        assertThrows(NullPointerException.class, () -> root.attachChild(null));
        assertThrows(IllegalArgumentException.class, () -> root.attachChildAt(null, 0));
        assertThrows(NullPointerException.class, () -> root.detachChild(null));
    }

    @Test
    void childrenAreDetached() {
        TriggerGenericData root = new TriggerGenericData(1);
        TriggerGenericData branch = new TriggerGenericData(2);
        TriggerActionData action = new TriggerActionData(-1);
        TriggerActionData loose = new TriggerActionData(-2);
        root.attachChild(branch);
        root.attachChild(action);

        assertEquals(-1, root.detachChild(loose), "not a child");
        assertEquals(1, root.detachChild(action));
        assertNull(action.getParent());
        assertFalse(action.removeFromParent());

        branch.attachChild(action);
        assertTrue(action.removeFromParent());
        assertEquals(0, branch.getQuantity());

        assertEquals(0, branch.detachFromParent());
        assertEquals(-1, branch.detachFromParent());
        assertEquals(0, root.getQuantity());

        root.attachChild(branch);
        root.attachChild(action);
        root.setLastTrigger(branch);
        assertEquals(0, root.getLastTriggerIndex());
        root.detachAllChildren();
        assertEquals(0, root.getQuantity());
        assertNull(branch.getParent());
        assertEquals(-1, root.getLastTriggerIndex());
    }

    @Test
    void loaderBuildsTheTreeFromTheRecords() {
        ScriptKit kit = new ScriptKit();
        kit.add(TriggerFixtures.condition(1, TriggerGeneric.TargetType.FLAG, TriggerGeneric.ComparisonType.EQUAL_TO, 2, 3, 255,
                "targetId", (short) 1, "flag", (short) 1, "value", 4),
                TriggerFixtures.condition(2, TriggerGeneric.TargetType.TIMER, TriggerGeneric.ComparisonType.LESS_THAN, -1, 0, 1),
                TriggerFixtures.action(-1, TriggerAction.ActionType.FLAG, -2, "flagId", (short) 2),
                TriggerFixtures.action(-2, TriggerAction.ActionType.WIN_GAME, 0),
                TriggerFixtures.action(3, TriggerAction.ActionType.LOSE_GAME, 0));

        TriggerLoader loader = new TriggerLoader(kit.kwd);
        assertNull(loader.load(0), "no script");

        TriggerGenericData root = loader.load(1);
        assertEquals(2, root.getQuantity());
        TriggerGenericData flag = (TriggerGenericData) root.getChild(0);
        assertEquals(TriggerGeneric.TargetType.FLAG, flag.getType());
        assertEquals(TriggerGeneric.ComparisonType.EQUAL_TO, flag.getComparison());
        assertEquals(4, flag.<Integer>getUserData("value"));
        assertEquals(TriggerAction.ActionType.LOSE_GAME, ((TriggerActionData) root.getChild(1)).getType());

        TriggerGenericData timer = (TriggerGenericData) flag.getChild(0);
        assertEquals(TriggerGeneric.TargetType.TIMER, timer.getType());
        assertEquals(2, timer.getQuantity());
        assertEquals(TriggerAction.ActionType.FLAG, ((TriggerActionData) timer.getChild(0)).getType());
        assertEquals((short) 2, timer.getChild(0).getUserData("flagId", short.class));
        assertEquals(TriggerAction.ActionType.WIN_GAME, ((TriggerActionData) timer.getChild(1)).getType());
    }

    /** The base class names itself after the concrete kind */
    private static final class Probe extends TriggerData {

        Probe(int id) {
            super(id);
        }
    }
}
