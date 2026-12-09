/*
 * Copyright (C) 2014-2018 OpenKeeper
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
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ResourceBundle;
import toniarts.openkeeper.game.component.TrapRecharging;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.gui.CursorFactory;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.kmf.ControlPointType;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.utils.AssetUtils;
import toniarts.openkeeper.utils.TextParameter;
import toniarts.openkeeper.utils.Utils;
import toniarts.openkeeper.view.animation.AnimationLoader;
import toniarts.openkeeper.view.effect.procedural.ProceduralMeshFactory;
import toniarts.openkeeper.view.text.EntityTextParser;

/**
 * View control that is intended specifically for traps
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class TrapViewControl extends EntityViewControl<Trap, TrapViewState> {

    private boolean initialized = false;
    private Node readyArcs;
    private boolean unfinishedExtras;

    public TrapViewControl(EntityId entityId, EntityData entityData, Trap data, TrapViewState viewState,
            AssetManager assetManager, EntityTextParser<Trap> textParser) {
        super(entityId, entityData, data, viewState, assetManager, textParser);
    }

    /**
     * Sets whether to show the effects that are in Dungeon Keeper II's data
     * but the original never shows. Off unless set
     *
     * @param unfinishedExtras true to show them
     */
    public void setUnfinishedExtras(boolean unfinishedExtras) {
        this.unfinishedExtras = unfinishedExtras;
    }

    @Override
    protected Collection<Class<? extends EntityComponent>> getWatchedComponents() {
        Collection<Class<? extends EntityComponent>> components = super.getWatchedComponents();
        components.add(TrapRecharging.class);
        return components;
    }

    @Override
    public void setSpatial(Spatial spatial) {
        super.setSpatial(spatial);

        // Play the starting animation
        if (spatial != null && !initialized) {
            setState(null, targetState);
            initialized = true;
        }
    }

    @Override
    public String getTooltip(short playerId) {
        ResourceBundle bundle = Utils.getMainTextResourceBundle();
        Trap trap = getDataObject();
        String tooltip;
        if (currentState.blueprint) {
            tooltip = bundle.getString("2512");
        } else if (playerId != getOwnerId()) {
            tooltip = "%" + TextParameter.ENTITY_NAME.getId();
        } else if (trap.getFlags().contains(Trap.TrapFlag.GUARD_POST)) {
            tooltip = bundle.getString("2538");
        } else {
            tooltip = bundle.getString("2527");
        }

        return textParser.parseText(tooltip, getEntity(), trap);
    }


    @Override
    protected void controlUpdate(float tpf) {
        super.controlUpdate(tpf);
        updateReadyArcs();
    }

    /**
     * A trap with arc points, the Lightning Trap, shows arcs between them while
     * it is armed and ready to fire. DK II has the points and draws such arcs
     * on the Electric Chair (0x5A3AA0), but never switches them on for a trap,
     * so they only show with the unfinished extras on. The arcs are part of
     * the trap's model, so they hide with it
     */
    private void updateReadyArcs() {
        Node mesh = !unfinishedExtras || currentState.blueprint || getEntity().get(TrapRecharging.class) != null
                ? null : findArcMesh();
        if (readyArcs != null && readyArcs.getParent() != mesh) {
            readyArcs.removeFromParent();
            readyArcs = null;
        }
        if (readyArcs == null && mesh != null) {
            readyArcs = ProceduralMeshFactory.createLightningTrapArcs(mesh, assetManager);
            mesh.attachChild(readyArcs);
        }
    }

    private Node findArcMesh() {
        for (Spatial child : ((Node) spatial).getChildren()) {
            Map<Integer, List<Vector3f>> points = child.getUserData(KmfModelLoader.MESH_CONTROL_POINTS);
            if (child instanceof Node mesh && points != null && child.getCullHint() != Spatial.CullHint.Always) {
                for (int id : points.keySet()) {
                    if (ControlPointType.of(id) == ControlPointType.ELECTRIC_ARC) {
                        return mesh;
                    }
                }
            }
        }
        return null;
    }

    @Override
    public boolean isStopAnimation() {
        return currentState.blueprint;
    }

    private void playAnimation() {
        ArtResource resource = getAnimationData(currentState);
        AnimationLoader.playAnimation(spatial, resource, assetManager);
        isAnimationPlaying = resource != null && resource.getType() == ArtResource.ArtResourceType.ANIMATING_MESH;
        if (isAnimationPlaying) {
            Number fps = resource.getData(ArtResource.KEY_FPS);
            Number frames = resource.getData(ArtResource.KEY_FRAMES);
            if (fps != null && fps.floatValue() > 0 && frames != null && frames.floatValue() > 0) {
                spatial.depthFirstTraversal(model -> {
                    AnimComposer composer = model.getControl(AnimComposer.class);
                    if (composer != null) {
                        // Converted clips use their own time base. Match the authored
                        // duration without changing the shared clip or other instances.
                        var clip = composer.getAnimClip(KmfModelLoader.DUMMY_ANIM_CLIP_NAME);
                        if (clip != null) {
                            composer.setGlobalSpeed((float) (clip.getLength() * fps.floatValue() / frames.floatValue()));
                        }
                    }
                });
            }
        }
        if (currentState.blueprint) {
            spatial.depthFirstTraversal(model -> {
                AnimComposer composer = model.getControl(AnimComposer.class);
                if (composer != null) {
                    composer.reset();
                    composer.setEnabled(false);
                }
            });
            isAnimationPlaying = false;
            AssetUtils.setBlueprint(assetManager, spatial);
        }
    }

    @Override
    public void setTargetState(TrapViewState viewState) {
        super.setTargetState(viewState);

        setState(currentState, targetState);
    }

    private void setState(TrapViewState current, TrapViewState target) {
        Objects.requireNonNull(target, "You need to give the target state!");

        if (spatial == null) {
            return;
        }
        boolean constructionChanged = current == null || current.blueprint != target.blueprint;
        currentState = target;
        if (constructionChanged) {
            playAnimation();
            if (current != null && !target.blueprint && spatial.getCullHint() != Spatial.CullHint.Always) {
                ThingSounds.play(getDataObject().getSoundCategory(), ThingSounds.MANUFACTURED, spatial.getWorldTranslation());
            }
        }
    }

    @Override
    public CursorFactory.CursorType getInHandCursor() {
        return CursorFactory.CursorType.HOLD_THING;
    }

    @Override
    protected ArtResource getAnimationData(TrapViewState viewState) {
        return getDataObject().getMeshResource();
    }

    @Override
    public void onHover(short playerId) {
        if (!currentState.blueprint) {
            super.onHover(playerId);
        }
    }

    @Override
    public void onHoverEnd(short playerId) {
        super.onHoverEnd(playerId);

        // Restore blueprint state
        if (currentState.blueprint) {
            AssetUtils.setBlueprint(assetManager, spatial);
        }
    }
}
