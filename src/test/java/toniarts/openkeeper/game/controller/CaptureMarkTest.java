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

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CaptureMark;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Slapped;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.tools.convert.map.CreatureGoldFixtures;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A keeper with a Prison marks a creature it can't slap for its workers to
 * capture first (DKII.EXE 0x408EE0, 0x513DC0)
 */
class CaptureMarkTest {

    private static final short KEEPER_ID = Player.KEEPER1_ID;
    private static final short ENEMY_ID = Player.KEEPER2_ID;

    private final Room prison = RoomFixtures.room((short) 11, 0);
    private final IRoomController prisonController = proxy(IRoomController.class, Map.of("getRoom", prison, "isDungeonHeart", false));
    private final PlayerRoomControl rooms = new PlayerRoomControl(new Keeper(false, KEEPER_ID), List.of());
    private final PlayerRoomControl enemyRooms = new PlayerRoomControl(new Keeper(false, ENEMY_ID), List.of());
    private final EntityData entityData = new DefaultEntityData();
    private final GameWorldController world = world();

    @Test
    void secondClickTakesTheMarkOff() {
        rooms.onBuild(prisonController);
        EntityId enemy = creature(ENEMY_ID, ENEMY_ID);

        world.interact(enemy, KEEPER_ID);
        assertEquals(1 << KEEPER_ID, marks(enemy));

        world.interact(enemy, KEEPER_ID);
        assertEquals(0, marks(enemy));
        assertNull(entityData.getComponent(enemy, Slapped.class));
    }

    @Test
    void markIsNeitherSetNorTakenOffWithoutAPrison() {
        EntityId enemy = creature(ENEMY_ID, ENEMY_ID);
        world.interact(enemy, KEEPER_ID);
        assertNull(entityData.getComponent(enemy, CaptureMark.class));

        rooms.onBuild(prisonController);
        world.interact(enemy, KEEPER_ID);
        rooms.onSold(prisonController);
        world.interact(enemy, KEEPER_ID);
        assertEquals(1 << KEEPER_ID, marks(enemy));
    }

    @Test
    void eachKeeperHasItsOwnMark() {
        rooms.onBuild(prisonController);
        enemyRooms.onBuild(prisonController);
        EntityId hero = creature(Player.GOOD_PLAYER_ID, Player.GOOD_PLAYER_ID);

        world.interact(hero, KEEPER_ID);
        world.interact(hero, ENEMY_ID);
        assertEquals(1 << KEEPER_ID | 1 << ENEMY_ID, marks(hero));

        world.interact(hero, KEEPER_ID);
        assertEquals(1 << ENEMY_ID, marks(hero));
    }

    @Test
    void knockedOutEnemyIsMarkedToo() {
        rooms.onBuild(prisonController);
        EntityId enemy = creature(ENEMY_ID, ENEMY_ID);
        entityData.setComponent(enemy, new Unconscious());

        world.interact(enemy, KEEPER_ID);

        assertEquals(1 << KEEPER_ID, marks(enemy));
    }

    @Test
    void creatureThatCanBeSlappedIsNotMarked() {
        rooms.onBuild(prisonController);
        EntityId own = creature(KEEPER_ID, KEEPER_ID);
        EntityId prisoner = creature(ENEMY_ID, KEEPER_ID);
        entityData.setComponent(prisoner, new CreatureImprisoned());

        for (EntityId creature : List.of(own, prisoner)) {
            world.interact(creature, KEEPER_ID);

            assertNotNull(entityData.getComponent(creature, Slapped.class));
            assertNull(entityData.getComponent(creature, CaptureMark.class));
        }
    }

    @Test
    void tortureVictimAndCorpseAreNotMarked() {
        rooms.onBuild(prisonController);
        EntityId victim = creature(ENEMY_ID, KEEPER_ID);
        EntityId corpse = creature(ENEMY_ID, ENEMY_ID);
        entityData.removeComponent(corpse, Health.class);

        world.interact(victim, KEEPER_ID);
        world.interact(corpse, KEEPER_ID);

        assertNull(entityData.getComponent(victim, CaptureMark.class));
        assertNull(entityData.getComponent(corpse, CaptureMark.class));
    }

    private int marks(EntityId creature) {
        return entityData.getComponent(creature, CaptureMark.class).players;
    }

    private EntityId creature(short ownerId, short controlId) {
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new CreatureComponent(), new Owner(ownerId, controlId), new Health(500, 500),
                new Interaction(true, true, true, false, false));
        return creature;
    }

    private GameWorldController world() {
        IKwdFile kwdFile = proxy(IKwdFile.class, Map.of("getMap", new GameMap(0, 0), "getThings", List.of(), "getPlayers", List.of(),
                "getRoomById", prison, "getCreature", CreatureGoldFixtures.goldCreature((short) 1, 0, (short) 0)));
        return new GameWorldController(proxy(IGameController.class, Map.of()),
                proxy(ILevelInfo.class, Map.of("getLevelData", kwdFile, "getPlayers", Map.of())), entityData, Map.of(),
                Map.of(KEEPER_ID, proxy(IPlayerController.class, Map.of("getRoomControl", rooms)),
                        ENEMY_ID, proxy(IPlayerController.class, Map.of("getRoomControl", enemyRooms))),
                () -> 0.0, proxy(GameEventService.class, Map.of()));
    }

    private static <T> T proxy(Class<T> type, Map<String, Object> results) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> switch (method.getName()) {
            case "hashCode" ->
                System.identityHashCode(proxy);
            case "equals" ->
                proxy == args[0];
            default ->
                results.get(method.getName());
        }));
    }

}
