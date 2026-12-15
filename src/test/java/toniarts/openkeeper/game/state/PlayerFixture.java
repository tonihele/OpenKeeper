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

import com.jme3.app.state.AppStateManager;
import de.lessvoid.nifty.Nifty;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.controller.PlayerController;
import toniarts.openkeeper.game.controller.WorldLevels;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.lobby.ClientInfo;
import toniarts.openkeeper.game.state.session.LocalGameSession;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperDefeatFixtures;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.view.map.MapRoomContainer;

/**
 * The client side of a local game on the synthetic level, on a headless
 * application: the game client state with its loading screen, the player
 * state and the real HUD XML with its screen controller. The 3D view of the
 * game (the map, the entities, the camera) is not loaded, it needs the game
 * files and a renderer.
 */
public final class PlayerFixture implements AutoCloseable {

    public static final short KEEPER = Player.KEEPER1_ID;
    public static final short RIVAL = Player.KEEPER2_ID;

    public final HeadlessApp headless;
    public final AppStateManager stateManager;
    final Nifty nifty;
    public final LocalGameSession session = new LocalGameSession();
    final GameLevel gameLevel = KeeperDefeatFixtures.level();
    public final IKwdFile level;
    public final Keeper keeper = new Keeper(false, KEEPER);
    final Keeper rival = new Keeper(true, RIVAL);
    public final GameClientState client;
    public final PlayerState player;
    final PlayerScreenController screen;
    final MainMenuState menu;

    /**
     * Level data the tests add to the synthetic level, by the name of the
     * method of the level (and its first argument, if any, e.g.
     * {@code getKeeperSpellById3})
     */
    public final Map<String, Object> levelData = new java.util.HashMap<>();

    public PlayerFixture() throws Exception {
        headless = new HeadlessApp().withPlaceholderTextures().withCameraSweeps();
        stateManager = headless.app().getStateManager();
        nifty = headless.nifty();
        try (InputStream in = PlayerFixture.class.getResourceAsStream("/Interface/GameHUD.xml")) {
            HeadlessApp.set(headless.app(), "gameUiXml", in.readAllBytes());
        }
        HeadlessApp.set(gameLevel, "name", "World");
        HeadlessApp.set(gameLevel, "textTableId", GameLevel.TextTable.LEVEL_1);
        IKwdFile synthetic = WorldLevels.level(gameLevel);
        level = (IKwdFile) java.lang.reflect.Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> {
                    String key = method.getName() + (args != null && args.length == 1 ? String.valueOf(args[0]) : "");
                    if (levelData.containsKey(key)) {
                        return levelData.get(key);
                    }
                    if (levelData.containsKey(method.getName())) {
                        return levelData.get(method.getName());
                    }
                    if (method.getName().equals("equals") && args != null && args.length == 1) {
                        return proxy == args[0];
                    }
                    if (method.getName().equals("hashCode") && args == null) {
                        return System.identityHashCode(proxy);
                    }
                    try {
                        method.setAccessible(true);
                        return method.invoke(synthetic, args);
                    } catch (java.lang.reflect.InvocationTargetException ex) {
                        throw ex.getCause();
                    }
                });

        ClientInfo me = new ClientInfo(0, null, 0);
        me.setName("Me");
        me.setKeeper(keeper);
        me.setReady(true);
        ClientInfo computer = new ClientInfo(0, null, 1);
        computer.setKeeper(rival);
        computer.setReady(true);
        client = new GameClientState(level, KEEPER, List.of(me, computer), session, headless.app(), null);

        // The game data as the client would get it from the server
        players().put(KEEPER, keeper);
        players().put(RIVAL, rival);
        keeper.setPlayer(level.getPlayer(KEEPER));
        rival.setPlayer(level.getPlayer(RIVAL));
        controllers().put(KEEPER, new PlayerController(level, keeper, level.getImp(), session.getEntityData(), level.getVariables()));

        // Of the map view, only the rooms of the players are here
        MapView mapView = allocate(MapView.class);
        HeadlessApp.set(toniarts.openkeeper.view.PlayerMapViewState.class, mapView, "mapRoomContainer",
                new MapRoomContainer(session.getEntityData(), level));
        HeadlessApp.set(client, "playerMapViewState", mapView);

        // The main menu, its empty screen is used in the game too
        menu = new MainMenuState(false, headless.app().getAssetManager(), headless.app());
        nifty.addXml("Interface/MainMenu.xml");

        player = new PlayerState(KEEPER, level, session.getEntityData(), false, headless.app(), null);
        HeadlessApp.set(client, "playerState", player);
        screen = player.getScreen();
        stateManager.attach(client);
        stateManager.attach(player);
        stateManager.update(0);
    }

    /**
     * The map view of the game, only made (without its constructor that
     * loads the map) to give the information about the rooms
     */
    static final class MapView extends toniarts.openkeeper.view.PlayerMapViewState {

        private MapView() {
            super(null, null, null, null, null, (short) 0, false, null, null);
        }

        @Override
        protected void updateProgress(float progress) {
            // Not loaded
        }

        @Override
        public void markPendingTaggedTiles(java.util.List<toniarts.openkeeper.utils.Point> points, boolean tagged) {
            // No fog of war to show them in
        }

        @Override
        public void setPossessedCreature(com.simsilica.es.EntityId entityId) {
            // No fog of war to follow it in
        }

        @Override
        public void setCeilingVisible(boolean visible) {
            // No map is drawn
        }
    }

    public static <T> T allocate(Class<T> type) throws ReflectiveOperationException {
        java.lang.reflect.Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Object unsafe = field.get(null);
        return type.cast(unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, type));
    }

    @SuppressWarnings("unchecked")
    Map<Short, Keeper> players() throws ReflectiveOperationException {
        return (Map<Short, Keeper>) HeadlessApp.get(client, "players");
    }

    @SuppressWarnings("unchecked")
    Map<Short, Object> controllers() throws ReflectiveOperationException {
        return (Map<Short, Object>) HeadlessApp.get(client, "playerControllers");
    }

    /**
     * Shows the HUD of the game, as the player state does when the game
     * starts. The states of the 3D view that it attaches are taken away.
     */
    public void showHud() throws ReflectiveOperationException {
        player.setEnabled(true);

        // The camera, the interaction, the possession, the console and the messages of the game view
        java.util.List<?> viewStates = (java.util.List<?>) HeadlessApp.get(player, "appStates");
        for (Object state : viewStates) {
            stateManager.detach((com.jme3.app.state.AppState) state);
        }
        viewStates.clear();
        update();
    }

    /**
     * One frame of the HUD: Nifty, the queued tasks and the screen update
     */
    public void update() {
        headless.update();
        screen.update(1f);
        headless.update();
    }

    String currentScreen() {
        return nifty.getCurrentScreen() == null ? null : nifty.getCurrentScreen().getScreenId();
    }

    @Override
    public void close() throws IOException {
        try {
            client.detach();
        } catch (RuntimeException ex) {
            // The test may have taken it down already
        }
        headless.close();
    }
}
