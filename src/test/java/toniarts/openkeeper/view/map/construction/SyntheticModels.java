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
package toniarts.openkeeper.view.map.construction;

import com.jme3.anim.AnimClip;
import com.jme3.anim.AnimComposer;
import com.jme3.anim.TransformTrack;
import com.jme3.asset.AssetInfo;
import com.jme3.asset.AssetKey;
import com.jme3.asset.AssetLoader;
import com.jme3.asset.AssetLocator;
import com.jme3.asset.AssetManager;
import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.material.Material;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Quad;
import com.jme3.texture.Image;
import com.jme3.texture.Texture2D;
import com.jme3.util.BufferUtils;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * An asset manager that has every model of the game ({@code Models/*.j3o}) as
 * a small synthetic one: a node with a quad that wears a flat-lit material
 * with a diffuse map. The name of each asked model is recorded. The textures
 * are 1x1 white images.
 */
public final class SyntheticModels {

    private static final List<String> ASKED = new ArrayList<>();

    private SyntheticModels() {
    }

    public static AssetManager assets() {
        DesktopAssetManager assets = new DesktopAssetManager(true);
        assets.registerLocator("/", Locator.class);
        assets.registerLoader(Loader.class, "j3o");
        assets.registerLocator("/", toniarts.openkeeper.HeadlessApp.PlaceholderTextureLocator.class);
        return assets;
    }

    /**
     * The names of the models asked since the last call, in the order asked
     */
    public static synchronized List<String> asked() {
        List<String> copy = new ArrayList<>(ASKED);
        ASKED.clear();
        return copy;
    }

    private static synchronized void ask(String name) {
        ASKED.add(name);
    }

    public static final class Locator implements AssetLocator {

        @Override
        public void setRootPath(String rootPath) {
            // Nothing is read from the disk
        }

        @Override
        public AssetInfo locate(AssetManager manager, AssetKey key) {
            if (!key.getName().startsWith("Models/") || !key.getName().endsWith(".j3o")) {
                return null;
            }
            return new AssetInfo(manager, key) {
                @Override
                public InputStream openStream() {
                    return new ByteArrayInputStream(new byte[0]);
                }
            };
        }
    }

    public static final class Loader implements AssetLoader {

        @Override
        public Object load(AssetInfo info) {
            String name = info.getKey().getName();
            ask(name.substring("Models/".length(), name.length() - ".j3o".length()));
            Node model = new Node(name);
            // Like the converted models: an animated node over the geometry
            Node animated = new Node("model");
            animated.setUserData(KmfModelLoader.FRAME_FACTOR_FUNCTION, "WRAP");
            AnimClip clip = new AnimClip(KmfModelLoader.DUMMY_ANIM_CLIP_NAME);
            clip.setTracks(new TransformTrack[]{new TransformTrack(animated, new float[]{0, 1},
                new Vector3f[]{new Vector3f(), new Vector3f(0.25f, 0, 0)}, null, null)});
            AnimComposer composer = new AnimComposer();
            composer.addAnimClip(clip);
            animated.addControl(composer);
            Geometry geometry = new Geometry("geometry", new Quad(1, 1));
            Material material = new Material(info.getManager(), "MatDefs/DkLighting/Flat.j3md");
            Texture2D texture = new Texture2D(new Image(Image.Format.RGBA8, 1, 1,
                    BufferUtils.createByteBuffer(4), null, com.jme3.texture.image.ColorSpace.sRGB));
            texture.setKey(new TextureKey("Textures/synthetic.png"));
            material.setTexture("DiffuseMap", texture);
            geometry.setMaterial(material);
            if (name.contains("3dmap_level") || name.contains("Secret_Level")) {
                // The levels of the campaign map: normal, decayed and highlighted
                geometry.setUserData(KmfModelLoader.MATERIAL_ALTERNATIVE_TEXTURES,
                        new java.util.ArrayList<>(List.of("Textures/Level.png", "Textures/Level_D.png", "Textures/Level_E.png")));
            }
            if (name.contains("Alternatives")) {
                // A terrain with alternative textures: decaying or of a random look
                material.setKey(new com.jme3.asset.MaterialKey("Materials/Alternatives_0.j3m"));
                geometry.setUserData(KmfModelLoader.MATERIAL_ALTERNATIVE_TEXTURES,
                        new java.util.ArrayList<>(List.of("Textures/Alternative0.png", "Textures/Alternative1.png",
                                "Textures/Alternative2.png")));
            }
            animated.attachChild(geometry);
            model.attachChild(animated);
            return model;
        }
    }
}
