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

import com.simsilica.es.EntityId;
import toniarts.openkeeper.utils.Point;

/**
 * The camera of the player in the GUI game, as the tool level_camera drives it. Only a game with a screen has one,
 * see {@link WorldSource#camera()}.
 */
public interface CameraControl {

    /**
     * Jumps to a tile. This ends following a creature
     *
     * @param tile the tile to look at
     */
    void lookAt(Point tile);

    /**
     * The place of an action of the keeper, for the automatic camera. It goes there when and how it sees fit
     *
     * @param tile the tile of the action
     */
    default void show(Point tile) {
        lookAt(tile);
    }

    /**
     * The keeper is attacked there, the automatic camera goes to the fight
     *
     * @param tile where
     */
    default void fight(Point tile) {
    }

    /** How many seconds the automatic camera still waits after somebody moved the camera, 0 if it does not */
    default double autoPause() {
        return 0;
    }

    /**
     * Follows a creature: the camera keeps looking at it until it is told otherwise
     *
     * @param creature the creature, {@code null} ends following
     */
    void follow(EntityId creature);

    /**
     * Zooms by steps of the game's own zoom, clamped to the range of the camera mode. Does nothing while a camera
     * path plays
     *
     * @param steps positive zooms in, negative zooms out
     */
    void zoom(int steps);

    /**
     * Zooms to a fixed height, clamped to the range of the camera mode. Does nothing while a camera path plays
     *
     * @param height the height of the camera above the floor
     */
    void height(float height);

    /**
     * Switches the camera mode. Does nothing while a camera path plays
     *
     * @param view GAME, OVERHEAD or FAR
     */
    void view(String view);

    /** The creature that is followed, {@code null} if none */
    EntityId following();

    /**
     * Whether the camera jumps by itself to the target of every action of the keeper (level_tag_tiles,
     * level_build_room, level_drop)
     */
    boolean auto();

    void auto(boolean auto);

    /**
     * What the camera really shows, read on the render thread (not what the last command asked for)
     *
     * @return the state of the camera
     * @throws ToolException if the render thread does not answer, or there is no camera yet
     */
    State state();

    /**
     * The camera as the render thread sees it
     *
     * @param tile the tile under the middle of the screen
     * @param lookX the world x of the point in the middle of the screen
     * @param lookZ the world z (the y of the map) of the point in the middle of the screen
     * @param height the height of the camera above the floor, which is the zoom
     * @param view the camera mode of the game (GAME, OVERHEAD, FAR)
     * @param cutscene whether a camera path plays: the camera commands do nothing then
     */
    record State(Point tile, float lookX, float lookZ, float height, String view, boolean cutscene) {
    }
}
