package toniarts.openkeeper.tools.convert.map;

/**
 * Builds map data fixtures with a sound category for tests. Lives in the map package because the setters are
 * {@code protected} (parser-only).
 */
public final class SoundFixtures {

    private SoundFixtures() {
    }

    public static GameObject object(String soundCategory) {
        GameObject object = new GameObject();
        object.setSoundCategory(soundCategory);
        return object;
    }

    public static Creature creature(String soundCategory) {
        Creature creature = new Creature();
        creature.setSoundCategory(soundCategory);
        return creature;
    }

    public static Creature jack() {
        return creatureWithoutBody("JACK_BANK", 0);
    }

    public static Creature creatureWithoutBody(String soundCategory, int deathEffectId) {
        Creature creature = creature(soundCategory);
        creature.setFlags(java.util.EnumSet.noneOf(Creature.CreatureFlag.class));
        creature.setDeathEffectId(deathEffectId);
        return creature;
    }

    public static Shot jackExplosion() {
        Shot shot = shot(Shot.ProcessType.NONE, "");
        shot.setCreationEffectId(367);
        return shot;
    }

    public static Room room(String soundCategory) {
        Room room = new Room();
        room.setSoundCategory(soundCategory);
        return room;
    }

    public static Terrain terrain(String soundCategory) {
        Terrain terrain = new Terrain();
        terrain.setSoundCategory(soundCategory);
        return terrain;
    }

    public static Trap trap(String soundCategory) {
        Trap trap = new Trap();
        trap.setSoundCategory(soundCategory);
        return trap;
    }

    public static Shot shot(Shot.ProcessType processType, String soundCategory) {
        Shot shot = new Shot();
        shot.setProcessType(processType);
        shot.setSoundCategory(soundCategory);
        return shot;
    }

}
