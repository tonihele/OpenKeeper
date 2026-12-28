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
package toniarts.openkeeper.mcp;

import com.jme3.app.Application;
import com.jme3.app.state.BaseAppState;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import com.jme3.math.Vector3f;
import com.jme3.scene.Spatial;
import toniarts.openkeeper.game.state.PlayerState;
import toniarts.openkeeper.view.PlayerCamera;
import toniarts.openkeeper.view.PlayerCameraState;
import toniarts.openkeeper.view.PlayerEntityViewState;
import toniarts.openkeeper.view.PossessionCameraState;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import toniarts.openkeeper.game.controller.EventLog;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.state.GameClientState;
import toniarts.openkeeper.game.state.GameServerState;
import toniarts.openkeeper.game.state.loop.GameLoopManager;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.game.state.session.GameSessionListener;
import toniarts.openkeeper.tools.convert.AssetsConverter;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.utils.Point;
import com.simsilica.es.EntityId;

/**
 * The MCP bridge into the running GUI game: the read tools, and the keeper's actions through the game's own click path. The game starts it with {@code -mcp <port>} (see
 * {@code Main}), it is loaded by name, so the game has no dependency on this source set.
 * <p>
 * It listens on localhost only and serves the tools of {@link LevelReadTools} and {@link LevelActionTools} over the MCP stdio framing (one
 * JSON-RPC message a line) on every connection, one connection at a time. {@link BridgeProxy} connects Claude
 * Code's stdio to it. While no game is loaded, the tools say so.
 * <p>
 * The state finds the game on the render thread ({@link #update}), but never reads it there: the tools run on the
 * connection thread and read through {@link GameLoopManager#readConsistent}.
 */
public class McpBridgeState extends BaseAppState {

    private static final Logger LOGGER = Logger.getLogger(McpBridgeState.class.getName());
    /**
     * The keeper of the local game, like in the headless server. This is the player of the {@code LocalGameSession}
     * (its private {@code PLAYER_ID}, which every click of the session carries, also those of the actions of the
     * bridge), so the bridge does not read it from the client: a session of another player would need the session
     * to say who it is, and the tools ({@code LevelWorld#KEEPER}) are written for this one keeper
     */
    static final short KEEPER = toniarts.openkeeper.tools.convert.map.Player.KEEPER1_ID;

    private final int port;
    private volatile RunningGameSource source;
    private GameLoopManager loop;
    private GameSessionClientService session;
    private GameSessionListener listener;
    private ServerSocket server;
    private Thread acceptor;
    private volatile ClientCamera camera;
    private volatile ClientPause pause;

    /**
     * @param port the port to listen on, on localhost
     */
    public McpBridgeState(int port) {
        this.port = port;
    }

    @Override
    protected void initialize(Application app) {
        try {
            server = new ServerSocket(port, 1, InetAddress.getLoopbackAddress());
        } catch (IOException e) {
            LOGGER.log(Level.SEVERE, "The MCP bridge can't listen on localhost:" + port, e);
            return;
        }
        camera = new ClientCamera(task -> app.enqueue(task), new GameView());
        // The viewer sees what the agent does, without calls of the agent
        camera.auto(true);
        pause = new ClientPause(task -> app.enqueue(task), this::playerPause, () -> {
            GameLoopManager current = loop;
            return current != null && current.isPaused();
        });
        acceptor = new Thread(this::accept, "MCP bridge");
        acceptor.setDaemon(true);
        acceptor.start();
        LOGGER.log(Level.INFO, "The MCP bridge listens on localhost:{0}", String.valueOf(port));
    }

    @Override
    protected void cleanup(Application app) {
        detach();
        try {
            if (server != null) {
                server.close();
            }
        } catch (IOException e) {
            LOGGER.log(Level.FINE, "Closing the bridge", e);
        }
    }

    @Override
    protected void onEnable() {
    }

    @Override
    protected void onDisable() {
    }

    // ---------------------------------------------------------------- the game
    @Override
    public void update(float tpf) {
        ClientCamera cam = camera;
        if (cam != null) {
            cam.update();
        }
        GameServerState gameServer = getStateManager().getState(GameServerState.class);
        GameClientState client = getStateManager().getState(GameClientState.class);
        PlayerState player = getStateManager().getState(PlayerState.class);
        if (player != null) {
            // After a win the game stays up for this bridge to deliver the result
            player.mcpBridgeAttached();
        }
        GameLoopManager current = gameServer == null ? null : gameServer.getGameLoop();
        if (current == null || client == null) {
            follow(null, null);
        } else {
            follow(current, client.getGameClientService());
        }
    }

    /**
     * Reads the game that is running now
     *
     * @param current the loops of the game, {@code null} while there is none (not loaded yet, or ended)
     * @param gameSession the session of the client of that game, to listen to it
     */
    void follow(GameLoopManager current, GameSessionClientService gameSession) {
        if (current == null) {
            detach();
        } else if (current != loop) {
            detach();
            attach(current, gameSession);
        }
    }

    /** The port the bridge listens on, differs from the one asked for when that was 0 */
    int port() {
        return server.getLocalPort();
    }

    private void attach(GameLoopManager gameLoop, GameSessionClientService gameSession) {
        IKwdFile level = gameLoop.getGameController().getLevelInfo().getLevelData();
        Path folder = Paths.get(AssetsConverter.getAssetsFolder()).resolve("Interface").resolve("Texts");
        EventLog log = RunningGameSource.newLog(gameLoop, EventLog.Texts.load(folder, level.getGameLevel().getName().toUpperCase(Locale.ROOT)));
        listener = listener(log);
        session = gameSession;
        session.addGameSessionListener(listener);
        loop = gameLoop;
        RunningGameSource running = new RunningGameSource(gameLoop, log, gameSession, camera, pause);
        running.onResultDelivered(this::resultDelivered);
        source = running;
        LOGGER.log(Level.INFO, "The MCP bridge reads the game {0}", level.getGameLevel().getName());
    }

    private void detach() {
        if (session != null && listener != null) {
            session.removeGameSessionListener(listener);
        }
        session = null;
        listener = null;
        loop = null;
        source = null;
    }

    /** What the game tells its player goes to the log, the listener does nothing else */
    static GameSessionListener listener(EventLog log) {
        return (GameSessionListener) Proxy.newProxyInstance(GameSessionListener.class.getClassLoader(),
                new Class<?>[]{GameSessionListener.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "hashCode" -> {
                            return System.identityHashCode(proxy);
                        }
                        case "equals" -> {
                            return proxy == args[0];
                        }
                        case "toString" -> {
                            return "MCP bridge listener";
                        }
                        case "onShowMessage" -> log.message((Integer) args[0], KEEPER);
                        case "onPlaySpeech" -> log.speech((Integer) args[0], Boolean.TRUE.equals(args[1]));
                        case "onGameEnded" -> log.end(Boolean.TRUE.equals(args[0]), KEEPER);
                        case "onTileFlash" -> log.flash(castList(args[0]), Boolean.TRUE.equals(args[1]), args[2]);
                        case "onFlashButton" -> log.flashButton((TriggerAction.MakeType) args[0], (Short) args[1],
                                (TriggerAction.ButtonType) args[2], Boolean.TRUE.equals(args[3]), (Integer) args[4]);
                        case "onSetWidescreen" -> log.widescreen(Boolean.TRUE.equals(args[0]));
                        case "onEvent" -> log.logSounds(new GameEvent((GameEventType) args[0], (GameEvent.ThingFlag) args[1], (Integer) args[2],
                                (GameEvent.ThingFlag) args[3], (Integer) args[4], (EntityId) args[5], (Point) args[6]), KEEPER);
                        default -> {
                            // The rest is of no use without a screen
                        }
                    }
                    return null;
                });
    }

    @SuppressWarnings("unchecked")
    private static List<Point> castList(Object points) {
        return (List<Point>) points;
    }

    /**
     * A client has been given the ended result: the game may exit now, it has waited for this
     */
    private void resultDelivered() {
        PlayerState player = getStateManager().getState(PlayerState.class);
        if (player != null) {
            player.mcpResultRead();
        }
    }

    /** The pause menu of the player: its own pause, on the render thread */
    private void playerPause(boolean paused) {
        PlayerState player = getStateManager().getState(PlayerState.class);
        if (player == null) {
            throw new IllegalStateException("the player is not there yet: the level has not started to show");
        }
        player.setPaused(paused);
    }

    /** The camera and the scene of the client, read and moved on the render thread */
    private final class GameView implements ClientCamera.View {

        @Override
        public ClientCamera.Reading read() {
            PlayerCameraState cameraState = getStateManager().getState(PlayerCameraState.class);
            if (cameraState == null || cameraState.getCamera() == null) {
                return null;
            }
            PlayerCamera playerCamera = cameraState.getCamera();
            return new ClientCamera.Reading(playerCamera.getLookAt(), playerCamera.getHeight(), playerCamera.getMode().name(),
                    cameraState.isCutscene());
        }

        @Override
        public void lookAt(Vector3f position) {
            PlayerCameraState cameraState = getStateManager().getState(PlayerCameraState.class);
            if (cameraState != null) {
                cameraState.setCameraLookAt(position);
            }
        }

        @Override
        public void zoom(int steps) {
            PlayerCameraState cameraState = getStateManager().getState(PlayerCameraState.class);
            if (cameraState != null && cameraState.getCamera() != null && !cameraState.isCutscene()) {
                cameraState.getCamera().zoomSteps(steps);
            }
        }

        @Override
        public void height(float height) {
            PlayerCameraState cameraState = getStateManager().getState(PlayerCameraState.class);
            if (cameraState != null && cameraState.getCamera() != null && !cameraState.isCutscene()) {
                cameraState.getCamera().zoomToHeight(height);
            }
        }

        @Override
        public void view(String name) {
            PlayerCameraState cameraState = getStateManager().getState(PlayerCameraState.class);
            if (cameraState != null) {
                cameraState.switchView(toniarts.openkeeper.tools.convert.map.Thing.Camera.CameraMode.valueOf(name));
            }
        }

        @Override
        public void glideTo(Vector3f position) {
            PlayerCameraState cameraState = getStateManager().getState(PlayerCameraState.class);
            if (cameraState != null) {
                cameraState.zoomToPoint(position);
            }
        }

        /** In the middle 60 % of the screen */
        @Override
        public boolean inView(Vector3f position) {
            PlayerCameraState cameraState = getStateManager().getState(PlayerCameraState.class);
            if (cameraState == null || cameraState.getCamera() == null) {
                return false;
            }
            com.jme3.renderer.Camera screen = cameraState.getCamera().getCamera();
            Vector3f at = screen.getScreenCoordinates(position);
            return at.z < 1 && at.x > screen.getWidth() * 0.2f && at.x < screen.getWidth() * 0.8f
                    && at.y > screen.getHeight() * 0.2f && at.y < screen.getHeight() * 0.8f;
        }

        @Override
        public boolean busy() {
            PlayerCameraState cameraState = getStateManager().getState(PlayerCameraState.class);
            PossessionCameraState possession = getStateManager().getState(PossessionCameraState.class);
            return cameraState == null || !cameraState.isEnabled() || (possession != null && possession.isEnabled());
        }

        @Override
        public Vector3f positionOf(EntityId creature) {
            GameClientState client = getStateManager().getState(GameClientState.class);
            PlayerEntityViewState entities = client == null ? null : client.getEntityViewState();
            Spatial spatial = entities == null ? null : entities.getEntitySpatial(creature);
            return spatial == null ? null : spatial.getLocalTranslation();
        }
    }

    // ---------------------------------------------------------------- the connections
    private void accept() {
        while (!server.isClosed()) {
            try (Socket socket = server.accept()) {
                LOGGER.log(Level.INFO, "An MCP client connected to the bridge");
                WorldTools tools = WorldTools.forGame(McpWorldServer.jsonMapper(), this::running);
                McpWorldServer.serve(socket.getInputStream(), socket.getOutputStream(), tools);
            } catch (IOException e) {
                if (!server.isClosed()) {
                    LOGGER.log(Level.WARNING, "An MCP connection of the bridge failed", e);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException e) {
                LOGGER.log(Level.SEVERE, "The MCP bridge failed", e);
            }
        }
    }

    private WorldSource running() {
        RunningGameSource current = source;
        if (current == null) {
            throw new ToolException("no game is running yet, start a level (or wait until it has loaded)");
        }
        return current;
    }
}
