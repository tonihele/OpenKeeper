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

import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.filter.FieldFilter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.GameEnded;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.KeeperComponent;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.KeeperDefeated;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.controller.GameWorldController;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.entity.EntityController;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.game.task.Task;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.Point;

/**
 * Watches the Dungeon Hearts. A keeper whose heart is destroyed is defeated:
 * he is marked destroyed, loses the game, his heart room is left in ruins and
 * his land goes back to nobody. From 5 turns later his imps die and his other
 * creatures leave.
 * In a skirmish or multiplayer game the last keeper standing wins, and when a
 * keeper wins, by the level script too, every keeper who is not his ally
 * loses. A keeper who loses by the level script can leave the last side
 * standing too. In the campaign, a level can have the last enemy heart leave a
 * Portal Gem.
 */
public final class KeeperDefeatSystem implements IGameLogicUpdatable {

    private static final short OBJECT_PORTAL_GEM_ID = 28;
    /**
     * DK II (0x4DAA10) deals with the creatures of a defeated keeper from 5
     * turns after the defeat
     */
    private static final int TURNS_BEFORE_CREATURES_GO = 5;

    /**
     * A creature in these states is not in control of itself, or is in the
     * middle of a swing or a cast, so it is sent away on a later turn
     */
    private static final Set<CreatureState> LEFT_ALONE = EnumSet.of(CreatureState.DEAD, CreatureState.ENTERING_DUNGEON,
            CreatureState.PICKED_UP, CreatureState.UNCONSCIOUS, CreatureState.STUNNED, CreatureState.IMPRISONED,
            CreatureState.TORTURED, CreatureState.DRAGGED, CreatureState.FALLEN, CreatureState.GETTING_UP,
            CreatureState.SLAPPED, CreatureState.MELEE_ATTACK, CreatureState.CAST_SPELL, CreatureState.CHICKEN);

    private final EntityData entityData;
    private final ILevelInfo levelInfo;
    private final IGameController gameController;
    private final IMapController mapController;
    private final IObjectsController objectsController;
    private final GameEventService gameEventService;
    private final boolean lastKeeperWins;
    private final EntitySet hearts;
    private final EntitySet defeats;
    private final EntitySet endedGames;
    private final Map<EntityId, Short> heartOwners = new HashMap<>();
    private final Map<Short, EntitySet> defeatedKeepersCreatures = new HashMap<>();

    /**
     * Watches the hearts
     *
     * @param entityData the entity data
     * @param levelInfo the level
     * @param gameController ends the game for the keepers
     * @param mapController the map, for the heart rooms
     * @param objectsController creates the Portal Gem
     * @param gameEventService tells of the destroyed hearts
     * @param lastKeeperWins whether the last keeper standing wins the game,
     * as in a skirmish or multiplayer game
     */
    public KeeperDefeatSystem(EntityData entityData, ILevelInfo levelInfo, IGameController gameController,
            IMapController mapController, IObjectsController objectsController, GameEventService gameEventService,
            boolean lastKeeperWins) {
        this.entityData = entityData;
        this.levelInfo = levelInfo;
        this.gameController = gameController;
        this.mapController = mapController;
        this.objectsController = objectsController;
        this.gameEventService = gameEventService;
        this.lastKeeperWins = lastKeeperWins;

        hearts = entityData.getEntities(new FieldFilter(ObjectComponent.class, "objectId", FiveByFiveRotatedController.OBJECT_HEART_ID),
                ObjectComponent.class, Owner.class, Health.class);
        processAddedHearts(hearts);
        defeats = entityData.getEntities(new FieldFilter(KeeperDefeated.class, "creaturesGone", false), KeeperDefeated.class);
        endedGames = entityData.getEntities(KeeperComponent.class, GameEnded.class);
    }

    @Override
    public void processTick(float tpf) {
        if (hearts.applyChanges()) {
            processAddedHearts(hearts.getAddedEntities());
            processChangedHearts(hearts.getChangedEntities());

            // A removed entity has no components left, so we remember the owners
            for (Entity heart : hearts.getRemovedEntities()) {
                heartDestroyed(heart.getId());
            }
        }
        if (endedGames.applyChanges() && lastKeeperWins) {
            for (Entity player : endedGames.getAddedEntities()) {
                if (player.get(GameEnded.class).won) {
                    rivalsLose(levelInfo.getPlayer(player.get(KeeperComponent.class).playerId));
                } else if (endedGames.stream().noneMatch(ended -> ended.get(GameEnded.class).won)) {

                    // A keeper who loses, by the level script too, can leave one side standing, which wins (0x4BE630)
                    checkLastKeeperStanding();
                }
            }
        }

        // Half a turn spares the rounding of the game time
        defeats.applyChanges();
        double delay = (TURNS_BEFORE_CREATURES_GO - 0.5) / levelInfo.getLevelData().getGameLevel().getTicksPerSec();
        double now = gameController.getGameTimer().getGameTime();
        for (Entity defeat : defeats) {
            KeeperDefeated keeperDefeated = defeat.get(KeeperDefeated.class);
            if (now - keeperDefeated.time < delay) {
                continue;
            }

            // Only the keeper's own creatures are looked at, and no more once they are all gone
            EntitySet creatures = defeatedKeepersCreatures.computeIfAbsent(keeperDefeated.playerId,
                    keeperId -> entityData.getEntities(new FieldFilter(Owner.class, "ownerId", keeperId), Owner.class, CreatureComponent.class));
            creatures.applyChanges();
            if (creatures.isEmpty()) {
                defeatedKeepersCreatures.remove(keeperDefeated.playerId).release();
                defeat.set(new KeeperDefeated(keeperDefeated.playerId, keeperDefeated.time, true));
            } else {
                sendCreaturesAway(creatures);
            }
        }
    }

    /**
     * When a keeper wins a skirmish or multiplayer game, every other keeper
     * loses unless the two are allies of each other. The winner's allies don't
     * win from it (0x4BE630)
     *
     * @param winner the keeper who won
     */
    private void rivalsLose(Keeper winner) {
        for (Keeper keeper : getKeepersStillPlaying()) {
            if (keeper != winner && (winner.isEnemy(keeper.getId()) || keeper.isEnemy(winner.getId()))) {
                gameController.endGame(keeper.getId(), false);
            }
        }
    }

    private void processAddedHearts(Set<Entity> addedHearts) {
        for (Entity heart : addedHearts) {
            heartOwners.put(heart.getId(), heart.get(Owner.class).ownerId);
        }

        // A heart that starts with no health, as set in the level editor, is already destroyed
        processChangedHearts(addedHearts);
    }

    private void processChangedHearts(Set<Entity> changedHearts) {
        for (Entity heart : changedHearts) {
            if (heart.get(Health.class).health <= 0) {
                heartDestroyed(heart.getId());
            }
        }
    }

    private void heartDestroyed(EntityId heart) {
        Short ownerId = heartOwners.remove(heart);
        Keeper keeper = ownerId != null ? levelInfo.getPlayer(ownerId) : null;
        if (keeper == null || keeper.isDestroyed()) {
            return;
        }

        keeper.setDestroyed(getKiller(heart, keeper.getId()));
        entityData.setComponent(entityData.createEntity(), new KeeperDefeated(keeper.getId(), gameController.getGameTimer().getGameTime(), false));
        ruinHeartRoom(keeper);
        abandonLand(keeper.getId());
        if (!isAi(keeper)) {
            gameController.endGame(keeper.getId(), false);
        }
        if (lastKeeperWins) {
            checkLastKeeperStanding();
        } else {
            checkPortalGem(keeper);
        }
    }

    /**
     * The keeper is killed by whoever was hitting the heart
     *
     * @param heart the heart
     * @param keeperId the owner of the heart
     * @return the player who destroyed the heart, 0 if not known
     */
    private short getKiller(EntityId heart, short keeperId) {
        for (EntityId attacker : entityData.findEntities(new FieldFilter(AttackTarget.class, "entityId", heart), AttackTarget.class, Owner.class)) {
            short attackerOwner = entityData.getComponent(attacker, Owner.class).ownerId;
            if (attackerOwner != keeperId) {
                return attackerOwner;
            }
        }

        return 0;
    }

    private void ruinHeartRoom(Keeper keeper) {
        if (keeper.getDungeonHeartLocation() == null) {
            return;
        }

        IRoomController room = mapController.getRoomControllerByCoordinates(keeper.getDungeonHeartLocation());
        if (room != null && room.isDungeonHeart()) {

            // The ruined heart no longer stores gold, what it held is no longer the keeper's
            PlayerGoldControl goldControl = gameController.getPlayerControllers().get(keeper.getId()).getGoldControl();
            goldControl.subGold(room.getUsedCapacity(ObjectType.GOLD));
            goldControl.setGoldMax(goldControl.getGoldMax() - room.getMaxCapacity(ObjectType.GOLD));
            room.destroy();
            gameEventService.emit(GameEventType.DUNGEON_HEART_DESTROYED, keeper.getDungeonHeartLocation());
        }
    }

    /**
     * Nobody holds the land of a defeated keeper. His rooms, all but the ruined
     * heart, become neutral and his other tiles lose their claim, a reinforced
     * wall turning back into rock and a claimed path into a dirt path
     *
     * @param keeperId the defeated keeper
     */
    private void abandonLand(short keeperId) {
        Set<IRoomController> rooms = new HashSet<>();
        for (IMapTileController tile : mapController.getMapData()) {
            if (tile.getOwnerId() != keeperId) {
                continue;
            }

            IRoomController room = mapController.getRoomControllerByCoordinates(tile.getLocation());
            if (room != null) {
                if (!room.isDungeonHeart()) {
                    rooms.add(room);
                }
                continue;
            }

            Terrain terrain = mapController.getTerrain(tile);
            short terrainId = terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE) ? terrain.getDestroyedTypeTerrainId() : terrain.getTerrainId();
            mapController.alterTerrain(tile.getLocation(), terrainId, Player.NEUTRAL_PLAYER_ID);
        }

        for (IRoomController room : rooms) {
            mapController.transferRoom(room, Player.NEUTRAL_PLAYER_ID);
        }
    }

    /**
     * Like in DK II (0x4DAA10), on every turn the creatures of a defeated
     * keeper are dealt with. The workers die, so that nobody claims his land
     * back: each is dealt damage equal to its health. His own creatures in his
     * own Prison die the same way. The others are sent out
     * of the dungeon through the nearest portal, whatever they were doing. One
     * already on its way, held in a Prison or in a keeper's hand, or not in
     * control of itself is left alone. One that finds no portal to get to wanders about and tries again
     * when its walk ends.<br>
     * DK II credits the kill of the workers to the keeper who destroyed the
     * heart (+0x132), there are no kill credits here yet
     *
     * @param creatures the creatures of the defeated keeper
     */
    private void sendCreaturesAway(EntitySet creatures) {
        ICreaturesController creaturesController = gameController.getGameWorldController().getCreaturesController();
        for (EntityId entity : creatures.getEntityIds()) {
            boolean imprisoned = entityData.getComponent(entity, CreatureImprisoned.class) != null;
            Owner owner = entityData.getComponent(entity, Owner.class);
            if (imprisoned && owner.controlId != owner.ownerId) {
                continue;
            }

            // One held in a keeper's hand is nowhere on the map, it is dealt with once it is dropped. A worker
            // that died in the hand would leave its gold nowhere, and its removal fails on that
            if (entityData.getComponent(entity, InHand.class) != null) {
                continue;
            }
            if (imprisoned || entityData.getComponent(entity, CreatureComponent.class).worker) {
                Health health = entityData.getComponent(entity, Health.class);
                if (health != null && health.health > 0) {
                    EntityController.setDamage(entityData, entity, health.health);
                }
                continue;
            }

            ICreatureController creature = creaturesController.createController(entity);
            Task task = creature.getAssignedTask();
            CreatureState state = creature.getStateMachine().getCurrentState();
            if ((task != null && task.getTaskType() == TaskType.LEAVE) || LEFT_ALONE.contains(state)
                    || (state == CreatureState.WANDER && !creature.isStopped())) {
                continue;
            }

            // The state it leaves lets go of its task first, the wander state keeps the new one
            creature.getStateMachine().changeState(CreatureState.WANDER);
            if (gameController.getTaskManager().assignTask(creature, Creature.JobType.LEAVE)) {
                creature.getStateMachine().changeState(CreatureState.WORK);
            } else {
                creature.navigateToRandomPoint();
            }
        }
    }

    private void checkLastKeeperStanding() {
        List<Keeper> standing = getKeepersStillPlaying();
        if (standing.isEmpty()) {
            return;
        }

        // A surviving side can contain more than one allied keeper. Require
        // their alliance to be mutual so inconsistent alliance data cannot
        // award a win while a surviving pair still considers itself hostile.
        for (int i = 0; i < standing.size(); i++) {
            Keeper keeper = standing.get(i);
            for (int j = i + 1; j < standing.size(); j++) {
                Keeper other = standing.get(j);
                if (keeper.isEnemy(other.getId()) || other.isEnemy(keeper.getId())) {
                    return;
                }
            }
        }

        // Deliver the result to every survivor. This also lets AI-only
        // matches terminate and awards every member of a surviving team.
        for (Keeper keeper : standing) {
            gameController.endGame(keeper.getId(), true);
        }
    }

    /**
     * When the level says so, the heart of the last enemy keeper leaves a
     * Portal Gem behind for the heroes
     *
     * @param keeper the keeper who was just destroyed
     */
    private void checkPortalGem(Keeper keeper) {
        if (!isHeartMakingGem(keeper) || getKeepersStanding().size() > 1) {
            return;
        }

        Point heartTile = keeper.getDungeonHeartLocation();
        objectsController.loadObject(OBJECT_PORTAL_GEM_ID, Player.GOOD_PLAYER_ID, heartTile.x, heartTile.y);
    }

    private boolean isHeartMakingGem(Keeper keeper) {
        return levelInfo.getLevelData().getGameLevel().getLvlFlags().contains(GameLevel.LevFlag.HEART_MAKES_GEM)
                && isAi(keeper) && keeper.getDungeonHeartLocation() != null;
    }

    private boolean isAi(Keeper keeper) {
        // Skirmish and multiplayer players come from the lobby, the map's player record only tells the campaign
        if (lastKeeperWins) {
            return keeper.isAi();
        }
        return keeper.getPlayer() != null && keeper.getPlayer().isAi();
    }

    /**
     * The keepers standing whose game hasn't ended, by a win or a loss
     */
    private List<Keeper> getKeepersStillPlaying() {
        List<Keeper> playing = getKeepersStanding();
        playing.removeIf(keeper -> endedGames.stream().anyMatch(ended -> ended.get(KeeperComponent.class).playerId == keeper.getId()));
        return playing;
    }

    private List<Keeper> getKeepersStanding() {
        List<Keeper> standing = new ArrayList<>();
        for (Keeper keeper : levelInfo.getPlayers().values()) {
            if (keeper.getId() >= Player.KEEPER1_ID && !keeper.isDestroyed()) {
                standing.add(keeper);
            }
        }

        return standing;
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        hearts.release();
        defeats.release();
        defeatedKeepersCreatures.values().forEach(EntitySet::release);
        defeatedKeepersCreatures.clear();
        endedGames.release();
        heartOwners.clear();
    }

}
