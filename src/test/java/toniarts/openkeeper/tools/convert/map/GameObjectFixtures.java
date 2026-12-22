package toniarts.openkeeper.tools.convert.map;

import java.util.EnumSet;
import java.util.List;

/**
 * Builds {@link GameObject} fixtures for tests. Lives in {@code GameObject}'s
 * own package because its setters are {@code protected} (parser-only).
 */
public final class GameObjectFixtures {

    private GameObjectFixtures() {
    }

    public static GameObject gameObject(String name, GameObject.ObjectFlag... flags) {
        EnumSet<GameObject.ObjectFlag> set = EnumSet.noneOf(GameObject.ObjectFlag.class);
        for (GameObject.ObjectFlag flag : flags) {
            set.add(flag);
        }

        GameObject object = new GameObject();
        object.setName(name);
        object.setFlags(set);
        return object;
    }

    public static GameObject gameObject(String name, short objectId, int tooltipStringId, GameObject.ObjectFlag... flags) {
        GameObject object = gameObject(name, flags);
        object.setObjectId(objectId);
        object.setTooltipStringId(tooltipStringId);
        return object;
    }

    public static GameObject gameObject(short objectId, ArtResource meshResource, ArtResource... additionalResources) {
        GameObject object = gameObject("Object " + objectId);
        object.setObjectId(objectId);
        object.setMeshResource(meshResource);
        object.setAdditionalResources(List.of(additionalResources));
        return object;
    }

    /**
     * A piece of furniture
     *
     * @param objectId the object ID
     * @param width the width in tiles
     * @return the object
     */
    public static GameObject furniture(short objectId, float width) {
        GameObject object = gameObject("Object " + objectId);
        object.setObjectId(objectId);
        object.setWidth(width);
        return object;
    }

    /**
     * Gives the object its width, in tiles
     *
     * @param object the object
     * @param width the width
     * @return the same object
     */
    public static GameObject withWidth(GameObject object, float width) {
        object.setWidth(width);
        return object;
    }

    /**
     * Gives the object its health
     *
     * @param object the object
     * @param hp the health
     * @return the same object
     */
    public static GameObject withHp(GameObject object, int hp) {
        object.setHp(hp);
        return object;
    }

    /**
     * An object with an effect of its own
     *
     * @param objectId the object ID
     * @param miscEffectId the effect ID
     * @return the object
     */
    public static GameObject objectWithEffect(short objectId, int miscEffectId) {
        GameObject object = gameObject(objectId, null);
        object.setMiscEffectId(miscEffectId);
        return object;
    }

    public static ArtResource animation(int frames, int fps) {
        ArtResource animation = new ArtResource();
        animation.setData(ArtResource.KEY_FRAMES, frames);
        animation.setData(ArtResource.KEY_FPS, fps);
        return animation;
    }

    /**
     * A gold pile with the three art resources a stored pile changes between
     *
     * @return the object
     */
    public static GameObject goldPile() {
        GameObject object = gameObject("Gold pile", GameObject.ObjectFlag.OBJECT_TYPE_GOLD);
        object.setAdditionalResources(List.of(new ArtResource(), new ArtResource(), new ArtResource()));
        return object;
    }

}
