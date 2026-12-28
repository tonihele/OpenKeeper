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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.LongSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * The {@link CameraControl} of the GUI game. The tools run on the connection thread, but the camera belongs to the
 * render thread: every move goes through the executor of that thread, and following is done by {@link #update()},
 * which the bridge calls on every frame. The same call runs the automatic camera, see {@link #automatic}.
 */
public final class ClientCamera implements CameraControl {

    private static final Logger LOGGER = Logger.getLogger(ClientCamera.class.getName());

    /** What the camera can do and see in the game, the part that needs the scene */
    public interface View {

        /** Looks at a point of the world, on the render thread */
        void lookAt(Vector3f position);

        /** Zooms by steps of the game's own zoom, on the render thread */
        void zoom(int steps);

        /** Zooms to a height, on the render thread */
        void height(float height);

        /** Switches to the camera mode GAME, OVERHEAD or FAR, on the render thread */
        void view(String view);

        /** Glides to a point of the world as the game does for its own camera moves, on the render thread */
        default void glideTo(Vector3f position) {
            lookAt(position);
        }

        /** Whether the point is well within what the screen shows, on the render thread */
        default boolean inView(Vector3f position) {
            return false;
        }

        /** Whether the camera is not the keeper's to move now: possession or a paused view, on the render thread */
        default boolean busy() {
            return false;
        }

        /** Where a creature is shown, {@code null} if it has no spatial (not there, or in the hand) */
        Vector3f positionOf(EntityId creature);

        /** What the camera shows now, on the render thread, {@code null} if there is no camera state yet */
        Reading read();
    }

    /**
     * The camera as the view reads it
     *
     * @param lookAt the point in the middle of the screen, on the floor
     * @param height the height of the camera
     * @param view the camera mode
     * @param cutscene whether a camera path plays
     */
    public record Reading(Vector3f lookAt, float height, String view, boolean cutscene) {
    }

    /** How long a read waits for the render thread, in milliseconds */
    static final long READ_TIMEOUT_MS = 5000;
    /** The least time between two moves of the automatic camera, in real seconds */
    static final double MOVE_EVERY_SECONDS = 3;
    /** How long the automatic camera waits after somebody moved the camera */
    static final double MANUAL_PAUSE_SECONDS = 10;
    /** How long a fight keeps the camera after it was last seen */
    static final double FIGHT_HOLD_SECONDS = 8;
    /** A glide of the game is over after half a second, longer than this it is not ours any more */
    private static final double GLIDE_SECONDS = 1;
    /** How far the middle of the screen moves before somebody else must have done it, in world units */
    private static final float MOVED = 0.05f;

    private final Executor renderThread;
    private final View view;
    private volatile EntityId following;
    private volatile boolean auto;
    private final long readTimeoutMs;
    private final LongSupplier nanos;
    /** The place of the newest action that the camera has not dealt with */
    private volatile Vector3f action;
    private volatile Vector3f fight;
    private volatile double fightSeen;
    private volatile double pausedUntil = Double.NEGATIVE_INFINITY;
    private volatile boolean gliding;
    // Only the render thread
    private double lastMove = Double.NEGATIVE_INFINITY;
    private double glideStart;
    private Vector3f glideTarget;
    private Vector3f lastLook;

    /**
     * @param renderThread runs a task on the render thread
     * @param view the camera and the scene
     */
    public ClientCamera(Executor renderThread, View view) {
        this(renderThread, view, READ_TIMEOUT_MS);
    }

    ClientCamera(Executor renderThread, View view, long readTimeoutMs) {
        this(renderThread, view, readTimeoutMs, System::nanoTime);
    }

    ClientCamera(Executor renderThread, View view, long readTimeoutMs, LongSupplier nanos) {
        this.nanos = nanos;
        this.renderThread = renderThread;
        this.view = view;
        this.readTimeoutMs = readTimeoutMs;
    }

    private double seconds() {
        return nanos.getAsLong() / 1e9;
    }

    /** A jump somebody asked for: the automatic camera waits after it */
    @Override
    public void lookAt(Point tile) {
        following = null;
        manual();
        Vector3f position = WorldUtils.pointToVector3f(tile);
        renderThread.execute(() -> {
            view.lookAt(position);
            if (gliding) {
                // A glide on its way would pull the camera back: a glide to where it is replaces it
                view.glideTo(position);
                gliding = false;
            }
            lastLook = null;
        });
    }

    private void manual() {
        pausedUntil = seconds() + MANUAL_PAUSE_SECONDS;
        action = null;
    }

    @Override
    public void show(Point tile) {
        action = WorldUtils.pointToVector3f(tile);
    }

    @Override
    public void fight(Point tile) {
        fight = WorldUtils.pointToVector3f(tile);
        fightSeen = seconds();
    }

    @Override
    public double autoPause() {
        return Math.max(0, pausedUntil - seconds());
    }

    @Override
    public void zoom(int steps) {
        renderThread.execute(() -> view.zoom(steps));
    }

    @Override
    public void height(float height) {
        renderThread.execute(() -> view.height(height));
    }

    @Override
    public void view(String name) {
        renderThread.execute(() -> view.view(name));
    }

    @Override
    public void follow(EntityId creature) {
        manual();
        following = creature;
    }

    @Override
    public EntityId following() {
        return following;
    }

    @Override
    public boolean auto() {
        return auto;
    }

    @Override
    public void auto(boolean auto) {
        this.auto = auto;
    }

    @Override
    public State state() {
        CompletableFuture<Reading> reading = new CompletableFuture<>();
        renderThread.execute(() -> {
            try {
                reading.complete(view.read());
            } catch (RuntimeException e) {
                reading.completeExceptionally(e);
            }
        });
        Reading r;
        try {
            r = reading.get(readTimeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            throw new ToolException("the render thread did not answer within " + readTimeoutMs / 1000.0 + " seconds, try again");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ToolException("interrupted while the camera was read");
        } catch (ExecutionException e) {
            throw new ToolException("the camera could not be read: " + e.getCause());
        }
        if (r == null) {
            throw new ToolException("the camera is not there yet: the level has not started to show");
        }
        return new State(WorldUtils.vectorToPoint(r.lookAt()), r.lookAt().x, r.lookAt().z, r.height(), r.view(), r.cutscene());
    }

    /**
     * Moves the camera to the creature that is followed, or else runs the automatic camera. Call it on the render
     * thread, on every frame
     */
    public void update() {
        EntityId creature = following;
        if (creature != null) {
            Vector3f position = view.positionOf(creature);
            if (position != null) {
                view.lookAt(position);
            }
            lastLook = null;
            action = null;
            return;
        }
        automatic();
    }

    /**
     * The automatic camera: to the fight while there is one, else to the newest action. It does not move when the
     * place is well in view, at most every {@link #MOVE_EVERY_SECONDS}, and not for {@link #MANUAL_PAUSE_SECONDS}
     * after somebody else moved the camera, in a cutscene or in possession
     */
    private void automatic() {
        if (!auto) {
            lastLook = null;
            action = null;
            gliding = false;
            return;
        }
        Reading reading;
        try {
            reading = view.read();
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "The camera can't be read", e);
            return;
        }
        if (reading == null || reading.cutscene() || view.busy()) {
            // The game moves the camera then, that is nobody's manual move
            lastLook = null;
            action = null;
            gliding = false;
            return;
        }
        double now = seconds();
        Vector3f look = reading.lookAt();
        if (gliding && (look.distance(glideTarget) < MOVED || now - glideStart > GLIDE_SECONDS)) {
            gliding = false;
        } else if (!gliding && lastLook != null && look.distance(lastLook) > MOVED) {
            manual();
        }
        lastLook = look.clone();
        if (now < pausedUntil) {
            action = null;
            return;
        }
        boolean fighting = fight != null && now - fightSeen < FIGHT_HOLD_SECONDS;
        Vector3f target = fighting ? fight : action;
        if (fighting) {
            action = null;
        }
        if (target == null) {
            return;
        }
        try {
            if (view.inView(target)) {
                action = null;
            } else if (now - lastMove >= MOVE_EVERY_SECONDS) {
                action = null;
                lastMove = now;
                glideStart = now;
                glideTarget = target;
                gliding = true;
                view.glideTo(target);
            }
        } catch (RuntimeException e) {
            // A camera problem must not break the game or an action
            LOGGER.log(Level.WARNING, "The automatic camera failed", e);
            action = null;
        }
    }
}
