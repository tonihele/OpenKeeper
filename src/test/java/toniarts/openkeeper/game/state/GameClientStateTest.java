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
package toniarts.openkeeper.game.state;

import com.jme3.app.LegacyApplication;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.renderer.Camera;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.component.KeeperComponent;
import toniarts.openkeeper.game.component.PlayerMana;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.lobby.ClientInfo;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.view.ClientEntityData;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * The client starts a level and reads the players' mana on the entity data the
 * client really gets, the one that refuses look-ups and changes
 */
class GameClientStateTest {

    private static final short OTHER_PLAYER_ID = Player.KEEPER1_ID + 1;

    private final EntityData server = new DefaultEntityData();
    private final Keeper keeper = new Keeper(false, Player.KEEPER1_ID);
    private final Keeper otherKeeper = new Keeper(true, OTHER_PLAYER_ID);
    private final Keeper goodPlayer = new Keeper(true, Player.GOOD_PLAYER_ID);
    private EntityId otherPlayerEntity;
    private Main app;
    private GameClientState client;

    @BeforeEach
    void startLevel() throws Exception {
        createPlayerEntity(Player.KEEPER1_ID, new PlayerMana(100, 1000, 30, 10));
        otherPlayerEntity = createPlayerEntity(OTHER_PLAYER_ID, new PlayerMana(500, 2000, 0, 0));
        server.setComponent(server.createEntity(), new KeeperComponent(Player.GOOD_PLAYER_ID));

        var constructor = Main.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        app = constructor.newInstance();
        set(app, "cam", new Camera(800, 600));
        set(app, "inputManager", new InputManager(stub(MouseInput.class, Map.of()),
                stub(KeyInput.class, Map.of("getInputTimeNanos", 0L)), null, null));
        ClientInfo player = new ClientInfo(0, null, 0);
        player.setKeeper(keeper);
        client = new GameClientState(stub(IKwdFile.class, Map.of()), Player.KEEPER1_ID, List.of(player),
                stub(GameSessionClientService.class, Map.of("getEntityData", new ClientEntityData(server))), app, null);
        client.setupPlayers(List.of(keeper, otherKeeper, goodPlayer));
    }

    @AfterEach
    void close() {
        server.close();
    }

    @Test
    void theKeepersOfTheLevelAreThere() {
        assertSame(keeper, client.getPlayer());
        assertSame(otherKeeper, client.getPlayer(OTHER_PLAYER_ID));
    }

    @Test
    void theManaOfEveryPlayerIsRead() {
        PlayerMana mana = client.getPlayerMana(Player.KEEPER1_ID);

        assertEquals(100, mana.mana);
        assertEquals(1000, mana.maxMana);
        assertEquals(30, mana.manaGain);
        assertEquals(10, mana.manaLoose);
        assertEquals(500, client.getPlayerMana(OTHER_PLAYER_ID).mana);
    }

    @Test
    void aPlayerWithoutManaReadsZero() {
        assertEquals(0, client.getPlayerMana(Player.GOOD_PLAYER_ID).mana);
    }

    @Test
    void theManaFollowsTheServer() {
        server.setComponent(otherPlayerEntity, new PlayerMana(620, 2000, 120, 0));
        client.update(0.1f);

        assertEquals(620, client.getPlayerMana(OTHER_PLAYER_ID).mana);
        assertEquals(100, client.getPlayerMana(Player.KEEPER1_ID).mana);
    }

    @Test
    void leavingTheLevelLetsGoOfTheMana() {
        client.initialize(app.getStateManager(), app);
        client.cleanup();
        server.setComponent(otherPlayerEntity, new PlayerMana(620, 2000, 120, 0));
        client.update(0.1f);

        assertEquals(0, client.getPlayerMana(OTHER_PLAYER_ID).mana);
    }

    private EntityId createPlayerEntity(short playerId, PlayerMana mana) {
        EntityId entityId = server.createEntity();
        server.setComponents(entityId, new KeeperComponent(playerId), mana);
        return entityId;
    }

    private static void set(Main app, String name, Object value) throws ReflectiveOperationException {
        var field = LegacyApplication.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(app, value);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, Map<String, Object> results) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> results.get(method.getName()));
    }

}
