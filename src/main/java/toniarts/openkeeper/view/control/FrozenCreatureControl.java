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
package toniarts.openkeeper.view.control;

import com.jme3.anim.AnimComposer;
import com.jme3.asset.AssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.material.Material;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.control.AbstractControl;
import com.jme3.texture.Texture;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.WatchedEntity;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.tools.convert.AssetsConverter;
import toniarts.openkeeper.utils.AssetUtils;

/**
 * Holds a frozen creature in its pose and covers it in ice until it thaws
 * (0x48BE50). It goes after the {@link CreatureViewControl}, which sets the
 * speed of the animation on every frame.
 */
public final class FrozenCreatureControl extends AbstractControl {

    private static final String FROZEN_TEXTURE = "CreatureFreeze";
    private static final String THAWED_TEXTURE = "FrozenCreatureControl.thawedTexture";

    private final WatchedEntity entity;
    private final AssetManager assetManager;
    private boolean frozen;

    /**
     * Creates the control for a creature
     *
     * @param entityId the creature entity
     * @param entityData the entity data
     * @param assetManager the asset manager
     */
    public FrozenCreatureControl(EntityId entityId, EntityData entityData, AssetManager assetManager) {
        this.assetManager = assetManager;
        entity = entityData.watchEntity(entityId, Frozen.class);
    }

    /**
     * Call when the creature is no longer shown
     */
    public void cleanup() {
        entity.release();
    }

    @Override
    protected void controlUpdate(float tpf) {
        boolean wasFrozen = frozen;
        entity.applyChanges();
        frozen = entity.get(Frozen.class) != null;
        if (!frozen && !wasFrozen) {
            return;
        }

        // On every frame, the model changes with the animation
        for (Spatial child : ((Node) spatial).getChildren()) {
            if (Boolean.FALSE.equals(child.getUserData(AssetUtils.USER_DATA_KEY_REMOVABLE))) {
                continue;
            }
            child.depthFirstTraversal(node -> {
                if (node instanceof Geometry geometry) {
                    updateTexture(geometry);
                }
            });
            AnimComposer animComposer = child.getControl(AnimComposer.class);
            if (frozen && animComposer != null) {

                // Keeps the direction it plays in
                animComposer.setGlobalSpeed(Math.copySign(0, animComposer.getGlobalSpeed()));
            }
        }
    }

    private void updateTexture(Geometry geometry) {
        Material material = geometry.getMaterial();
        Texture thawed = geometry.getUserData(THAWED_TEXTURE);
        if (!frozen && thawed != null) {
            material.setTexture("DiffuseMap", thawed);
            geometry.setUserData(THAWED_TEXTURE, null);
        } else if (frozen && thawed == null && material != null && material.getTextureParam("DiffuseMap") != null) {
            geometry.setUserData(THAWED_TEXTURE, material.getTextureParam("DiffuseMap").getTextureValue());
            Material ice = material.clone();
            ice.setTexture("DiffuseMap", assetManager.loadTexture(new TextureKey(
                    AssetUtils.getCanonicalAssetKey(AssetsConverter.TEXTURES_FOLDER + "/" + FROZEN_TEXTURE + ".png"), false)));
            geometry.setMaterial(ice);
        }
    }

    @Override
    protected void controlRender(RenderManager rm, ViewPort vp) {

    }

}
