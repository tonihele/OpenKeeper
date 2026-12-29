package toniarts.openkeeper.game.logic;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.controller.entity.IEntityController;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.Effect;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.*;

class DeathSoundTest {
    private final DefaultEntityData entityData = new DefaultEntityData();
    private final List<GameEvent> killed = new ArrayList<>();
    private Effect explosion = new Effect();
    private final List<Integer> effects = new ArrayList<>();
    private final List<Float> effectYaw = new ArrayList<>();
    private final IKwdFile level = proxy(IKwdFile.class, (name, args) -> switch (name) {
        case "getImp" -> SoundFixtures.imp();
        case "getCreature" -> (short) args[0] == 1 ? SoundFixtures.imp() : SoundFixtures.jack();
        case "getShotById" -> (short) args[0] == 65 ? SoundFixtures.jackExplosion() : null;
        case "getEffect" -> (int) args[0] == 367 ? explosion : null;
        case "getObject" -> SoundFixtures.object("CHICKEN_BANK");
        default -> null;
    });
    private final ServerGameEventService events = new ServerGameEventService(entityData,
            proxy(PlayerService.class, (name, args) -> {
                if (name.equals("sendEffect")) {
                    effects.add((int) args[0]);
                    effectYaw.add((float) args[4]);
                    assertEquals(new Vector3f(3, 1, 4), args[3]);
                }
                if (name.equals("sendEvent") && args[0] != GameEventType.CREATURE_HURT) {
                    assertNull(args[7]);
                    assertNotNull(entityData.getComponent((EntityId) args[5], Position.class));
                    if (args[0] == GameEventType.JACK_EXPLODED) {
                        assertEquals(List.of(367), effects);
                    }
                    killed.add(new GameEvent((GameEventType) args[0], (GameEvent.ThingFlag) args[1], (int) args[2],
                            (GameEvent.ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]));
                }
                return null;
            }));
    private final HealthSystem system = new HealthSystem(entityData,
            proxy(IEntityPositionLookup.class, (name, args) -> name.equals("getEntityController")
                    ? proxy(IEntityController.class, (method, values) -> {
                        if (method.equals("remove")) entityData.removeEntity((EntityId) args[0]);
                        return null;
                    }) : null),
            Map.of(MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, variable(MiscType.CREATURE_DYING_STATE_DURATION_SECONDS),
                    MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND, variable(MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND),
                    MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND, variable(MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND)),
            null, proxy(ILevelInfo.class, (name, args) -> name.equals("getLevelData") ? level : null),
            List.of(), null, () -> 0, events);

    @AfterEach
    void close() {
        system.stop();
        entityData.close();
    }

    @Test
    void lethalDamageEmitsOneObjectCueThatSurvivesRemoval() {
        EntityId chicken = object(ObjectsController.OBJECT_CHICKEN_ID);
        entityData.setComponent(chicken, new Damage(10));
        system.processTick(0.25f);
        system.processTick(0.25f);
        assertNull(entityData.getComponent(chicken, ObjectComponent.class));
        assertEquals(1, killed.size());
        GameEvent event = killed.getFirst();
        assertEquals(GameEventType.CHICKEN_KILLED, event.type);
        assertEquals(GameEvent.ThingFlag.OBJECT, event.subjectKind);
        assertEquals(ObjectsController.OBJECT_CHICKEN_ID, event.subjectId);
        assertEquals(List.of(new GameEventSounds.Sound("CHICKEN_BANK", ThingSounds.DESTROYED, new Point(3, 4))),
                GameEventSounds.getSounds(event, level));
    }

    @Test
    void nonlethalDamageAndHealingDoNotPlayTheDeathCue() {
        EntityId chicken = object(ObjectsController.OBJECT_CHICKEN_ID);
        entityData.setComponent(chicken, new Damage(3));
        system.processTick(0.25f);
        assertEquals(7, entityData.getComponent(chicken, Health.class).health);
        entityData.setComponent(chicken, new Damage(-3));
        system.processTick(0.25f);
        assertEquals(10, entityData.getComponent(chicken, Health.class).health);
        assertTrue(killed.isEmpty());
    }

    @Test
    void ordinaryRemovalDoesNotPlayTheDeathCue() {
        EntityId chicken = object(ObjectsController.OBJECT_CHICKEN_ID);
        system.processTick(0.25f);
        entityData.removeEntity(chicken);
        system.processTick(0.25f);
        assertTrue(killed.isEmpty());
    }

    @Test
    void otherDestroyedObjectsDoNotBecomeChickenDeaths() {
        EntityId object = object((short) 4);
        entityData.setComponent(object, new Damage(10));
        system.processTick(0.25f);
        assertNull(entityData.getComponent(object, ObjectComponent.class));
        assertTrue(killed.isEmpty());
    }

    @Test
    void impLeavesOnePairOfLimbsAndBloodAtTheFatalHitWithoutACorpse() {
        EntityId imp = creature((short) 1);
        entityData.setComponent(imp, new Damage(1));
        system.processTick(0.25f);
        assertTrue(effects.isEmpty());

        entityData.setComponents(imp, new Position(1.5f, new Vector3f(3, 1, 4)), new Damage(9));
        system.processTick(0.25f);
        assertNull(entityData.getComponent(imp, CreatureComponent.class));
        assertNull(entityData.getComponent(imp, Position.class));
        system.processTick(0.25f);
        // Either limb effect starts 228 on the client. A separate mana event would double it.
        assertEquals(2, effects.size());
        assertTrue(effects.getFirst() == 226 || effects.getFirst() == 227);
        assertEquals(229, effects.getLast());
        assertEquals(List.of(1.5f, 1.5f), effectYaw);
    }

    @Test
    void frozenImpOnlyShatters() {
        EntityId imp = creature((short) 1);
        entityData.setComponents(imp, new Frozen(0, 10), new Damage(10));
        system.processTick(0.25f);
        assertNull(entityData.getComponent(imp, CreatureComponent.class));
        assertEquals(List.of(260), effects);
    }

    @Test
    void removingAnImpWithoutKillingItProducesNoDeathEffect() {
        EntityId imp = creature((short) 1);
        system.processTick(0.25f);
        entityData.removeEntity(imp);
        system.processTick(0.25f);
        assertTrue(effects.isEmpty());
    }

    @Test
    void jackExplodesOnceAtHisLastPositionOnlyOnLethalDamage() {
        EntityId jack = creature((short) 46);
        entityData.setComponent(jack, new Damage(1));
        system.processTick(0.25f);
        assertTrue(effects.isEmpty());
        assertTrue(killed.isEmpty());

        entityData.setComponent(jack, new Damage(9));
        system.processTick(0.25f);
        system.processTick(0.25f);
        assertNull(entityData.getComponent(jack, CreatureComponent.class));
        assertEquals(List.of(367), effects);
        assertEquals(1, killed.size());
        GameEvent event = killed.getFirst();
        assertEquals(GameEventType.JACK_EXPLODED, event.type);
        assertEquals(GameEvent.ThingFlag.CREATURE, event.subjectKind);
        assertEquals(46, event.subjectId);
        assertEquals(List.of(new GameEventSounds.Sound("JACK_BANK", 844, new Point(3, 4))),
                GameEventSounds.getSounds(event, level));
    }

    @Test
    void missingExplosionEffectLeavesJackSilent() {
        explosion = null;
        EntityId jack = creature((short) 46);
        entityData.setComponent(jack, new Damage(10));
        system.processTick(0.25f);
        assertNull(entityData.getComponent(jack, CreatureComponent.class));
        assertTrue(effects.isEmpty());
        assertTrue(killed.isEmpty());
    }

    @Test
    void anotherCreatureLeavingNoBodyDoesNotExplode() {
        entityData.setComponent(creature((short) 12), new Damage(10));
        system.processTick(0.25f);
        assertTrue(effects.isEmpty());
        assertTrue(killed.isEmpty());
    }

    private EntityId creature(short creatureId) {
        EntityId id = entityData.createEntity();
        CreatureComponent creature = new CreatureComponent();
        creature.creatureId = creatureId;
        entityData.setComponents(id, creature, new Health(10, 10), new Position(0, new Vector3f(3, 1, 4)));
        return id;
    }

    private EntityId object(short objectId) {
        EntityId id = entityData.createEntity();
        entityData.setComponents(id, new ObjectComponent(objectId, null), new Health(10, 10),
                new Position(0, new Vector3f(3, 1, 4)));
        return id;
    }

    private static toniarts.openkeeper.tools.convert.map.Variable.MiscVariable variable(MiscType type) {
        return CreatureSleepFixtures.variable(type, 1);
    }

    private interface Call { Object invoke(String name, Object[] args); }
    private static <T> T proxy(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> call.invoke(method.getName(), args)));
    }
}
