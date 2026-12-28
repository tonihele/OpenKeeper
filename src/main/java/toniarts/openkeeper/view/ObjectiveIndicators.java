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
package toniarts.openkeeper.view;

import com.jme3.asset.AssetManager;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Node;
import com.jme3.ui.Picture;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import java.util.HashMap;
import java.util.Map;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.PlayerObjective;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;

/** Direction pointers for discovered creature objectives outside the main view. */
public final class ObjectiveIndicators implements AutoCloseable {

    private static final float RADIUS = 21;
    private final EntitySet objectives;
    private final Map<EntityId, Target> targets = new HashMap<>();
    private final AssetManager assets;
    private final Node root = new Node("Objective indicators");
    private final Vector3f projected = new Vector3f();

    public ObjectiveIndicators(EntityData data, AssetManager assets, Node gui) {
        this.assets = assets;
        // Health is removed at death while the corpse can retain its position.
        objectives = data.getEntities(PlayerObjective.class, Position.class, Health.class);
        gui.attachChild(root);
    }

    public void update(Camera camera, IFogOfWarInformation fog, boolean showHud) {
        if (objectives.applyChanges()) {
            for (Entity removed : objectives.getRemovedEntities()) {
                Target target = targets.remove(removed.getId());
                if (target != null && target.marker != null) {
                    target.marker.removeFromParent();
                }
            }
        }
        for (Entity entity : objectives) {
            Target target = targets.computeIfAbsent(entity.getId(), id -> new Target());
            Vector3f position = entity.get(Position.class).position;
            target.observe(position, fog);
            if (!showHud || !target.discovered || !project(camera, position, projected)) {
                if (target.marker != null) {
                    target.marker.removeFromParent();
                }
                continue;
            }
            if (target.marker == null) {
                target.marker = createMarker();
            }
            if (target.marker.getParent() == null) {
                root.attachChild(target.marker);
            }
            target.marker.setLocalTranslation(projected.x, projected.y, 0);
            target.marker.getChild("Pointer").getLocalRotation().fromAngleNormalAxis(projected.z, Vector3f.UNIT_Z);
        }
    }

    // DKII 0x488F67 and 0x48A17D check the tile on movement. The discovery
    // bit survives a return to fog. Clearing the objective resets it (0x49B056).
    private static final class Target {
        private Point tile;
        private boolean discovered;
        private Node marker;

        void observe(Vector3f position, IFogOfWarInformation fog) {
            if (!discovered && fog != null) {
                Point current = WorldUtils.vectorToPoint(position);
                if (!current.equals(tile)) {
                    tile = current;
                    // The Level 19 flyover reveals all three princes temporarily.
                    discovered = fog.isPermanentlyExplored(tile);
                }
            }
        }
    }

    // Intersect the ray from screen centre with the HUD boundary (DKII 0x41FEB0).
    // Keep homogeneous coordinates so a target behind the camera stays on its side.
    static boolean project(Camera camera, Vector3f position, Vector3f result) {
        float halfWidth = camera.getWidth() / 2f;
        float halfHeight = camera.getHeight() / 2f;
        result.set(position.x, WorldUtils.FLOOR_HEIGHT, position.z);
        float w = camera.getViewProjectionMatrix().multProj(result, result);
        float dx = result.x * halfWidth;
        float dy = result.y * halfHeight;
        if (dx == 0 && dy == 0) {
            return false;
        }
        // GameHUD.xml has a 72px top bar and a 220px bottom panel. The
        // minimap occupies the left 230px and rises above the lower controls.
        float scale = (halfWidth - RADIUS) / Math.abs(dx);
        if (dy > 0) {
            scale = Math.min(scale, (halfHeight - 72 - RADIUS) / dy);
        } else if (dy < 0) {
            scale = Math.min(scale, (halfHeight - 156 - RADIUS) / -dy);
            if (dx < 0 && halfWidth + dx * scale < 230 + RADIUS) {
                float mapTop = (halfHeight - 220 - RADIUS) / -dy;
                float mapRight = (halfWidth - 230 - RADIUS) / -dx;
                scale = Math.max(mapTop, mapRight);
            }
        }
        if (scale <= 0 || w * scale > 1) {
            return false;
        }
        result.set(halfWidth + dx * scale, halfHeight + dy * scale, FastMath.atan2(-dx, dy));
        return true;
    }

    // DKII 0x41FB40 draws texture 38 rotated, then texture 165 upright.
    private Node createMarker() {
        Node marker = new Node("Objective");
        Node pointer = new Node("Pointer");
        pointer.attachChild(picture("arrow", 0));
        marker.attachChild(pointer);
        marker.attachChild(picture("Objective", 1));
        return marker;
    }

    private Picture picture(String name, float depth) {
        Picture picture = new Picture(name);
        picture.setImage(assets, "Textures/GUI/Nav/" + name + ".png", true);
        picture.setWidth(2 * RADIUS);
        picture.setHeight(2 * RADIUS);
        picture.setLocalTranslation(-RADIUS, -RADIUS, depth);
        return picture;
    }

    @Override
    public void close() {
        root.removeFromParent();
        objectives.release();
        targets.clear();
    }
}
