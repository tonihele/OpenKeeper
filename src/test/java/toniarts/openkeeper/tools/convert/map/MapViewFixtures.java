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

import toniarts.openkeeper.utils.Color;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The terrains and rooms of a small level for the tests of the map view. The
 * pieces are named, the models are synthetic ones.
 */
public final class MapViewFixtures {

    public static final short ROCK = 1;
    public static final short PATH = 2;
    public static final short CLAIMED = 3;
    public static final short WATER = 4;
    public static final short LAVA = 5;
    public static final short LAIR = 6;
    public static final short WALL = 7;
    public static final short GOLD = 8;
    public static final short LAIR_ROOM_ID = 1;
    public static final short PORTAL_TERRAIN = 9;
    public static final short PORTAL_ROOM_ID = 3;

    private MapViewFixtures() {
    }

    private static ArtResource art(String name) {
        return WorldFixtures.artResource(name, ArtResource.ArtResourceType.MESH, 0);
    }

    private static Terrain terrain(short id, String name, String complete, String side, String top,
            Terrain.TerrainFlag... flags) {
        Terrain terrain = TerrainFixtures.terrain(id, TerrainFixtures.flags(flags), 0, 100, 100, id);
        terrain.setName(name);
        terrain.setCompleteResource(art(complete));
        terrain.setSideResource(art(side));
        terrain.setTopResource(art(top));
        terrain.setLightHeight(1f);
        terrain.setTextureFrames((short) 1);
        terrain.setWibbleH((short) 8);
        terrain.setWibbleV((short) 4);
        terrain.setLeanH(new short[]{4, 4, 4});
        terrain.setLeanV(new short[]{2, 2, 2});
        terrain.setAmbientLight(new Color(40, 50, 60));
        terrain.setTerrainLight(new Color(10, 20, 30));
        terrain.setDestroyedEffectId(0);
        return terrain;
    }

    public static Map<Short, Terrain> terrains() {
        Map<Short, Terrain> terrains = new LinkedHashMap<>();
        terrains.put(ROCK, terrain(ROCK, "Rock", "RockC", "RockS", "RockT", Terrain.TerrainFlag.SOLID,
                Terrain.TerrainFlag.RANDOM_TEXTURE, Terrain.TerrainFlag.TAGGABLE));
        terrains.put(PATH, terrain(PATH, "Path", "PathC", "PathS", "PathT"));
        terrains.put(CLAIMED, terrain(CLAIMED, "Claimed", "ClaimedC", "ClaimedS", "ClaimedT",
                Terrain.TerrainFlag.OWNABLE, Terrain.TerrainFlag.CONSTRUCTION_TYPE_QUAD, Terrain.TerrainFlag.PLAYER_COLOURED_PATH,
                Terrain.TerrainFlag.AMBIENT_LIGHT, Terrain.TerrainFlag.TERRAIN_LIGHT, Terrain.TerrainFlag.AMBIENT_COLOR_RED));
        Terrain water = terrain(WATER, "Water", "WaterC", "WaterS", "WaterT", Terrain.TerrainFlag.WATER,
                Terrain.TerrainFlag.CONSTRUCTION_TYPE_WATER);
        // The surface of the water is an animated alpha texture
        water.setTopResource(WorldFixtures.artResource("WaterT", ArtResource.ArtResourceType.ALPHA, 10,
                ArtResource.ArtResourceFlag.ANIMATING_TEXTURE));
        terrains.put(WATER, water);
        terrains.put(LAVA, terrain(LAVA, "Lava", "LavaC", "LavaS", "LavaT", Terrain.TerrainFlag.LAVA,
                Terrain.TerrainFlag.CONSTRUCTION_TYPE_WATER));
        terrains.put(LAIR, terrain(LAIR, "Lair", "LairC", "LairS", "LairT", Terrain.TerrainFlag.ROOM,
                Terrain.TerrainFlag.OWNABLE));
        terrains.put(WALL, terrain(WALL, "Wall", "WallC", "WallS", "WallT", Terrain.TerrainFlag.SOLID,
                Terrain.TerrainFlag.OWNABLE, Terrain.TerrainFlag.TORCH, Terrain.TerrainFlag.ALLOW_ROOM_WALLS,
                Terrain.TerrainFlag.PLAYER_COLOURED_WALL));
        Terrain gold = terrain(GOLD, "Gold", "GoldC", "GoldS", "GoldT", Terrain.TerrainFlag.SOLID);
        gold.setGoldValue(500);
        terrains.put(GOLD, gold);
        terrains.put(PORTAL_TERRAIN, terrain(PORTAL_TERRAIN, "Portal", "PortalC", "PortalS", "PortalT",
                Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE));
        return terrains;
    }

    public static List<Room> rooms() {
        List<Room> rooms = new ArrayList<>();
        Room lair = RoomViewFixtures.room("Lair", Room.TileConstruction.NORMAL, "LairRoom");
        lair.setRoomId(LAIR_ROOM_ID);
        lair.setTerrainId(LAIR);
        lair.setFlags(EnumSet.of(Room.RoomFlag.PLACEABLE_ON_LAND));
        lair.setTorchColor(new Color(0, 0, 0));
        lair.setTorch(art("RoomTorch"));
        lair.setCeilingResource(art("LairCeiling"));
        rooms.add(lair);
        Room portal = RoomViewFixtures.room("Portal", Room.TileConstruction._3_BY_3, "PortalRoom");
        portal.setRoomId(PORTAL_ROOM_ID);
        portal.setTerrainId(PORTAL_TERRAIN);
        portal.setTorchColor(new Color(10, 200, 20));
        portal.setFlags(EnumSet.of(Room.RoomFlag.TORCH_COLOR_GREEN));
        portal.setTorchIntensity(128);
        portal.setTorchRadius(3f);
        portal.setTorchHeight(1f);
        rooms.add(portal);
        return rooms;
    }

    public static Collection<Terrain> terrainList() {
        return terrains().values();
    }

    /**
     * A creature of the given name that has an idle animation
     */
    public static Creature creature(String name) {
        Creature creature = new Creature();
        creature.setName(name);
        creature.setNameStringId(1234);
        creature.getAttributes().setUnhappyThreshold((short) 1);
        ArtResource idle = WorldFixtures.artResource(name + "Idle", ArtResource.ArtResourceType.ANIMATING_MESH, 10);
        creature.setAnimation(Creature.AnimationType.IDLE_1, idle);
        creature.setAnimation(Creature.AnimationType.IDLE_2, WorldFixtures.artResource("", ArtResource.ArtResourceType.NONE, 10));
        return creature;
    }

    /**
     * An action point over an area that reveals it through the fog
     */
    public static Thing.ActionPoint revealingActionPoint(int id, int startX, int startY, int endX, int endY) {
        Thing.ActionPoint actionPoint = ActionPointFixtures.actionPoint(id, startX, startY, endX, endY);
        actionPoint.setFlags(EnumSet.of(Thing.ActionPoint.ActionPointFlag.REVEAL_THROUGH_FOG_OF_WAR));
        return actionPoint;
    }

    /**
     * A creature of the given sight and perception range, in tiles
     */
    public static Creature creatureThatSees(float sight, float perception) {
        Creature creature = new Creature();
        creature.getAttributes().setDistanceCanSee(sight);
        creature.getAttributes().setPerceptionRange(perception);
        return creature;
    }

    public static Shot shot(short id, String name, ArtResource mesh) {
        Shot shot = new Shot();
        shot.setShotId(id);
        shot.setName(name);
        shot.setMeshResource(mesh);
        return shot;
    }

    public static Door door(short id, boolean barricade, ArtResource mesh, ArtResource close) {
        Door door = DoorFixtures.door(id, 0, barricade ? new Door.DoorFlag[]{Door.DoorFlag.IS_BARRICADE} : new Door.DoorFlag[0]);
        door.setMesh(mesh);
        door.setCloseResource(close);
        return door;
    }

    public static Trap trap(short id, ArtResource mesh) {
        Trap trap = new Trap();
        trap.setTrapId(id);
        trap.setMeshResource(mesh);
        return trap;
    }

    public static ArtResource resource(String name, ArtResource.ArtResourceType type) {
        ArtResource resource = WorldFixtures.artResource(name, type, 10);
        resource.setData(ArtResource.KEY_WIDTH, 1f);
        resource.setData(ArtResource.KEY_HEIGHT, 2f);
        return resource;
    }
}
