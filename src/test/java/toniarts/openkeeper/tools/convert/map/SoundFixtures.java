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

    public static Creature animatedCreature(String soundCategory, Creature.AnimationType animation, ArtResource art) {
        Creature creature = creature(soundCategory);
        creature.setFlags(java.util.EnumSet.noneOf(Creature.CreatureFlag.class));
        creature.setAnimation(animation, art);
        return creature;
    }

    public static Creature jack() {
        Creature jack = creature("JACK_BANK");
        jack.setFlags(java.util.EnumSet.noneOf(Creature.CreatureFlag.class));
        return jack;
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

    public static Shot shot(Shot.ProcessType processType, String soundCategory) {
        Shot shot = new Shot();
        shot.setProcessType(processType);
        shot.setSoundCategory(soundCategory);
        return shot;
    }

    public static Trap trap(String soundCategory) {
        Trap trap = new Trap();
        trap.setSoundCategory(soundCategory);
        return trap;
    }

    /** A fighter with a melee weapon, a body material and a mood speech */
    public static Creature fighter(String soundCategory, short creatureId, Creature.AttackType melee, Material material,
            int angerStringIdPay) {
        Creature creature = creature(soundCategory);
        creature.setCreatureId(creatureId);
        creature.setMeleeAttackType(melee);
        creature.setMaterial(material);
        creature.setAngerStringIdPay(angerStringIdPay);
        return creature;
    }

    public static GameObject object(String soundCategory, Material material) {
        GameObject object = object(soundCategory);
        object.setMaterial(material);
        return object;
    }

    public static Door door(Material material) {
        Door door = new Door();
        door.setMaterial(material);
        return door;
    }

    public static Trap trap(Material material) {
        Trap trap = new Trap();
        trap.setMaterial(material);
        return trap;
    }

    public static Shot shot(String soundCategory, Shot.ShotFlag... flags) {
        Shot shot = shot(Shot.ProcessType.values()[0], soundCategory);
        java.util.EnumSet<Shot.ShotFlag> set = java.util.EnumSet.noneOf(Shot.ShotFlag.class);
        set.addAll(java.util.List.of(flags));
        shot.setFlags(set);
        return shot;
    }

    public static KeeperSpell keeperSpell(String soundCategory, KeeperSpell.KeeperSpellFlag... flags) {
        KeeperSpell spell = new KeeperSpell();
        spell.setSoundCategory(soundCategory);
        java.util.EnumSet<KeeperSpell.KeeperSpellFlag> set = java.util.EnumSet.noneOf(KeeperSpell.KeeperSpellFlag.class);
        set.addAll(java.util.List.of(flags));
        spell.setFlags(set);
        return spell;
    }

}
