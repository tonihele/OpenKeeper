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
package toniarts.openkeeper.view.fogofwar;

import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.fogofwar.FogOfWarRules;
import toniarts.openkeeper.game.fogofwar.FogState;
import toniarts.openkeeper.game.fogofwar.LineOfSightTable;
import toniarts.openkeeper.game.fogofwar.SightOfEvilReveal;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.PossessionCameraState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import javax.annotation.Nullable;

/**
 * The live, per-viewer fog-of-war orchestrator. Runs entirely client-side:
 * it is driven by the same shared {@link EntityData} the renderer already
 * reads (see the fog-of-war design document §4), so it needs no networking
 * of its own beyond the handful of scripted/cheat triggers that originate on
 * the server (reveal action points, the reset/disable console commands).
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class FogOfWarController implements IFogOfWarInformation {

    private static final float VISION_UPDATE_INTERVAL = 0.15f;
    /**
     * The fog is lifted around the possessed creature again when it has moved
     * this many tiles, not at every step
     */
    private static final int POSSESSION_STEP = 4;
    /**
     * And this far: the far corner of a view as wide as it is deep, plus the
     * tiles the creature moves before it is lifted again
     */
    private static final int POSSESSION_RADIUS = (int) Math.ceil(PossessionCameraState.VIEW_DISTANCE_TILES * Math.sqrt(2)) + POSSESSION_STEP;

    private final EntityData entityData;
    private final IKwdFile kwdFile;
    private final IMapDataInformation<? extends IMapTileInformation> mapData;
    private final short viewerId;
    private final Consumer<Point[]> onTilesDirty;
    private final Consumer<EntityId> onEnemySighted;
    private final Consumer<Point> onSightOfEvilClosing;

    private final FogState state;
    private final LineOfSightTable losTable;

    private EntitySet creatureEntities;
    private EntitySet imprisonedCreatures;
    private EntitySet deadCreatures;
    private EntitySet doorEntities;

    private final Map<Point, Entity> doorsByPosition = new HashMap<>();
    private final Set<Point> closedDoorTiles = new HashSet<>();
    private final Set<EntityId> seenEnemies = new HashSet<>();
    private final Set<Point> pendingTaggedTiles = new HashSet<>();

    // Scripts may run on the game thread; visibility is read by the renderer.
    // Keep their temporary reveals separate from permanent exploration.
    private final Set<Point> scriptRevealedTiles = ConcurrentHashMap.newKeySet();

    private final List<Consumer<Point[]>> additionalTilesDirtyListeners = new ArrayList<>();

    private EntityId possessedCreature;
    private Point possessionCentre; // Where the fog was last lifted around the possessed creature
    private volatile Set<Point> possessionTiles = Set.of();
    private float visionUpdateAccumulator;

    private SightOfEvilReveal sightOfEvil;
    private Point sightOfEvilCentre;
    private double sightOfEvilElapsedTicks;
    private volatile Set<Point> sightOfEvilTiles = Set.of();

    public FogOfWarController(EntityData entityData, IKwdFile kwdFile,
            IMapDataInformation<? extends IMapTileInformation> mapData, short viewerId,
            Consumer<Point[]> onTilesDirty, Consumer<EntityId> onEnemySighted, Consumer<Point> onSightOfEvilClosing) {
        this.entityData = entityData;
        this.kwdFile = kwdFile;
        this.mapData = mapData;
        this.viewerId = viewerId;
        this.onTilesDirty = onTilesDirty;
        this.onEnemySighted = onEnemySighted;
        this.onSightOfEvilClosing = onSightOfEvilClosing;

        this.state = new FogState(viewerId, mapData.getWidth(), mapData.getHeight());
        this.losTable = LineOfSightTable.generate(7);
    }

    /**
     * Registers an additional listener for tile-visibility changes, alongside
     * the one passed to the constructor. Used to keep things other than the
     * terrain (e.g. the entities standing on a tile) in sync with fog state,
     * without those things having to poll {@link #isVisible(Point)}
     * themselves.
     */
    public void addTilesDirtyListener(Consumer<Point[]> listener) {
        additionalTilesDirtyListeners.add(listener);
    }

    private void fireTilesDirty(Point[] points) {
        onTilesDirty.accept(points);
        for (Consumer<Point[]> listener : additionalTilesDirtyListeners) {
            listener.accept(points);
        }
    }

    public void start() {
        creatureEntities = entityData.getEntities(Position.class, Owner.class, CreatureComponent.class);
        imprisonedCreatures = entityData.getEntities(CreatureImprisoned.class);
        deadCreatures = entityData.getEntities(Death.class);
        doorEntities = entityData.getEntities(Position.class, DoorComponent.class, DoorViewState.class);
    }

    public void stop() {
        creatureEntities.release();
        imprisonedCreatures.release();
        deadCreatures.release();
        doorEntities.release();
    }

    /**
     * Advances the fog of war: creature vision, possession and the
     * "enemy sighted" check. Must not be called before
     * {@link #seedLevelStart()}, the seeding would wipe what this did.
     *
     * @param tpf time since the last update, in seconds
     */
    public void update(float tpf) {
        visionUpdateAccumulator += tpf;
        if (visionUpdateAccumulator >= VISION_UPDATE_INTERVAL) {
            visionUpdateAccumulator -= VISION_UPDATE_INTERVAL;

            updateDoors();
            updateCreatureVision();
            updatePossession();
        }

        Set<Point> dirty = state.drainDirtyTiles();
        Set<Point> sightOfEvilChanges = updateSightOfEvil(tpf);
        if (!sightOfEvilChanges.isEmpty()) {
            dirty = new HashSet<>(dirty);
            dirty.addAll(sightOfEvilChanges);
        }
        if (!dirty.isEmpty()) {
            if (!pendingTaggedTiles.isEmpty()) {
                // A tile that just became visible is no longer "pending" -
                // its real selected state (server-authoritative) takes over
                for (Point p : dirty) {
                    if (isVisible(p)) {
                        pendingTaggedTiles.remove(p);
                    }
                }
            }
            fireTilesDirty(dirty.toArray(new Point[0]));
        }
    }

    /**
     * Local-only "looks tagged" overlay for still-unexplored tiles (§8.5,
     * see {@link IFogOfWarInformation#isPendingTagged(Point)}). Called when
     * the viewer drags a tag/dig selection over an area that may include
     * unexplored tiles - already-visible tiles are left alone since their
     * real selected state (from the server) already governs their look.
     */
    public void markPendingTagged(List<Point> points, boolean tagged) {
        List<Point> changed = new ArrayList<>();
        for (Point p : points) {

            // A drag can run past the map edge, there is no tile there
            if (mapData.getTile(p) == null || isVisible(p)) {
                continue;
            }
            boolean wasPending = pendingTaggedTiles.contains(p);
            if (tagged) {
                pendingTaggedTiles.add(p);
            } else {
                pendingTaggedTiles.remove(p);
            }
            if (wasPending != tagged) {
                changed.add(p);
            }
        }
        if (!changed.isEmpty()) {
            fireTilesDirty(changed.toArray(new Point[0]));
        }
    }

    private void updateDoors() {
        doorEntities.applyChanges();
        updateDoors(doorEntities);
    }

    private void updateDoors(EntitySet doors) {
        doorsByPosition.clear();
        closedDoorTiles.clear();
        for (Entity e : doors) {

            // A blueprint is no door yet, it doesn't block the view
            if (e.get(DoorViewState.class).blueprint) {
                continue;
            }
            Position position = e.get(Position.class);
            Point p = WorldUtils.vectorToPoint(position.position);
            doorsByPosition.put(p, e);
            if (!e.get(DoorViewState.class).open) {
                closedDoorTiles.add(p);
            }
        }
    }

    private boolean blocksSight(int x, int y) {
        IMapTileInformation tile = mapData.getTile(x, y);
        if (tile == null) {
            return true;
        }
        Terrain terrain = kwdFile.getTerrain(tile.getTerrainId());
        if (terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
            return true;
        }
        Entity door = doorsByPosition.get(new Point(x, y));
        if (door == null) {
            return false;
        }
        Door doorData = kwdFile.getDoorById(door.get(DoorComponent.class).doorId);
        return !doorData.getFlags().contains(Door.DoorFlag.IS_BARRICADE);
    }

    private void updateCreatureVision() {
        creatureEntities.applyChanges();
        imprisonedCreatures.applyChanges();
        deadCreatures.applyChanges();

        for (Entity e : creatureEntities) {
            Owner owner = e.get(Owner.class);
            if (owner.ownerId != viewerId) {
                continue;
            }
            if (imprisonedCreatures.containsId(e.getId()) || deadCreatures.containsId(e.getId())) {
                continue;
            }

            Position position = e.get(Position.class);
            Point tile = WorldUtils.vectorToPoint(position.position);
            if (closedDoorTiles.contains(tile)) {
                continue;
            }

            Creature.Attributes attributes = kwdFile.getCreature(e.get(CreatureComponent.class).creatureId).getAttributes();
            int radius = FogOfWarRules.clampVisionRadius(attributes.getDistanceCanSee());
            FogOfWarRules.exploreVisionRing(state, this::blocksSight, losTable, tile.x, tile.y, radius);
            FogOfWarRules.perceiveDisc(state, tile.x, tile.y, attributes.getPerceptionRange());
        }

        // "Enemy sighted" (§8.5.3): the first time an enemy creature's tile
        // becomes explored, notify once. Checked after our own creatures'
        // vision above so a tile explored this very pass still counts.
        Set<Point> newlyDirty = state.peekDirtyTiles();
        if (newlyDirty.isEmpty()) {
            return;
        }
        for (Entity e : creatureEntities) {
            Owner owner = e.get(Owner.class);
            if (owner.ownerId == viewerId || owner.ownerId == Player.NEUTRAL_PLAYER_ID) {
                continue;
            }
            EntityId id = e.getId();
            if (seenEnemies.contains(id)) {
                continue;
            }
            Position position = e.get(Position.class);
            Point tile = WorldUtils.vectorToPoint(position.position);
            if (newlyDirty.contains(tile) && state.isExplored(tile.x, tile.y)) {
                seenEnemies.add(id);
                onEnemySighted.accept(id);
            }
        }
    }

    private void updatePossession() {
        if (possessedCreature == null) {
            return;
        }
        Entity e = creatureEntities.getEntity(possessedCreature);
        Position position = e != null ? e.get(Position.class) : null;
        if (position == null) {
            // The creature is gone (e.g. killed), possession end is on its way
            return;
        }
        Point tile = WorldUtils.vectorToPoint(position.position);
        FogOfWarRules.explore(state, tile.x, tile.y);
        if (possessionCentre == null || possessionCentre.distance(tile) >= POSSESSION_STEP) {
            possessionCentre = tile;
            liftFogAround(tile);
        }
    }

    /**
     * Shows the tiles the possessed creature can see from where it stands. The
     * ones it has left behind stay as they are until the possession ends
     */
    private void liftFogAround(Point centre) {
        Set<Point> lifted = new HashSet<>(possessionTiles);
        List<Point> hidden = new ArrayList<>();
        for (int x = centre.x - POSSESSION_RADIUS; x <= centre.x + POSSESSION_RADIUS; x++) {
            for (int y = centre.y - POSSESSION_RADIUS; y <= centre.y + POSSESSION_RADIUS; y++) {
                Point p = new Point(x, y);
                if (mapData.getTile(p) == null || centre.distance(p) > POSSESSION_RADIUS) {
                    continue;
                }
                if (!isVisible(p)) {
                    hidden.add(p);
                }

                // Even if it is in view already, that may be just for a while
                lifted.add(p);
            }
        }
        possessionTiles = lifted;
        if (!hidden.isEmpty()) {
            fireTilesDirty(hidden.toArray(new Point[0]));
        }
    }

    private boolean revealsThroughFog(int x, int y) {
        IMapTileInformation tile = mapData.getTile(x, y);
        return tile != null
                && kwdFile.getTerrain(tile.getTerrainId()).getFlags().contains(Terrain.TerrainFlag.REVEAL_THROUGH_FOG_OF_WAR);
    }

    /**
     * Re-runs the level-start seeding (§6.2): clears everything, then
     * explores the viewer's own tiles and their non-solid neighbours, any
     * neutral {@code ALWAYS_EXPLORED} terrain, clears the map border, and
     * finally reveals action points flagged for it.
     * <p>
     * The original "Fog of War" skirmish/network on-off option is not parsed
     * anywhere in this codebase's level loader, so this always seeds as if
     * fog were enabled (matching campaign behaviour) rather than half-wiring
     * a checkbox with no backing data.
     */
    public void seedLevelStart() {
        state.clearAll();
        Set<Point> previouslyRevealed = new HashSet<>(scriptRevealedTiles);
        scriptRevealedTiles.clear();
        pendingTaggedTiles.clear();
        seedOwnedAndAlwaysExploredTiles();
        clearBorder();
        seedActionPoints();

        Set<Point> dirty = new HashSet<>(state.drainDirtyTiles());
        dirty.addAll(previouslyRevealed);
        if (!dirty.isEmpty()) {
            fireTilesDirty(dirty.toArray(new Point[0]));
        }
    }

    /**
     * Seeds the fog of a loaded game. The client saves its explored map, like
     * DK II keeps an explored bit on every tile, and that is put back. A save
     * without it is built again: the level start seeding, and round the
     * viewer's own land what their creatures see from it. Every floor tile the
     * viewer owns explores the tiles in sight as far as a creature sees (DK
     * II's creatures all see 4 tiles), walls and doors block the sight. The
     * land explored further out is dark again then, and the creatures explore
     * it again as they go there.
     *
     * @param exploredTiles the saved explored map, a row of 1s (explored) and
     * 0s per y, or {@code null} if the save has none
     */
    public void seedLoadedGame(@Nullable String[] exploredTiles) {
        if (exploredTiles != null) {
            state.clearAll();
            pendingTaggedTiles.clear();
            for (int y = 0; y < Math.min(exploredTiles.length, mapData.getHeight()); y++) {
                for (int x = 0; x < Math.min(exploredTiles[y].length(), mapData.getWidth()); x++) {
                    if (exploredTiles[y].charAt(x) == '1') {
                        FogOfWarRules.explore(state, x, y);
                    }
                }
            }
            Set<Point> dirty = state.drainDirtyTiles();
            if (!dirty.isEmpty()) {
                fireTilesDirty(dirty.toArray(new Point[0]));
            }
            return;
        }

        seedLevelStart();

        int radius = 0;
        for (Creature creature : kwdFile.getCreatureList()) {
            radius = Math.max(radius, FogOfWarRules.clampVisionRadius(creature.getAttributes().getDistanceCanSee()));
        }

        // The doors block the sight, we haven't taken them in yet
        EntitySet doors = entityData.getEntities(Position.class, DoorComponent.class, DoorViewState.class);
        try {
            updateDoors(doors);
            for (int y = 0; y < mapData.getHeight(); y++) {
                for (int x = 0; x < mapData.getWidth(); x++) {
                    IMapTileInformation tile = mapData.getTile(x, y);
                    if (tile != null && tile.getOwnerId() == viewerId && !blocksSight(x, y)) {
                        FogOfWarRules.exploreVisionRing(state, this::blocksSight, losTable, x, y, radius);
                    }
                }
            }
        } finally {
            doors.release();
        }
        clearBorder();

        Set<Point> dirty = state.drainDirtyTiles();
        if (!dirty.isEmpty()) {
            fireTilesDirty(dirty.toArray(new Point[0]));
        }
    }

    private void seedOwnedAndAlwaysExploredTiles() {
        int width = mapData.getWidth();
        int height = mapData.getHeight();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                IMapTileInformation tile = mapData.getTile(x, y);
                if (tile == null) {
                    continue;
                }
                Terrain terrain = kwdFile.getTerrain(tile.getTerrainId());
                if (tile.getOwnerId() == viewerId) {
                    FogOfWarRules.explore(state, x, y);
                    if (!terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
                        FogOfWarRules.explore(state, x - 1, y);
                        FogOfWarRules.explore(state, x + 1, y);
                        FogOfWarRules.explore(state, x, y - 1);
                        FogOfWarRules.explore(state, x, y + 1);
                    }
                } else if (tile.getOwnerId() == Player.NEUTRAL_PLAYER_ID
                        && terrain.getFlags().contains(Terrain.TerrainFlag.ALWAYS_EXPLORED)) {
                    FogOfWarRules.explore(state, x, y);
                }
            }
        }
    }

    private void clearBorder() {
        int width = mapData.getWidth();
        int height = mapData.getHeight();
        for (int x = 0; x < width; x++) {
            FogOfWarRules.unexplore(state, x, 0);
            FogOfWarRules.unexplore(state, x, height - 1);
        }
        for (int y = 0; y < height; y++) {
            FogOfWarRules.unexplore(state, 0, y);
            FogOfWarRules.unexplore(state, width - 1, y);
        }
    }

    private void seedActionPoints() {
        for (Thing.ActionPoint ap : kwdFile.getThings(Thing.ActionPoint.class)) {
            if (ap.getFlags().contains(Thing.ActionPoint.ActionPointFlag.REVEAL_THROUGH_FOG_OF_WAR)) {
                FogOfWarRules.exploreRect(state, new Point(ap.getStartX(), ap.getStartY()),
                        new Point(ap.getEndX(), ap.getEndY()));
            }
        }
    }

    /**
     * The {@code RESET_FOW} console command: re-seed as if the level had
     * just started.
     */
    public void resetToLevelStart() {
        seedLevelStart();
    }

    /**
     * The {@code REMOVE_FOW} cheat: reveal everything and stop hiding
     * anything further.
     */
    public void disableFogOfWar() {
        state.revealAll();
        state.setFogEnabled(false);

        Set<Point> dirty = state.drainDirtyTiles();
        if (!dirty.isEmpty()) {
            fireTilesDirty(dirty.toArray(new Point[0]));
        }
    }

    /**
     * §6.4: a tile now owned by the viewer becomes explored.
     */
    public void onTileOwnerChanged(List<Point> tiles) {
        for (Point p : tiles) {
            IMapTileInformation tile = mapData.getTile(p);
            if (tile != null && tile.getOwnerId() == viewerId) {
                FogOfWarRules.explore(state, p.x, p.y);
            }
        }
    }

    /**
     * §6.1/§6.4: a room built for the viewer whose {@code TileConstruction}
     * is one of the "whole room at once" kinds is explored in full.
     */
    public void onRoomBuilt(short ownerId, List<Point> tiles) {
        if (tiles.isEmpty() || ownerId != viewerId) {
            return;
        }
        IMapTileInformation sample = mapData.getTile(tiles.get(0));
        if (sample == null) {
            return;
        }
        Room room = kwdFile.getRoomByTerrain(sample.getTerrainId());
        if (room == null) {
            return;
        }
        Room.TileConstruction construction = room.getTileConstruction();
        if (construction == Room.TileConstruction._3_BY_3
                || construction == Room.TileConstruction._3_BY_3_ROTATED
                || construction == Room.TileConstruction._5_BY_5_ROTATED) {
            FogOfWarRules.exploreTiles(state, tiles);
        }
    }

    /**
     * Scripted reveal/conceal of an action point's tiles. Ending a cinematic
     * reveal removes only its temporary visibility, preserving tiles already
     * explored or discovered by creatures/ownership during the reveal.
     */
    public void revealActionPointTiles(List<Point> points, boolean reveal) {
        List<Point> dirty = new ArrayList<>();
        for (Point point : points) {
            if (mapData.getTile(point) == null) {
                continue;
            }
            boolean changed = reveal ? scriptRevealedTiles.add(point) : scriptRevealedTiles.remove(point);
            if (changed) {
                dirty.add(point);
            }
        }
        if (!dirty.isEmpty()) {
            fireTilesDirty(dirty.toArray(new Point[0]));
        }
    }

    /**
     * The Sight of Evil keeper spell: reveal an area through the fog for a
     * while, without exploring it. Only one is active at a time, a new cast
     * replaces the previous one.
     *
     * @param centre the cast tile
     * @param radius the radius of the revealed area, in tiles
     * @param durationTicks how long the area stays revealed, in game ticks
     */
    public void startSightOfEvil(Point centre, int radius, int durationTicks) {
        sightOfEvil = new SightOfEvilReveal(centre.x, centre.y, radius, durationTicks, mapData.getWidth(), mapData.getHeight());
        sightOfEvilCentre = new Point(centre.x, centre.y);
        sightOfEvilElapsedTicks = 0;
    }

    /**
     * Advances the Sight of Evil reveal
     *
     * @param tpf time since the last update, in seconds
     * @return the tiles that were revealed or hidden again
     */
    private Set<Point> updateSightOfEvil(float tpf) {
        Set<Point> revealed = new HashSet<>();
        if (sightOfEvil != null) {
            boolean wasClosing = sightOfEvil.isClosingSoundDue(sightOfEvilElapsedTicks);
            sightOfEvilElapsedTicks += tpf * kwdFile.getGameLevel().getTicksPerSec();
            if (!wasClosing && sightOfEvil.isClosingSoundDue(sightOfEvilElapsedTicks)) {
                onSightOfEvilClosing.accept(new Point(sightOfEvilCentre.x, sightOfEvilCentre.y));
            }
            if (sightOfEvil.isOver(sightOfEvilElapsedTicks)) {
                sightOfEvil = null;
            } else {
                for (int x = sightOfEvil.getMinX(); x < sightOfEvil.getMaxX(); x++) {
                    for (int y = sightOfEvil.getMinY(); y < sightOfEvil.getMaxY(); y++) {
                        if (sightOfEvil.isRevealed(x, y, sightOfEvilElapsedTicks)) {
                            revealed.add(new Point(x, y));
                        }
                    }
                }
            }
        }

        Set<Point> previous = sightOfEvilTiles;
        if (revealed.equals(previous)) {
            return Set.of();
        }
        Set<Point> changed = new HashSet<>(revealed);
        changed.addAll(previous);
        changed.removeIf(p -> revealed.contains(p) && previous.contains(p));
        sightOfEvilTiles = Set.copyOf(revealed);
        return changed;
    }

    /**
     * §6.9/§2: while possessing a creature, its own tile explores every
     * tick, and {@link #isVisible(Point)} bypasses fog as far as the creature
     * can see (the first-person camera renders without it; this keeps the two
     * in sync). Pass {@code null} when possession ends.
     */
    public void setPossessedCreature(EntityId entityId) {
        if (Objects.equals(this.possessedCreature, entityId)) {
            return;
        }
        this.possessedCreature = entityId;
        possessionCentre = null;
        if (entityId != null) {
            updatePossession();
            return;
        }

        // Back in the fog, except for what has been explored in the meantime
        Set<Point> lifted = possessionTiles;
        possessionTiles = Set.of();
        Point[] hidden = lifted.stream().filter(p -> !isVisible(p)).toArray(Point[]::new);
        if (hidden.length > 0) {
            fireTilesDirty(hidden);
        }
    }

    @Override
    public boolean isVisible(Point p) {
        if (possessionTiles.contains(p) || scriptRevealedTiles.contains(p)) {
            return true;
        }
        if (sightOfEvilTiles.contains(p)) {
            return true;
        }
        return FogOfWarRules.isVisible(state, p.x, p.y, revealsThroughFog(p.x, p.y));
    }

    @Override
    public boolean isExplored(Point p) {
        return state.isExplored(p.x, p.y) || scriptRevealedTiles.contains(p);
    }

    @Override
    public boolean isLightingRevealed(Point p) {
        return isExplored(p) || sightOfEvilTiles.contains(p);
    }

    @Override
    public boolean isPerceived(Point p) {
        return state.isPerceived(p.x, p.y);
    }

    @Override
    public boolean isHighlightable(Point p) {
        IMapTileInformation tile = mapData.getTile(p);
        if (tile == null) {
            return false;
        }
        if (!isExplored(p)) {
            return true;
        }
        return kwdFile.getTerrain(tile.getTerrainId()).getFlags().contains(Terrain.TerrainFlag.TAGGABLE);
    }

    @Override
    public boolean isPendingTagged(Point p) {
        return !isVisible(p) && pendingTaggedTiles.contains(p);
    }

}
