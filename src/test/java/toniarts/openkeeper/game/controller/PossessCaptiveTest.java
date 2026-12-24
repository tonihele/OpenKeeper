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

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CombatPitFighter;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.controller.player.PlayerCreatureControl;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerManaControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.player.PlayerSpellControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureFlagFixtures;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.SummonReaperFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * The Possession spell can't be cast on a creature that is held in a Prison, on
 * a torture device or in a Combat Pit (DKII.EXE 0x517AB0)
 */
class PossessCaptiveTest {

    private static final short KEEPER_ID = 3;
    private static final short CREATURE_ID = 5;
    private static final int MANA = 1000;
    private static final int MANA_COST = 100;

    private final EntityData entityData = new DefaultEntityData();
    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private final KeeperSpell possession = ShotFixtures.keeperSpell(KeeperSpell.CastRule.OWN_LAND, KeeperSpell.TargetRule.POSESSION, MANA_COST);
    private final GameWorldController world;

    PossessCaptiveTest() {
        keeper.setMana(MANA);
        world = world();
    }

    @Test
    void ownCreatureCanBePossessed() {
        cast(creature(new Owner(KEEPER_ID, KEEPER_ID)));

        assertNotNull(KeeperSpellCastValidator.findLastCast(entityData, KEEPER_ID, possession.getId()));
        assertEquals(MANA - MANA_COST, keeper.getMana());
    }

    @Test
    void prisonerCannotBePossessed() {
        cast(creature(new Owner(Player.GOOD_PLAYER_ID, KEEPER_ID), new CreatureImprisoned()));

        assertNotCast();
    }

    @Test
    void tortureVictimCannotBePossessed() {
        cast(creature(new Owner(Player.GOOD_PLAYER_ID, KEEPER_ID), new CreatureTortured()));

        assertNotCast();
    }

    @Test
    void ownPrisonerCannotBePossessed() {
        cast(creature(new Owner(KEEPER_ID, KEEPER_ID), new CreatureImprisoned()));

        assertNotCast();
    }

    @Test
    void ownTortureVictimCannotBePossessed() {
        cast(creature(new Owner(KEEPER_ID, KEEPER_ID), new CreatureTortured()));

        assertNotCast();
    }

    @Test
    void ownPitFighterCannotBePossessed() {
        cast(creature(new Owner(KEEPER_ID, KEEPER_ID), new CombatPitFighter()));

        assertNotCast();
    }

    private void cast(EntityId target) {
        world.castKeeperSpell(possession.getId(), target, new Point(1, 1), new Vector2f(1, 1), KEEPER_ID);
    }

    private void assertNotCast() {
        assertNull(KeeperSpellCastValidator.findLastCast(entityData, KEEPER_ID, possession.getId()));
        assertEquals(MANA, keeper.getMana());
    }

    private EntityId creature(EntityComponent... components) {
        EntityId entityId = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = CREATURE_ID;
        entityData.setComponent(entityId, creatureComponent);
        entityData.setComponents(entityId, components);
        return entityId;
    }

    /**
     * A 3x3 map of the keeper's own land
     */
    private GameWorldController world() {
        GameMap map = new GameMap(3, 3);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                map.getTiles()[x][y] = new Tile() {

                    @Override
                    public short getPlayerId() {
                        return KEEPER_ID;
                    }
                };
            }
        }
        Terrain land = TerrainFixtures.terrain((short) 0, flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, (short) 0);
        Creature creature = CreatureFlagFixtures.creature(CREATURE_ID, EnumSet.noneOf(Creature.CreatureFlag.class));
        Shot shot = SummonReaperFixtures.shot((short) 0, Shot.ProcessType.NONE);
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                land;
            case "getCreature" ->
                creature;
            case "getKeeperSpellById" ->
                possession;
            case "getShotById" ->
                shot;
            case "getPlayer" ->
                new Player();
            case "getThings", "getPlayers" ->
                List.of();
            default ->
                null;
        });
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" ->
                kwdFile;
            case "getPlayers" ->
                Map.of(KEEPER_ID, keeper);
            default ->
                keeper;
        });
        PlayerSpellControl spells = new PlayerSpellControl(keeper, List.of(possession));
        spells.setTypeAvailable(possession, true);
        IPlayerController player = proxy(IPlayerController.class, (name, args) -> switch (name) {
            case "getRoomControl" ->
                new PlayerRoomControl(keeper, List.of());
            case "getGoldControl" ->
                new PlayerGoldControl(keeper);
            case "getManaControl" ->
                new PlayerManaControl(keeper, Map.of(Variable.MiscVariable.MiscType.MAXIMUM_MANA_THRESHOLD,
                        CreatureSleepFixtures.variable(Variable.MiscVariable.MiscType.MAXIMUM_MANA_THRESHOLD, MANA)));
            case "getCreatureControl" ->
                new PlayerCreatureControl(keeper, null, List.of());
            case "getSpellControl" ->
                spells;
            default ->
                null;
        });
        IEntityPositionLookup[] lookup = new IEntityPositionLookup[1];
        GameWorldController[] worldHolder = new GameWorldController[1];
        lookup[0] = proxy(IEntityPositionLookup.class, (name, args) -> name.equals("getEntityLocation")
                ? worldHolder[0].getMapController().getMapData().getTile(1, 1) : List.of());
        worldHolder[0] = new GameWorldController(proxy(IGameController.class, (name, args) -> switch (name) {
            case "getEntityLookupService" ->
                lookup[0];
            case "getGameWorldController" ->
                worldHolder[0];
            default ->
                null;
        }), levelInfo, entityData, Map.of(Variable.MiscVariable.MiscType.MINIMUM_IMP_THRESHOLD, new Variable.MiscVariable()),
                Map.of(KEEPER_ID, player), () -> 0, proxy(GameEventService.class, (name, args) -> null));
        worldHolder[0].setEntityPositionLookup(lookup[0]);
        return worldHolder[0];
    }

    @FunctionalInterface
    private interface Handler {

        Object handle(String name, Object[] args);
    }

    private static <T> T proxy(Class<T> type, Handler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.handle(method.getName(), args)));
    }
}
