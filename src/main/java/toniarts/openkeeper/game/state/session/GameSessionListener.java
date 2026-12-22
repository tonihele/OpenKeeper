/*
 * Copyright (C) 2014-2017 OpenKeeper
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
package toniarts.openkeeper.game.state.session;

import com.jme3.math.Vector3f;
import com.jme3.network.service.rmi.Asynchronous;
import com.simsilica.es.EntityId;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.listener.MapListener;
import toniarts.openkeeper.game.listener.PlayerListener;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.utils.Point;

import java.util.Collection;

/**
 * The game callbacks the server sends to the client
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public interface GameSessionListener extends MapListener, PlayerListener {

    /**
     * Client should start to load the game data up visually
     *
     * @param players the players
     */
    @Asynchronous
    public void onGameDataLoaded(Collection<Keeper> players);

    /**
     * Signal that a player is ready and loaded up
     *
     * @param keeperId the keeper ID of the player
     */
    @Asynchronous
    public void onLoadComplete(short keeperId);

    /**
     * Game loading status update from a client
     *
     * @param progress current progress of a player
     * @param keeperId the keeper ID of the player
     */
    @Asynchronous
    public void onLoadStatusUpdate(float progress, short keeperId);

    /**
     * Client should start the visuals
     */
    @Asynchronous
    public void onGameStarted();

    /**
     * The game has been paused
     */
    @Asynchronous
    public void onGamePaused();

    /**
     * The game has been resumed
     */
    @Asynchronous
    public void onGameResumed();

    /**
     * The client should set widescreen mode
     *
     * @param enable on/off
     */
    @Asynchronous
    public void onSetWidescreen(boolean enable);

    /**
     * The level script turned the automatic system messages on or off
     *
     * @param enabled true if the system messages are shown
     */
    @Asynchronous
    public void onSetSystemMessages(boolean enabled);

    /**
     * The game has ended for the client
     *
     * @param win if true, the client won the game, if not, lost
     */
    @Asynchronous
    public void onGameEnded(boolean win);

    @Asynchronous(reliable = false)
    void onEffect(int effectId, EntityId entity, int controlPointId, Vector3f position, float yaw);

    @Asynchronous(reliable = false)
    void onEvent(GameEventType type, GameEvent.ThingFlag subjectKind, int subjectId, GameEvent.ThingFlag targetKind, int targetId,
                   EntityId entity, Point position);

    /**
     * The client should play a speech
     *
     * @param speechId     speech ID
     * @param showText     show subtitles
     * @param introduction introduction
     * @param pathId       camera path ID
     */
    @Asynchronous
    public void onPlaySpeech(int speechId, boolean showText, boolean introduction, int pathId);

    /**
     * The client should do a transition
     *
     * @param pathId the camera path ID
     * @param start  the starting coordinates
     */
    @Asynchronous
    public void onDoTransition(short pathId, Vector3f start);

    @Asynchronous
    public void onFlashButton(TriggerAction.MakeType buttonType, short targetId, TriggerAction.ButtonType targetButtonType, boolean enabled, int time);

    @Asynchronous
    public void onRotateViewAroundPoint(Vector3f point, boolean relative, int angle, int time);

    @Asynchronous
    public void onShowMessage(int textId);

    /**
     * Show a system message with its mentor speech
     *
     * @param speechId the mentor speech ID, the text is the speech text
     * @param position the place the message is about, or {@code null}
     * @param namedPlayerId the player whose name the text shows as %3, 0 for
     * none
     * @param seconds how long the message is held
     * @param tabSeconds how long the message shows its tab at most
     * @param graphic the tab's icon, DK II's graphic id of the message (1 to
     * 6)
     * @param entityId the creature the message is about, wherever it goes, or
     * {@code null}
     */
    @Asynchronous
    public void onShowMentorMessage(int speechId, Vector3f position, short namedPlayerId, float seconds, float tabSeconds, int graphic, EntityId entityId);

    /**
     * A keeper gave gold to another keeper, and the client is one of the two
     *
     * @param giverId the keeper who gave the gold
     * @param receiverId the keeper who got the gold
     * @param amount the amount of gold given
     */
    @Asynchronous
    public void onGoldGiven(short giverId, short receiverId, int amount);

    @Asynchronous
    public void onZoomViewToPoint(Vector3f point);

    /**
     * A keeper gave mana to another keeper, and the client is one of the two
     *
     * @param giverId the keeper who gave the mana
     * @param receiverId the keeper who got the mana
     * @param amount the amount of mana given
     */
    @Asynchronous
    public void onManaGiven(short giverId, short receiverId, int amount);

    @Asynchronous
    public void onZoomViewToEntity(EntityId entityId);

    @Asynchronous
    public void onShowUnitFlower(EntityId entityId, int interval);

    @Asynchronous
    public void setPossession(EntityId target);

}
