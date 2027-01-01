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
package toniarts.openkeeper.game.controller.player;

import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.PlayerSpell;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.data.ResearchableType;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.ResearchOrderFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.ResearchOrder;
import toniarts.openkeeper.tools.convert.map.Variable.ResearchOrder.ResearchOrderType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * DK II researches in the order of the research order variables, and each
 * step takes the research points given there, not the research times of the
 * rooms, doors, traps and spells
 */
class ResearchOrderTest {

    private static final short SPELL_A = 4;
    private static final short SPELL_B = 6;
    private static final short DOOR = 1;
    private static final short ROOM = 7;

    @Test
    void researchesInTheResearchOrder() {
        Keeper keeper = new Keeper(false, (short) 3);
        PlayerSpell spellA = addSpell(keeper, SPELL_A, false);
        PlayerSpell spellB = addSpell(keeper, SPELL_B, false);
        ResearchableEntity door = addDoor(keeper, false);

        PlayerResearchControl researchControl = researchControl(keeper,
                step(ResearchOrderType.SPELL, SPELL_B), step(ResearchOrderType.DOOR, DOOR), step(ResearchOrderType.SPELL, SPELL_A));
        researchControl.initialize();
        assertSame(spellB, keeper.getCurrentResearch());

        assertSame(spellB, researchControl.research(1000));
        researchControl.completeResearch();
        assertSame(door, keeper.getCurrentResearch());
        spellB.setDiscovered(true); // The spellbook materializes

        assertSame(door, researchControl.research(1000));
        researchControl.completeResearch();
        assertSame(spellA, keeper.getCurrentResearch());

        // The Player Information window's Level of Research counts each one (DK II's CPlayer +0x17B)
        assertEquals(2, keeper.getResearchCompleted());
    }

    @Test
    void discoveringTakesTheResearchPointsOfTheOrder() {
        Keeper keeper = new Keeper(false, (short) 3);
        PlayerSpell spell = addSpell(keeper, SPELL_A, false);

        // The spell's own research time is 500
        PlayerResearchControl researchControl = researchControl(keeper, step(ResearchOrderType.SPELL, SPELL_A));
        researchControl.initialize();

        assertNull(researchControl.research(999));
        assertSame(spell, researchControl.research(1));
    }

    @Test
    void finishedResearchIsKeptUntilCompleted() {
        Keeper keeper = new Keeper(false, (short) 3);
        PlayerSpell spellA = addSpell(keeper, SPELL_A, false);
        PlayerSpell spellB = addSpell(keeper, SPELL_B, false);

        PlayerResearchControl researchControl = researchControl(keeper,
                step(ResearchOrderType.SPELL, SPELL_A), step(ResearchOrderType.SPELL, SPELL_B));
        researchControl.initialize();

        assertNull(researchControl.research(999));
        assertSame(spellA, researchControl.research(1));
        assertEquals(1000, spellA.getResearch());

        // The book could not be stored: still the same item, nothing lost, tried again next time
        assertSame(spellA, keeper.getCurrentResearch());
        assertSame(spellA, researchControl.research(1));
        assertEquals(1001, spellA.getResearch());

        // Stored: now the progress is reset and the next item is researched
        researchControl.completeResearch();
        assertEquals(0, spellA.getResearch());
        assertSame(spellB, keeper.getCurrentResearch());
    }

    @Test
    void upgradesComeAfterAllTheDiscoveries() {
        Keeper keeper = new Keeper(false, (short) 3);
        PlayerSpell spellA = addSpell(keeper, SPELL_A, true);
        addSpell(keeper, SPELL_B, true);
        ResearchableEntity door = addDoor(keeper, false);

        PlayerResearchControl researchControl = researchControl(keeper,
                step(ResearchOrderType.SPELL, SPELL_A), step(ResearchOrderType.SPELL, SPELL_B), step(ResearchOrderType.DOOR, DOOR));
        researchControl.initialize();
        assertSame(door, keeper.getCurrentResearch());

        researchControl.research(1000);
        researchControl.completeResearch();
        assertSame(spellA, keeper.getCurrentResearch());
    }

    @Test
    void upgradingTakesTheResearchPointsOfTheOrder() {
        Keeper keeper = new Keeper(false, (short) 3);
        PlayerSpell spell = addSpell(keeper, SPELL_A, true);

        // The spell's own upgrade research time is 1500
        PlayerResearchControl researchControl = researchControl(keeper, step(ResearchOrderType.SPELL, SPELL_A));
        researchControl.initialize();

        assertNull(researchControl.research(999));
        assertSame(spell, researchControl.research(1));
    }

    @Test
    void whatIsNotInTheOrderIsNotResearched() {
        Keeper keeper = new Keeper(false, (short) 3);
        keeper.getAvailableRooms().add(new ResearchableEntity(ROOM, ResearchableType.ROOM));

        PlayerResearchControl researchControl = researchControl(keeper, step(ResearchOrderType.SPELL, SPELL_A));
        researchControl.initialize();

        assertFalse(researchControl.isAnythingToReaseach());
    }

    /**
     * 0x4C2DC0: a room, door or trap that became owned some other way is skipped at once
     */
    @Test
    void researchMovesOnWhenCurrentDoorBecomesOwned() {
        Keeper keeper = new Keeper(false, (short) 3);
        ResearchableEntity door = addDoor(keeper, false);
        PlayerSpell spell = addSpell(keeper, SPELL_A, false);

        PlayerResearchControl researchControl = researchControl(keeper,
                step(ResearchOrderType.DOOR, DOOR), step(ResearchOrderType.SPELL, SPELL_A));
        researchControl.initialize();
        assertSame(door, keeper.getCurrentResearch());

        door.setDiscovered(true); // A script grant
        assertNull(researchControl.research(5));

        assertSame(spell, keeper.getCurrentResearch());
        assertEquals(5, spell.getResearch());
        assertEquals(0, door.getResearch());
    }

    /**
     * 0x4C2DC0: an owned spell carries on with its upgrade, one without an upgrade moves on
     */
    @Test
    void ownedSpellCarriesOnWithItsUpgradeOnlyIfItHasOne() {
        Keeper keeper = new Keeper(false, (short) 3);
        PlayerSpell upgradeable = addSpell(keeper, SPELL_A, false);
        ResearchableEntity plain = new ResearchableEntity(SPELL_B, false, ResearchableType.SPELL);
        keeper.getAvailableSpells().add(plain);
        ResearchableEntity door = addDoor(keeper, false);

        PlayerResearchControl researchControl = researchControl(keeper, step(ResearchOrderType.SPELL, SPELL_A),
                step(ResearchOrderType.SPELL, SPELL_B), step(ResearchOrderType.DOOR, DOOR));
        researchControl.initialize();
        assertSame(upgradeable, keeper.getCurrentResearch());

        upgradeable.setDiscovered(true);
        researchControl.research(5);
        assertSame(upgradeable, keeper.getCurrentResearch());
        assertEquals(5, upgradeable.getResearch());

        keeper.setCurrentResearch(plain);
        plain.setDiscovered(true);
        researchControl.research(5);
        assertSame(door, keeper.getCurrentResearch());
        assertEquals(0, plain.getResearch());
    }

    private static PlayerSpell addSpell(Keeper keeper, short id, boolean discovered) {
        PlayerSpell spell = new PlayerSpell(id, discovered);
        keeper.getAvailableSpells().add(spell);
        return spell;
    }

    private static ResearchableEntity addDoor(Keeper keeper, boolean discovered) {
        ResearchableEntity door = new ResearchableEntity(DOOR, discovered, ResearchableType.DOOR);
        keeper.getAvailableDoors().add(door);
        return door;
    }

    private static ResearchOrder step(ResearchOrderType type, short id) {
        return ResearchOrderFixtures.researchOrder(type, id, 1000);
    }

    private static PlayerResearchControl researchControl(Keeper keeper, ResearchOrder... researchOrder) {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getResearchOrder" -> List.of(researchOrder);
                    case "getKeeperSpellById" -> ResearchOrderFixtures.keeperSpell(((Integer) args[0]).shortValue(), 500, 1500);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        return new PlayerResearchControl(keeper, kwdFile, new PlayerStatsControl(keeper));
    }

}
