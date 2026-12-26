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
package toniarts.openkeeper.game.controller;

import com.simsilica.es.EntityData;
import com.simsilica.es.base.DefaultEntityData;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import toniarts.openkeeper.game.data.CampaignLevel;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.game.state.session.SaveGame;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.HeroGateFixtures;
import toniarts.openkeeper.tools.convert.map.HeroPartyFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;

import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * A small level to run a game on without the game data: 5 x 5 tiles of rock
 * with a 3 x 3 Treasury of the keeper in the middle, and a hero party
 */
public final class TreasuryLevelFixtures {

    public static final short KEEPER_ID = Player.KEEPER1_ID;
    public static final short ENEMY_ID = Player.KEEPER2_ID;
    public static final short ROCK_ID = 1;
    public static final short TREASURY_ID = 2;
    public static final short PARTY_ID = 5;
    private static final String LEVEL_NAME = "Treasury";
    public static final String LEVEL_FILE_NAME = "MyTreasury";
    public static final Map<MiscType, Variable.MiscVariable> SETTINGS = new EnumMap<>(MiscType.class);
    public static final Thing.HeroParty HERO_PARTY = HeroPartyFixtures.heroParty(PARTY_ID, HeroPartyFixtures.member(),
            HeroPartyFixtures.member(Thing.Creature.CreatureFlag.LEADER));

    static {
        for (MiscType type : MiscType.values()) {
            SETTINGS.put(type, CreatureSleepFixtures.variable(type, 1000));
        }
    }

    /**
     * A 5 x 5 level of rock with a 3 x 3 Treasury of the keeper in the middle
     */
    public static final IKwdFile LEVEL = level();
    public static final PlayerService PLAYER_SERVICE = (PlayerService) Proxy.newProxyInstance(PlayerService.class.getClassLoader(),
            new Class<?>[]{PlayerService.class}, (proxy, method, args) -> null);

    private TreasuryLevelFixtures() {
    }

    /**
     * Plays the level for a few ticks and saves it
     *
     * @param file where to save
     * @param campaignLevel the campaign level, or {@code null}
     * @param ticks how many ticks of a quarter of a second to play
     * @return the saved game read back
     * @throws IOException if the file can't be written or read
     */
    public static SaveGame savedGame(Path file, CampaignLevel campaignLevel, int ticks) throws IOException {
        EntityData entityData = new DefaultEntityData();
        GameController controller = new GameController(LEVEL, List.of(new Keeper(false, KEEPER_ID)), false, entityData, SETTINGS, PLAYER_SERVICE);
        controller.start();
        for (int tick = 0; tick < ticks; tick++) {
            controller.processTick(0.25f);
        }
        new SaveGame(LEVEL_FILE_NAME, campaignLevel, controller.getGameTimer().getGameTime(), controller.getLevelInfo(),
                controller.getPlayerControllers().values(), controller.getTriggerControls(), List.of(),
                controller.getGameWorldController().getMapController().getRoomControllers(), entityData).write(file);
        return SaveGame.read(file);
    }

    private static IKwdFile level() {
        Terrain rock = TerrainFixtures.terrain(ROCK_ID, flags(Terrain.TerrainFlag.SOLID), 0, 100, 100, ROCK_ID);
        Terrain treasuryTerrain = TerrainFixtures.terrain(TREASURY_ID, flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, 100, 100, TREASURY_ID);
        Room treasury = HeroGateFixtures.heroGateRoom((short) 1, "Treasury", Room.TileConstruction.NORMAL,
                Room.RoomFlag.PLACEABLE_ON_LAND);
        GameObject pillar = GameObjectFixtures.gameObject("Treasury Pillar");
        GameObject gold = GameObjectFixtures.gameObject("Gold", GameObject.ObjectFlag.OBJECT_TYPE_GOLD);
        GameLevel gameLevel = CreatureSleepFixtures.level(LEVEL_NAME, 4);
        Player player = new Player();
        GameMap map = new GameMap(5, 5);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 5; y++) {
                boolean room = x > 0 && x < 4 && y > 0 && y < 4;
                map.getTiles()[x][y] = new Tile() {

                    @Override
                    public short getTerrainId() {
                        return room ? TREASURY_ID : ROCK_ID;
                    }

                    @Override
                    public short getPlayerId() {
                        return room ? KEEPER_ID : 0;
                    }
                };
            }
        }

        return (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> {
            return switch (method.getName()) {
                case "getMap" ->
                    map;
                case "getTerrain" ->
                    (short) args[0] == TREASURY_ID ? treasuryTerrain : rock;
                case "getRoomByTerrain" ->
                    treasury;
                case "getObject" ->
                    ((Number) args[0]).intValue() == ObjectsController.OBJECT_GOLD_PILE_ID
                    || ((Number) args[0]).intValue() == ObjectsController.OBJECT_GOLD_ID ? gold : pillar;
                case "getPlayers" ->
                    Map.of(KEEPER_ID, player, ENEMY_ID, player);
                case "getPlayer" ->
                    player;
                case "getGameLevel" ->
                    gameLevel;
                case "getFileName" ->
                    LEVEL_FILE_NAME;
                case "getVariables" ->
                    SETTINGS;
                case "getThings" ->
                    args[0] == Thing.HeroParty.class ? List.of(HERO_PARTY) : List.of();
                default ->
                    Set.class.isAssignableFrom(method.getReturnType()) ? new HashSet<>()
                    : Collection.class.isAssignableFrom(method.getReturnType()) ? new ArrayList<>()
                    : Map.class.isAssignableFrom(method.getReturnType()) ? new HashMap<>() : null;
            };
        });
    }

}
