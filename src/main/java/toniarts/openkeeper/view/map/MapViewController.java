/*
 * Copyright (C) 2014-2015 OpenKeeper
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
package toniarts.openkeeper.view.map;

import com.jme3.asset.AssetInfo;
import com.jme3.asset.AssetKey;
import com.jme3.asset.AssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
 import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.*;
import com.jme3.texture.Texture;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.common.EntityInstance;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.*;
import toniarts.openkeeper.utils.AssetUtils;
import toniarts.openkeeper.utils.Color;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.control.TorchControl;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;
import toniarts.openkeeper.view.lighting.LightConstants;
import toniarts.openkeeper.view.lighting.LightRules;
import toniarts.openkeeper.view.lighting.LightSource;
import toniarts.openkeeper.view.loader.ILoader;
import toniarts.openkeeper.game.map.WallSection;
import toniarts.openkeeper.game.map.WallSection.WallDirection;
import toniarts.openkeeper.view.map.construction.RoomConstructor;
import toniarts.openkeeper.view.map.construction.SingleQuadConstructor;
import toniarts.openkeeper.view.map.construction.WaterConstructor;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.FloatBuffer;
import java.util.*;

import static toniarts.openkeeper.view.lighting.LightConstants.CLAIM_SCAN_LIGHT_INTENSITY;
import static toniarts.openkeeper.view.lighting.LightConstants.DEFAULT_TORCH_LIGHT_HEIGHT_TILES_FALLBACK;

/**
 * Loads whole maps, and handles the maps
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public abstract class MapViewController implements ILoader<IKwdFile> {

    private static final Logger logger = System.getLogger(MapViewController.class.getName());

    public final static ColorRGBA COLOR_FLASH = new ColorRGBA(0.8f, 0, 0, 1);
    private final static ColorRGBA COLOR_TAG = new ColorRGBA(0.6f, 0.6f, 1, 1);
    private final static boolean DEFORM_TERRAIN = !Boolean.getBoolean("openkeeper.flatTerrain"); // For comparing against the flat look
    /**
     * The original's tile highlight: a base colour
     * added to the tile's lighting, plus a flat additive overlay pass. Tagged =
     * (128, 128, 200) and the BlueTexture (63, 64, 255); flashing = pure red
     * and the RedTexture (255, 64, 65).
     */
    private final static ColorRGBA TAG_BASE = new ColorRGBA(128 / 255f, 128 / 255f, 200 / 255f, 1);
    public final static ColorRGBA TAG_OVERLAY = new ColorRGBA(63 / 255f, 64 / 255f, 1f, 1);
    private final static ColorRGBA FLASH_BASE = new ColorRGBA(1f, 0f, 0f, 1);
    public final static ColorRGBA FLASH_OVERLAY = new ColorRGBA(1f, 64 / 255f, 65 / 255f, 1);
    private final static int PAGE_SQUARE_SIZE = 8; // Divide the terrain to square "pages"
    private final static int MAX_TILES_AT_ONCE = PAGE_SQUARE_SIZE * PAGE_SQUARE_SIZE; // More queued tiles than this are updated page by page
    private final static int FLOOR_INDEX = 0;
    private final static int WALL_INDEX = 1;
    private final static int TOP_INDEX = 2;
    private final static String MAP_NODE = "Map";
    private final static String TERRAIN_NODE = "Terrain";
    private final static String ROOM_NODE = "Rooms";
    /**
     * Terrain type 38, "Claim Scan" -- the stand-in for a tile the local
     * player has perceived but not yet explored, when the tile is owned or
     * a room.
     */
    private static final short CLAIM_SCAN_TERRAIN_ID = 38;
    /**
     * Room ids the portal light is hard-coded
     * to -- {@code KwdFile.ROOM_PORTAL_ID} is private, so this is its own
     * copy rather than reaching into that class.
     */
    private static final short ROOM_PORTAL_ID = 3;
    private static final short ROOM_HERO_PORTAL_ID = 25;
    private final boolean torchesEnabled;
    private final boolean ceilingEnabled;
    private List<Node> pages;
    private final IKwdFile kwdFile;
    private Node map;
    private final AssetManager assetManager;
    private final IMapInformation mapClientService;
    private final IFogOfWarInformation fogOfWarInformation;
    private Terrain unexploredPlaceholderTerrain;
    private Terrain claimScanTerrain;
    private boolean claimScanTerrainResolved;
    private Node roomsNode;
    private final short playerId;
    private final Set<Point> flashedTiles = new HashSet<>();
    private final Set<Point> queuedTiles = new HashSet<>(); // Waiting to be updated, see queueTiles()
    private TileLook[] drawnTiles; // What each tile and its neighbours were last built with, by tile index
    private final List<EntityInstance<Terrain>> waterBatches = new ArrayList<>(); // Lakes and rivers
    private final List<EntityInstance<Terrain>> lavaBatches = new ArrayList<>(); // Lakes and rivers, but hot
    private Spatial waterSurface; // Currently attached merged water mesh, if any
    private Spatial lavaSurface; // Currently attached merged lava mesh, if any
    private boolean waterOutdated; // The tiles it covers or their shores have changed since it was built
    private boolean lavaOutdated; // And the lava
    private Spatial ceilingSurface; // Currently attached merged ceiling mesh, if any
    private boolean ceilingVisible = true; // Runtime show/hide toggle, independent of ceilingEnabled (which decides whether it's built at all)
    private boolean ceilingOutdated; // Something it is made of has changed since it was built
    private final Map<Point, RoomInstance> roomCoordinates = new HashMap<>(); // A quick glimpse whether room at specific coordinates is already "found"
    private final EffectManagerState effectManager;
    private RoomFlameManager roomFlames;
    private final Map<RoomInstance, Spatial> roomNodes = new HashMap<>(); // Room instances by node
    private final Map<Point, Thing.Room> roomThings = new HashMap<>();
    private final Map<RoomInstance, RoomConstructor> roomActuals = new HashMap<>(); // Rooms by room constructor
    private final Map<Point, EntityInstance<Terrain>> terrainBatchCoordinates = new HashMap<>(); // A quick glimpse whether terrain batch at specific coordinates is already "found"
    private final Map<RoomInstance, float[]> roomShapes = new HashMap<>(); // How the terrain bent the rooms when they were built
    private final Map<RoomInstance, Set<Point>> roomPillars = new HashMap<>(); // The straight tiles of the rooms
    private TerrainDeformer deformer; // Bends the terrain and the rooms, null if turned off
    private boolean initialLoadDone; // Pillars changing after this leave already built neighbours stale
    private final Set<Point> pillarDirtyTiles = new HashSet<>(); // Tiles around pillars that changed since built
    private final Map<String, Material> randomTextureMaterials = new HashMap<>(); // Alternative terrain materials by asset name, configured once and reused
    private final LightRules lightRules;
    private final boolean litSolidTerrain;
    private boolean terrainAmbientEnabled = LightConstants.TERRAIN_AMBIENT_ENABLED;

    protected MapViewController(AssetManager assetManager, IKwdFile kwdFile, IMapInformation mapClientService,
            short playerId, boolean torchesEnabled, boolean ceilingEnabled) {
        this(assetManager, kwdFile, mapClientService, playerId, torchesEnabled, false, ceilingEnabled);
    }

    protected MapViewController(AssetManager assetManager, IKwdFile kwdFile, IMapInformation mapClientService,
            IFogOfWarInformation fogOfWarInformation, EffectManagerState effectManager, short playerId,
            boolean torchesEnabled, boolean ceilingEnabled) {
        this(assetManager, kwdFile, mapClientService, fogOfWarInformation, Objects.requireNonNull(effectManager),
                playerId, torchesEnabled, false, ceilingEnabled);
    }

    /**
     * Map viewer set-up: no fog of war, and solid rock lit like any other tile
     * (minimum ambient floor) instead of staying black where no light reaches.
     */
    protected MapViewController(AssetManager assetManager, IKwdFile kwdFile, IMapInformation mapClientService,
            short playerId, boolean torchesEnabled, boolean litSolidTerrain, boolean ceilingEnabled) {
        this(assetManager, kwdFile, mapClientService, IFogOfWarInformation.ALWAYS_VISIBLE, null,
                playerId, torchesEnabled, litSolidTerrain, ceilingEnabled);
    }

    private MapViewController(AssetManager assetManager, IKwdFile kwdFile, IMapInformation mapClientService,
            IFogOfWarInformation fogOfWarInformation, EffectManagerState effectManager, short playerId,
            boolean torchesEnabled, boolean litSolidTerrain, boolean ceilingEnabled) {
        this.effectManager = effectManager;
        this.litSolidTerrain = litSolidTerrain;
        this.kwdFile = kwdFile;
        this.assetManager = assetManager;
        this.mapClientService = mapClientService;
        this.fogOfWarInformation = fogOfWarInformation;
        this.playerId = playerId;
        this.torchesEnabled = torchesEnabled;
        this.ceilingEnabled = ceilingEnabled;

        // Lighting consults the same local-viewer fog as the renderer
        // (cursor colour, terrain-light selection)
        this.lightRules = new LightRules(fogOfWarInformation);
    }

    public LightRules getLightRules() {
        return lightRules;
    }

    @Override
    public Spatial load(AssetManager assetManager, IKwdFile object) {

        long startTime = System.nanoTime();
        
        lightRules.initAmbientMap(getMapData().getWidth(), getMapData().getHeight());

        //Create a root
        map = new Node(MAP_NODE);
        if (DEFORM_TERRAIN) {
            deformer = new TerrainDeformer(getMapData().getWidth(), getMapData().getHeight(),
                    (x, y) -> TerrainDeformer.TileShape.of(getTerrain(getMapData().getTile(x, y))));

            // The terrain around a door stays straight
            for (Thing.Door door : kwdFile.getThings(Thing.Door.class)) {
                deformer.setDoor(door.getPosX(), door.getPosY(), true);
            }
        }
        Node terrain = new Node(TERRAIN_NODE);
        generatePages(terrain);
        roomsNode = new Node(ROOM_NODE);
        terrain.attachChild(roomsNode);

        // The walls are built in the order of the tiles, the rock around a room before the room itself.
        // The tiles of the pillars have to be known by then
        straightenAllPillars();

        // Before anything is built: a tile that changes while we are loading is updated afterwards
        drawnTiles = new TileLook[getMapData().getSize()];
        for (IMapTileInformation tile : getMapData()) {
            drawnTiles[tile.getIndex()] = getTileLook(tile);
        }

        // Go through the fixed rooms and construct them
        // We might not need the room list on the client ever, we can draw them without
        for (Thing.Room room : kwdFile.getThings(Thing.Room.class)) {
            Point p = new Point(room.getPosX(), room.getPosY());
            handleRoom(p, kwdFile.getRoomByTerrain(getMapData().getTile(p).getTerrainId()), room);
        }

        // Go through the map
        int index = 0;
        int tilesCount = getMapData().getSize();

        for (IMapTileInformation tile : getMapData()) {

            try {
                handleTile(tile, terrain);
            } catch (Exception e) {
                logger.log(Level.ERROR, "Failed to handle tile at " + tile.getLocation() + "!", e);
            }

            // Update progress
            updateProgress((float) ++index / tilesCount);
        }

        // Batch the terrain pages
        for (Node page : pages) {
            ((BatchNode) page.getChild(FLOOR_INDEX)).batch();
            ((BatchNode) page.getChild(WALL_INDEX)).batch();
            ((BatchNode) page.getChild(TOP_INDEX)).batch();
            bindPageBatchMaterials(page);
        }
        map.attachChild(terrain);

        // Create the water and lava surfaces
        refreshWaterAndLavaSurfaces(true, true);

        // Create the ceiling
        refreshCeilingSurface();

        initialLoadDone = true;
        long loadTimeMs = (System.nanoTime() - startTime) / 1_000_000L;
        logger.log(Level.INFO, "Map {0} loaded in {1} ms", new Object[]{object.getGameLevel().getName(), loadTimeMs});

        return map;
    }

    /**
     * @return the thing that bends the terrain, {@code null} if it is turned off
     */
    public TerrainDeformer getDeformer() {
        return deformer;
    }

    /**
     * A door appeared on or vanished from a tile after the load (the ones in
     * the map file are known already). The terrain around it is rebuilt
     * straight (or bent again).
     */
    public void setDoor(int x, int y, boolean present) {
        if (deformer == null) {
            return;
        }
        deformer.setDoor(x, y, present);
        drawnTiles[getMapData().getTile(x, y).getIndex()] = null;
        updateTiles(new Point(x, y));
    }

    public IMapDataInformation<IMapTileInformation> getMapData() {
        return mapClientService.getMapData();
    }

    /**
     * Resolves the terrain to render for a tile. An unexplored tile normally
     * renders as generic, undifferentiated solid rock - regardless of what
     * it actually is - matching the classic Dungeon Keeper look: what you
     * haven't dug into yet reads as plain rock, diggable like any other,
     * until you actually reveal it. The one exception is
     * {@link #isClaimScanTile(IMapTileInformation)}: a perceived-but-
     * unexplored tile that is owned or a room substitutes the Claim Scan
     * terrain instead, so it still looks like anonymous rock but glows
     * (handleTerrainLight) to signal something is there.
     */
    private Terrain getTerrain(IMapTileInformation tile) {
        if (!fogOfWarInformation.isVisible(tile.getLocation())) {
            if (isClaimScanTile(tile)) {
                Terrain claimScan = getClaimScanPlaceholderTerrain();
                if (claimScan != null) {
                    return claimScan;
                }
            }
            Terrain placeholder = getUnexploredPlaceholderTerrain();
            if (placeholder != null) {
                return placeholder;
            }
        }
        return kwdFile.getTerrain(tile.getTerrainId());
    }

    /**
     * A tile the local player has perceived
     * (but not explored) shows the Claim Scan stand-in instead of plain rock
     * when it's owned by someone, or its real terrain is a room - i.e. when
     * the rock placeholder would otherwise be hiding a claimed area.
     */
    private boolean isClaimScanTile(IMapTileInformation tile) {
        if (!fogOfWarInformation.isPerceived(tile.getLocation())) {
            return false;
        }
        if (tile.getOwnerId() != Player.NEUTRAL_PLAYER_ID) {
            return true;
        }
        return kwdFile.getTerrain(tile.getTerrainId()).getFlags().contains(Terrain.TerrainFlag.ROOM);
    }

    private Terrain getClaimScanPlaceholderTerrain() {
        if (!claimScanTerrainResolved) {
            claimScanTerrain = kwdFile.getTerrain(CLAIM_SCAN_TERRAIN_ID);
            claimScanTerrainResolved = true;
        }
        return claimScanTerrain;
    }

    private Terrain getUnexploredPlaceholderTerrain() {
        if (unexploredPlaceholderTerrain == null) {
            unexploredPlaceholderTerrain = findUnexploredPlaceholderTerrain();
        }
        return unexploredPlaceholderTerrain;
    }

    /**
     * Finds the plain, undug rock terrain (solid, not ownable, not
     * impenetrable, not a room, no gold) to stand in for anything unexplored.
     * Explicitly avoids any special/neighbour-aware construction type (quad,
     * water) - the placeholder must always resolve to the simple, static
     * "just load this one model" path in {@link #handleTop}, never the
     * auto-tiling machinery meant for claimed surfaces.
     */
    private Terrain findUnexploredPlaceholderTerrain() {
        Terrain fallback = null;
        for (Terrain candidate : kwdFile.getTerrainList()) {
            if (!candidate.getFlags().contains(Terrain.TerrainFlag.SOLID)
                    || candidate.getFlags().contains(Terrain.TerrainFlag.OWNABLE)
                    || candidate.getFlags().contains(Terrain.TerrainFlag.IMPENETRABLE)
                    || candidate.getFlags().contains(Terrain.TerrainFlag.ROOM)
                    || candidate.getFlags().contains(Terrain.TerrainFlag.WATER)
                    || candidate.getFlags().contains(Terrain.TerrainFlag.LAVA)
                    || candidate.getFlags().contains(Terrain.TerrainFlag.CONSTRUCTION_TYPE_QUAD)
                    || candidate.getFlags().contains(Terrain.TerrainFlag.CONSTRUCTION_TYPE_WATER)
                    || candidate.getGoldValue() > 0) {
                continue;
            }
            if (fallback == null) {
                fallback = candidate;
            }
            if ("rock".equalsIgnoreCase(candidate.getName())) {
                return candidate;
            }
        }
        return fallback;
    }

    /**
     * (Re)builds the merged water and/or lava surface mesh from the current
     * {@link #waterBatches}/{@link #lavaBatches} and attaches it, replacing
     * whatever was attached before. {@code Water.construct(...)} merges an
     * entire batch list into one mesh, so this must re-run in full whenever
     * fog reveals a new batch (see {@link #findTerrainBatch}) - there's no
     * incremental variant to append to.
     */
    private void refreshWaterAndLavaSurfaces(boolean waterChanged, boolean lavaChanged) {
        if (waterChanged) {
            waterSurface = replaceSurface(waterSurface, waterBatches);
        }
        if (lavaChanged) {
            lavaSurface = replaceSurface(lavaSurface, lavaBatches);
        }
    }

    private Spatial replaceSurface(Spatial oldSurface, List<EntityInstance<Terrain>> batches) {
        if (oldSurface != null) {
            oldSurface.removeFromParent();
        }
        if (batches.isEmpty()) {
            return null;
        }
        Spatial surface = Water.construct(assetManager, batches, deformer);
        if (surface instanceof Geometry geometry && AssetUtils.isVertexMaterial(geometry.getMaterial())) {
            lightRules.bindMaterials(List.of(geometry.getMaterial()));
        }
        map.attachChild(surface);
        return surface;
    }

    /**
     * Tiles sharing a {@code CeilingBatchKey} get merged into one
     * {@link Ceiling#construct} draw call: the resolved terrain drives the
     * material's static lighting tint and the resource name (if any) is a
     * room's ceiling texture override - see {@link Room#getCeilingResource()}.
     */
    private record CeilingBatchKey(short terrainId, String ceilingResourceName) {
    }

    /**
     * Rebuilds the whole ceiling from scratch: the {@link ClearanceField} for
     * the current map, a patch for every open tile the fog-of-war currently
     * reveals, grouped into one merged mesh per resolved material. Like
     * {@link #refreshWaterAndLavaSurfaces}, there's no incremental variant -
     * every dig, room change or fog reveal just rebuilds the whole thing. That
     * is slow, so there is no ceiling at all while it is hidden.
     */
    private void refreshCeilingSurface() {
        ceilingOutdated = false;
        if (ceilingSurface != null) {
            ceilingSurface.removeFromParent();
            ceilingSurface = null;
        }
        if (!ceilingEnabled || !ceilingVisible) {
            return;
        }

        IMapDataInformation<IMapTileInformation> mapData = getMapData();
        int width = mapData.getWidth();
        int height = mapData.getHeight();

        Set<Point> pillarTiles = new HashSet<>();
        for (RoomInstance roomInstance : new HashSet<>(roomCoordinates.values())) {
            pillarTiles.addAll(PillarPlacement.getPillarTiles(roomInstance));
        }

        ClearanceField clearanceField = new ClearanceField(width, height,
                createSolidGrid(mapData, pillarTiles));

        Map<CeilingBatchKey, List<Point>> batchTiles = new HashMap<>();
        Map<CeilingBatchKey, Terrain> batchTerrain = new HashMap<>();
        Map<CeilingBatchKey, ArtResource> batchResource = new HashMap<>();
        int ceilingTileCount = 0;
        for (IMapTileInformation tile : mapData) {
            Terrain terrain = getTerrain(tile);
            Point p = tile.getLocation();
            if (terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)
                    || pillarTiles.contains(p) || !fogOfWarInformation.isVisible(p)) {
                continue;
            }

            ArtResource ceilingResource = getRoomCeilingResource(p);
            CeilingBatchKey key = new CeilingBatchKey(terrain.getTerrainId(),
                    ceilingResource != null ? ceilingResource.getName() : null);
            batchTiles.computeIfAbsent(key, k -> new ArrayList<>()).add(p);
            ceilingTileCount++;
            batchTerrain.putIfAbsent(key, terrain);
            if (ceilingResource != null) {
                batchResource.putIfAbsent(key, ceilingResource);
            }
        }

        if (batchTiles.isEmpty()) {
            return;
        }

        Node surface = new Node("Ceiling");
        List<Material> ceilingMaterials = new ArrayList<>();
        ClearanceFieldSamples clearanceSamples = new ClearanceFieldSamples(clearanceField,
                ceilingTileCount >= ClearanceFieldSamples.MINIMUM_TILES_FOR_CACHE);
        for (Map.Entry<CeilingBatchKey, List<Point>> batch : batchTiles.entrySet()) {
            CeilingBatchKey key = batch.getKey();
            Geometry ceilingGeometry = Ceiling.construct(assetManager,
                    batchTerrain.get(key), batchResource.get(key), batch.getValue(), deformer,
                    pillarTiles, clearanceSamples);
            surface.attachChild(ceilingGeometry);
            ceilingMaterials.add(ceilingGeometry.getMaterial());
        }
        lightRules.bindMaterials(ceilingMaterials);
        ceilingSurface = surface;
        map.attachChild(ceilingSurface);
    }

    /**
     * Per-tile solidity for the {@link ClearanceField}. The field's window scan
     * probes each tile up to 81 times, so it is resolved once per tile rather
     * than re-resolving (fog-substituted) terrain that many times over. A
     * pillar has its own little ceiling cap - it needs to push the cave
     * ceiling away and get no patch of its own, exactly like a solid tile.
     */
    private boolean[] createSolidGrid(IMapDataInformation<IMapTileInformation> mapData, Set<Point> pillarTiles) {
        int width = mapData.getWidth();
        int height = mapData.getHeight();
        boolean[] solid = new boolean[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                IMapTileInformation t = mapData.getTile(x, y);
                solid[y * width + x] = t == null || getTerrain(t).getFlags().contains(Terrain.TerrainFlag.SOLID);
            }
        }
        for (Point p : pillarTiles) {
            if (p.x >= 0 && p.x < width && p.y >= 0 && p.y < height) {
                solid[p.y * width + p.x] = true;
            }
        }
        return solid;
    }

    /**
     * Get the room on a tile, as the map shows it
     *
     * @param p the tile
     * @return the room, {@code null} if there is none on the tile
     */
    public RoomInstance getRoomInstance(Point p) {
        return roomCoordinates.get(p);
    }

    /**
     * @return the ceiling texture override of the room at the tile, or
     * {@code null} if none
     */
    private ArtResource getRoomCeilingResource(Point p) {
        RoomInstance roomInstance = roomCoordinates.get(p);
        if (roomInstance == null) {
            return null;
        }
        ArtResource resource = roomInstance.getRoom().getCeilingResource();
        return (resource != null && resource.getName() != null && !resource.getName().isEmpty()) ? resource : null;
    }

    /**
     * Shows or hides the ceiling. It is built when it is shown and dropped
     * when it is hidden. Has no effect if this scene was constructed with the
     * ceiling disabled entirely.
     *
     * @param visible show the ceiling
     */
    public void setCeilingVisible(boolean visible) {
        ceilingVisible = visible;
        if (map != null) {
            refreshCeilingSurface();
        }
    }

    /**
     * Have the tiles updated by the next {@link #updateQueuedTiles(Vector3f)}
     *
     * @param points tile coordinates to update
     */
    public void queueTiles(Point... points) {
        for (Point point : points) {
            if (isLookChanged(getMapData().getTile(point)) || roomCoordinates.containsKey(point)) {
                queuedTiles.add(point);
            }
        }
    }

    /**
     * Update the queued tiles. When there are many of them, as when the fog is
     * lifted for a possession, only the page closest to the viewer. Call this
     * every frame.
     *
     * @param viewer where the map is looked at from
     */
    public void updateQueuedTiles(Vector3f viewer) {
        if (queuedTiles.isEmpty()) {
            return;
        }
        List<Point> tiles = new ArrayList<>(queuedTiles);
        if (tiles.size() > MAX_TILES_AT_ONCE) {
            Point closest = Collections.min(tiles, Comparator.comparingDouble(
                    p -> FastMath.sqr(p.x - viewer.x) + FastMath.sqr(p.y - viewer.z)));
            tiles.removeIf(p -> p.x / PAGE_SQUARE_SIZE != closest.x / PAGE_SQUARE_SIZE
                    || p.y / PAGE_SQUARE_SIZE != closest.y / PAGE_SQUARE_SIZE);
        }
        tiles.forEach(queuedTiles::remove);
        updateTiles(tiles.toArray(Point[]::new));
    }

    /**
     * Update the selected tiles (and neighbouring tiles if needed)
     *
     * @param points tile coordinates to update
     */
    public void updateTiles(Point... points) {
        Set<RoomInstance> oldRooms = new HashSet<>(roomNodes.keySet());
        Map<RoomInstance, Point> oldAlignments = new HashMap<>();
        roomNodes.keySet().forEach(room -> oldAlignments.put(room, room.getWallAlignment()));
        Set<Point> pointsToUpdate = new HashSet<>();
        Set<RoomInstance> roomsNextTo = new HashSet<>();

        // FIXME: This is really quite heavy and unneeded, just a quick "fix"
        // If this touches any rooms, reconstruct them and add the neighbouring tiles to update list
        for (Point point : points) {

            // Most updates (a dig or claim hit, gold, mana) change nothing we
            // show, and a tag or a flash only the tile itself, not its
            // neighbours or rooms
            IMapTileInformation tile = getMapData().getTile(point);
            TileLook look = getTileLook(tile);
            TileLook drawn = drawnTiles[tile.getIndex()];
            boolean realigned = isRealigned(tile);
            if (look.equals(drawn) && !realigned) {
                continue;
            }
            drawnTiles[tile.getIndex()] = look;
            pointsToUpdate.add(point);
            if (!realigned && drawn != null && drawn.terrainId == look.terrainId && drawn.ownerId == look.ownerId) {
                continue;
            }

            // The shape of the walls around the tile changes too
            Point[] surroundingTiles = WorldUtils.getSurroundingTiles(getMapData(), point, true);
            if (deformer != null) {
                deformer.invalidateTile(point.x, point.y);
            }
            ceilingOutdated = true;
            pointsToUpdate.addAll(Arrays.asList(surroundingTiles));
            RoomInstance roomInstance = roomCoordinates.get(point);
            if (roomInstance != null) {
                for (Point roomCoordinate : roomInstance.getCoordinates()) {
                    pointsToUpdate.addAll(Arrays.asList(WorldUtils.getSurroundingTiles(getMapData(), roomCoordinate, true)));
                    pointsToUpdate.add(roomCoordinate);
                }
                removeRoomInstances(roomInstance);
            } else {

                // Also remove the surrounding rooms, if this room needs to be merged to other rooms
                boolean newRoom = kwdFile.getTerrain(tile.getTerrainId()).getFlags().contains(Terrain.TerrainFlag.ROOM);
                for (Point surroundingPoint : surroundingTiles) {
                    roomInstance = roomCoordinates.get(surroundingPoint);
                    if (roomInstance != null && newRoom) {
                        removeRoomInstances(roomInstance);
                    } else if (roomInstance != null) {
                        roomsNextTo.add(roomInstance);
                    }
                }
            }
        }

        // Claiming a tile rarely changes anything but the walls of the rooms next to it. They are
        // only reconstructed if they are bent differently now
        for (RoomInstance roomInstance : roomsNextTo) {
            if (!roomActuals.containsKey(roomInstance)) {
                continue; // Removed already
            }
            if (hasOwnWalls(roomInstance)
                    || !Arrays.equals(roomShapes.get(roomInstance), getRoomShape(roomInstance))) {
                removeRoomInstances(roomInstance);
            } else {
                updateRoomWalls(roomInstance);
            }
        }

        // Reconstruct all tiles in the area
        int waterBatchesBefore = waterBatches.size();
        int lavaBatchesBefore = lavaBatches.size();

        // The banks of the liquids may have changed shape, the surface follows them
        if (deformer != null) {
            for (Point point : pointsToUpdate) {
                EntityInstance<Terrain> liquid = terrainBatchCoordinates.get(point);
                if (liquid != null) {
                    if (liquid.getEntity().getFlags().contains(Terrain.TerrainFlag.LAVA)) {
                        lavaOutdated = true;
                    } else {
                        waterOutdated = true;
                    }
                }
            }
        }
        Set<BatchNode> nodesNeedBatching = new HashSet<>();
        Node terrainNode = (Node) map.getChild(TERRAIN_NODE);
        for (Point point : pointsToUpdate) {
            rebuildTile(point, terrainNode, nodesNeedBatching);
        }

        // A removed room comes back with any of its explored tiles, but the ones that were
        // rebuilt above may all be unexplored
        oldRooms.removeAll(roomNodes.keySet());
        for (RoomInstance roomInstance : oldRooms) {
            for (Point point : roomInstance.getCoordinates()) {
                Terrain terrain = getTerrain(getMapData().getTile(point));
                if (terrain.getFlags().contains(Terrain.TerrainFlag.ROOM)) {
                    handleRoom(point, kwdFile.getRoomByTerrain(terrain.getTerrainId()), null);
                }
            }
        }

        // A room that is lined up another way now gets other pieces on all of its walls, and its
        // torches move too. That happens once, or when the room joins another one
        oldAlignments.forEach((oldRoom, alignment) -> {
            if (roomNodes.containsKey(oldRoom) && oldRoom.getWallAlignment().equals(alignment)) {
                return;
            }
            for (Point point : oldRoom.getCoordinates()) {
                RoomInstance roomInstance = roomCoordinates.get(point);
                if (roomInstance == null || roomInstance.getWallAlignment().equals(alignment)) {
                    continue;
                }
                for (Point tile : WorldUtils.getSurroundingTiles(getMapData(), point, true)) {
                    if (pointsToUpdate.add(tile)) {
                        rebuildTile(tile, terrainNode, nodesNeedBatching);
                    }
                }
            }
        });

        // The tiles around a pillar that was straightened (or released) while the above was going on were
        // deformed with the old field, redo them now that the pillars are known
        Set<Point> stale = new HashSet<>(pillarDirtyTiles);
        pillarDirtyTiles.clear();
        for (Point point : stale) {
            if (getMapData().getTile(point) != null) {
                rebuildTile(point, terrainNode, nodesNeedBatching);
            }
        }

        // Batch
        for (BatchNode batchNode : nodesNeedBatching) {
            batchNode.batch();
            // Re-batching creates new batched geometries/materials in place,
            // so the page's region registration must be refreshed
            if (batchNode.getParent() instanceof Node page) {
                bindPageBatchMaterials(page);
            }
        }

        // These cover the whole map and there's no incremental variant of them,
        // so rebuild them just once if more tiles are on their way. Only a newly
        // fog-revealed lake doesn't wait for its surface
        boolean last = queuedTiles.isEmpty();
        boolean refreshWater = waterBatches.size() != waterBatchesBefore || waterOutdated && last;
        boolean refreshLava = lavaBatches.size() != lavaBatchesBefore || lavaOutdated && last;
        refreshWaterAndLavaSurfaces(refreshWater, refreshLava);
        if (last) {
            waterOutdated = false;
            lavaOutdated = false;

            // Dig, fog and room changes all reshape which tiles get a ceiling
            // patch and how tall it is
            if (ceilingOutdated) {
                refreshCeilingSurface();
            }
        }
        if (roomFlames != null) {
            roomFlames.retainRooms(roomNodes.keySet());
        }
    }

    private float[] getRoomShape(RoomInstance roomInstance) {
        return deformer != null ? deformer.getShape(roomInstance.getCoordinates()) : null;
    }

    /**
     * Only the hero gates do. Those walls reach past the tiles of the room, so
     * they bend with the tiles around it. The walls of other rooms are built
     * with the tiles they are on
     */
    private boolean hasOwnWalls(RoomInstance roomInstance) {
        return roomNodes.get(roomInstance) instanceof Node roomNode && roomNode.getChild("Wall") != null;
    }

    private void rebuildTile(Point point, Node terrainNode, Set<BatchNode> nodesNeedBatching) {
        IMapTileInformation tile = getMapData().getTile(point);

        // The tile is built from its neighbours too, and they may have changed before
        // their own update. That one still has to be done, even if they have changed
        // back by then
        for (Point neighbour : WorldUtils.getSurroundingTiles(getMapData(), point, true)) {
            IMapTileInformation neighbourTile = getMapData().getTile(neighbour);
            if (isLookChanged(neighbourTile)) {
                drawnTiles[neighbourTile.getIndex()] = null;
            }
        }

        // Reconstruct and mark for patching
        // The tile node needs to created anew, somehow the BatchNode just doesn't get it if I remove children from subnode
        Node pageNode = getPageNode(point, terrainNode);
        Node tileNode = getTileNode(point, (Node) pageNode.getChild(FLOOR_INDEX));
        if (!tileNode.getChildren().isEmpty()) {
            tileNode.removeFromParent();
            ((BatchNode) pageNode.getChild(FLOOR_INDEX)).attachChildAt(new Node(tileNode.getName()), getTileNodeIndex(point));
            nodesNeedBatching.add((BatchNode) pageNode.getChild(FLOOR_INDEX));
        }
        tileNode = getTileNode(point, (Node) pageNode.getChild(WALL_INDEX));
        if (!tileNode.getChildren().isEmpty()) {
            tileNode.removeFromParent();
            ((BatchNode) pageNode.getChild(WALL_INDEX)).attachChildAt(new Node(tileNode.getName()), getTileNodeIndex(point));
            nodesNeedBatching.add((BatchNode) pageNode.getChild(WALL_INDEX));
        }
        tileNode = getTileNode(point, (Node) pageNode.getChild(TOP_INDEX));
        if (!tileNode.getChildren().isEmpty()) {
            tileNode.removeFromParent();
            ((BatchNode) pageNode.getChild(TOP_INDEX)).attachChildAt(new Node(tileNode.getName()), getTileNodeIndex(point));
            nodesNeedBatching.add((BatchNode) pageNode.getChild(TOP_INDEX));
        }

        // Reconstruct
        handleTile(tile, (Node) map.getChild(TERRAIN_NODE));
    }

    /**
     * Everything a tile is built from. Rooms and neighbouring walls are built
     * from just the first two.
     *
     * @param terrainId the terrain it shows, see {@link #getTerrain(IMapTileInformation)}
     * @param realTerrainId the terrain it is, it gives a tile in the fog its light
     * @param health only of the terrains that show it
     */
    private record TileLook(short terrainId, short ownerId, short realTerrainId, Tile.BridgeTerrainType bridgeTerrainType,
            Integer health, boolean tagged, boolean flashing, boolean lightingRevealed, boolean perceived) {
    }

    private TileLook getTileLook(IMapTileInformation tile) {
        Terrain terrain = getTerrain(tile);
        Point p = tile.getLocation();
        return new TileLook(terrain.getTerrainId(), tile.getOwnerId(), tile.getTerrainId(), tile.getBridgeTerrainType(),
                terrain.getFlags().contains(Terrain.TerrainFlag.DECAY) ? tile.getHealthPercent() : null,
                isTagged(tile), isFlashing(tile), fogOfWarInformation.isLightingRevealed(p), fogOfWarInformation.isPerceived(p));
    }

    private boolean isLookChanged(IMapTileInformation tile) {
        return !getTileLook(tile).equals(drawnTiles[tile.getIndex()]);
    }

    /**
     * Sets the right material to tile (selected / decayed...)
     *
     * @param node
     */
    private void setTileMaterialToGeometries(final IMapTileInformation tile, final Node node) {

        // Change the material on geometries
        Terrain terrain = getTerrain(tile);
        final boolean tagged = isTagged(tile);
        if (!isFlashing(tile) && !tagged
                && !terrain.getFlags().contains(Terrain.TerrainFlag.DECAY)) {
            return;
        }

        node.depthFirstTraversal(new SceneGraphVisitor() {
            @Override
            public void visit(Spatial spatial) {
                if (!(spatial instanceof Geometry)) {
                    return;
                }

                Geometry geometry = (Geometry) spatial;

                // For RANDOM_TEXTURE terrain (rock/gold/gems), setRandomTexture() has
                // already replaced this geometry's material with one from
                // randomTextureMaterials - a cache explicitly shared and reused across
                // every tile with the same texture variant. Mutating that material in
                // place (as below) would tint every other tile sharing the cached
                // instance, not just this one. Clone it into a tile-private material
                // before making any per-tile change.
                // A geometry still associated with its page's BatchNode (already
                // merged into a batch mesh) throws on setMaterial() - it must be
                // ungrouped first. This can happen here even on a supposedly-fresh
                // rebuild, so check unconditionally rather than assuming it never is.
                if (geometry.isGrouped()) {
                    geometry.unassociateFromGroupNode();
                }
                Material material = geometry.getMaterial().clone();
                geometry.setMaterial(material);

                if (terrain.getFlags().contains(Terrain.TerrainFlag.DECAY)) {
                    applyDecayTexture(material, spatial, tile, terrain);
                }
                applyHighlight(material, isFlashing(tile), tagged);
            }

        });
    }

    private void applyDecayTexture(Material material, Spatial spatial, IMapTileInformation tile, Terrain terrain) {
        List<String> textures = spatial.getUserData(KmfModelLoader.MATERIAL_ALTERNATIVE_TEXTURES);
        if (textures == null) {
            return;
        }

        // FIXME: This doesn't sit well with the material thinking (meaning we produce the actual material files)
        // Now we have a random starting texture...
        int textureIndex = Math.round((textures.size() - 1) * (1 - tile.getHealthPercent() / 100f));
        String diffuseTexture = textures.get(textureIndex);
        String diffuseTextureKey = AssetUtils.getCanonicalAssetKey(diffuseTexture);
        String currentTexture = material.getTextureParam("DiffuseMap").getTextureValue().getKey().getName();
        if (diffuseTextureKey.equals(currentTexture)) {
            return;
        }
        try {
            Texture texture = assetManager.loadTexture(new TextureKey(diffuseTextureKey, false));
            material.setTexture("DiffuseMap", texture);

            AssetUtils.assignMapsToMaterial(assetManager, material);
        } catch (Exception e) {
            logger.log(Level.WARNING, "Error applying decay texture: {0} to {1} terrain! ({2})", new Object[]{diffuseTexture, terrain.getName(), e.getMessage()});
        }
    }

    private static void applyHighlight(Material material, boolean flashing, boolean tagged) {
        // Vertex's Ambient is replaced by the per-tile ambient map,
        // so the highlight goes through its own additive Tint instead
        if (AssetUtils.isVertexMaterial(material)) {
            // A flashing tile overrides a tagged one (as in the original)
            if (flashing) {
                material.setColor("Tint", FLASH_BASE);
                material.setColor("TintOverlay", FLASH_OVERLAY);
            } else if (tagged) {
                material.setColor("Tint", TAG_BASE);
                material.setColor("TintOverlay", TAG_OVERLAY);
            }
            return;
        }
        if (flashing) {
            setAmbientColour(material, COLOR_FLASH);
        }
        if (tagged) {
            setAmbientColour(material, TAG_BASE);
        }
    }

    private static void setAmbientColour(Material material, ColorRGBA colour) {
        material.setColor("Ambient", colour);
        // Vertex (jME's CommonMat-parameter-free def) has no
        // UseMaterialColors; guard like AssetUtils does so the flag
        // is only flipped on defs that declare it
        if (material.getMaterialDef().getMaterialParam("UseMaterialColors") != null) {
            material.setBoolean("UseMaterialColors", true);
        }
    }

    private boolean isTagged(IMapTileInformation tile) {
        return tile.isSelected(playerId) || fogOfWarInformation.isPendingTagged(tile.getLocation());
    }

    private boolean isFlashing(final IMapTileInformation tile) {
        return flashedTiles.contains(tile.getLocation());
    }

    /**
     * Generate the page nodes
     *
     * @param root where to generate pages on
     */
    private void generatePages(Node root) {
        pages = new ArrayList<>(((int) Math.ceil(getMapData().getHeight() / (float) PAGE_SQUARE_SIZE))
                * ((int) Math.ceil(getMapData().getWidth() / (float) PAGE_SQUARE_SIZE)));
        for (int y = 0; y < (int) Math.ceil(getMapData().getHeight() / (float) PAGE_SQUARE_SIZE); y++) {
            for (int x = 0; x < (int) Math.ceil(getMapData().getWidth() / (float) PAGE_SQUARE_SIZE); x++) {
                Node page = new Node(x + "_" + y);

                // Create batch nodes for ceiling, floor and walls
                BatchNode floor = new BatchNode("floor");
                floor.setShadowMode(RenderQueue.ShadowMode.Receive); // Floors don't cast
                generateTileNodes(floor, x, y);
                page.attachChild(floor);
                BatchNode wall = new BatchNode("wall");
                wall.setShadowMode(RenderQueue.ShadowMode.CastAndReceive); // Walls cast and receive shadows
                generateTileNodes(wall, x, y);
                page.attachChild(wall);
                BatchNode ceiling = new BatchNode("ceiling");
                ceiling.setShadowMode(RenderQueue.ShadowMode.Off); // No lights above ceilings
                generateTileNodes(ceiling, x, y);
                page.attachChild(ceiling);

                pages.add(page);
                root.attachChild(page);
            }
        }
    }

    /**
     * Create tile nodes inside a page
     *
     * @param pageBatch the page
     * @param pageX page x
     * @param pageY page y
     */
    private void generateTileNodes(BatchNode pageBatch, int pageX, int pageY) {
        for (int y = 0; y < PAGE_SQUARE_SIZE; y++) {
            for (int x = 0; x < PAGE_SQUARE_SIZE; x++) {
                pageBatch.attachChild(new Node((x + pageX * PAGE_SQUARE_SIZE) + "_" + (y + pageY * PAGE_SQUARE_SIZE)));
            }
        }
    }

    /**
     * Hooks the Vertex materials of a page's batched geometry up to the lighting
     */
    private void bindPageBatchMaterials(Node page) {
        if (page == null) {
            return;
        }
        List<Material> materials = new ArrayList<>();
        // The merged batch geometries are the batch node's direct Geometry
        for (int i = 0; i <= TOP_INDEX; i++) {
            if (!(page.getChild(i) instanceof BatchNode batchNode)) {
                continue;
            }
            for (Spatial child : batchNode.getChildren()) {
                // Only Vertex materials take the shared light data;
                // Flat things are lit CPU-side per thing
                if (child instanceof Geometry geometry && geometry.getMesh() != null
                        && geometry.getMaterial() != null
                        && AssetUtils.isVertexMaterial(geometry.getMaterial())) {
                    materials.add(geometry.getMaterial());
                }
            }
        }
        lightRules.bindMaterials(materials);
    }

    private Spatial getWallSpatial(IMapTileInformation tile, WallDirection direction) {
        Terrain terrain = getTerrain(tile);
        ArtResource artResource = terrain.getSideResource();
        String modelName = artResource.getName();
        Point p = tile.getLocation();
        IMapTileInformation neigbourTile;
        neigbourTile = switch (direction) {
            case NORTH ->
                getMapData().getTile(p.x, p.y - 1);
            case SOUTH ->
                getMapData().getTile(p.x, p.y + 1);
            case EAST ->
                getMapData().getTile(p.x + 1, p.y);
            default ->
                getMapData().getTile(p.x - 1, p.y); // WEST
        };

        // Check for out of bounds
        if (neigbourTile == null) {
            return loadModel(modelName, artResource);
        }

        // getTerrain() already substitutes the generic rock placeholder for an
        // unexplored neighbour, so it reads as SOLID here exactly like real rock would
        if (getTerrain(neigbourTile).getFlags().contains(Terrain.TerrainFlag.SOLID)) {
            return null;
        }

        if (!(terrain.getFlags().contains(Terrain.TerrainFlag.ALLOW_ROOM_WALLS))) {
            return loadModel(modelName, artResource);
        } else if (hasRoomWalls(neigbourTile)) {
            return getRoomWall(neigbourTile, direction);
        }

        return loadModel(modelName, artResource);
    }

    private Spatial getRoomWall(IMapTileInformation tile, WallDirection direction) {
        Point p = tile.getLocation();
        Room room = kwdFile.getRoomByTerrain(tile.getTerrainId());
        RoomInstance roomInstance = handleRoom(p, room, null);
        RoomConstructor rc = roomActuals.get(roomInstance);
        return rc.getWallSpatial(p, direction);
    }

    /**
     * Sets random material (from the list) to all the geometries that have been
     * tagged for this in this spatial
     *
     * @param spatial the spatial
     * @param tile the tile
     */
    private void setRandomTexture(final Spatial spatial, final IMapTileInformation tile) {

        // Check the data on geometry, basically we could allow the players to play with different skins
        spatial.depthFirstTraversal(new SceneGraphVisitor() {
            @Override
            public void visit(Spatial spatial) {
                List<String> textures = spatial.getUserData(KmfModelLoader.MATERIAL_ALTERNATIVE_TEXTURES);
                if (textures != null) {

                    // The principle is bit wrong, the random texture is tied to the tile, and not material etc.
                    // But it is probably just the tops of few tiles, so...
                    // ROCK TOP.kmf contains 2 texture alternatives while Rock declares 3 textureFrames
                    // in Terrain.kwd. Wrap the third weighted slot to the default texture instead of
                    // trying to load the nonexistent T_Rock_Top2T_Rock_top2_2.j3m material.
                    int tex = Math.floorMod(tile.getRandomTextureIndex(), textures.size());
                    if (tex != 0) { // 0 is the default anyway
                        Geometry g = (Geometry) spatial;
                        Material m = g.getMaterial();
                        String asset = m.getAssetName();

                        // Load new material, but only configure each alternative material once and reuse it
                        String alternativeAsset = asset.substring(0,
                                asset.lastIndexOf(KmfModelLoader.MATERIAL_ALTERNATIVE_TEXTURE_SUFFIX_SEPARATOR) + 1).concat(tex + ".j3m");
                        Material newMaterial = randomTextureMaterials.get(alternativeAsset);
                        if (newMaterial == null) {
                            AssetInfo newMaterialInfo = assetManager.locateAsset(new AssetKey<>(alternativeAsset));
                            if (newMaterialInfo != null) {
                                try {
                                    newMaterial = assetManager.loadMaterial(newMaterialInfo.getKey().getName());
                                    AssetUtils.assignMapsToMaterial(assetManager, newMaterial);
                                    randomTextureMaterials.put(alternativeAsset, newMaterial);
                                } catch (Exception e) {

                                    logger.log(Level.WARNING, "Failed to load a random texture to terrain id " + tile.getTerrainId() + ", texture index " + tex + "!", e);
                                }
                            }
                        }
                        if (newMaterial != null) {
                            g.setMaterial(newMaterial);
                        }
                    }
                }
            }
        });
    }

    private Spatial loadModel(final String model, final ArtResource artResource) {
        Spatial spatial = AssetUtils.loadModel(assetManager, model, artResource);

        return spatial;
    }

    /**
     * Handle single tile from the map, represented by the X & Y coordinates
     *
     * @param tile tile to handle
     * @param root the root node
     */
    private void handleTile(IMapTileInformation tile, Node root) {

        // Get the terrain (an unexplored tile substitutes plain rock here, see getTerrain())
        Terrain terrain = getTerrain(tile);
        Point p = tile.getLocation();
        Node pageNode = getPageNode(p, root);

        // This tile is about to be rebuilt -- drop its old torch/terrain
        // lights before (re)creating them below
        lightRules.clearTileLights(p);

        handleSlabLight(p, terrain, tile.getOwnerId());

        // Per-tile ambient and lighting reveal (including Sight of Evil), blended across tile borders
        lightRules.setTileAmbient(p.x, p.y, getVertexAmbient(terrain, tile.getOwnerId()),
                fogOfWarInformation.isLightingRevealed(p));

        // Room
        boolean isRoomTile = terrain.getFlags().contains(Terrain.TerrainFlag.ROOM);
        RoomInstance roomInstance = null;
        Room room = null;
        if (isRoomTile) {

            // Construct the actual room
            room = kwdFile.getRoomByTerrain(terrain.getTerrainId());
            roomInstance = handleRoom(p, room, null);
        }

        // Torch (see https://github.com/tonihele/OpenKeeper/issues/128). Only on
        // lit revealed ground: a tile that is merely perceived (claim scan) shows no torches.
        // After the room is found, as some rooms put their torches between the wall furniture.
        // DK II hangs none over a tile with a door (CBridge 0x439B90)
        if (torchesEnabled && fogOfWarInformation.isLightingRevealed(p) && !terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)
                && (deformer == null || !deformer.isDoor(p.x, p.y))) {
            handleTorch(tile, pageNode, roomInstance);
        }

        if (isRoomTile) {

            // Swap the terrain if this is a bridge
            Terrain bridgeTerrain = kwdFile.getTerrainBridge(tile.getBridgeTerrainType(), room);
            if (bridgeTerrain == null) {
                // Ordinary room on land: the room constructor builds the geometry,
                // but the tile still carries the room terrain's own light
                handleTerrainLight(tile, terrain, true, roomInstance);
                return;
            }
            terrain = bridgeTerrain;
        }

        handleTerrainLight(tile, terrain, isRoomTile, roomInstance);

        handleTop(tile, terrain, pageNode);
        if (terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
            handleSide(tile, pageNode, terrain);
        }
    }

    private void handleTorch(IMapTileInformation tile, Node pageNode, RoomInstance roomInstance) {

        // DKII places at most one torch per tile. At corners, the direction order makes the
        // perpendicular wall skip this tile and resume on the next eligible tile in its run.
        for (WallDirection direction : TorchPlacement.getTorchDirections(tile.getX(), tile.getY(), roomInstance)) {
            Point neighbor = switch (direction) {
                case NORTH -> new Point(tile.getX(), tile.getY() - 1);
                case WEST -> new Point(tile.getX() - 1, tile.getY());
                case SOUTH -> new Point(tile.getX(), tile.getY() + 1);
                case EAST -> new Point(tile.getX() + 1, tile.getY());
            };
            Terrain wallTerrain = getTorchTerrain(neighbor.x, neighbor.y);
            if (wallTerrain != null) {
                addTorch(tile, pageNode, direction, wallTerrain);
                return;
            }
        }
    }

    private void addTorch(IMapTileInformation tile, Node pageNode, WallDirection direction, Terrain wallTerrain) {
        String name = "Torch1"; // null: no model, the light is still added (Hero gate frontend)
        float height = wallTerrain.getLightHeight();
        float angleY;
        Vector3f position;

        switch (direction) {
            case NORTH -> {
                angleY = -FastMath.HALF_PI;
                position = new Vector3f(0, height, -WorldUtils.TILE_WIDTH / 2);
            }
            case WEST -> {
                angleY = 0;
                position = new Vector3f(-WorldUtils.TILE_WIDTH / 2, height, 0);
            }
            case SOUTH -> {
                angleY = FastMath.HALF_PI;
                position = new Vector3f(0, height, WorldUtils.TILE_WIDTH / 2);
            }
            case EAST -> {
                angleY = FastMath.PI;
                position = new Vector3f(WorldUtils.TILE_WIDTH / 2, height, 0);
            }
            default -> throw new IllegalStateException("Unexpected torch direction: " + direction);
        }

        // Torch colour/intensity/radius: the room's
        // own values if this tile is in a room, else the global defaults.
        int red;
        int green;
        int blue;
        float intensity;
        float radius;
        float lightHeight;
        float maxRadius = LightConstants.TORCH_LIGHT_MAX_RADIUS_TILES;

        // Room wall torches are defined by the room type. Resolve the room directly from
        // terrain because ordinary RoomInstances are registered after torches are handled.
        if (getTerrain(tile).getFlags().contains(Terrain.TerrainFlag.ROOM)) {
            Room room = kwdFile.getRoomByTerrain(tile.getTerrainId());
            // A room only has a torch model if it names one; otherwise it gets
            // the light but no model. torchColor == 0 (below) removes the torch entirely
            ArtResource torch = room.getTorch();
            if (torch != null && torch.getName() != null && !torch.getName().isEmpty()) {
                name = torch.getName();
            } else {
                name = null;
            }

            Color torchColor = room.getTorchColor();
            if (torchColor == null) {
                return;
            }
            // Each TORCH_COLOR_* room flag adds its channel's full value on top of the stored colour
            int torchRed = LightConstants.withBonus(torchColor.getRed(), room.getFlags().contains(Room.RoomFlag.TORCH_COLOR_RED), LightConstants.TORCH_OVER_BRIGHT_BONUS);
            int torchGreen = LightConstants.withBonus(torchColor.getGreen(), room.getFlags().contains(Room.RoomFlag.TORCH_COLOR_GREEN), LightConstants.TORCH_OVER_BRIGHT_BONUS);
            int torchBlue = LightConstants.withBonus(torchColor.getBlue(), room.getFlags().contains(Room.RoomFlag.TORCH_COLOR_BLUE), LightConstants.TORCH_OVER_BRIGHT_BONUS);
            boolean defaultLight = false;
            if (torchRed == 0 && torchGreen == 0 && torchBlue == 0) {
                defaultLight = true;
                torchRed = LightConstants.getDefaultTorchLightRed(kwdFile);
                torchGreen = LightConstants.getDefaultTorchLightGreen(kwdFile);
                torchBlue = LightConstants.getDefaultTorchLightBlue(kwdFile);
            }
            torchRed = Math.min(torchRed, LightConstants.TORCH_MAX_CHANNEL);
            torchGreen = Math.min(torchGreen, LightConstants.TORCH_MAX_CHANNEL);
            torchBlue = Math.min(torchBlue, LightConstants.TORCH_MAX_CHANNEL);
            // Only an unowned room shows its own (mostly green) torch colour
            red = torchRed;
            green = torchGreen;
            blue = torchBlue;
            intensity = defaultLight ? LightConstants.getDefaultTorchLightIntensity(kwdFile) : room.getTorchIntensity() / 128f;
            radius = defaultLight ? LightConstants.getDefaultTorchLightRadiusTiles(kwdFile) : room.getTorchRadius();
            position.y = lightHeight = defaultLight ? DEFAULT_TORCH_LIGHT_HEIGHT_TILES_FALLBACK : room.getTorchHeight();
            maxRadius = LightConstants.TORCH_LIGHT_MAX_RADIUS_TILES;
        } else {
            red = LightConstants.getDefaultTorchLightRed(kwdFile);
            green = LightConstants.getDefaultTorchLightGreen(kwdFile);
            blue = LightConstants.getDefaultTorchLightBlue(kwdFile);
            intensity = LightConstants.getDefaultTorchLightIntensity(kwdFile);
            radius = LightConstants.getDefaultTorchLightRadiusTiles(kwdFile);
            lightHeight = LightConstants.getDefaultTorchLightHeightTiles(kwdFile);
        }

        if (name != null) {
            attachTorchModel(tile, pageNode, name, angleY, position);
        }

        // The light sits inside the floor tile, hugging the wall face
        // (the model is placed separately above), and stays small
        lightRules.addTorchLight(tile.getLocation(), TorchPlacement.getTorchLightPosition(tile.getLocation(), direction, lightHeight),
                red, green, blue, intensity, Math.min(radius, maxRadius));
    }

    private void attachTorchModel(IMapTileInformation tile, Node pageNode, String name, float angleY, Vector3f position) {
        Spatial spatial = AssetUtils.loadModel(assetManager, name, null);
        spatial.addControl(new TorchControl(kwdFile, assetManager, angleY));
        spatial.rotate(0, angleY, 0);
        Vector3f worldPosition = WorldUtils.pointToVector3f(tile.getLocation()).addLocal(position);
        if (deformer != null) {
            // The wall face this torch hangs on is bent by the terrain deformation,
            // move the torch through the same field so it stays on the wall
            deformer.deform(worldPosition, worldPosition, null);
        }
        spatial.setLocalTranslation(worldPosition);

        Node parent = (Node) getTileNode(tile.getLocation(), (Node) pageNode.getChild(WALL_INDEX));
        // This tile node can still carry a translation left over from when this
        // exact tile was rendered as SOLID (either genuinely solid terrain, or -
        // just as often - the unexplored fog-rock placeholder while this tile
        // hadn't been explored yet): handleSide() positions a solid tile's wall
        // geometry by translating the WHOLE tile node via
        // AssetUtils.translateToTile(), not by offsetting the geometry itself.
        // A torch is only ever placed once this host tile is confirmed non-solid
        // (real floor terrain), and fog exploration is sticky - it will never
        // become solid again - so it's safe, and necessary, to zero that out
        // before attaching anything positioned in absolute (tile.getLocation())
        // terms here, or the tile's own offset ends up applied twice.
        parent.setLocalTranslation(Vector3f.ZERO);
        parent.attachChild(spatial);
    }

    private Terrain getTorchTerrain(int x, int y) {
        IMapTileInformation tile = getMapData().getTile(x, y);
        if (tile == null) {
            return null;
        }
        Terrain terrain = getTerrain(tile);
        return TorchPlacement.hasTorches(terrain) ? terrain : null;
    }

    private RoomInstance handleRoom(Point p, Room room, Thing.Room thing) {
        if (roomCoordinates.containsKey(p)) {
            RoomInstance roomInstance = roomCoordinates.get(p);
            return roomInstance;
        }

        RoomInstance roomInstance = new RoomInstance(room, thing != null ? thing : roomThings.get(p));
        roomInstance.setOwnerId(getMapData().getTile(p).getOwnerId());
        findRoom(p, roomInstance, thing);
        findRoomWallSections(roomInstance);
        straightenPillars(roomInstance);

        Spatial roomNode = handleRoom(roomInstance);
        if (roomNode != null) {
            roomsNode.attachChild(roomNode);
        }

        // Add to registry
        roomNodes.put(roomInstance, roomNode);

        // Portal light
        if (room.getRoomId() == ROOM_PORTAL_ID || room.getRoomId() == ROOM_HERO_PORTAL_ID) {
            Point center = getRoomCenterTile(roomInstance);
            // Tile (x, y) is centred on (x, y) in world space, not (x + 0.5, y + 0.5)
            Vector3f position = new Vector3f(center.x, 0.49f, center.y);
            lightRules.addPortalLight(roomInstance, position);
        }

        return roomInstance;
    }

    /**
     * The centroid of a room's coordinates, used as its "centre tile"
     *.
     */
    /**
     * The room tile closest to the centroid: for a non-convex room the plain
     * centroid can fall outside the room, but the portal light belongs on a
     * real room tile.
     */
    static Point getRoomCenterTile(RoomInstance roomInstance) {
        Point centroid = getRoomCenter(roomInstance);
        Point best = centroid;
        double bestDistance = Double.MAX_VALUE;
        for (Point coordinate : roomInstance.getCoordinates()) {
            double distance = centroid.distance(coordinate);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = coordinate;
            }
        }
        return best;
    }

    private static Point getRoomCenter(RoomInstance roomInstance) {
        long sumX = 0;
        long sumY = 0;
        List<Point> coordinates = roomInstance.getCoordinates();
        for (Point coordinate : coordinates) {
            sumX += coordinate.x;
            sumY += coordinate.y;
        }
        int count = coordinates.size();
        return new Point((int) (sumX / count), (int) (sumY / count));
    }

    /**
     * Handle top construction on the tile
     *
     * @param tile this tile
     * @param terrain DO NOT REMOVE. Need for construct water bed
     * @param pageNode page node
     */
    private void handleTop(IMapTileInformation tile, Terrain terrain, Node pageNode) {

        ArtResource model = terrain.getCompleteResource();
        Point p = tile.getLocation();
        Spatial spatial;
        // For water construction type (lava & water), there are 8 pieces (0-7 suffix) in complete resource
        // And in the top resource there is the actual lava/water
        if (terrain.getFlags().contains(Terrain.TerrainFlag.CONSTRUCTION_TYPE_WATER)) {

            // Store the batch instance
            if (!terrainBatchCoordinates.containsKey(p)) {
                EntityInstance<Terrain> entityInstance = new EntityInstance<>(terrain);
                findTerrainBatch(p, entityInstance);
                if (terrain.getFlags().contains(Terrain.TerrainFlag.LAVA)) {
                    lavaBatches.add(entityInstance);
                } else {
                    waterBatches.add(entityInstance);
                }
            }

            spatial = new WaterConstructor(kwdFile).construct(getMapData(), p.x, p.y, terrain, assetManager, model.getName());

        } else if (terrain.getFlags().contains(Terrain.TerrainFlag.CONSTRUCTION_TYPE_QUAD)) {
            // If this resource is type quad, parse it together. With fixed Hero Lair
            String modelName = (model == null && terrain.getTerrainId() == 35) ? "hero_outpost_floor" : model.getName();
            spatial = new SingleQuadConstructor(kwdFile).construct(getMapData(), p.x, p.y, terrain, assetManager, modelName);

        } else {

            if (terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
                model = terrain.getTopResource();
            }
            spatial = loadModel(model.getName(), model);
        }

        if (terrain.getFlags().contains(Terrain.TerrainFlag.RANDOM_TEXTURE)) {
            setRandomTexture(spatial, tile);
        }

        Node topTileNode;
        if (terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
            topTileNode = getTileNode(p, (Node) pageNode.getChild(TOP_INDEX));
        } else {
            topTileNode = getTileNode(p, (Node) pageNode.getChild(FLOOR_INDEX));
        }

        topTileNode.attachChild(spatial);
        applyTerrainLighting(topTileNode, terrain, tile.getOwnerId());
        // setTileMaterialToGeometries (tag/flash/decay tint) may clone a
        // fresh Material past this point - register whatever's actually on
        // the geometries afterwards, not applyTerrainLighting's now possibly
        // stale list, or LightRules would keep pushing light updates onto an
        // orphaned Material no longer attached to anything on screen.
        setTileMaterialToGeometries(tile, topTileNode);
        lightRules.bindMaterials(collectMaterials(topTileNode));
        AssetUtils.translateToTile(topTileNode, p);
        if (deformer != null) {
            deformer.apply(spatial, pageNode.getParent());
        }
    }

    private void handleSide(IMapTileInformation tile, Node pageNode, Terrain terrain) {
        Point p = tile.getLocation();
        Node sideTileNode = getTileNode(p, (Node) pageNode.getChild(WALL_INDEX));

        List<Spatial> walls = new ArrayList<>(WallDirection.values().length);
        for (WallDirection direction : WallDirection.values()) {
            Spatial wall = getWallSpatial(tile, direction);
            if (wall instanceof BatchNode batched && deformer != null) {
                wall = unbatch(batched);
            }
            if (wall != null) {
                wall.rotate(0, direction.getAngle(), 0);
                sideTileNode.attachChild(wall);
                walls.add(wall);
            }
        }

        applyTerrainLighting(sideTileNode, terrain, tile.getOwnerId());
        setTileMaterialToGeometries(tile, sideTileNode);
        lightRules.bindMaterials(collectMaterials(sideTileNode));
        AssetUtils.translateToTile(sideTileNode, p);
        if (deformer != null) {
            for (Spatial wall : walls) {
                deformer.apply(wall, pageNode.getParent());
            }
        }
    }

    /**
     * The room wall end pieces come out of the room constructor already
     * batched. A batch keeps its vertices in world space and refreshes them
     * from the original meshes, so it can't be bent afterwards: take the
     * pieces out of it, the page batch merges them like any other wall.
     */
    private static Node unbatch(BatchNode batched) {
        Node result = new Node(batched.getName());
        result.setLocalTransform(batched.getLocalTransform());
        for (Spatial child : new ArrayList<>(batched.getChildren())) {
            if (child instanceof Geometry geometry && !geometry.isGrouped()) {
                continue; // The merged result
            }
            child.depthFirstTraversal(new SceneGraphVisitor() {
                @Override
                public void visit(Spatial spatial) {
                    if (spatial instanceof Geometry geometry && geometry.isGrouped()) {
                        geometry.unassociateFromGroupNode();
                    }
                }
            });
            result.attachChild(child);
        }
        return result;
    }

    public void flashTile(boolean enabled, List<Point> points) {
        if (enabled) {
            flashedTiles.addAll(points);
        } else {
            flashedTiles.removeAll(points);
        }

        updateTiles(points.toArray(Point[]::new));
    }

    /**
     * Get the terrain tile node
     *
     * @param p the tile coordinates
     * @param page the page node
     * @return tile node
     */
    private Node getTileNode(Point p, Node page) {
        return (Node) page.getChild(getTileNodeIndex(p));
    }

    /**
     * Get index for the tile node, where it should be
     *
     * @param p the tile coordinates
     * @return the index inside the page
     */
    private int getTileNodeIndex(Point p) {
        int tileX = p.x - ((int) Math.floor(p.x / (float) PAGE_SQUARE_SIZE)) * PAGE_SQUARE_SIZE;
        int tileY = p.y - ((int) Math.floor(p.y / (float) PAGE_SQUARE_SIZE)) * PAGE_SQUARE_SIZE;
        return tileY * PAGE_SQUARE_SIZE + tileX;
    }

    /**
     * Get the terrain "page" we are on
     *
     * @param p the tile coordinates
     * @param root the root node
     * @return page node
     */
    protected Node getPageNode(Point p, Node root) {
        int pageX = (int) Math.floor(p.x / (float) PAGE_SQUARE_SIZE);
        int pageY = (int) Math.floor(p.y / (float) PAGE_SQUARE_SIZE);

        // Get the page index
        int index = pageX;
        if (pageY > 0) {
            int pagesPerRow = (int) Math.ceil(getMapData().getWidth() / (float) PAGE_SQUARE_SIZE);
            index += pagesPerRow * pageY;
        }
        return (Node) root.getChild(index);
    }

    /**
     * Checks if this terrain piece is actually a room and the room type has
     * walls
     *
     * @param tile the terrain tile
     * @return true if this is a room and it has its own walls
     */
    private boolean hasRoomWalls(IMapTileInformation tile) {
        Terrain terrain = getTerrain(tile);
        if (terrain.getFlags().contains(Terrain.TerrainFlag.ROOM)) {

            Room room = kwdFile.getRoomByTerrain(terrain.getTerrainId());
            return hasRoomWalls(room);
        }
        return false;
    }

    public static boolean hasRoomWalls(Room room) {
        return room.getFlags().contains(Room.RoomFlag.HAS_WALLS)
                || room.getTileConstruction() == Room.TileConstruction.HERO_GATE_FRONT_END
                || room.getTileConstruction() == Room.TileConstruction.HERO_GATE_3_BY_1;
    }

    /**
     * Find the room starting from a certain point, rooms are never diagonally
     * attached
     *
     * @param p starting point
     * @param roomInstance the room instance
     * @param thing fixed room item
     */
    private void findRoom(Point p, RoomInstance roomInstance, Thing.Room thing) {
        IMapTileInformation tile = getMapData().getTile(p);

        // Get the terrain
        Terrain terrain = kwdFile.getTerrain(tile.getTerrainId());
        if (terrain.getFlags().contains(Terrain.TerrainFlag.ROOM)) {

            if (!roomCoordinates.containsKey(p)) {
                if (tile.getOwnerId() == roomInstance.getOwnerId()
                        && roomInstance.getRoom().equals(kwdFile.getRoomByTerrain(terrain.getTerrainId()))) {

                    // Add the coordinate
                    roomCoordinates.put(p, roomInstance);
                    roomInstance.addCoordinate(p);
                    if (thing != null) {
                        roomThings.put(p, thing);
                    }

                    // Find north
                    findRoom(new Point(p.x, p.y - 1), roomInstance, thing);

                    // Find east
                    findRoom(new Point(p.x + 1, p.y), roomInstance, thing);

                    // Find south
                    findRoom(new Point(p.x, p.y + 1), roomInstance, thing);

                    // Find west
                    findRoom(new Point(p.x - 1, p.y), roomInstance, thing);
                }
            }
        }
    }

    /**
     * Find a terrain batch starting from a certain point, they are never
     * diagonally attached
     *
     * @param p starting point
     * @param entityInstance the batch instance
     */
    private void findTerrainBatch(Point p, EntityInstance<Terrain> entityInstance) {
        IMapTileInformation tile = getMapData().getTile(p);

        if (!terrainBatchCoordinates.containsKey(p)) {

            // Get the terrain
            Terrain terrain = getTerrain(tile);
            Terrain bridgeTerrain = kwdFile.getTerrainBridge(tile.getBridgeTerrainType(), terrain);
            if (bridgeTerrain != null) {
                terrain = bridgeTerrain;
            }

            if (entityInstance.getEntity().equals(terrain)) {

                // Add the coordinate
                terrainBatchCoordinates.put(p, entityInstance);
                entityInstance.addCoordinate(p);

                // Find north
                findTerrainBatch(new Point(p.x, p.y - 1), entityInstance);

                // Find east
                findTerrainBatch(new Point(p.x + 1, p.y), entityInstance);

                // Find south
                findTerrainBatch(new Point(p.x, p.y + 1), entityInstance);

                // Find west
                findTerrainBatch(new Point(p.x - 1, p.y), entityInstance);
            }
        }
    }

    /**
     * Constructs the given room
     *
     * @param roomInstance the room instance
     */
    private Spatial handleRoom(RoomInstance roomInstance) {
        RoomConstructor roomConstructor = RoomFactory.constructRoom(roomInstance, assetManager, kwdFile);
        roomActuals.put(roomInstance, roomConstructor);
        updateRoomWalls(roomInstance);
        if (roomConstructor != null) {
            // Vertex ambient: the room's own terrain type, used
            // by RoomConstructor to pre-swap its floor/wall materials to
            // Vertex BEFORE it batches them (jME forbids re-materialling
            // after batching).
            Terrain roomTerrain = kwdFile.getTerrain(roomInstance.getRoom().getTerrainId());
            roomConstructor.setAmbient(getVertexAmbient(roomTerrain, roomInstance.getOwnerId()));

            Spatial roomNode = roomConstructor.construct(fogOfWarInformation, deformer);
            roomShapes.put(roomInstance, getRoomShape(roomInstance));
            if (effectManager != null && kwdFile.getEffect(20) != null && RoomFlameControl.isEligible(roomInstance)) {
                if (roomFlames == null) {
                    roomFlames = new RoomFlameManager(roomsNode, effectManager, fogOfWarInformation);
                }
                roomFlames.add(roomInstance);
            }
            List<Material> materials = roomConstructor.getLightingMaterials();
            if (!materials.isEmpty()) {
                lightRules.bindMaterials(materials);
            }

            return roomNode;
        }
        return null;
    }

    /**
     * Handle the terrain-light source for a tile: a positioned {@code LightSource}, not a material
     * constant, so it illuminates its surroundings like a torch does.
     * <p>
     * {@code terrain} is whatever {@link #getTerrain(IMapTileInformation)}
     * already resolved for this tile's mesh (real terrain, the Claim Scan
     * stand-in, or the plain rock stand-in) - the fog decision lives there,
     * not here, so mesh and light can never disagree about what a tile is.
     */
    private void handleTerrainLight(IMapTileInformation tile, Terrain terrain, boolean isRoomTile, RoomInstance roomInstance) {
        Point p = tile.getLocation();
        // The dungeon heart room gets no terrain light
        if (isRoomTile && roomInstance != null && roomInstance.getRoom() == kwdFile.getDungeonHeart()) {
            return;
        }
        Terrain lightingTerrain = isRoomTile
                ? (isInteriorRoomSlab(p, roomInstance) ? terrain : null)
                : terrain;
        boolean useClaimScanColour = false;
        boolean perceivedUnexplored = false;

        // Perceived-but-unexplored, non-room tile: terrains that
        // reveal through fog keep their own light, everything else glows as
        // Claim Scan. The mesh keeps its rock stand-in (see getTerrain()); only
        // the light looks at the real terrain. Tests lighting reveal, not isVisible():
        // isVisible() is already true for a perceived reveal-through-fog tile
        // (Impenetrable Rock, water, lava), which must glow like any other.
        if (!isRoomTile && !fogOfWarInformation.isLightingRevealed(p) && fogOfWarInformation.isPerceived(p)) {
            perceivedUnexplored = true;
            Terrain real = kwdFile.getTerrain(tile.getTerrainId());
            lightingTerrain = real.getFlags().contains(Terrain.TerrainFlag.REVEAL_THROUGH_FOG_OF_WAR)
                    ? real
                    : getClaimScanPlaceholderTerrain();
            // Gold/gems (goldValue != 0) keep their own colour through the rock;
            // the rest take the CLAIM_SCAN_LIGHT_* colour.
            useClaimScanColour = lightingTerrain != null && lightingTerrain.getGoldValue() == 0;
        }

        if (lightingTerrain == null || !lightingTerrain.getFlags().contains(Terrain.TerrainFlag.TERRAIN_LIGHT)
                || !isTerrainLightEnabled(isRoomTile, perceivedUnexplored)) {
            return;
        }

        boolean claimScan = useClaimScanColour || lightingTerrain.getTerrainId() == CLAIM_SCAN_TERRAIN_ID;
        int[] rgb = claimScan ? getClaimScanLightColour() : getTerrainLightColour(lightingTerrain);

        // Tile (x, y) is centred on (x, y) in world space
        Vector3f position = new Vector3f(p.x, lightingTerrain.getLightHeight(), p.y);
        LightSource light = lightRules.addTerrainLight(p, position, rgb[0], rgb[1], rgb[2],
                claimScan ? CLAIM_SCAN_LIGHT_INTENSITY
                        : isRoomTile ? LightConstants.ROOM_TERRAIN_LIGHT_INTENSITY : LightConstants.TERRAIN_LIGHT_INTENSITY);
        // Water and lava must not tint the colour of a torch that lights the same ground
        EnumSet<Terrain.TerrainFlag> flags = lightingTerrain.getFlags();
        light.setYieldsToTorches(flags.contains(Terrain.TerrainFlag.WATER) || flags.contains(Terrain.TerrainFlag.LAVA));
    }

    /**
     * Only the claim-scan / perceived glow is kept; room and ordinary
     * terrain lights are switched off (see LightConstants)
     */
    private static boolean isTerrainLightEnabled(boolean isRoomTile, boolean perceivedUnexplored) {
        if (isRoomTile) {
            return LightConstants.ROOM_LIGHTING_ENABLED;
        }
        return perceivedUnexplored || LightConstants.EXPLORED_TERRAIN_LIGHTS_ENABLED;
    }

    /**
     * The stand-in's own baked colour is always overridden by these level variables.
     */
    private int[] getClaimScanLightColour() {
        // Green and blue are only dimmed by the intensity when gamma correction is applied
        float scale = Main.getUserSettings().getAppSettings().isGammaCorrection() ? CLAIM_SCAN_LIGHT_INTENSITY : 1f;
        return new int[]{LightConstants.getClaimScanLightRed(kwdFile),
            Math.round(LightConstants.getClaimScanLightGreen(kwdFile) * scale),
            Math.round(LightConstants.getClaimScanLightBlue(kwdFile) * scale)};
    }

    private static int[] getTerrainLightColour(Terrain terrain) {
        Color c = terrain.getTerrainLight();
        EnumSet<Terrain.TerrainFlag> flags = terrain.getFlags();
        return new int[]{
            LightConstants.withBonus(c.getRed(), flags.contains(Terrain.TerrainFlag.TERRAIN_COLOR_RED), LightConstants.TERRAIN_OVER_BRIGHT_BONUS),
            LightConstants.withBonus(c.getGreen(), flags.contains(Terrain.TerrainFlag.TERRAIN_COLOR_GREEN), LightConstants.TERRAIN_OVER_BRIGHT_BONUS),
            LightConstants.withBonus(c.getBlue(), flags.contains(Terrain.TerrainFlag.TERRAIN_COLOR_BLUE), LightConstants.TERRAIN_OVER_BRIGHT_BONUS)};
    }

    /**
     * Slab light: enabled when the terrain's own
     * {@code Light} block has a non-zero colour. Not used by stock terrain.
     * {@code PLAYER_COLOURED} uses the slab owner's colour.
     */
    private void handleSlabLight(Point p, Terrain terrain, short ownerId) {
        Light light = terrain.getSlabLight();
        if (light == null || light.getColor() == null) {
            return;
        }
        Color c = light.getColor();
        if (c.getRed() == 0 && c.getGreen() == 0 && c.getBlue() == 0) {
            return;
        }
        EnumSet<Light.LightFlag> flags = light.getFlags();
        int red = LightConstants.withBonus(c.getRed(), flags.contains(Light.LightFlag.COLOR_RED), LightConstants.OVER_BRIGHT_BONUS);
        int green = LightConstants.withBonus(c.getGreen(), flags.contains(Light.LightFlag.COLOR_GREEN), LightConstants.OVER_BRIGHT_BONUS);
        int blue = LightConstants.withBonus(c.getBlue(), flags.contains(Light.LightFlag.COLOR_BLUE), LightConstants.OVER_BRIGHT_BONUS);
        if (flags.contains(Light.LightFlag.PLAYER_COLOURED)) {
            int[] player = LightConstants.getPlayerLightColour(ownerId);
            red = Math.max(LightConstants.PLAYER_COLOURED_MIN, red * player[0] / 255);
            green = Math.max(LightConstants.PLAYER_COLOURED_MIN, green * player[1] / 255);
            blue = Math.max(LightConstants.PLAYER_COLOURED_MIN, blue * player[2] / 255);
        }
        Vector3f offset = LightConstants.toJmeOffset(light.getmKPos());
        Vector3f position = new Vector3f(p.x + offset.x, offset.y, p.y + offset.z);
        lightRules.addSlabLight(p, position, red, green, blue, light.getRadius(),
                flags.contains(Light.LightFlag.PULSE), flags.contains(Light.LightFlag.FLICKER));
    }

    /**
     * All 8 neighbours belong to the same room instance.
     */
    private boolean isInteriorRoomSlab(Point p, RoomInstance roomInstance) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                if (!roomInstance.hasCoordinate(new Point(p.x + dx, p.y + dy))) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Swaps every geometry under {@code node}'s Flat material (created by
     * KmfModelLoader) for a Vertex material carrying this tile's
     * per-terrain-type vertex ambient, and returns them
     * so the caller can register them with {@link LightRules} -- terrain
     * lights and global ambient are pushed
     * into these materials continuously by {@link SceneLights}, since they
     * change with flicker/pulse/settings.
     */
    private List<Material> applyTerrainLighting(Node node, Terrain terrain, short ownerId) {
        List<Material> materials = new ArrayList<>();
        ColorRGBA ambient = getVertexAmbient(terrain, ownerId);
        boolean solid = terrain.getFlags().contains(Terrain.TerrainFlag.SOLID);
        node.depthFirstTraversal(new SceneGraphVisitor() {
            @Override
            public void visit(Spatial spatial) {
                if (spatial instanceof BatchNode batchNode) {
                    // Room-wall corner pieces (RoomConstructor.getWallSpatial)
                    // pre-swap themselves to Vertex before their own
                    // internal batch() call (jME forbids re-materialling
                    // after batching, whether per-geometry or via
                    // BatchNode.setMaterial) -- just collect the result here.
                    Material existing = firstGeometryMaterial(batchNode);
                    if (existing != null && AssetUtils.isVertexMaterial(existing)) {
                        materials.add(existing);
                    }
                    return; // traversal still descends; children are isBatched() and skipped below
                }
                if (!(spatial instanceof Geometry geometry) || geometry.isBatched()) {
                    return;
                }
                Material vertex = AssetUtils.createVertexMaterial(assetManager, geometry.getMaterial(), ambient);
                if (solid && !litSolidTerrain) {
                    vertex.setFloat("MinLight", 0f);
                } else if (solid) {
                    vertex.setFloat("RockFloor", LightConstants.LIT_SOLID_ROCK_MIN_LIGHT);
                }
                if (solid && !litSolidTerrain) {
                    // The ambient map is sampled bilinearly: keep the neighbouring floor's ambient off the wall
                    vertex.setFloat("AmbientScale", 0f);
                }
                geometry.setMaterial(vertex);
                materials.add(vertex);
            }
        });
        return materials;
    }

    private static Material firstGeometryMaterial(Node node) {
        Material[] result = new Material[1];
        node.depthFirstTraversal(new SceneGraphVisitor() {
            @Override
            public void visit(Spatial spatial) {
                if (result[0] == null && spatial instanceof Geometry geometry) {
                    result[0] = geometry.getMaterial();
                }
            }
        });
        return result[0];
    }

    /**
     * Gathers whatever Material each Geometry under {@code node} currently
     * carries - called after {@link #applyTerrainLighting} (Vertex
     * conversion) and {@link #setTileMaterialToGeometries} (tag/flash/decay
     * tint, which clones a fresh Material for a tagged/flashing/decaying
     * tile) have both already run, so this always matches what's actually
     * rendered instead of a pre-clone reference.
     */
    private static List<Material> collectMaterials(Node node) {
        List<Material> materials = new ArrayList<>();
        node.depthFirstTraversal(new SceneGraphVisitor() {
            @Override
            public void visit(Spatial spatial) {
                if (spatial instanceof BatchNode batchNode) {
                    Material existing = firstGeometryMaterial(batchNode);
                    if (existing != null && AssetUtils.isVertexMaterial(existing)) {
                        materials.add(existing);
                    }
                    return;
                }
                if (!(spatial instanceof Geometry geometry) || geometry.isBatched()) {
                    return;
                }
                materials.add(geometry.getMaterial());
            }
        });
        return materials;
    }

    /**
     * Overrides {@link LightConstants#TERRAIN_AMBIENT_ENABLED}; call before
     * the map is loaded (the ambient is baked into the materials).
     */
    public void setTerrainAmbientEnabled(boolean terrainAmbientEnabled) {
        this.terrainAmbientEnabled = terrainAmbientEnabled;
    }

    private ColorRGBA getVertexAmbient(Terrain terrain, short ownerId) {
        if (!LightConstants.ROOM_LIGHTING_ENABLED && terrain.getFlags().contains(Terrain.TerrainFlag.ROOM)) {
            return ColorRGBA.Black; // no per-room ambient, see LightConstants.ROOM_LIGHTING_ENABLED
        }
        if (!terrainAmbientEnabled
                || (!litSolidTerrain && terrain.getFlags().contains(Terrain.TerrainFlag.SOLID))) {
            // see LightConstants.TERRAIN_AMBIENT_ENABLED; solid tiles (rock, walls) get none unless lit solid rock is on
            return ColorRGBA.Black;
        }
        if (terrain.getFlags().contains(Terrain.TerrainFlag.AMBIENT_LIGHT)) {
            Color c = terrain.getAmbientLight();
            int r = LightConstants.withBonus(c.getRed(), terrain.getFlags().contains(Terrain.TerrainFlag.AMBIENT_COLOR_RED), LightConstants.TERRAIN_OVER_BRIGHT_BONUS);
            int g = LightConstants.withBonus(c.getGreen(), terrain.getFlags().contains(Terrain.TerrainFlag.AMBIENT_COLOR_GREEN), LightConstants.TERRAIN_OVER_BRIGHT_BONUS);
            int b = LightConstants.withBonus(c.getBlue(), terrain.getFlags().contains(Terrain.TerrainFlag.AMBIENT_COLOR_BLUE), LightConstants.TERRAIN_OVER_BRIGHT_BONUS);
            float scale = terrain.getFlags().contains(Terrain.TerrainFlag.ROOM)
                    && Main.getUserSettings().getAppSettings().isGammaCorrection() ? LightConstants.ROOM_AMBIENT_SCALE : 1f;
            return new ColorRGBA(r * scale / 255f, g * scale / 255f, b * scale / 255f, 1f);
        }

        // Player-coloured (claimed) paths and walls get no owner tint here: they
        // are lit by the torches and other lights only. The owner tint that used
        // to be added as ambient made a red keeper's claimed tiles read red.
        return ColorRGBA.Black;
    }

    /**
     * Material tweak used for {@link Water}'s own material, which does not
     * come from a KMF model. {@code UseMaterialColors} is false there, so the
     * parameters have no visible effect.
     *
     * @param material the material to adjust
     * @param terrain the terrain data
     */
    public static void setTerrainMaterialLighting(Material material, Terrain terrain) {

        // Ambient light
        if (terrain.getFlags().contains(Terrain.TerrainFlag.AMBIENT_LIGHT)) {
            Color c = terrain.getAmbientLight();
            int r = c.getRed();
            if (terrain.getFlags().contains(Terrain.TerrainFlag.AMBIENT_COLOR_RED)) {
                r += 256;
            }
            int g = c.getGreen();
            if (terrain.getFlags().contains(Terrain.TerrainFlag.AMBIENT_COLOR_GREEN)) {
                g += 256;
            }
            int b = c.getBlue();
            if (terrain.getFlags().contains(Terrain.TerrainFlag.AMBIENT_COLOR_BLUE)) {
                b += 256;
            }
            material.setColor("Ambient", new ColorRGBA(r / 255f, g / 255f, b / 255f, 0));
        }

        // Not sure what the terrain light is supposed to be
        if (terrain.getFlags().contains(Terrain.TerrainFlag.TERRAIN_LIGHT)) {
            Color c = terrain.getTerrainLight();
            int r = c.getRed();
            if (terrain.getFlags().contains(Terrain.TerrainFlag.TERRAIN_COLOR_RED)) {
                r += 256;
            }
            int g = c.getGreen();
            if (terrain.getFlags().contains(Terrain.TerrainFlag.TERRAIN_COLOR_GREEN)) {
                g += 256;
            }
            int b = c.getBlue();
            if (terrain.getFlags().contains(Terrain.TerrainFlag.TERRAIN_COLOR_BLUE)) {
                b += 256;
            }
            material.setColor("Specular", new ColorRGBA(r / 255f, g / 255f, b / 255f, 0));
        }
        material.setColor("Diffuse", ColorRGBA.White);
        if (material.getMaterialDef().getMaterialParam("UseMaterialColors") != null) {
            material.setBoolean("UseMaterialColors", false); // Hmm...
        }
    }

    /**
     * Remove all the given room instances (and actually removes them from the
     * scene)
     *
     * @param instances room instances to remove
     */
    /**
     * The pillar models are straight, so the terrain around them is too
     */
    private void straightenPillars(RoomInstance instance) {
        if (deformer == null) {
            return;
        }
        Set<Point> pillars = PillarPlacement.getPillarTiles(instance);
        if (!pillars.isEmpty()) {
            roomPillars.put(instance, pillars);
            for (Point p : pillars) {
                deformer.setStraight(p.x, p.y, true);
                markAroundDirty(p);
            }
        }
    }

    private void markAroundDirty(Point p) {
        if (!initialLoadDone) {
            return;
        }
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                pillarDirtyTiles.add(new Point(p.x + dx, p.y + dy));
            }
        }
    }

    /**
     * Finds the pillar tiles of all the rooms ahead of the actual room construction, without registering
     * the rooms. The rooms get registered (and the pillars tracked) as they are met.
     */
    private void straightenAllPillars() {
        if (deformer == null) {
            return;
        }
        Set<Point> visited = new HashSet<>();
        for (IMapTileInformation tile : getMapData()) {
            Point start = tile.getLocation();
            Terrain terrain = getTerrain(tile);
            if (visited.contains(start) || !terrain.getFlags().contains(Terrain.TerrainFlag.ROOM)) {
                continue;
            }
            Room room = kwdFile.getRoomByTerrain(terrain.getTerrainId());
            if (room == null) {
                continue;
            }

            // Flood the room, like findRoom does
            RoomInstance instance = new RoomInstance(room, roomThings.get(start));
            java.util.ArrayDeque<Point> queue = new java.util.ArrayDeque<>();
            queue.add(start);
            visited.add(start);
            while (!queue.isEmpty()) {
                Point p = queue.poll();
                instance.addCoordinate(p);
                for (Point n : new Point[]{new Point(p.x, p.y - 1), new Point(p.x + 1, p.y),
                    new Point(p.x, p.y + 1), new Point(p.x - 1, p.y)}) {
                    IMapTileInformation neighbour = getMapData().getTile(n);
                    if (neighbour == null || visited.contains(n)) {
                        continue;
                    }
                    Terrain neighbourTerrain = getTerrain(neighbour);
                    if (neighbourTerrain.getFlags().contains(Terrain.TerrainFlag.ROOM)
                            && room.equals(kwdFile.getRoomByTerrain(neighbourTerrain.getTerrainId()))) {
                        visited.add(n);
                        queue.add(n);
                    }
                }
            }
            for (Point p : PillarPlacement.getPillarTiles(instance)) {
                deformer.setStraight(p.x, p.y, true);
            }
        }
    }

    private void releasePillars(RoomInstance instance) {
        Set<Point> pillars = roomPillars.remove(instance);
        if (pillars != null && deformer != null) {
            for (Point p : pillars) {
                deformer.setStraight(p.x, p.y, false);
                markAroundDirty(p);
            }
        }
    }

    protected void removeRoomInstances(RoomInstance... instances) {
        for (RoomInstance instance : instances) {
            Spatial roomNode = roomNodes.remove(instance);
            if (roomNode != null) { // Not built, if it failed or there is no constructor for the room
                roomsNode.detachChild(roomNode);
            }

            roomActuals.remove(instance);
            roomShapes.remove(instance);
            releasePillars(instance);
            for (Point p : instance.getCoordinates()) {
                roomCoordinates.remove(p);
            }

            lightRules.removeRoomLight(instance);
        }
    }

    /**
     * Find room wall sections, continuous sections facing the same way
     *
     * @param roomInstance room instance
     */
    private void findRoomWallSections(RoomInstance roomInstance) {
        if (hasRoomWalls(roomInstance.getRoom())) {
            for (Point p : roomInstance.getCoordinates()) {
                Point alignment = getRoomWallAlignment(getMapData().getTile(p));
                if (alignment != null) {
                    roomInstance.setWallAlignment(alignment);
                    break;
                }
            }
            roomInstance.setWallSections(WallSection.findWallSections(roomInstance, getMapData(), kwdFile));
        }
    }

    /**
     * How the walls of the room on the tile are lined up, see
     * {@link RoomInstance#getWallAlignment()}
     *
     * @param tile the tile
     * @return the alignment, or null if it isn't known. The walls themselves
     * tell it then
     */
    protected Point getRoomWallAlignment(IMapTileInformation tile) {
        return null;
    }

    /**
     * Whether the room on the tile was built lined up another way than it is
     */
    private boolean isRealigned(IMapTileInformation tile) {
        RoomInstance roomInstance = roomCoordinates.get(tile.getLocation());
        if (roomInstance == null || !hasRoomWalls(roomInstance.getRoom())) {
            return false;
        }
        Point alignment = getRoomWallAlignment(tile);
        return alignment != null && !alignment.equals(roomInstance.getWallAlignment());
    }

    /**
     * Update the selected rooms' walls
     *
     * @param rooms the rooms to update
     */
    protected void updateRoomWalls(RoomInstance... rooms) {
        for (RoomInstance room : rooms) {
            findRoomWallSections(room);
        }
    }

    protected void updateRoomWalls(List<RoomInstance> rooms) {
        updateRoomWalls(rooms.toArray(RoomInstance[]::new));
    }

    /**
     * Redraws a room instance
     *
     * @param roomInstance the instance to redraw
     */
    protected void updateRoom(RoomInstance roomInstance) {

        // Redraw
        updateRoomWalls(roomInstance);
    }

    /**
     * If you want to monitor the map loading progress, use this method
     *
     * @param progress current progress from 0.0 to 1.0
     */
    protected abstract void updateProgress(final float progress);

}
