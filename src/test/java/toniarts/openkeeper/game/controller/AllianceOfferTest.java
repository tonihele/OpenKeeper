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

import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.AllianceOffer;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperDefeatFixtures;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A keeper offers an alliance, the other keeper accepts it and either can
 * leave it (DKII.EXE 0x513EE0, 0x513FF0, 0x513F60)
 */
class AllianceOfferTest {

    private static final short OFFERER_ID = 3;
    private static final short ACCEPTOR_ID = 4;
    private static final short BYSTANDER_ID = 5;

    private final Map<Short, Keeper> keepers = new TreeMap<>();
    private final DefaultEntityData entityData = new DefaultEntityData();
    private final List<List<Object>> events = new ArrayList<>();
    private final GameController game = game();

    @Test
    void anOfferIsToldToTheOtherKeeperAndAlliesNobodyYet() {
        game.offerAlliance(OFFERER_ID, ACCEPTOR_ID, true);

        assertEquals(1, offers().size());
        assertEquals(OFFERER_ID, offers().get(0).offererId);
        assertEquals(ACCEPTOR_ID, offers().get(0).targetId);
        assertEquals(List.of(List.of(GameEventType.ALLIANCE_OFFERED, (int) OFFERER_ID, 0, ACCEPTOR_ID)), events);
        assertFalse(keepers.get(OFFERER_ID).isAlly(ACCEPTOR_ID));
        assertFalse(keepers.get(ACCEPTOR_ID).isAlly(OFFERER_ID));
    }

    @Test
    void acceptingAlliesBothWaysClearsTheOffersAndTellsEveryKeeper() {
        game.offerAlliance(OFFERER_ID, ACCEPTOR_ID, true);
        game.offerAlliance(ACCEPTOR_ID, OFFERER_ID, true);
        events.clear();

        game.acceptAlliance(ACCEPTOR_ID, OFFERER_ID);

        assertTrue(keepers.get(OFFERER_ID).isAlly(ACCEPTOR_ID));
        assertTrue(keepers.get(ACCEPTOR_ID).isAlly(OFFERER_ID));
        assertFalse(keepers.get(BYSTANDER_ID).isAlly(OFFERER_ID));
        assertTrue(offers().isEmpty());
        assertEquals(List.of(
                List.of(GameEventType.ALLIANCE_FORMED, (int) ACCEPTOR_ID, (int) OFFERER_ID, OFFERER_ID),
                List.of(GameEventType.ALLIANCE_FORMED, (int) ACCEPTOR_ID, (int) OFFERER_ID, ACCEPTOR_ID),
                List.of(GameEventType.ALLIANCE_FORMED, (int) ACCEPTOR_ID, (int) OFFERER_ID, BYSTANDER_ID)), events);
    }

    @Test
    void acceptingWithoutAnOfferDoesNothing() {
        game.offerAlliance(OFFERER_ID, ACCEPTOR_ID, true);
        game.offerAlliance(OFFERER_ID, ACCEPTOR_ID, false);
        events.clear();

        game.acceptAlliance(ACCEPTOR_ID, OFFERER_ID);

        assertTrue(offers().isEmpty());
        assertTrue(events.isEmpty());
        assertFalse(keepers.get(OFFERER_ID).isAlly(ACCEPTOR_ID));
        assertFalse(keepers.get(ACCEPTOR_ID).isAlly(OFFERER_ID));
    }

    @Test
    void leavingEndsTheAllianceBothWaysAndTellsTheTwoKeepers() {
        game.offerAlliance(OFFERER_ID, ACCEPTOR_ID, true);
        game.acceptAlliance(ACCEPTOR_ID, OFFERER_ID);
        events.clear();

        game.leaveAlliance(OFFERER_ID, ACCEPTOR_ID);

        assertFalse(keepers.get(OFFERER_ID).isAlly(ACCEPTOR_ID));
        assertFalse(keepers.get(ACCEPTOR_ID).isAlly(OFFERER_ID));
        assertEquals(List.of(
                List.of(GameEventType.ALLIANCE_BROKEN, (int) OFFERER_ID, (int) ACCEPTOR_ID, OFFERER_ID),
                List.of(GameEventType.ALLIANCE_BROKEN, (int) OFFERER_ID, (int) ACCEPTOR_ID, ACCEPTOR_ID)), events);
    }

    private List<AllianceOffer> offers() {
        return entityData.findEntities(null, AllianceOffer.class).stream()
                .map(id -> entityData.getComponent(id, AllianceOffer.class)).toList();
    }

    /**
     * A one tile map with the heroes, the neutral player and three keepers
     */
    private GameController game() {
        Map<Short, Player> players = new TreeMap<>();
        for (short id = Player.GOOD_PLAYER_ID; id <= BYSTANDER_ID; id++) {
            keepers.put(id, new Keeper(false, id));
            players.put(id, new Player());
        }
        GameMap map = new GameMap(1, 1);
        map.getTiles()[0][0] = new Tile();
        Terrain path = TerrainFixtures.terrain((short) 0, TerrainFixtures.flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, (short) 0);
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                path;
            case "getPlayer" ->
                new Player();
            case "getGameLevel" ->
                KeeperDefeatFixtures.level();
            case "getPlayers" ->
                players;
            case "getPlayerAlliances" ->
                Set.of();
            case "getImp" ->
                null;
            default ->
                List.of();
        });
        return new GameController(kwdFile, List.copyOf(keepers.values()), false, entityData, Map.of(
                MiscType.MAXIMUM_MANA_THRESHOLD, VariableFixtures.miscVariable(MiscType.MAXIMUM_MANA_THRESHOLD, 0),
                MiscType.MAXIMUM_MANA_GAIN_PER_SECOND, VariableFixtures.miscVariable(MiscType.MAXIMUM_MANA_GAIN_PER_SECOND, 0),
                MiscType.MAX_NUMBER_OF_THINGS_IN_HAND, VariableFixtures.miscVariable(MiscType.MAX_NUMBER_OF_THINGS_IN_HAND, 0)),
                proxy(PlayerService.class, (name, args) -> name.equals("sendEvent")
                ? events.add(List.of(args[0], args[2], args[4], args[7])) : null));
    }

    @FunctionalInterface
    private interface Handler {

        Object handle(String name, Object[] args);
    }

    private static <T> T proxy(Class<T> type, Handler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.handle(method.getName(), args)));
    }
}
