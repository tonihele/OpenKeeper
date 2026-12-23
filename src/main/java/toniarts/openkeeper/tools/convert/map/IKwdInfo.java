package toniarts.openkeeper.tools.convert.map;

/**
 * Common KWD info
 */
interface IKwdInfo extends Comparable<IKwdInfo> {

    GameMap getMap();

    GameLevel getGameLevel();

    /**
     * Get the name of the level's file, the one the level can be loaded with.
     * A user's map can have another name in {@link #getGameLevel()}
     *
     * @return the file name without the extension
     */
    String getFileName();

}
