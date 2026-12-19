/*
 * Copyright (C) 2014-2015 OpenKeeper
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
package toniarts.openkeeper.view.effect;

import com.jme3.app.Application;
import com.jme3.app.state.AbstractAppState;
import com.jme3.app.state.AppStateManager;
import com.jme3.asset.AssetManager;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.PlayerMapViewState;
import toniarts.openkeeper.view.lighting.LightRules;

import java.lang.System.Logger;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;

/**
 * An app state to manage ALL the effects in the world. Mainly their lifetime.
 *
 * @author ArchDemon
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public class EffectManagerState extends AbstractAppState {

    private static final Logger logger = System.getLogger(EffectManagerState.class.getName());

    private final IKwdFile kwdFile;
    private final AssetManager assetManager;
    private final List<VisualEffect> activeEffects = new ArrayList<>();
    private final List<VisualEffect> particleEffects = new ArrayList<>();
    private double bridgeStepRemainder;
    private AppStateManager stateManager;
    private Supplier<LightRules> lightRulesSupplier;

    public EffectManagerState(IKwdFile kwdFile, AssetManager assetManager) {
        this.kwdFile = kwdFile;
        this.assetManager = assetManager;
    }

    @Override
    public void initialize(AppStateManager stateManager, Application app) {
        super.initialize(stateManager, app);
        this.stateManager = stateManager;
    }

    @Override
    public void update(float tpf) {
        activeEffects.addAll(particleEffects);
        particleEffects.clear();
        // Existing and newly initialized generators use the same bridge clock.
        bridgeStepRemainder += tpf;
        int bridgeSteps = (int) ((bridgeStepRemainder + 1e-7) / 0.05);
        bridgeStepRemainder -= bridgeSteps * 0.05;

        Iterator<VisualEffect> iterator = activeEffects.iterator();
        // Maintain the effects (on every frame?)
        while (iterator.hasNext()) {
            VisualEffect visualEffect = iterator.next();
            if (!visualEffect.update(tpf, bridgeSteps)) {
                iterator.remove();
            }
        }
    }

    /**
     * Loads up an particle effect
     *
     * @param node the node to attach the effect to
     * @param location particle effect node location, maybe {@code null}
     * @param effectId the effect ID to load
     * @param infinite the effect should restart always, infinite effect (room
     * effects...?)
     */
    public void loadSingleEffect(Node node, Vector3f location, int effectId, boolean infinite) {

        clearActiveEffects();
        // Load the effect
        load(node, location, effectId, infinite);
    }

    public void clearActiveEffects() {
        activeEffects.forEach(VisualEffect::removeEffect);
        activeEffects.clear();
        particleEffects.forEach(VisualEffect::removeEffect);
        particleEffects.clear();
    }

    @Override
    public void cleanup() {
        clearActiveEffects();
        stateManager = null;
        super.cleanup();
    }

    /**
     * Loads up an particle effect
     *
     * @param node the node to attach the effect to
     * @param location particle effect node location, maybe {@code null}
     * @param effectId the effect ID to load
     * @param infinite the effect should restart always, infinite effect (room
     * effects...?)
     * @return the effect, {@code null} if there is none
     */
    public VisualEffect load(Node node, Vector3f location, int effectId, boolean infinite) {
        return load(node, location, effectId, infinite, Player.NEUTRAL_PLAYER_ID);
    }

    /**
     * Loads up an particle effect owned by a specific player, so that any
     * effect elements using the player color table get tinted with the
     * owner's color instead of their literal authored color
     *
     * @param node the node to attach the effect to
     * @param location particle effect node location, maybe {@code null}
     * @param effectId the effect ID to load
     * @param infinite the effect should restart always, infinite effect (room
     * effects...?)
     * @param ownerId the player who owns the effect
     * @return the effect, {@code null} if there is none
     */
    public VisualEffect load(Node node, Vector3f location, int effectId, boolean infinite, short ownerId) {
        return load(node, location, effectId, infinite, ownerId, false);
    }

    /**
     * Loads up an particle effect owned by a specific player
     *
     * @param emitOverLifetime emit the elements every effect tick for the
     * effect's whole lifetime (hp), instead of a single burst
     * @see #load(Node, Vector3f, int, boolean, short)
     */
    public VisualEffect load(Node node, Vector3f location, int effectId, boolean infinite, short ownerId,
            boolean emitOverLifetime) {

        // Load the effect
        if (effectId == 0) {
            return null;
        }
        VisualEffect visualEffect = new VisualEffect(this, node, location, kwdFile.getEffect(effectId), infinite,
                ownerId, emitOverLifetime);
        activeEffects.add(visualEffect);
        return visualEffect;
    }

    public VisualEffect loadSustained(Node node, Vector3f location, int effectId) {
        return loadSustained(node, location, effectId, false);
    }

    public VisualEffect loadSustained(Node node, Vector3f location, int effectId, boolean infinite) {
        if (effectId == 0) {
            return null;
        }
        VisualEffect effect = new VisualEffect(this, node, location, kwdFile.getEffect(effectId), infinite,
                Player.NEUTRAL_PLAYER_ID, false, true);
        activeEffects.add(effect);
        return effect;
    }

    void spawnParticleEffect(Node parent, Vector3f worldPosition, int id, short ownerId,
            float yaw, VisualEffect origin) {
        var definition = kwdFile.getEffect(id);
        if (definition == null || isSolidEffectPosition(worldPosition)) {
            return;
        }
        Vector3f localPosition = parent.worldToLocal(worldPosition, null);
        VisualEffect effect = new VisualEffect(this, parent, localPosition, definition, false, ownerId,
                false, true);
        var worldRotation = new Quaternion().fromAngleAxis(yaw, Vector3f.UNIT_Y);
        effect.getEffectNode().setLocalRotation(parent.getWorldRotation().inverse().mult(worldRotation));
        effect.trackScene(parent);
        if (origin != null) {
            origin.ownParticleEffect(effect);
        }
        // A generator born during traversal first advances on the next pass.
        particleEffects.add(effect);
    }

    /** Spawns the value-dependent digit animation used by DK II for sale proceeds. */
    public void loadGoldValue(Node parent, Vector3f location, int value, com.jme3.renderer.Camera camera) {
        Node digits = GoldValueEffect.create(value, kwdFile, assetManager, camera);
        digits.setLocalTranslation(location);
        parent.attachChild(digits);
    }

    /**
     * For scenes without a {@link PlayerMapViewState} (the main menu): where
     * the effects get their light rules from instead. The supplier may return
     * {@code null} while there are none.
     */
    public void setLightRulesSupplier(Supplier<LightRules> lightRulesSupplier) {
        this.lightRulesSupplier = lightRulesSupplier;
    }

    /**
     * @return the light rules lighting the effects, {@code null} if there are
     * none (yet)
     */
    public LightRules getLightRules() {
        if (lightRulesSupplier != null) {
            return lightRulesSupplier.get();
        }
        PlayerMapViewState mapViewState = getPlayerMapViewState();
        // Guard against racing the map loader thread's LightRules writes
        // (see PlayerMapViewState.isMapLoaded()) with a ConcurrentModificationException.
        return mapViewState != null && mapViewState.isMapLoaded() ? mapViewState.getMapLoader().getLightRules() : null;
    }

    public PlayerMapViewState getPlayerMapViewState() {
        // Effects may be loaded before this state has been initialized (or after cleanup)
        return stateManager != null ? stateManager.getState(PlayerMapViewState.class) : null;
    }

    boolean isSolidEffectPosition(Vector3f position) {
        var tile = WorldUtils.vectorToPoint(position);
        return isSolidEffectTile(tile.x, tile.y);
    }

    boolean isSolidEffectTile(int x, int z) {
        PlayerMapViewState map = getPlayerMapViewState();
        if (map == null || !map.isMapLoaded()) {
            return false;
        }
        var information = map.getMapInformation();
        var tile = new toniarts.openkeeper.utils.Point(x, z);
        return information.getMapData().getTile(tile) == null || information.isSolid(tile);
    }

    public AssetManager getAssetManger() {
        return assetManager;
    }

    public IKwdFile getKwdFile() {
        return kwdFile;
    }
}
