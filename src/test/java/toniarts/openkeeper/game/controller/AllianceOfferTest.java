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
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.AllianceOffer;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A keeper offers an alliance, the other keeper accepts it and either can
 * break it (DKII.EXE 0x513EE0, 0x513FF0, 0x513F60)
 */
class AllianceOfferTest {

    private static final short OFFERER_ID = 3;
    private static final short ACCEPTOR_ID = 4;
    private static final short BYSTANDER_ID = 5;

    private final Map<Short, Keeper> keepers = new TreeMap<>();
    private final DefaultEntityData entityData = new DefaultEntityData();
    private final List<List<Object>> events = new ArrayList<>();
    private final GameWorldController world = world();

    @Test
    void anOfferIsToldToTheOtherKeeperAndAlliesNobodyYet() {
        world.offerAlliance(OFFERER_ID, ACCEPTOR_ID, true);

        assertEquals(1, offers().size());
        assertEquals(OFFERER_ID, offers().get(0).offererId);
        assertEquals(ACCEPTOR_ID, offers().get(0).targetId);
        assertEquals(List.of(List.of(GameEventType.ALLIANCE_OFFERED, (int) OFFERER_ID, ACCEPTOR_ID)), events);
        assertFalse(keepers.get(OFFERER_ID).isAlly(ACCEPTOR_ID));
        assertFalse(keepers.get(ACCEPTOR_ID).isAlly(OFFERER_ID));
    }

    @Test
    void acceptingAlliesBothWaysClearsTheOffersAndTellsEveryKeeper() {
        world.offerAlliance(OFFERER_ID, ACCEPTOR_ID, true);
        world.offerAlliance(ACCEPTOR_ID, OFFERER_ID, true);
        events.clear();

        world.acceptAlliance(ACCEPTOR_ID, OFFERER_ID);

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
        world.offerAlliance(OFFERER_ID, ACCEPTOR_ID, true);
        world.offerAlliance(OFFERER_ID, ACCEPTOR_ID, false);
        events.clear();

        world.acceptAlliance(ACCEPTOR_ID, OFFERER_ID);

        assertTrue(offers().isEmpty());
        assertTrue(events.isEmpty());
        assertFalse(keepers.get(OFFERER_ID).isAlly(ACCEPTOR_ID));
        assertFalse(keepers.get(ACCEPTOR_ID).isAlly(OFFERER_ID));
    }

    @Test
    void breakingEndsTheAllianceBothWaysAndTellsTheTwoKeepers() {
        world.offerAlliance(OFFERER_ID, ACCEPTOR_ID, true);
        world.acceptAlliance(ACCEPTOR_ID, OFFERER_ID);
        events.clear();

        world.breakAlliance(OFFERER_ID, ACCEPTOR_ID);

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
    private GameWorldController world() {
        for (short id = Player.GOOD_PLAYER_ID; id <= BYSTANDER_ID; id++) {
            keepers.put(id, new Keeper(false, id));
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
            case "getThings", "getPlayers" ->
                List.of();
            default ->
                null;
        });
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" ->
                kwdFile;
            case "getPlayers" ->
                keepers;
            default ->
                null;
        });
        IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (name, args) -> List.of());
        Map<Short, IPlayerController> playerControllers = new TreeMap<>();
        for (short id : keepers.keySet()) {
            playerControllers.put(id, proxy(IPlayerController.class, (name, args) -> null));
        }
        GameWorldController gameWorld = new GameWorldController(
                proxy(IGameController.class, (name, args) -> name.equals("getEntityLookupService") ? lookup : null),
                levelInfo, entityData, Map.of(), playerControllers, null,
                proxy(GameEventService.class, (name, args) -> events.add(List.of(args))));
        gameWorld.setEntityPositionLookup(lookup);
        events.clear();
        return gameWorld;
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
