package toniarts.openkeeper.game.sound;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.state.session.PlayerService;
import java.util.ArrayList;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.CreatureSpell;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.utils.Point;

import com.jme3.math.Vector3f;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The game logic only creates {@link GameEvent}s, what the client makes of them is the client's matter.
 */
class GameEventTest {

    private EntityData entityData;
    private ServerGameEventService service;
    private final List<Object[]> sent = new ArrayList<>();

    @Test
    void gasReactionUsesTheWorkersOwnBankAndAnExclusivePositionalVoice() {
        short workerId = 1;
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) ->
                        method.getName().equals("getCreature") && (short) args[0] == workerId
                                ? SoundFixtures.creature("WORKER_BANK") : null);
        Point tile = new Point(2, 3);
        GameEventType type = GameEventType.CREATURE_REACTED_TO_GAS;
        GameEvent event = new GameEvent(type, ThingFlag.CREATURE, workerId, null, 0, new EntityId(1), tile);

        assertEquals(List.of(new GameEventSounds.Sound("WORKER_BANK", 0x336, tile)), GameEventSounds.getSounds(event, level));
        assertTrue(GameEventSounds.isExclusive(type));
    }

    @Test
    void creatureReleaseWithMissingDataOrZeroEventStaysSilent() {
        CreatureSpell[] spells = {ShotFixtures.withSoundEvent(ShotFixtures.creatureSpell((short) 1,
                EnumSet.noneOf(CreatureSpell.CreatureSpellFlag.class), CreatureSpell.AlternativeShot.NONE, (short) 1, 0), 0x115)};
        Shot[] shots = {ShotFixtures.withSoundCategory(ShotFixtures.fireball(), "SHOT_BANK")};
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getCreatureSpellById" -> spells[0];
                    case "getShotById" -> shots[0];
                    default -> null;
                });
        GameEvent event = new GameEvent(GameEventType.SHOT_LAUNCH, ThingFlag.CREATURE_SPELL, 1,
                null, 0, null, new Point(2, 3));
        assertEquals(List.of(new GameEventSounds.Sound("SHOT_BANK", 0x115, new Point(2, 3))),
                GameEventSounds.getSounds(event, level));
        CreatureSpell definition = spells[0];
        spells[0] = null;
        assertTrue(GameEventSounds.getSounds(event, level).isEmpty());
        spells[0] = definition;
        Shot shot = shots[0];
        shots[0] = null;
        assertTrue(GameEventSounds.getSounds(event, level).isEmpty());
        shots[0] = shot;
        ShotFixtures.withSoundEvent(spells[0], 0);
        assertTrue(GameEventSounds.getSounds(event, level).isEmpty());
    }

    @Test
    void keeperHealPlaysTheChoirOnceFromTheSpellBank() {
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getKeeperSpellById" -> (int) args[0] == 10 ? SoundFixtures.keeperSpell("KEEPER_SPELL_HEAL") : null;
                    case "getShotById" -> ShotFixtures.healShot((short) 4, 54);
                    default -> null;
                });
        Point tile = new Point(2, 3);
        GameEvent launch = new GameEvent(GameEventType.SHOT_LAUNCH, ThingFlag.KEEPER_SPELL, 10, null, 0, null, tile);
        GameEvent hit = new GameEvent(GameEventType.SHOT_HIT, ThingFlag.SHOT, 4, ThingFlag.CREATURE, 1, new EntityId(1), tile);

        assertEquals(List.of(new GameEventSounds.Sound("KEEPER_SPELL_HEAL", 239, tile)), GameEventSounds.getSounds(launch, level));
        assertTrue(GameEventSounds.getSounds(hit, level).isEmpty());
    }

    @Test
    void aGenericShotLaunchStillUsesItsOrdinaryLaunchEvent() {
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> method.getName().equals("getShotById")
                        ? ShotFixtures.withSoundCategory(ShotFixtures.fireball(), "SHOT_BANK") : null);
        GameEvent event = new GameEvent(GameEventType.SHOT_LAUNCH, ThingFlag.SHOT, 1,
                null, 0, null, new Point(2, 3));
        assertEquals(List.of(new GameEventSounds.Sound("SHOT_BANK", 0xEF, new Point(2, 3))),
                GameEventSounds.getSounds(event, level));
    }

    @Test
    void aBounceOfAShotPlaysTheBounceFromTheShotsOwnBank() {
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> method.getName().equals("getShotById")
                        ? ShotFixtures.withSoundCategory(ShotFixtures.grenade(), "SPELL_GRENADE") : null);
        GameEvent event = new GameEvent(GameEventType.SHOT_BOUNCE, ThingFlag.SHOT, ShotFixtures.GRENADE_ID,
                null, 0, null, new Point(2, 3));
        assertEquals(List.of(new GameEventSounds.Sound("SPELL_GRENADE", 340, new Point(2, 3))),
                GameEventSounds.getSounds(event, level));
    }

    @BeforeEach
    void setUp() {
        entityData = new DefaultEntityData();
        PlayerService playerService = (PlayerService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{PlayerService.class}, (proxy, method, args) -> {
                    if (method.getName().equals("sendEvent")) {
                        sent.add(args);
                    }
                    return null;
                });
        service = new ServerGameEventService(entityData, playerService);
    }

    @Test
    void uniquePortalArrivalUsesTheAuthoredPortalBankForEveryoneWithoutAPosition() {
        service.emit(GameEventType.PORTAL_UNIQUE_ARRIVED, ThingFlag.ROOM, 25, (Point) null);
        assertEquals(1, sent.size());
        Object[] args = sent.getFirst();
        assertNull(args[7], "The native request has no owner-only audience gate");
        GameEvent event = new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]);
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, values) ->
                        method.getName().equals("getRoomById") && (int) values[0] == 25
                                ? SoundFixtures.room("CUSTOM_PORTAL") : null);
        assertEquals(List.of(new GameEventSounds.Sound("CUSTOM_PORTAL", 0x34B, null)),
                GameEventSounds.getSounds(event, level));
        IKwdFile missing = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, values) -> null);
        assertTrue(GameEventSounds.getSounds(event, missing).isEmpty());
    }

    @Test
    void activatedSpecialSoundSurvivesRemovalOfTheCrate() {
        EntityId special = entityData.createEntity();
        entityData.setComponents(special, new ObjectComponent((short) 117, AbstractRoomController.ObjectType.SPECIAL),
                new Position(0, new Vector3f(2, 1, 3)));
        service.emit(GameEventType.SPECIAL_ACTIVATED, special);
        entityData.removeEntity(special);

        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) ->
                        method.getName().equals("getObject") ? SoundFixtures.object("CUSTOM_SPECIAL") : null);
        assertEquals(1, sent.size());
        Object[] args = sent.get(0);
        GameEvent event = new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]);
        assertEquals(List.of(new GameEventSounds.Sound("CUSTOM_SPECIAL", 0x80, new Point(2, 3))),
                GameEventSounds.getSounds(event, kwdFile));
        assertEquals(0x84, ThingSounds.getSpecialActivationEvent(118));
        assertEquals(0x310, ThingSounds.getSpecialActivationEvent(128));
        assertEquals(-1, ThingSounds.getSpecialActivationEvent(1));
    }

    @Test
    void terrainCompletionRoutesTheOriginalTerrainBankAtTheWorkedTile() {
        Point tile = new Point(5, 7);
        service.emit(GameEventType.TERRAIN_CONVERTED, ThingFlag.TERRAIN, 2, tile);
        Object[] args = sent.getFirst();
        GameEvent event = new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]);
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, values) -> method.getName().equals("getTerrain")
                        ? SoundFixtures.terrain((short) values[0] == 2 ? "ORIGINAL_TERRAIN" : "FINISHED_WALL") : null);
        assertEquals(List.of(new GameEventSounds.Sound("ORIGINAL_TERRAIN", ThingSounds.TERRAIN_COMPLETE, tile)),
                GameEventSounds.getSounds(event, kwdFile));
        assertNull(args[7], "The positional cue is sent to all players");
    }

    @Test
    void workerStorageAcknowledgementUsesTheWorkerBankAndPosition() {
        Point worker = new Point(4, 7);
        service.emit(GameEventType.CREATURE_STORED_ITEM, ThingFlag.CREATURE, 1, worker);
        Object[] args = sent.getFirst();
        GameEvent event = new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]);
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, values) -> method.getName().equals("getCreature")
                        ? SoundFixtures.creature("WORKER_BANK") : null);
        assertEquals(List.of(new GameEventSounds.Sound("WORKER_BANK", ThingSounds.CREATURE_STORE_ITEM, worker)),
                GameEventSounds.getSounds(event, kwdFile));
        assertNull(args[7], "The acknowledgement is positional, not an owner-only announcement");
    }

    @Test
    void heartOpeningKeepsItsPositionAndRecipientAndUsesTheRoomBank() {
        Point centre = new Point(3, 4);
        service.emitToPlayer(GameEventType.DUNGEON_HEART_OPENING, centre, (short) 3);
        assertEquals(1, sent.size());
        Object[] args = sent.getFirst();
        assertEquals(centre, args[6]);
        assertEquals((short) 3, args[7], "Opening audio belongs only to the Heart's keeper");
        GameEvent event = new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]);
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, values) -> switch (method.getName()) {
                    case "getDungeonHeart" -> SoundFixtures.room("HEART_ROOM_BANK");
                    case "getObject" -> SoundFixtures.object("CORE_OBJECT_BANK");
                    default -> null;
                });
        assertEquals(List.of(new GameEventSounds.Sound("HEART_ROOM_BANK", ThingSounds.OBJECT_CREATE, centre)),
                GameEventSounds.getSounds(event, kwdFile));
    }

    @Test
    void destroyedHeartExplodesFromTheRoomBank() {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, values) -> method.getName().equals("getDungeonHeart")
                        ? SoundFixtures.room("HEART_ROOM_BANK") : null);
        GameEvent event = new GameEvent(GameEventType.DUNGEON_HEART_DESTROYED, null, 0, null, 0, null, new Point(3, 4));
        assertEquals(List.of(new GameEventSounds.Sound("HEART_ROOM_BANK", 0xF4, new Point(3, 4))),
                GameEventSounds.getSounds(event, kwdFile));
    }

    @Test
    void missingHeartRoomDefinitionDoesNotFallBackToTheCoreObjectBank() {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, values) -> null);
        GameEvent event = new GameEvent(GameEventType.DUNGEON_HEART_OPENING, null, 0, null, 0, null, new Point(3, 4));
        assertTrue(GameEventSounds.getSounds(event, kwdFile).isEmpty());
    }

    @Test
    void guardStandingCueUsesTheGuardCreatureCategoryAndPosition() {
        Point post = new Point(4, 7);
        service.emit(GameEventType.CREATURE_STANDING_GUARD, ThingFlag.CREATURE, 13, post);
        Object[] args = sent.getFirst();
        GameEvent event = new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]);
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, values) -> method.getName().equals("getCreature")
                        ? SoundFixtures.creature("GUARD_CREATURE") : null);
        assertEquals(List.of(new GameEventSounds.Sound("GUARD_CREATURE", ThingSounds.CREATURE_GUARD, post)),
                GameEventSounds.getSounds(event, kwdFile));
        assertNull(args[7], "A positional reaction, not an owner-only announcement");
    }

    @AfterEach
    void tearDown() {
        entityData.close();
    }

    @Test
    void emitCreatesAnEventForEveryone() {
        service.emit(GameEventType.ROOM_SOLD, ThingFlag.ROOM, 7, new Point(3, 4));

        assertEquals(1, sent.size());
        Object[] args = sent.get(0);
        assertEquals(GameEventType.ROOM_SOLD, args[0]);
        assertEquals(ThingFlag.ROOM, args[1]);
        assertEquals(7, args[2]);
        assertEquals(new Point(3, 4), args[6]);
        assertNull(args[7], "No player means everyone");
    }

    @Test
    void emitToPlayerHasNoPlaceAndIsOnlyForThePlayer() {
        service.emitToPlayer(GameEventType.TILES_TAGGED, (short) 2);

        Object[] args = sent.get(0);
        assertNull(args[6]);
        assertNull(args[1]);
        assertEquals((short) 2, args[7]);
    }

    @Test
    void capturedRoomEventCarriesItsTypeOnlyToTheCapturingPlayer() {
        service.emitToPlayer(GameEventType.ROOM_CAPTURED, ThingFlag.ROOM, 42, (short) 3);
        assertEquals(1, sent.size());
        Object[] args = sent.getFirst();
        assertEquals(GameEventType.ROOM_CAPTURED, args[0]);
        assertEquals(ThingFlag.ROOM, args[1]);
        assertEquals(42, args[2]);
        assertNull(args[6], "Narrator speech is not positional");
        assertEquals((short) 3, args[7]);
    }

    @Test
    void entityEventKnowsTheThingTypeOfTheEntity() {
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, new ObjectComponent((short) 5, AbstractRoomController.ObjectType.GOLD),
                new Position(0, new Vector3f(2.4f, 0, 6.2f)));

        service.emit(GameEventType.SLAPPED, entity);

        Object[] args = sent.get(0);
        assertEquals(ThingFlag.OBJECT, args[1]);
        assertEquals(5, args[2]);
        assertEquals(entity, args[5]);
        assertEquals(new Point(2, 6), args[6]);
    }

    @Test
    void entityThatIsNoThingMakesNoEvent() {
        service.emit(GameEventType.SLAPPED, entityData.createEntity(), new Vector3f());

        assertTrue(sent.isEmpty());
    }

    @Test
    void mentorTellsOfAVampireRisenInTheGraveyard() {
        GameEvent event = new GameEvent(GameEventType.GRAVEYARD_VAMPIRE_RISEN, null, 0, null, 0, null, null);

        assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, MentorType.GRAVE001.getId(), null)),
                GameEventSounds.getSounds(event, null));
    }

    @Test
    void storedGoldClinksWithTheGoldsDropSound() {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> method.getName().equals("getObject") && (int) args[0] == 1 ? SoundFixtures.object("OBJECT_GOLD") : null);
        GameEvent event = new GameEvent(GameEventType.CREATURE_STORE_GOLD, ThingFlag.CREATURE, 2, null, 0, null, new Point(4, 5));

        // DK II (0x466AC0) plays the gold object's sound 0xC4 at the creature
        assertEquals(List.of(new GameEventSounds.Sound("OBJECT_GOLD", 0xC4, new Point(4, 5))),
                GameEventSounds.getSounds(event, kwdFile));
    }

    @Test
    void slappedObjectSquawksOnItsOwnCategory() {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> method.getName().equals("getObject") ? SoundFixtures.object("OBJECT_CHICKEN") : null);
        GameEvent event = new GameEvent(GameEventType.SLAPPED, ThingFlag.OBJECT, 3, null, 0, null, new Point(1, 2));

        List<GameEventSounds.Sound> sounds = GameEventSounds.getSounds(event, kwdFile);

        assertEquals(List.of(
                new GameEventSounds.Sound("OBJECT_CHICKEN", ThingSounds.SLAP, new Point(1, 2)),
                new GameEventSounds.Sound("OBJECT_CHICKEN", ThingSounds.OBJECT_SLAPPED, new Point(1, 2))), sounds);
    }

    @Test
    void handSlapIsNotPositional() {
        GameEvent event = new GameEvent(GameEventType.HAND_SLAP, null, 0, null, 0, null, null);

        List<GameEventSounds.Sound> sounds = GameEventSounds.getSounds(event, null);

        assertEquals(List.of(new GameEventSounds.Sound(GlobalCategory.HAND, ThingSounds.SLAP, null)), sounds);
    }

    @Test
    void mentorTellsOfAPrisonerRisenAsASkeleton() {
        GameEvent event = new GameEvent(GameEventType.PRISON_SKELETON_RISEN, null, 0, null, 0, null, null);

        assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, MentorType.PRISN004.getId(), null)),
                GameEventSounds.getSounds(event, null));
    }

    @Test
    void mentorTellsOfAnAlarm() {
        GameEvent event = new GameEvent(GameEventType.ALARM_RAISED, null, 0, null, 0, null, null);

        assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, MentorType.MISC077.getId(), null)),
                GameEventSounds.getSounds(event, null));
    }

    @Test
    void shakenTileRumblesFromTheTremorSpellsBank() {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> method.getName().equals("getKeeperSpellById") ? SoundFixtures.keeperSpell("KEEPER_SPELL_TREMOR") : null);
        GameEvent event = new GameEvent(GameEventType.TREMOR_SHAKE, ThingFlag.KEEPER_SPELL, 8, null, 0, null, new Point(3, 4));

        // DK II (0x510440) plays sound 0x2EC from the spell's bank
        assertEquals(List.of(new GameEventSounds.Sound("KEEPER_SPELL_TREMOR", 0x2EC, new Point(3, 4))), GameEventSounds.getSounds(event, kwdFile));
    }

    @Test
    void madeTrapPlaysItsMadeSoundAtTheCrate() {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> method.getName().equals("getTrapById") ? SoundFixtures.trap("TRAP_GAS") : null);
        GameEvent event = new GameEvent(GameEventType.WORKSHOP_ITEM_MADE, ThingFlag.TRAP, 1, null, 0, null, new Point(3, 4));

        // DK II (0x4F5240) plays sound 0x10F from the trap's bank at the crate
        assertEquals(List.of(new GameEventSounds.Sound("TRAP_GAS", 0x10F, new Point(3, 4))), GameEventSounds.getSounds(event, kwdFile));
    }

    @Test
    void mentorTellsWhichTrapOrDoorWasMade() {

        // DK II's message 0x1A picks the speech by the crate's object type: 5 is the Alarm Trap's crate, "An Alarm Trap
        // has been created in your Workshop", 92 the Guard Post's
        assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, 1400, null)),
                GameEventSounds.getSounds(new GameEvent(GameEventType.WORKSHOP_ITEM_MADE_MESSAGE, null, 5, null, 0, null, null), null));
        assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, 1487, null)),
                GameEventSounds.getSounds(new GameEvent(GameEventType.WORKSHOP_ITEM_MADE_MESSAGE, null, 92, null, 0, null, null), null));
        assertEquals(List.of(),
                GameEventSounds.getSounds(new GameEvent(GameEventType.WORKSHOP_ITEM_MADE_MESSAGE, null, 1, null, 0, null, null), null));
    }

    @Test
    void workerMakesTheSoundOfArmingATrapOrBuildingADoor() {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> method.getName().equals("getCreature") ? SoundFixtures.creature("CREATURE_IMP") : null);

        // DK II plays 0x328 (0x4671B0) and 0x327 (0x467460) from the worker's bank, not 0x10F from the trap's or door's
        assertEquals(List.of(new GameEventSounds.Sound("CREATURE_IMP", 0x328, new Point(3, 4))), GameEventSounds.getSounds(
                new GameEvent(GameEventType.CREATURE_ARM_TRAP, ThingFlag.CREATURE, 1, null, 0, null, new Point(3, 4)), kwdFile));
        assertEquals(List.of(new GameEventSounds.Sound("CREATURE_IMP", 0x327, new Point(3, 4))), GameEventSounds.getSounds(
                new GameEvent(GameEventType.CREATURE_BUILD_DOOR, ThingFlag.CREATURE, 1, null, 0, null, new Point(3, 4)), kwdFile));
    }

    @Test
    void firingTrapPlaysItsTriggerSound() {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> method.getName().equals("getTrapById") ? SoundFixtures.trap("TRAP_SENTRY") : null);
        GameEvent event = new GameEvent(GameEventType.TRAP_FIRED, ThingFlag.TRAP, 1, null, 0, null, new Point(3, 4));

        // DK II (0x4A80E0) plays sound 0xEB from the trap's bank where the trap is
        assertEquals(List.of(new GameEventSounds.Sound("TRAP_SENTRY", 0xEB, new Point(3, 4))), GameEventSounds.getSounds(event, kwdFile));
    }

    @Test
    void mentorSaysThereIsNotEnoughGold() {

        // DK II's message 0x37 variant 6 (0x4C3860, 0x4C33B0) has no speech of its own in the message table and takes
        // the default one, "You do not have enough gold"
        assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, MentorType.GOLD002.getId(), null)),
                GameEventSounds.getSounds(new GameEvent(GameEventType.NOT_ENOUGH_GOLD, null, 0, null, 0, null, null), null));
    }

    @Test
    void sacrificeSpeechIsTheMentorsTempleSpeech() {
        assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, MentorType.MISC075.getId(), null)),
                GameEventSounds.getSounds(new GameEvent(GameEventType.SACRIFICE_SPEECH, null, 1, null, 0, null, null), null));
        assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, MentorType.TEMPL019.getId(), null)),
                GameEventSounds.getSounds(new GameEvent(GameEventType.SACRIFICE_SPEECH, null, 20, null, 0, null, null), null));
        assertTrue(GameEventSounds.getSounds(new GameEvent(GameEventType.SACRIFICE_SPEECH, null, 47, null, 0, null, null), null).isEmpty());
    }

    @Test
    void thingWithoutSoundCategoryMakesNoSound() {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> method.getName().equals("getRoomById") ? SoundFixtures.room(null) : null);
        GameEvent event = new GameEvent(GameEventType.ROOM_SOLD, ThingFlag.ROOM, 3, null, 0, null, new Point(1, 1));

        assertTrue(GameEventSounds.getSounds(event, kwdFile).isEmpty());
    }

    @Test
    void shockOnTheElectricChairZapsTheChairAndTheVictimCries() {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getObject" -> SoundFixtures.object("OBJECT_ELECTRIC_CHAIR");
                    case "getCreature" -> SoundFixtures.creature("CREATURE_TROLL");
                    default -> null;
                });
        GameEvent event = new GameEvent(GameEventType.TORTURE_ELECTROCUTED, ThingFlag.OBJECT, 61, ThingFlag.CREATURE, 10,
                null, new Point(1, 2));

        assertEquals(List.of(
                new GameEventSounds.Sound("OBJECT_ELECTRIC_CHAIR", ThingSounds.ELECTRIC_CHAIR_ZAP, new Point(1, 2)),
                new GameEventSounds.Sound("CREATURE_TROLL", ThingSounds.CREATURE_ELECTROCUTED, new Point(1, 2))),
                GameEventSounds.getSounds(event, kwdFile));
    }

    @Test
    void mentorTellsOfAConversion() {
        GameEvent event = new GameEvent(GameEventType.TORTURE_CONVERTED, null, 0, null, 0, null, null);

        assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, MentorType.TORTC004.getId(), null)),
                GameEventSounds.getSounds(event, null));
    }

    @Test
    void victimOnTheTortureWheelIsNotInterrupted() {
        assertTrue(GameEventSounds.isExclusive(GameEventType.TORTURE_WHEEL));
    }

    @Test
    void onlyHurtIsExclusive() {
        assertTrue(GameEventSounds.isExclusive(GameEventType.CREATURE_HURT));
        assertFalse(GameEventSounds.isExclusive(GameEventType.CREATURE_DIE));
    }
}
