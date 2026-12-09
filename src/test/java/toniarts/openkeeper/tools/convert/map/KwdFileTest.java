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
package toniarts.openkeeper.tools.convert.map;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.tools.convert.map.ArtResource.ArtResourceType;
import toniarts.openkeeper.tools.convert.map.Variable.Availability;
import toniarts.openkeeper.tools.convert.map.Variable.CreatureStats.StatType;
import toniarts.openkeeper.utils.PathUtils;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Loads a complete synthetic map (level info plus all catalogs) through the
 * real parser.
 */
class KwdFileTest {

    @TempDir
    static Path base;

    static IKwdFile kwd;

    @BeforeAll
    static void load() throws IOException {
        kwd = KwdFixtureWorld.write(base);
    }

    @Test
    void levelInfoIsParsed() {
        GameLevel level = kwd.getGameLevel();
        assertEquals("TestLevel", level.getName());
        assertEquals("A test level", level.getDescription());
        assertEquals("Tester", level.getAuthor());
        assertEquals("test@example.com", level.getEmail());
        assertEquals("Some info", level.getInformation());
        assertEquals(66, level.getTriggerId());
        assertEquals(20, level.getTicksPerSec());
        assertEquals(List.of("Hello", "World"), level.getMessages());
        assertEquals("LevelSound", level.getSoundCategory());
        assertEquals(3, level.getTalismanPieces());
        assertEquals(GameLevel.TextTable.LEVEL_2, level.getTextTableId());
        assertEquals(11, level.getTextTitleId());
        assertEquals(12, level.getTextPlotId());
        assertEquals(Map.of((short) 5, 500, (short) 6, 600), level.getIntroductionOverrideTextIds());
        assertEquals("Terr", level.getTerrainPath());
        assertEquals(4, level.getPlayerCount());
        assertEquals("Hero", level.getHeroName());
        assertEquals(88, level.getSpeechHornyId());
        assertEquals(2, level.getRewardPrev().size());
        assertEquals(GameLevel.LevelReward.ALARM, level.getRewardPrev().get(0));
        assertEquals(2, level.getUnknown().length);
        assertEquals(1234, level.getUnknown()[1]);
        // The effect catalogs are added when the map has no overrides
        assertEquals(MapDataTypeEnum.EFFECT_ELEMENTS, level.getFilePath(MapDataTypeEnum.EFFECT_ELEMENTS).getId());
        assertEquals(KwdFixtureWorld.PATH_COUNT + 2, level.getPaths().size());
    }

    @Test
    void mapTilesAndBridgeTerrains() {
        GameMap map = kwd.getMap();
        assertEquals(3, map.getWidth());
        assertEquals(2, map.getHeight());
        Tile tile = map.getTile(2, 1);
        assertEquals(20, tile.getTerrainId());
        assertEquals(2, tile.getPlayerId());
        assertEquals(Tile.BridgeTerrainType.LAVA, tile.getFlag());
        assertEquals(9, tile.getUnknown());
        assertEquals(Tile.BridgeTerrainType.WATER, map.getTile(1, 0).getFlag());
        // Water and lava are found from the terrain flags
        assertEquals(30, map.getWater().getTerrainId());
        assertEquals(31, map.getLava().getTerrainId());
    }

    @Test
    void terrainIsParsed() {
        Terrain terrain = kwd.getTerrain((short) 20);
        assertEquals("Rock", terrain.getName());
        assertEquals(1.5f, terrain.getDepth());
        assertEquals(2.5f, terrain.getLightHeight());
        assertEquals(java.util.EnumSet.of(Terrain.TerrainFlag.SOLID, Terrain.TerrainFlag.ATTACKABLE), terrain.getFlags());
        assertEquals(14, terrain.getGoldValue());
        assertEquals(900, terrain.getStartingHealth());
        assertEquals(31, terrain.getMaxHealthTypeTerrainId());
        assertEquals(1000, terrain.getMaxHealth());
        assertEquals("Dirt", terrain.getSoundCategory());
        assertEquals("DirtFp", terrain.getSoundCategoryFirstPerson());
        assertEquals(50, terrain.getTerrainLight().getRed());
        assertEquals(1, terrain.getWibbleH());
        assertArrayEquals(new short[]{2, 3, 4}, terrain.getLeanH());
        assertEquals(2, terrain.getSlabLight().getmKPos().y);
        assertEquals(4, terrain.getSlabLight().getRadius());
        assertEquals(10, terrain.getSlabLight().getColor().getRed());
        assertNull(terrain.getSideResource());
        ArtResource complete = terrain.getCompleteResource();
        assertEquals("RockMesh", complete.getName());
        assertEquals(ArtResourceType.TERRAIN_MESH, complete.getType());
        assertEquals(7, complete.getData("unknown_1").intValue());
    }

    @Test
    void artResourceTypesAreParsedFromRooms() {
        Room room = kwd.getRoomById(5);
        ArtResource torch = room.getTorch();
        assertEquals("Torch", torch.getName());
        assertEquals(ArtResourceType.ANIMATING_MESH, torch.getType());
        assertEquals(24, torch.<Number>getData(ArtResource.KEY_FRAMES).intValue());
        assertEquals(12, torch.<Number>getData(ArtResource.KEY_FPS).intValue());
        assertEquals(6, torch.<Number>getData(ArtResource.KEY_START_AF).intValue());
        assertEquals(8, torch.<Number>getData(ArtResource.KEY_END_AF).intValue());
        assertTrue(torch.getFlags().contains(ArtResource.ArtResourceFlag.HAS_START_ANIMATION));
    }

    @Test
    void roomsAreIndexedByIdAndTerrain() {
        Room room = kwd.getRoomById(3);
        assertEquals("Portal", room.getName());
        assertSame(room, kwd.getPortal());
        assertSame(room, kwd.getRoomByTerrain((short) 21));
        assertEquals(750, room.getCost());
        assertEquals(1.5f, room.getTorchHeight());
        assertEquals(List.of(200, 201, 202, 203, 204, 205, 206, 207), room.getEffects());
        assertEquals(List.of((short) 10, (short) 11, (short) 12, (short) 13, (short) 14, (short) 15, (short) 16, (short) 17),
                room.getObjects());
        assertEquals("RoomSound", room.getSoundCategory());
        assertEquals(-2, room.getHealthGain());
        assertSame(kwd.getDungeonHeart(), kwd.getRoomById(5));
        assertEquals(2, kwd.getRooms().size());
        // A room that cannot be on land is bridged by the map's water
        assertSame(kwd.getMap().getWater(), kwd.getTerrainBridge(Tile.BridgeTerrainType.WATER, kwd.getTerrain((short) 21)));
        assertSame(kwd.getMap().getLava(), kwd.getTerrainBridge(Tile.BridgeTerrainType.LAVA, room));
        assertNull(kwd.getTerrainBridge(Tile.BridgeTerrainType.WATER, kwd.getTerrain((short) 20)));
        assertNull(kwd.getTerrainBridge(Tile.BridgeTerrainType.WATER, (Room) null));
        assertNull(kwd.getTerrainBridge(Tile.BridgeTerrainType.WATER, kwd.getRoomById(5)));
    }

    @Test
    void doorsAndTrapsAreParsed() {
        Door door = kwd.getDoorById(2);
        assertEquals("Wooden", door.getName());
        assertEquals(2, door.getHeight());
        assertEquals(200, door.getHealth());
        assertEquals(120, door.getGoldCost());
        assertEquals("DoorSound", door.getSoundCategory());
        assertEquals(1, kwd.getDoors().size());

        Trap trap = kwd.getTrapById(4);
        assertEquals("Boulder", trap.getName());
        assertEquals(1f, trap.getHeight());
        assertEquals(300, trap.getHealth());
        assertEquals(0.5f, trap.getShotDelay());
        assertEquals("TrapSound", trap.getSoundCategory());
        assertEquals(1, kwd.getTraps().size());
    }

    @Test
    void objectsAndSpellsAreParsed() {
        GameObject object = kwd.getObject(7);
        assertEquals("Gem", object.getName());
        assertEquals(0.5f, object.getAirFriction());
        assertEquals("ObjSound", object.getSoundCategory());
        assertSame(object, kwd.getLevelGem());
        assertEquals(1, kwd.getObjectList().size());

        CreatureSpell creatureSpell = kwd.getCreatureSpellById((short) 9);
        assertEquals("Fireball", creatureSpell.getName());
        assertEquals(8f, creatureSpell.getRange());
        assertEquals(2f, creatureSpell.getRechargeTime());

        KeeperSpell keeperSpell = kwd.getKeeperSpellById(6);
        assertEquals("Lightning", keeperSpell.getName());
        assertEquals("SpellSound", keeperSpell.getSoundCategory());
        assertEquals("GuiSound", keeperSpell.getSoundCategoryGui());
        assertEquals(2f, keeperSpell.getRechargeTime());
        assertEquals(1, kwd.getKeeperSpells().size());
    }

    @Test
    void effectsAndShotsAreParsed() {
        Effect effect = kwd.getEffect(40);
        assertEquals("Puff", effect.getName());
        assertEquals(List.of(41, 42), effect.getGenerateIds());
        assertEquals(-5, effect.getLowerHeightLimit());
        assertEquals(1, kwd.getEffects().size());

        EffectElement element = kwd.getEffectElement(50);
        assertEquals("Spark", element.getName());
        assertEquals(0.25f, element.getAirFriction());
        assertEquals(0.5f, element.getElasticity());
        assertEquals(1, kwd.getEffectElements().size());

        Shot shot = kwd.getShotById((short) 12);
        assertEquals("Arrow", shot.getName());
        assertEquals(0.5f, shot.getAirFriction());
        assertEquals("ShotSound", shot.getSoundCategory());
        assertEquals(11f, shot.getBurnDuration());
        assertEquals(1, kwd.getShots().size());
    }

    @Test
    void creaturesAreParsed() {
        Creature imp = kwd.getImp();
        assertNotNull(imp);
        assertEquals("Imp", imp.getName());
        assertSame(imp, kwd.getCreature((short) 1));
        Creature dwarf = kwd.getDwarf();
        assertEquals("Dwarf", dwarf.getName());
        assertEquals(3, kwd.getCreatureList().size());

        Creature horny = kwd.getCreature((short) 3);
        assertEquals("Horned", horny.getName());
        assertEquals("Translation", horny.getTranslationSoundGategory());
        assertEquals("CreatureSound", horny.getSoundCategory());
        assertEquals(777, horny.getAttributes().getHp());
        assertEquals(60, horny.getAttributes().getTimeAwake());
        assertEquals(1.5f, horny.getShotDelay());
        assertEquals("Walk", horny.getAnimation(Creature.AnimationType.WALK).getName());
        assertNull(horny.getAnimation(Creature.AnimationType.RUN));
        assertEquals(Creature.AttractionType.ROOM, horny.getAttractions()[0].getType());
        assertEquals(7, horny.getAttractions()[0].getRoomId());
        assertEquals(9, horny.getAttractions()[0].getRoomSize());
        assertEquals(Creature.AttractionType.GOLD, horny.getAttractions()[1].getType());
        assertEquals((0x01 << 8) | 0x12, horny.getAttractions()[1].getAmount());
        // The spell with id 0 is dropped
        assertEquals(2, horny.getSpells().size());
        assertEquals(20, horny.getSpells().get(0).getCreatureSpellId());
        assertTrue(horny.getSpells().get(0).isPlayAnimation());
        assertEquals(48, horny.getFootstepFrames().length);
        assertEquals(105, horny.getFootstepFrames()[5].getRight());
        // The extra bytes exist only on the bigger creature
        assertNull(horny.getUnknownExtraBytes());
        Creature extra = kwd.getCreature((short) 2);
        assertEquals(80, extra.getUnknownExtraBytes().length);
        assertEquals(0, extra.getUnknownExtraBytes()[0]);
        assertEquals(79, extra.getUnknownExtraBytes()[79]);
        assertEquals(7, extra.getUnknown());
        assertEquals(0.5f, extra.getUnknown_1());
    }

    @Test
    void playersAreParsed() {
        Player player = kwd.getPlayer((short) 1);
        assertEquals("Keeper 1", player.getName());
        assertEquals(5000, player.getStartingGold());
        assertTrue(player.isAi());
        assertEquals(66, player.getTriggerId());
        assertEquals(1200, player.getStartingCameraX());
        assertEquals(3400, player.getStartingCameraY());
        assertEquals(AI.AIType.MASTER_KEEPER, player.getAiAttributes().getAiType());
        assertEquals(7, player.getAiAttributes().getSpeed());
        assertFalse(kwd.getPlayer((short) 0).isAi());
        assertEquals(2, kwd.getPlayers().size());
    }

    @Test
    void thingsAreGroupedByType() {
        Thing.Object object = kwd.getThings(Thing.Object.class).get(0);
        assertEquals(8, object.getPosX());
        assertEquals(9, object.getPosY());
        assertEquals(7, object.getObjectId());
        assertEquals(3, object.getPlayerId());
        assertEquals(250, object.getMoneyAmount());
        assertEquals(1, object.getKeeperSpellId());

        Thing.Trap trap = kwd.getThings(Thing.Trap.class).get(0);
        assertEquals(4, trap.getTrapId());
        assertEquals(3, trap.getNumberOfShots());

        Thing.Door door = kwd.getThings(Thing.Door.class).get(0);
        assertEquals(2, door.getDoorId());
        assertEquals(77, door.getTriggerId());

        List<Thing.ActionPoint> points = kwd.getThings(Thing.ActionPoint.class);
        assertEquals(2, points.size());
        assertEquals("Start", points.get(0).getName());
        assertEquals(1, points.get(0).getStartX());
        assertEquals(4, points.get(0).getEndY());
        assertEquals(2, points.get(0).getNextWaypointId());

        Thing.NeutralCreature neutral = kwd.getThings(Thing.NeutralCreature.class).get(0);
        assertEquals(500, neutral.getGoldHeld());
        assertEquals(1000, neutral.getInitialHealth());
        Thing.GoodCreature good = kwd.getThings(Thing.GoodCreature.class).get(0);
        assertEquals(2000, good.getInitialHealth());
        assertEquals(600, good.getGoldHeld());
        Thing.KeeperCreature keeper = kwd.getThings(Thing.KeeperCreature.class).get(0);
        assertEquals(3000, keeper.getInitialHealth());
        assertEquals(2, keeper.getPlayerId());

        Thing.HeroParty party = kwd.getThings(Thing.HeroParty.class).get(0);
        assertEquals("Party", party.getName());
        assertEquals(2, party.getHeroPartyMembers().size());
        assertEquals(5, party.getHeroPartyMembers().get(1).getCreatureId());

        Thing.DeadBody body = kwd.getThings(Thing.DeadBody.class).get(0);
        assertEquals(2, body.getCreatureId());
        Thing.EffectGenerator generator = kwd.getThings(Thing.EffectGenerator.class).get(0);
        assertEquals(List.of(40, 0, 0, 0), generator.getEffectIds());
        Thing.Room thingRoom = kwd.getThings(Thing.Room.class).get(0);
        assertEquals(3, thingRoom.getPlayerId());
        Thing.Camera camera = kwd.getThings(Thing.Camera.class).get(0);
        assertEquals(1.5f, camera.getPosition().x);
        assertTrue(kwd.getThings(Thing.class).isEmpty());
    }

    @Test
    void triggersAreParsedAndLinked() {
        assertEquals(2, kwd.getTriggers().size());
        TriggerGeneric generic = (TriggerGeneric) kwd.getTrigger(10);
        assertEquals(TriggerGeneric.TargetType.PLAYER_GOLD, generic.getType());
        assertEquals(TriggerGeneric.ComparisonType.GREATER_THAN, generic.getTargetValueComparison());
        assertEquals(4, generic.getRepeatTimes());
        assertEquals(11, generic.getIdNext());
        assertEquals(12, generic.getIdChild());
        assertEquals(1500, generic.getUserData("value").intValue());
        TriggerAction action = (TriggerAction) kwd.getTrigger(11);
        assertEquals(TriggerAction.ActionType.CREATE_CREATURE, action.getType());
        assertEquals(3, action.getUserData("creatureId").intValue());
        assertEquals(300, action.getUserData("posX").intValue());
        assertNull(kwd.getTrigger(999));
    }

    @Test
    void variablesAreSortedByKind() {
        Map<Integer, Variable.CreaturePool> pool = kwd.getCreaturePool((short) 1);
        assertEquals(40, pool.get(3).getValue());
        assertNull(kwd.getCreaturePool((short) 9));

        assertEquals(1, kwd.getAvailabilities().size());
        Availability availability = kwd.getAvailabilities().get(0);
        assertEquals(Availability.AvailabilityType.ROOM, availability.getType());
        assertEquals(Availability.AvailabilityValue.AVAILABLE, availability.getValue());
        assertEquals(1, kwd.getResearchOrder().size());
        assertEquals(80, kwd.getResearchOrder().get(0).getResearchPoints());
        assertEquals(1, kwd.getSacrifices().size());
        assertEquals(5, kwd.getSacrifices().get(0).getRewardValue());
        assertEquals(1, kwd.getPlayerAlliances().size());
        assertEquals(101, kwd.getCreatureStats(2).get(StatType.HEALTH).getValue());
        assertNull(kwd.getCreatureStats(7));
        assertEquals(55, kwd.getCreatureFirstPersonStats().get(StatType.HEALTH).getValue());
        assertEquals(25, kwd.getVariables().get(Variable.MiscVariable.MiscType.ENTRANCE_GENERATION_SPEED_SECONDS).getValue());
    }
}
