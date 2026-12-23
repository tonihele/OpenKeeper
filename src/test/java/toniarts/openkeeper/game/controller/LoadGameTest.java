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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Party;
import toniarts.openkeeper.game.component.Storage;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.creature.IPartyController;
import toniarts.openkeeper.game.controller.creature.PartyController;
import toniarts.openkeeper.game.controller.creature.PartyType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.logic.IGameLogicUpdatable;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.game.state.session.SaveGame;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.EffectGeneratorFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.PlayerBreachFixtures;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.Trigger;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.TreasuryLevelFixtures.HERO_PARTY;
import static toniarts.openkeeper.game.controller.TreasuryLevelFixtures.KEEPER_ID;
import static toniarts.openkeeper.game.controller.TreasuryLevelFixtures.LEVEL;
import static toniarts.openkeeper.game.controller.TreasuryLevelFixtures.PARTY_ID;
import static toniarts.openkeeper.game.controller.TreasuryLevelFixtures.PLAYER_SERVICE;
import static toniarts.openkeeper.game.controller.TreasuryLevelFixtures.SETTINGS;

/**
 * Loading a saved game into a new game controller
 */
class LoadGameTest {

    @TempDir
    Path folder;

    @Test
    void testLoadedGameIsTheSavedGame() throws Exception {
        EntityData entityData = new DefaultEntityData();
        GameController game = new GameController(LEVEL, List.of(new Keeper(false, KEEPER_ID)), false, entityData, SETTINGS, PLAYER_SERVICE);
        game.start();
        game.getGameWorldController().addGold(KEEPER_ID, 1500);
        EntityId inHand = game.getGameWorldController().getObjectsController().addLooseGold(1, 1, 100, 1000);
        game.getPlayerController(KEEPER_ID).getHandControl().push(inHand, 0.0);
        for (int tick = 0; tick < 4; tick++) {
            game.processTick(0.25f);
        }

        // A hero party whose members have died and are gone
        PartyController party = new PartyController(HERO_PARTY);
        party.setType(PartyType.INVASION_PARTY);
        party.create();
        long memberId = 900;
        for (Thing.GoodCreature member : HERO_PARTY.getHeroPartyMembers()) {
            party.addMemberInstance(member, deadCreature(new EntityId(memberId++)));
        }

        Path first = folder.resolve("first.json.gz");
        save(game, entityData, List.of(party)).write(first);
        SaveGame saveGame = SaveGame.read(first);
        EntityData loadedEntityData = saveGame.createEntityData();
        GameController loaded = new GameController(LEVEL, saveGame, loadedEntityData, SETTINGS, PLAYER_SERVICE);

        // Loading makes nothing new: the rooms take over their furniture and storage, the game is as it was
        Path second = folder.resolve("second.json.gz");
        save(loaded, loadedEntityData, loaded.getGameWorldController().getCreaturesController().getCreatedParties()).write(second);
        JsonObject firstJson = readJson(first);
        JsonObject secondJson = readJson(second);
        firstJson.remove("nextEntityId");
        secondJson.remove("nextEntityId");
        assertEquals(firstJson, secondJson);

        assertEquals(1.0, loaded.getGameTimer().getGameTime());
        Keeper keeper = loaded.getLevelInfo().getPlayer(KEEPER_ID);
        assertEquals(1500, keeper.getGold());
        IPlayerController player = loaded.getPlayerController(KEEPER_ID);
        assertEquals(game.getPlayerController(KEEPER_ID).getGoldControl().getGoldMax(), player.getGoldControl().getGoldMax());
        assertEquals(1, player.getHandControl().getCount());
        assertEquals(inHand, player.getHandControl().peek());
        IRoomController treasury = loaded.getGameWorldController().getMapController().getRoomControllers().iterator().next();
        assertEquals(game.getGameWorldController().getMapController().getRoomControllers().iterator().next().getEntityId(), treasury.getEntityId());

        // The party members count as dead for the party triggers
        IPartyController loadedParty = loaded.getGameWorldController().getCreaturesController().getParty(PARTY_ID);
        assertTrue(loadedParty.isCreated());
        assertEquals(2, loadedParty.getActualMembers().size());
        for (ICreatureController member : loadedParty.getActualMembers()) {
            assertTrue(member.isDead());
        }

        // The Treasury knows its gold piles, more gold goes on them
        loaded.start();
        int goldPiles = loadedEntityData.findEntities(null, Gold.class).size();
        int storages = loadedEntityData.findEntities(null, Storage.class).size();
        loaded.getGameWorldController().addGold(KEEPER_ID, 100);
        assertEquals(goldPiles, loadedEntityData.findEntities(null, Gold.class).size());
        assertEquals(storages, loadedEntityData.findEntities(null, Storage.class).size());
        assertEquals(1600, keeper.getGold());

        // And the game carries on
        for (int tick = 0; tick < 4; tick++) {
            loaded.processTick(0.25f);
            ((IGameLogicUpdatable) loaded.getTaskManager()).processTick(0.25f);
        }
        assertEquals(2.0, loaded.getGameTimer().getGameTime());
    }

    @Test
    void testLoadedPartyKnowsItsConvertedLeader() throws Exception {
        EntityData entityData = new DefaultEntityData();
        GameController game = new GameController(LEVEL, List.of(new Keeper(false, KEEPER_ID)), false, entityData, SETTINGS, PLAYER_SERVICE);
        PartyController party = new PartyController(HERO_PARTY);
        party.setType(PartyType.INVASION_PARTY);
        party.create();
        EntityId dead = entityData.createEntity();
        EntityId converted = entityData.createEntity();
        entityData.setComponents(converted, new CreatureComponent(), new Health(10, 10), new Owner(KEEPER_ID, KEEPER_ID),
                new Party(party.getId(), false));
        party.addMemberInstance(HERO_PARTY.getHeroPartyMembers().get(0), deadCreature(dead));
        party.addMemberInstance(HERO_PARTY.getHeroPartyMembers().get(1),
                game.getGameWorldController().getCreaturesController().createController(converted));
        Path file = folder.resolve("party.json.gz");
        save(game, entityData, List.of(party)).write(file);

        SaveGame saveGame = SaveGame.read(file);
        GameController loaded = new GameController(LEVEL, saveGame, saveGame.createEntityData(), SETTINGS, PLAYER_SERVICE);

        IPartyController loadedParty = loaded.getGameWorldController().getCreaturesController().getParty(PARTY_ID);
        assertEquals(List.of(dead, converted), loadedParty.getActualMembers().stream().map(ICreatureController::getEntityId).toList());
        assertEquals(List.of(true, false), loadedParty.getActualMembers().stream().map(ICreatureController::isDead).toList());
        assertEquals(converted, loadedParty.getLeader().getEntityId());
        assertNull(loadedParty.getLeader().getParty(), "It has left the party");
    }

    @Test
    void testLoadedGameForgetsItsTasks() throws Exception {
        EntityData entityData = new DefaultEntityData();
        GameController game = new GameController(LEVEL, List.of(new Keeper(false, KEEPER_ID)), false, entityData, SETTINGS, PLAYER_SERVICE);
        game.start();
        EntityId carrier = entityData.createEntity();
        EntityId carried = entityData.createEntity();
        entityData.setComponent(carrier, new TaskComponent(1, carried, new Point(1, 1), TaskType.RESEARCH, 1f, true));
        entityData.setComponent(carried, new HauledBy(carrier));
        Path file = folder.resolve("tasks.json.gz");
        save(game, entityData, List.of()).write(file);

        SaveGame saveGame = SaveGame.read(file);
        EntityData loadedEntityData = saveGame.createEntityData();
        assertEquals(carrier, loadedEntityData.getComponent(carried, HauledBy.class).entityId);
        new GameController(LEVEL, saveGame, loadedEntityData, SETTINGS, PLAYER_SERVICE);

        // The creatures pick new tasks and put down what they carried
        assertNull(loadedEntityData.getComponent(carrier, TaskComponent.class));
        assertNull(loadedEntityData.getComponent(carried, HauledBy.class));
    }

    @Test
    void testNewGameStartsOver() {
        EntityData entityData = new DefaultEntityData();
        GameController game = new GameController(LEVEL, List.of(new Keeper(false, KEEPER_ID)), false, entityData, SETTINGS, PLAYER_SERVICE);
        game.start();
        game.processTick(0.5f);
        assertEquals(0.5, game.getGameTimer().getGameTime());

        game.createNewGame();

        assertEquals(0.0, game.getGameTimer().getGameTime());
    }

    @Test
    void testDestroyedRoomIsStillDestroyedAfterLoading() throws Exception {
        EntityData entityData = new DefaultEntityData();
        GameController game = new GameController(LEVEL, List.of(new Keeper(false, KEEPER_ID)), false, entityData, SETTINGS, PLAYER_SERVICE);
        IRoomController room = game.getGameWorldController().getMapController().getRoomControllers().iterator().next();
        room.destroy();
        Path file = folder.resolve("destroyed.json.gz");
        save(game, entityData, List.of()).write(file);

        SaveGame saveGame = SaveGame.read(file);
        GameController loaded = new GameController(LEVEL, saveGame, saveGame.createEntityData(), SETTINGS, PLAYER_SERVICE);

        IRoomController loadedRoom = loaded.getGameWorldController().getMapController().getRoomControllers().iterator().next();
        assertEquals(room.getEntityId(), loadedRoom.getEntityId());
        assertTrue(loadedRoom.isDestroyed());
    }

    @Test
    void testLoadedLevelScriptCarriesOn() throws Exception {
        Map<Integer, Trigger> triggers = Map.of(
                1, PlayerBreachFixtures.condition(1, TriggerGeneric.TargetType.PLAYER_CREATURE_SLAPPED, 2, 0, 255),
                2, PlayerBreachFixtures.action(2, 0, 0));
        Thing.EffectGenerator generator = EffectGeneratorFixtures.generatorAt(5, 2, 2, 10, 10, 10, 10);
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getTriggers" ->
                        triggers;
                    case "getPlayers" ->
                        Map.of(KEEPER_ID, PlayerBreachFixtures.player(KEEPER_ID, 1));
                    case "getThings" ->
                        args[0] == Thing.EffectGenerator.class ? List.of(generator) : List.of();
                    default ->
                        Proxy.getInvocationHandler(LEVEL).invoke(LEVEL, method, args);
                });
        List<Object> effects = new ArrayList<>();
        List<Object> systemMessages = new ArrayList<>();
        PlayerService playerService = (PlayerService) Proxy.newProxyInstance(PlayerService.class.getClassLoader(), new Class<?>[]{PlayerService.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "sendEffect" ->
                            effects.add(args[0]);
                        case "setSystemMessagesEnabled" ->
                            systemMessages.add(args[0]);
                    }
                    return null;
                });
        Creature goblin = ShotFixtures.creature((short) 4, EnumSet.noneOf(Creature.CreatureFlag.class), EnumSet.noneOf(Creature.CreatureFlag3.class));
        EntityData entityData = new DefaultEntityData();
        GameController game = new GameController(level, List.of(new Keeper(false, KEEPER_ID)), false, entityData, SETTINGS, playerService);
        game.start();
        game.processTick(0.25f);
        assertEquals(List.of(10), effects);

        // The script turns these on and off, and the player's slap is noticed
        game.getLevelInfo().setCreatureMoodsEnabled(true);
        game.getLevelInfo().setSystemMessagesEnabled(false);
        game.getLevelInfo().setTimerSpeechEnabled(true);
        game.setEffectGeneratorEnabled((short) 5, false);
        game.getPlayerController(KEEPER_ID).getStatsControl().creatureSlapped(goblin);
        game.processTick(0.25f);
        assertEquals(1, game.getLevelInfo().getFlag(0));

        Path file = folder.resolve("script.json.gz");
        save(game, entityData, List.of()).write(file);
        effects.clear();
        SaveGame saveGame = SaveGame.read(file);
        GameController loaded = new GameController(level, saveGame, saveGame.createEntityData(), SETTINGS, playerService);
        loaded.start();
        for (int tick = 0; tick < 8; tick++) {
            loaded.processTick(0.25f);
        }

        assertTrue(loaded.getLevelInfo().isCreatureMoodsEnabled());
        assertFalse(loaded.getLevelInfo().isSystemMessagesEnabled());
        assertTrue(loaded.getLevelInfo().isTimerSpeechEnabled());
        assertEquals(List.of(false), systemMessages, "The client is told");
        assertEquals(List.of(), effects, "The effect generator stays off");
        assertEquals(1, loaded.getLevelInfo().getFlag(0), "The slap from before the save is not new");

        // The next slap is
        loaded.getPlayerController(KEEPER_ID).getStatsControl().creatureSlapped(goblin);
        loaded.processTick(0.25f);
        assertEquals(2, loaded.getLevelInfo().getFlag(0));

        // And the script can turn the generator on again
        loaded.setEffectGeneratorEnabled((short) 5, true);
        loaded.processTick(0.25f);
        assertEquals(List.of(10), effects);
        assertTrue(loaded.getLevelInfo().getDisabledEffectGenerators().isEmpty());
    }

    private static SaveGame save(GameController game, EntityData entityData, Collection<IPartyController> parties) {
        return new SaveGame("Test", null, game.getGameTimer().getGameTime(), game.getLevelInfo(), game.getPlayerControllers().values(),
                game.getTriggerControls(), parties, game.getGameWorldController().getMapController().getRoomControllers(), entityData);
    }

    private static ICreatureController deadCreature(EntityId entityId) {
        return (ICreatureController) Proxy.newProxyInstance(ICreatureController.class.getClassLoader(), new Class<?>[]{ICreatureController.class},
                (proxy, method, args) -> "getEntityId".equals(method.getName()) ? entityId : null);
    }

    private static JsonObject readJson(Path file) throws IOException {
        try (Reader reader = new InputStreamReader(new GZIPInputStream(Files.newInputStream(file)), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

}
