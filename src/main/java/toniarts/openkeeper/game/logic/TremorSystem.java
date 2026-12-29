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
package toniarts.openkeeper.game.logic;

import com.jme3.math.Vector3f;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntitySet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import toniarts.openkeeper.game.component.Tremor;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Shakes the ground under the active tremors (the Tremor keeper spell). Every
 * tick each tremor picks a random open tile in its area, rocks fall there, it rumbles
 * and the reinforced walls next to it take damage (DKII.EXE 0x510440). Walls
 * of every keeper shake, the caster's own too, only neutral ones are spared.
 * The creatures on the open tiles there run away, no matter whose they are.
 */
public final class TremorSystem implements IGameLogicUpdatable {

    /**
     * Largest tremor radius, in tiles, DKII.EXE tremor shot handler (0x4AF330)
     */
    public static final int MAX_RADIUS = 5;

    /**
     * How many tremors can shake at once, a new one replaces the oldest (DKII.EXE
     * has 8 tremor slots, 0x510290)
     */
    public static final int MAX_TREMORS = 8;

    /**
     * "Tremor Rocks", the effect on the tile a tremor shakes
     */
    private static final int ROCKS_EFFECT_ID = 43;

    /**
     * The Tremor keeper spell, its sound category has the rumble
     */
    private static final int TREMOR_SPELL_ID = 8;

    /**
     * The tiles around a tile, clockwise from the north, and the tile itself
     * last
     */
    private static final int[][] AROUND = {
        {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, 0}
    };

    private final EntityData entityData;
    private final IGameTimer gameTimer;
    private final IMapController mapController;
    private final GameEventService gameEventService;
    private final IEntityPositionLookup entityPositionLookup;
    private final int damagePerTile;
    private final Random random;
    private EntitySet tremors;

    /**
     * Creates the tremor system
     *
     * @param entityData the entity data
     * @param gameTimer the game timer
     * @param mapController the map controller
     * @param gameSettings the level variables, the system reads
     * {@code TREMOR_DAMAGE_PER_TERRAIN_TILE_PER_SECOND} from them
     * @param gameEventService shows the falling rocks
     * @param entityPositionLookup finds the creatures that run away
     */
    public TremorSystem(EntityData entityData, IGameTimer gameTimer, IMapController mapController,
            Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings, GameEventService gameEventService,
            IEntityPositionLookup entityPositionLookup) {
        this(entityData, gameTimer, mapController, gameSettings, gameEventService, entityPositionLookup, new Random());
    }

    TremorSystem(EntityData entityData, IGameTimer gameTimer, IMapController mapController,
            Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings, GameEventService gameEventService,
            IEntityPositionLookup entityPositionLookup,
            Random random) {
        this.entityData = entityData;
        this.gameTimer = gameTimer;
        this.mapController = mapController;
        this.gameEventService = gameEventService;
        this.entityPositionLookup = entityPositionLookup;
        damagePerTile = (int) gameSettings.get(Variable.MiscVariable.MiscType.TREMOR_DAMAGE_PER_TERRAIN_TILE_PER_SECOND).getValue();
        this.random = random;
    }

    @Override
    public void processTick(float tpf) {
        tremors.applyChanges();

        List<Entity> active = new ArrayList<>(tremors);
        active.removeIf(entity -> {
            if (entity.get(Tremor.class).endTime <= gameTimer.getGameTime()) {
                entityData.removeEntity(entity.getId());
                return true;
            }
            return false;
        });

        // Only so many tremors at once, the newest ones win
        if (active.size() > MAX_TREMORS) {
            active.sort(Comparator.comparingDouble(entity -> entity.get(Tremor.class).startTime));
            while (active.size() > MAX_TREMORS) {
                entityData.removeEntity(active.remove(0).getId());
            }
        }

        for (Entity entity : active) {
            shake(entity.get(Tremor.class));
        }
    }

    private void shake(Tremor tremor) {
        int radius = Math.min(tremor.radius, MAX_RADIUS);
        Point epicentre = findEpicentre(tremor.centre, radius);
        if (epicentre == null) {
            return;
        }

        // Rocks fall on the middle of the tile, and it rumbles
        gameEventService.emitEffect(ROCKS_EFFECT_ID, new Vector3f(epicentre.x, WorldUtils.FLOOR_HEIGHT, epicentre.y), 0);
        gameEventService.emit(GameEventType.TREMOR_SHAKE, GameEvent.ThingFlag.KEEPER_SPELL, TREMOR_SPELL_ID, epicentre);

        // The walls around take damage, and the creatures on the open tiles around run away from the tremor's centre
        for (int[] offset : AROUND) {
            Point p = new Point(epicentre.x + offset[0], epicentre.y + offset[1]);
            IMapTileInformation tile = mapController.getMapData().getTile(p);
            if (tile == null) {
                continue;
            }
            if (!mapController.isSolid(p)) {
                entityPositionLookup.getEntityTypesInLocation(p, ICreatureController.class)
                        .forEach(creature -> creature.runFromTremor(tremor.centre, radius));
                continue;
            }
            Terrain terrain = mapController.getTerrain(tile);
            if (isWall(terrain) && tile.getOwnerId() != Player.NEUTRAL_PLAYER_ID) {
                mapController.applyTerrainDamage(p, getDamage());
            }
        }
    }

    /**
     * Picks a random tile in the square around the centre, and takes the
     * first open tile around it
     *
     * @param centre the tremor centre
     * @param radius the tremor radius
     * @return the epicentre, {@code null} if there are no open tiles there
     */
    private Point findEpicentre(Point centre, int radius) {
        int size = radius * 2 + 1;
        int pick = random.nextInt(size * size);
        int x = centre.x + pick % size - size / 2;
        int y = centre.y + pick / size - size / 2;
        for (int[] offset : AROUND) {
            Point p = new Point(x + offset[0], y + offset[1]);
            if (mapController.getMapData().getTile(p) != null && !mapController.isSolid(p)) {
                return p;
            }
        }

        return null;
    }

    private static boolean isWall(Terrain terrain) {
        return terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)
                && terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE);
    }

    private int getDamage() {
        int half = damagePerTile / 2;
        if (half <= 0) {
            return half;
        }

        return half + random.nextInt(half);
    }

    @Override
    public void start() {
        tremors = entityData.getEntities(Tremor.class);
    }

    @Override
    public void stop() {
        tremors.release();
        tremors = null;
    }

}
