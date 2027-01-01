/*
 * Copyright (C) 2014-2025 OpenKeeper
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
package toniarts.openkeeper.game.sound;

import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Material;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.utils.Point;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What a client hears of a {@link GameEvent}: the sound category and the sound event are picked here, from the
 * thing types of the event, the game logic knows nothing about them.
 */
public final class GameEventSounds {

    private static final short MAIDEN_OF_THE_NEST_ID = 45;
    /**
     * The mentor's speech for a made trap or door, by the object type of its
     * crate. DK II's message 0x1A (table at 0x6A0838), a crate type that is
     * not here has no message
     */
    private static final Map<Integer, Integer> ITEM_MADE_SPEECHES = Map.ofEntries(Map.entry(40, 1397), Map.entry(36, 1398),
            Map.entry(42, 1399), Map.entry(5, 1400), Map.entry(38, 1401), Map.entry(41, 1402), Map.entry(39, 1403),
            Map.entry(44, 1404), Map.entry(37, 1405), Map.entry(43, 1406), Map.entry(52, 1407), Map.entry(54, 1408),
            Map.entry(53, 1409), Map.entry(55, 1410), Map.entry(57, 1411), Map.entry(56, 1412), Map.entry(92, 1487));

    private GameEventSounds() {
        // Static helper
    }

    /**
     * A sound to play
     *
     * @param category the sound category
     * @param eventId the sound event
     * @param position the tile the sound comes from, {@code null} if the sound is not positional
     */
    public record Sound(String category, int eventId, @Nullable Point position) {

    }

    /**
     * The event is not restarted while the previous one of the same entity and type still plays
     */
    public static boolean isExclusive(GameEventType type) {
        return type == GameEventType.CREATURE_HURT || type == GameEventType.TORTURE_WHEEL
                || type == GameEventType.POSSESSED_DIG_BLOCKED || type == GameEventType.CREATURE_REACTED_TO_GAS
                || type == GameEventType.BOULDER_ROLLED || type == GameEventType.BOULDER_IN_WATER
                || type == GameEventType.BOULDER_ON_LAVA;
    }

    /**
     * @return the sounds the event makes, in the order they are played, empty if it makes none
     */
    public static List<Sound> getSounds(GameEvent event, IKwdFile kwdFile) {
        List<Sound> sounds = new ArrayList<>(2);
        String subject = getCategory(kwdFile, event.subjectKind, event.subjectId);
        switch (event.type) {
            case CREATURE_LEVEL_UP ->
                add(sounds, subject, ThingSounds.CREATURE_LEVEL_UP, event.position);
            case PORTAL_UNIQUE_ARRIVED ->
                add(sounds, subject, ThingSounds.ROOM_PORTAL_UNIQUE_ARRIVAL, null);
            case CREATURE_REBELLED ->
                add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.MOODS004.getId(), null);
            case CREATURE_ARRIVED -> { // The Horned Reaper has a sound of its own (0x4872A0)
                Creature creature = kwdFile.getCreature((short) event.subjectId);
                if (creature != null) {
                    add(sounds, subject, creature.getFlags().contains(Creature.CreatureFlag.IS_HORNY)
                            ? ThingSounds.CREATURE_HORNY_ARRIVAL : ThingSounds.CREATURE_ENTRANCE, event.position);
                }
            }
            case CREATURE_LAND ->
                add(sounds, subject, ThingSounds.CREATURE_LAND, event.position);
            case POSSESSED_DIG_BLOCKED ->
                add(sounds, subject, ThingSounds.CREATURE_DIG_BLOCKED, event.position);
            case CREATURE_REACTED_TO_GAS ->
                add(sounds, subject, ThingSounds.CREATURE_GAS_REACTION, event.position);
            case GRAVEYARD_VAMPIRE_RISEN ->
                add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.GRAVE001.getId(), null);
            case CREATURE_LEFT ->
                addCreatureLeftSpeech(sounds, kwdFile.getCreature((short) event.subjectId));
            case CREATURE_HURT -> {
                if (event.subjectKind == ThingFlag.OBJECT && event.subjectId == FiveByFiveRotatedController.OBJECT_HEART_ID) {
                    var heart = kwdFile.getDungeonHeart();
                    if (heart != null) {
                        add(sounds, heart.getSoundCategory(), GlobalType.ROOM_DUNGEON_HEART_DAMAGE.getId(), event.position);
                    }
                } else {
                    add(sounds, subject, ThingSounds.CREATURE_HIT, event.position);
                }
            }
            case JACK_EXPLODED ->
                add(sounds, subject, GlobalType.CREATURE_JACKINBOX_FIREWORKS.getId(), event.position);
            case CREATURE_DIE ->
                add(sounds, subject, ThingSounds.CREATURE_DIE, event.position);
            case PRISON_SKELETON_RISEN ->
                add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.PRISN004.getId(), null);
            case CREATURE_CLAIM_TILE ->
                add(sounds, subject, ThingSounds.CREATURE_CLAIM, event.position);
            case CREATURE_STANDING_GUARD ->
                add(sounds, subject, ThingSounds.CREATURE_GUARD, event.position);
            case CREATURE_STORED_ITEM ->
                add(sounds, subject, ThingSounds.CREATURE_STORE_ITEM, event.position);
            case CREATURE_REINFORCE_WALL ->
                add(sounds, subject, ThingSounds.CREATURE_REINFORCE, event.position);
            case CREATURE_SULK ->
                add(sounds, subject, ThingSounds.CREATURE_SULK, event.position);
            case CREATURE_ARM_TRAP -> // From the worker's own bank, not the trap's (0x4671B0)
                add(sounds, subject, ThingSounds.CREATURE_ARM_TRAP, event.position);
            case CREATURE_BUILD_DOOR -> // From the worker's own bank, not the door's (0x467460)
                add(sounds, subject, ThingSounds.CREATURE_BUILD_DOOR, event.position);
            case CREATURE_STORE_GOLD ->
                add(sounds, getCategory(kwdFile, ThingFlag.OBJECT, ObjectsController.OBJECT_GOLD_ID), ThingSounds.DROP, event.position);
            case MELEE_HIT ->
                addMeleeHit(sounds, event, kwdFile);
            case SPECIAL_ACTIVATED -> {
                int sound = event.subjectKind == ThingFlag.OBJECT
                        ? ThingSounds.getSpecialActivationEvent(event.subjectId) : -1;
                if (sound >= 0) {
                    add(sounds, subject, sound, event.position);
                }
            }
            case PICKED_UP ->
                add(sounds, subject, ThingSounds.PICK_UP, event.position);
            case DROPPED ->
                add(sounds, subject, ThingSounds.DROP, event.position);
            case SLAPPED -> {
                add(sounds, subject, ThingSounds.SLAP, event.position);

                // The slapped object makes a sound of its own, e.g. a chicken squawks
                if (event.subjectKind == ThingFlag.OBJECT) {
                    add(sounds, subject, ThingSounds.OBJECT_SLAPPED, event.position);
                }
            }
            case HAND_SLAP ->
                add(sounds, GlobalCategory.HAND, ThingSounds.SLAP, null);
            case TILES_TAGGED ->
                add(sounds, GlobalCategory.HAND, ThingSounds.TAG, null);
            case SHOT_LAUNCH -> {
                if (event.subjectKind == ThingFlag.CREATURE_SPELL) {
                    var spell = kwdFile.getCreatureSpellById((short) event.subjectId);
                    Shot shot = spell != null ? kwdFile.getShotById(spell.getShotTypeId()) : null;
                    if (shot != null && spell.getSoundEvent() > 0) {
                        add(sounds, shot.getSoundCategory(), spell.getSoundEvent(), event.position);
                    }
                } else {
                    add(sounds, subject, ThingSounds.SHOT_LAUNCH, event.position);
                }
            }
            case SHOT_HIT ->
                addShotHit(sounds, event, kwdFile, subject);
            case SHOT_BOUNCE -> // From the shot's own bank (0x4B5020)
                add(sounds, subject, GlobalType.SPELL_GRENADE_BOUNCE.getId(), event.position);
            case RAISE_DEAD_HIT ->
                add(sounds, subject, GlobalType.SPELL_HIT_CORPSE.getId(), event.position);
            case TRAP_FIRED -> // From the trap's own bank, the Magic Door's trap's too (0x4A80E0, 0x4A55F0)
                add(sounds, kwdFile.getTrapById(event.subjectId).getSoundCategory(), ThingSounds.TRAP_TRIGGER, event.position);
            case IMPS_CREATED ->
                add(sounds, ThingSounds.getCreateImpCategory(kwdFile), ThingSounds.SHOT_LAUNCH, event.position);
            case CALL_TO_ARMS_UNREACHABLE ->
                add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.MISC054.getId(), null);
            case ALARM_RAISED ->
                add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.MISC077.getId(), null);
            case TREMOR_SHAKE ->
                add(sounds, subject, GlobalType.KEEPER_SPELL_RUBBLE.getId(), event.position);
            case WORKSHOP_ITEM_MADE -> {
                // The crate plays the sound from the trap's or the door's own bank (0x4F5240)
                if (event.subjectKind == ThingFlag.DOOR) {
                    add(sounds, kwdFile.getDoorById(event.subjectId).getSoundCategory(), ThingSounds.MANUFACTURED, event.position);
                } else if (event.subjectKind == ThingFlag.TRAP) {
                    add(sounds, kwdFile.getTrapById(event.subjectId).getSoundCategory(), ThingSounds.MANUFACTURED, event.position);
                }
            }
            case WORKSHOP_ITEM_MADE_MESSAGE -> {
                Integer speech = ITEM_MADE_SPEECHES.get(event.subjectId);
                if (speech != null) {
                    add(sounds, SoundCategory.SPEECH_MENTOR, speech, null);
                }
            }
            case NOT_ENOUGH_GOLD -> // Message 0x37 variant 6, which has no speech of its own and takes the default one
                add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.GOLD002.getId(), null);
            case TORTURE_ELECTROCUTED -> {
                add(sounds, subject, ThingSounds.ELECTRIC_CHAIR_ZAP, event.position);
                add(sounds, getCategory(kwdFile, event.targetKind, event.targetId), ThingSounds.CREATURE_ELECTROCUTED,
                        event.position);
            }
            case TORTURE_WHEEL ->
                add(sounds, subject, ThingSounds.CREATURE_TORTURED, event.position);
            case TRAINING_DUMMY_HIT -> // From the dummy's own bank, at every blow (0x4A13F0)
                add(sounds, subject, ThingSounds.TRAINING_DUMMY_HIT, event.position);
            case TORTURE_CONVERTED ->
                add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.TORTC004.getId(), null);
            case TORTURE_CONVERTED_BY_ENEMY ->
                add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.TORTC006.getId(), null);
            case ROOM_TILES_LAID ->
                add(sounds, subject, ThingSounds.ROOM_LAY_TILE, event.position);
            case ROOM_TILE_BUILT ->
                add(sounds, subject, ThingSounds.OBJECT_CREATE, event.position);
            case DUNGEON_HEART_OPENING -> {
                var heart = kwdFile.getDungeonHeart();
                if (heart != null) {
                    add(sounds, heart.getSoundCategory(), ThingSounds.OBJECT_CREATE, event.position);
                }
            }
            case DUNGEON_HEART_DESTROYED -> { // The explosion (0x4DAA10)
                var heart = kwdFile.getDungeonHeart();
                if (heart != null) {
                    add(sounds, heart.getSoundCategory(), GlobalType.ROOM_DUNGEON_HEART_DESTROY.getId(), event.position);
                }
            }
            case ROOM_SOLD ->
                add(sounds, subject, ThingSounds.ROOM_SELL, event.position);
            case MANA_VAULT_CLAIMED ->
                add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.MANA004.getId(), null);
            case MANA_VAULT_LOST ->
                add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.MANA005.getId(), null);
            case PAY_DAY -> // Message 0x2E
                add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.MISC007.getId(), null);
            case ROOM_CAPTURED -> {
                if (event.subjectKind == ThingFlag.ROOM) {
                    add(sounds, SoundCategory.SPEECH_MENTOR,
                            RoomCaptureSpeech.forRoom(kwdFile.getRoomById(event.subjectId)).getId(), null);
                }
            }
            case CHICKEN_KILLED, TRAP_DESTROYED ->
                add(sounds, subject, ThingSounds.DESTROYED, event.position);
            case BOULDER_ROLLED ->
                add(sounds, subject, ThingSounds.BOULDER_ROLL, event.position);
            case BOULDER_TURNED ->
                add(sounds, subject, ThingSounds.BOULDER_HIT_WALL, event.position);
            case BOULDER_HIT_CREATURE ->
                add(sounds, subject, ThingSounds.BOULDER_HIT_CREATURE, event.position);
            case BOULDER_CRUSHED_CREATURE ->
                add(sounds, subject, ThingSounds.BOULDER_CRUSH_CREATURE, event.position);
            case BOULDER_HIT_DOOR ->
                add(sounds, subject, ThingSounds.BOULDER_HIT_DOOR, event.position);
            case BOULDER_HIT_METAL_DOOR ->
                add(sounds, subject, ThingSounds.BOULDER_HIT_METAL_DOOR, event.position);
            case BOULDER_IN_WATER ->
                add(sounds, subject, ThingSounds.BOULDER_IN_WATER, event.position);
            case BOULDER_ON_LAVA ->
                add(sounds, subject, ThingSounds.BOULDER_ON_LAVA, event.position);
            case TERRAIN_DESTROYED ->
                add(sounds, subject, ThingSounds.DESTROYED, event.position);
            case TERRAIN_CONVERTED ->
                add(sounds, subject, ThingSounds.TERRAIN_COMPLETE, event.position);
            case CASINO_JACKPOT_ANNOUNCED ->
                add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.CASIN001.getId(), null);
            case CASINO_DISCO_END ->
                add(sounds, subject, ThingSounds.ROOM_CASINO_DISCO_OVER, event.position);
            case CASINO_FIREWORKS ->
                add(sounds, GlobalCategory.EFFECTS, ThingSounds.FIREWORKS, event.position);
            case CASINO_DISCO_START ->
                add(sounds, subject, ThingSounds.ROOM_CASINO_DISCO_MUSIC, null); // Looped, DiscoViewState plays it and sets its volume
            case CASINO_JACKPOT -> {
                // The effect is the view's
            }
            case CREATURE_SACRIFICED ->
                add(sounds, subject, ThingSounds.CREATURE_SACRIFICE, event.position);
            case SACRIFICE_SPEECH ->
                addSacrificeSpeech(sounds, event.subjectId);
        }
        return sounds;
    }

    /**
     * The impact is heard at the attacker, followed by the attacker's grunt.
     */
    private static void addMeleeHit(List<Sound> sounds, GameEvent event, IKwdFile kwdFile) {
        Creature attacker = event.subjectKind == ThingFlag.CREATURE ? kwdFile.getCreature((short) event.subjectId) : null;
        if (attacker == null) {
            return;
        }
        String weapon = CombatSounds.getWeaponCategory(attacker.getMeleeAttackType());
        if (weapon == null) {
            return; // No sound at all, not even the grunt
        }
        int impact = CombatSounds.getMeleeImpactEvent(getMaterial(kwdFile, event.targetKind, event.targetId));
        if (impact >= 0) {
            add(sounds, weapon, impact, event.position);
        }
        add(sounds, attacker.getSoundCategory(), ThingSounds.CREATURE_HIT, event.position);
    }

    /**
     * The impact of a shot on a creature, only for the shots that recoil the victim.
     */
    private static void addShotHit(List<Sound> sounds, GameEvent event, IKwdFile kwdFile, @Nullable String category) {
        Shot shot = event.subjectKind == ThingFlag.SHOT ? kwdFile.getShotById((short) event.subjectId) : null;
        if (shot == null || !shot.getFlags().contains(Shot.ShotFlag.RECOIL) || event.targetKind != ThingFlag.CREATURE) {
            return;
        }
        add(sounds, category, CombatSounds.getShotImpactEvent(getMaterial(kwdFile, event.targetKind, event.targetId)),
                event.position);
    }

    /**
     * DK II's message 0x47: speech 1 is the mentor's reply to a sacrifice that completed no recipe, speeches 2 to 46
     * are the temple speeches the recipes name
     */
    private static void addSacrificeSpeech(List<Sound> sounds, int speechId) {
        if (speechId == 1) {
            add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.MISC075.getId(), null);
        } else if (speechId >= 2 && speechId <= 46) {
            add(sounds, SoundCategory.SPEECH_MENTOR, MentorType.TEMPL001.getId() + speechId - 2, null);
        }
    }

    /**
     * The mentor names the creature type that left, like DK II (message 0x14 in 0x4C4600). The Maiden of the
     * Nest leaves without a word. In the creature data the speech is the third of the mood speeches, after the
     * unhappy and the angry ones.
     */
    private static void addCreatureLeftSpeech(List<Sound> sounds, @Nullable Creature creature) {
        if (creature != null && creature.getCreatureId() != MAIDEN_OF_THE_NEST_ID && creature.getAngerStringIdPay() != 0) {
            add(sounds, SoundCategory.SPEECH_MENTOR, creature.getAngerStringIdPay() + 1, null);
        }
    }

    private static void add(List<Sound> sounds, @Nullable String category, int eventId, @Nullable Point position) {
        if (category != null && !category.isEmpty()) {
            sounds.add(new Sound(category, eventId, position));
        }
    }

    /**
     * @return the sound category of the thing type, {@code null} if it has none
     */
    @Nullable
    private static String getCategory(IKwdFile kwdFile, @Nullable ThingFlag kind, int id) {
        if (kind == null) {
            return null;
        }
        return switch (kind) {
            case CREATURE -> {
                Creature creature = kwdFile.getCreature((short) id);
                yield creature != null ? creature.getSoundCategory() : null;
            }
            case OBJECT -> {
                GameObject object = kwdFile.getObject(id);
                yield object != null ? object.getSoundCategory() : null;
            }
            case ROOM -> {
                var room = kwdFile.getRoomById(id);
                yield room != null ? room.getSoundCategory() : null;
            }
            case TERRAIN -> {
                var terrain = kwdFile.getTerrain((short) id);
                yield terrain != null ? terrain.getSoundCategory() : null;
            }
            case SHOT -> {
                Shot shot = kwdFile.getShotById((short) id);
                yield shot != null ? shot.getSoundCategory() : null;
            }
            case KEEPER_SPELL -> {
                KeeperSpell keeperSpell = kwdFile.getKeeperSpellById(id);
                yield keeperSpell != null ? keeperSpell.getSoundCategory() : null;
            }
            case TRAP -> {
                Trap trap = kwdFile.getTrapById(id);
                yield trap != null ? trap.getSoundCategory() : null;
            }
            default ->
                null;
        };
    }

    /**
     * @return the material of a creature, door, trap or object type, {@code null} if there is none
     */
    @Nullable
    private static Material getMaterial(IKwdFile kwdFile, @Nullable ThingFlag kind, int id) {
        if (kind == null) {
            return null;
        }
        return switch (kind) {
            case CREATURE -> {
                Creature creature = kwdFile.getCreature((short) id);
                yield creature != null ? creature.getMaterial() : null;
            }
            case DOOR -> {
                Door door = kwdFile.getDoorById(id);
                yield door != null ? door.getMaterial() : null;
            }
            case TRAP -> {
                Trap trap = kwdFile.getTrapById(id);
                yield trap != null ? trap.getMaterial() : null;
            }
            case OBJECT -> {
                GameObject object = kwdFile.getObject(id);
                yield object != null ? object.getMaterial() : null;
            }
            default ->
                null;
        };
    }
}
