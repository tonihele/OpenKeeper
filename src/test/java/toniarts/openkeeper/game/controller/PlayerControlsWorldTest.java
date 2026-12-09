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
package toniarts.openkeeper.game.controller;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.player.PlayerManufactureControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.player.PlayerStatsControl;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.listener.PlayerListener;
import toniarts.openkeeper.game.listener.PlayerResearchableEntityListener;
import toniarts.openkeeper.game.listener.PlayerSpellListener;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_ROOM;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_TERRAIN;

/**
 * The player controllers of the synthetic level: what they count, what they tell the listeners
 */
class PlayerControlsWorldTest {

    private WorldHarness w;
    private GameWorldController world;
    private IPlayerController player;
    private KeeperSpell spell;
    private Room treasury;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.fill(1, 1, 2, 1, TREASURY_TERRAIN, KEEPER);
        w.fill(5, 5, 5, 6, TREASURY_TERRAIN, KEEPER);
        w.keepers.get(KEEPER).setDungeonHeartLocation(new Point(1, 1));
        w.settings.put(toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType.MAXIMUM_MANA_THRESHOLD,
                toniarts.openkeeper.tools.convert.map.VariableFixtures.miscVariable(
                        toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType.MAXIMUM_MANA_THRESHOLD, 5000));
        spell = WorldFixtures.spell((short) 3, 100, 5f, (short) 7, KeeperSpell.CastRule.ANY_LAND, KeeperSpell.TargetRule.LAND);
        w.keeperSpells.add(spell);
        world = w.start();
        player = w.playerControllers.get(KEEPER);
        treasury = w.rooms.get(TREASURY_ROOM);
    }

    @Test
    void roomsAreCountedAndTheirSlabsSummed() {
        PlayerRoomControl rooms = player.getRoomControl();
        player.getRoomControl().setTypeAvailable(treasury, true, true);

        assertEquals(2, rooms.getTypeCount());
        assertEquals(2, rooms.getTypeCount(treasury));
        assertEquals(0, rooms.getTypeCount(w.rooms.get((short) 10)));
        assertEquals(4, rooms.getRoomSlabsCount());
        assertEquals(4, rooms.getRoomSlabsCount(treasury));
        assertEquals(0, rooms.getRoomSlabsCount(w.rooms.get((short) 10)));
        assertEquals(rooms.getRoomFurnitureCount((short) 0), rooms.getRoomFurnitureCount(TREASURY_ROOM), "All the rooms are treasuries");
        assertEquals(0, rooms.getRoomFurnitureCount((short) 10));
        assertEquals(2, rooms.getRoomControllers().get(treasury).size());
    }

    @Test
    void roomTypeAvailableWhenOwnedFollowsTheRoomsOfThePlayer() {
        Room workshop = w.rooms.get((short) 10);
        PlayerRoomControl rooms = player.getRoomControl();

        rooms.setTypeAvailableWhenOwned(workshop);
        assertNull(rooms.getTypes().get(workshop), "Not owned yet");

        w.keepers.get(KEEPER).setGold(1000);
        rooms.setTypeAvailableWhenOwned(treasury);
        assertNotNull(rooms.getTypes().get(treasury), "Owned");

        // Selling all of them takes the room type away
        w.sell(1, 1, 2, 1, KEEPER);
        w.sell(5, 5, 5, 6, KEEPER);
        assertNull(rooms.getTypes().get(treasury));
    }

    @Test
    void portalsCanBeClosed() {
        assertTrue(player.getRoomControl().isPortalsOpen(), "Open from the start");
        player.getRoomControl().setPortalsOpen(false);
        assertFalse(player.getRoomControl().isPortalsOpen());
    }

    @Test
    void statsRememberWhatTheKeeperHasDoneToWhichCreature() {
        PlayerStatsControl stats = player.getStatsControl();
        Creature knight = WorldFixtures.creature((short) 22);
        Creature imp = WorldFixtures.creature((short) 1);
        assertFalse(stats.hasSlapped());
        assertFalse(stats.hasPickedUp());
        assertFalse(stats.hasDropped());

        stats.creatureSlapped(knight);
        stats.creatureSlapped(knight);
        stats.creaturePickedUp(imp);
        stats.creatureDropped(knight);
        stats.payDay();
        stats.payDay();

        assertTrue(stats.hasSlapped());
        assertTrue(stats.hasSlapped(knight));
        assertFalse(stats.hasSlapped(imp));
        assertTrue(stats.hasPickedUp());
        assertTrue(stats.hasPickedUp(imp));
        assertFalse(stats.hasPickedUp(knight));
        assertTrue(stats.hasDropped());
        assertTrue(stats.hasDropped(knight));
        assertFalse(stats.hasDropped(imp));
        assertEquals(2, stats.getPayDays());
    }

    @Test
    void manufactureProgressStartsOverWhenAnItemIsFinished() {
        PlayerManufactureControl manufacture = player.getManufactureControl();

        assertFalse(manufacture.manufacture(30, 100));
        assertFalse(manufacture.manufacture(60, 100));
        assertEquals(90, manufacture.getProgress());
        manufacture.losePoints(100);
        assertEquals(0, manufacture.getProgress(), "Never below zero");
        assertFalse(manufacture.manufacture(99, 100));
        assertTrue(manufacture.manufacture(1, 100));
        assertEquals(0, manufacture.getProgress());
        assertNull(manufacture.getOrder());
        manufacture.setOrder(null);
    }

    @Test
    void goodAndNeutralPlayersHaveNoManaHandOrResearch() {
        IPlayerController hero = w.playerControllers.get(WorldHarness.HERO);

        assertNull(hero.getManaControl());
        assertNull(hero.getHandControl());
        assertNull(hero.getResearchControl());
        assertNull(hero.getManufactureControl());
        assertNotNull(hero.getGoldControl());
        assertNotNull(player.getHandControl());
        assertNotNull(player.getResearchControl());
        assertEquals(w.keepers.get(KEEPER), player.getKeeper());
    }

    @Test
    void listenersHearTheEventsOfAllTheControlsUntilTheyAreRemoved() {
        List<String> heard = new ArrayList<>();
        PlayerListener listener = (PlayerListener) Proxy.newProxyInstance(PlayerListener.class.getClassLoader(),
                new Class<?>[]{PlayerListener.class, PlayerResearchableEntityListener.class, PlayerSpellListener.class},
                (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return method.getName().equals("hashCode") ? System.identityHashCode(proxy) : method.getName().equals("equals") && proxy == args[0];
                    }
                    heard.add(method.getName());
                    return null;
                });
        player.addListener(listener);

        player.getGoldControl().addGold(100);
        player.getManaControl().updateMana(10, 0);
        player.getSpellControl().setTypeAvailable(spell, true, true);
        player.getRoomControl().setTypeAvailable(treasury, true, true);

        assertTrue(heard.contains("onGoldChange"), heard.toString());
        assertTrue(heard.contains("onManaChange"), heard.toString());
        assertTrue(heard.contains("onEntityAdded"), heard.toString());

        player.removeListener(listener);
        heard.clear();
        player.getGoldControl().addGold(100);
        player.getSpellControl().setTypeAvailable(spell, false, false);
        assertTrue(heard.isEmpty(), heard.toString());
    }

    @Test
    void researchResultsDiscoverAndRemoveTheTypesAndTellTheListeners() {
        toniarts.openkeeper.tools.convert.map.Door door = WorldFixtures.door((short) 2, 100, 400);
        player.getDoorControl().setTypeAvailable(door, true, false);
        List<String> heard = new ArrayList<>();
        player.getDoorControl().addListener(WorldHarness.proxy(toniarts.openkeeper.game.listener.PlayerDoorListener.class, (method, args) -> {
            heard.add(method.getName());
            return WorldHarness.NOTHING;
        }));
        var entity = player.getDoorControl().getTypes().get(door);
        assertFalse(entity.isDiscovered());

        player.getDoorControl().onResearchResultsAdded(door);
        assertTrue(entity.isDiscovered());
        player.getDoorControl().onResearchResultsRemoved(door);
        assertFalse(entity.isDiscovered());

        assertEquals(List.of("onEntityAdded", "onEntityRemoved"), heard);
    }

    @Test
    void researchListenersCanBeAddedAndRemoved() {
        List<String> heard = new ArrayList<>();
        PlayerResearchableEntityListener listener = WorldHarness.proxy(PlayerResearchableEntityListener.class, (method, args) -> {
            heard.add(method.getName());
            return WorldHarness.NOTHING;
        });
        player.getResearchControl().addListener(listener);
        player.getResearchControl().removeListener(listener);
        assertTrue(heard.isEmpty());
    }
}
