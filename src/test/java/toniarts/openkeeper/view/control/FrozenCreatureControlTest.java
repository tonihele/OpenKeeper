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

import com.jme3.anim.AnimClip;
import com.jme3.anim.AnimComposer;
import com.jme3.anim.AnimTrack;
import com.jme3.app.SimpleApplication;
import com.jme3.app.state.AppStateManager;
import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.ModelKey;
import com.jme3.asset.TextureKey;
import com.jme3.material.Material;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureFlagFixtures;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.view.PlayerEntityViewState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrozenCreatureControlTest {

    private final Texture skin = texture("Skin.png");
    private final Node scene = new Node();

    @Test
    void frozenCreatureIsHeldAndCoveredInIceUntilItThaws() {
        Creature creature = CreatureFlagFixtures.creature((short) 1, EnumSet.noneOf(Creature.CreatureFlag.class));
        creature.getAnimations().put(Creature.AnimationType.MELEE_ATTACK, new ArtResource("frozen-attack", ArtResource.ArtResourceType.MESH));
        creature.getAnimations().put(Creature.AnimationType.STAND_STILL, new ArtResource("frozen-stand", ArtResource.ArtResourceType.MESH));
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getGameLevel" -> new GameLevel();
                    case "getCreature" -> creature;
                    default -> null;
                });
        SimpleApplication app = new SimpleApplication() {
            @Override
            public void simpleInitApp() {
            }
        };
        DefaultEntityData entityData = new DefaultEntityData();
        PlayerEntityViewState view = new PlayerEntityViewState(kwdFile, assets(), entityData, (short) 3, null, scene);
        view.initialize(new AppStateManager(app), app);
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, new CreatureViewState((short) 1, 0, Creature.AnimationType.MELEE_ATTACK),
                new Position(0, new Vector3f()));
        update(view);
        assertEquals(1, getAnimationSpeed());
        assertSame(skin, getTexture());

        entityData.setComponent(entity, new Frozen(0, 10));
        update(view);
        assertEquals(0, getAnimationSpeed());
        assertTrue(getTexture().getName().contains("CreatureFreeze"));

        // The model of another animation gets the ice too
        entityData.setComponent(entity, new CreatureViewState((short) 1, 0, Creature.AnimationType.STAND_STILL));
        update(view);
        assertEquals("frozen-stand", scene.getChild("body").getParent().getName());
        assertEquals(0, getAnimationSpeed());
        assertTrue(getTexture().getName().contains("CreatureFreeze"));

        entityData.removeComponent(entity, Frozen.class);
        update(view);
        assertEquals(1, getAnimationSpeed());
        assertSame(skin, getTexture());
        view.cleanup();
        entityData.close();
    }

    private void update(PlayerEntityViewState view) {
        view.update(0.1f);
        scene.updateLogicalState(0.1f);
    }

    private double getAnimationSpeed() {
        return scene.getChild("body").getParent().getControl(AnimComposer.class).getGlobalSpeed();
    }

    private Texture getTexture() {
        return ((Geometry) scene.getChild("body")).getMaterial().getTextureParam("DiffuseMap").getTextureValue();
    }

    private DesktopAssetManager assets() {
        return new DesktopAssetManager(true) {
            @Override
            public Spatial loadModel(ModelKey key) {
                Mesh mesh = new Mesh();
                mesh.setBuffer(VertexBuffer.Type.Position, 3, new float[]{0, 0, 0});
                Geometry geometry = new Geometry("body", mesh);
                Material material = new Material(this, "Common/MatDefs/Light/Lighting.j3md");
                material.setTexture("DiffuseMap", skin);
                geometry.setMaterial(material);
                AnimClip clip = new AnimClip(KmfModelLoader.DUMMY_ANIM_CLIP_NAME);
                clip.setTracks(new AnimTrack[0]);
                AnimComposer animComposer = new AnimComposer();
                animComposer.addAnimClip(clip);
                Node model = new Node("model");
                model.setUserData(KmfModelLoader.FRAME_FACTOR_FUNCTION, "WRAP");
                model.attachChild(geometry);
                model.addControl(animComposer);
                Node wrapper = new Node();
                wrapper.attachChild(model);
                return wrapper;
            }

            @Override
            public Texture loadTexture(TextureKey key) {
                return texture(key.getName());
            }
        };
    }

    private static Texture texture(String name) {
        Texture texture = new Texture2D(new Image(Image.Format.RGBA8, 1, 1, BufferUtils.createByteBuffer(4), ColorSpace.Linear));
        texture.setKey(new TextureKey(name));
        texture.setName(name);
        return texture;
    }

}
