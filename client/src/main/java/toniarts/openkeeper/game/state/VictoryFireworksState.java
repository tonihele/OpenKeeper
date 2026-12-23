/*
 * Copyright (C) 2026 OpenKeeper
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

import com.jme3.app.state.AbstractAppState;
import com.jme3.app.state.AppStateManager;
import com.jme3.scene.Node;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.data.CampaignLevel;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.sound.GlobalCategory;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.game.state.session.GameSessionClientService;
import toniarts.openkeeper.game.state.session.LocalGameSession;
import toniarts.openkeeper.tools.convert.map.GameLevel.LevFlag;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.PlayerCameraState;
import toniarts.openkeeper.view.PlayerMapViewState;
import toniarts.openkeeper.view.effect.EffectManagerState;

/** Presents the Dungeon Heart fireworks on eligible local victories. */
final class VictoryFireworksState extends AbstractAppState {

    private static final int FIREWORKS_EFFECT = 320;
    private static final int DELAY_TICKS = 6;
    private static final int POSSESSED_DELAY_TICKS = 14;

    private final Node worldNode;
    private final EffectManagerState effectManager;
    private final Point heart;
    private final short keeperId;
    private float delaySeconds;
    private int voice = SoundEngine.NO_HANDLE;

    private VictoryFireworksState(Node worldNode, EffectManagerState effectManager, Point heart,
            short keeperId, float delaySeconds) {
        this.worldNode = worldNode;
        this.effectManager = effectManager;
        this.heart = heart;
        this.keeperId = keeperId;
        this.delaySeconds = delaySeconds;
    }

    static VictoryFireworksState start(AppStateManager stateManager, GameClientState gameState,
            GameSessionClientService session, PlayerMapViewState mapView, EffectManagerState effectManager,
            CampaignLevel campaignLevel, boolean possessing) {
        if (Main.isLevelArgumentGiven() || !(session instanceof LocalGameSession)
                || mapView == null || !mapView.isMapLoaded()) {
            return null;
        }

        // The other campaign levels have their own victory sequence.
        var level = gameState.getLevelData().getGameLevel();
        var flags = level.getLvlFlags();
        boolean myPetDungeon = flags.contains(LevFlag.IS_MY_PET_DUNGEON_LEVEL)
                || (campaignLevel != null && campaignLevel.getType() == CampaignLevel.LevelType.MPD);
        if (!myPetDungeon && !flags.contains(LevFlag.IS_SECRET_LEVEL) && !flags.contains(LevFlag.IS_SPECIAL_LEVEL)) {
            return null;
        }

        Keeper keeper = gameState.getPlayer();
        Point heart = keeper == null || keeper.isDestroyed() ? null : keeper.getDungeonHeartLocation();
        if (heart == null) {
            return null;
        }

        // Focus before the end-game screen detaches the player camera and controls.
        PlayerCameraState camera = stateManager.getState(PlayerCameraState.class);
        if (camera != null && camera.isInitialized()) {
            if (possessing) {
                camera.getCamera().initialize();
            }
            camera.setCameraLookAt(heart);
            camera.updateAudioListener();
        }
        if (possessing) {
            gameState.setPossessedCreature(null);
            gameState.setCeilingVisible(false);
        }

        int delayTicks = possessing ? POSSESSED_DELAY_TICKS : DELAY_TICKS;
        var fireworks = new VictoryFireworksState(mapView.getWorldNode(), effectManager, heart,
                keeper.getId(), (float) delayTicks / level.getTicksPerSec());
        stateManager.attach(fireworks);
        return fireworks;
    }

    @Override
    public void update(float tpf) {
        delaySeconds -= tpf;
        if (delaySeconds > 0f) {
            return;
        }
        setEnabled(false);
        effectManager.load(worldNode, WorldUtils.pointToVector3f(heart).addLocal(0, WorldUtils.TILE_HEIGHT, 0),
                FIREWORKS_EFFECT, false, keeperId);
        voice = SoundManager.playSound(GlobalCategory.EFFECTS, ThingSounds.FIREWORKS, heart);
    }

    @Override
    public void cleanup() {
        SoundManager.stopSound(voice);
        super.cleanup();
    }
}
