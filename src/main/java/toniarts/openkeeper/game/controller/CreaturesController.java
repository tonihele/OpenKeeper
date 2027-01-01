/*
 * Copyright (C) 2014-2017 OpenKeeper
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
import com.jme3.math.Vector3f;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.filter.FieldFilter;
import toniarts.openkeeper.game.component.AngrySpecialTimer;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureEfficiency;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.CreatureFall;
import toniarts.openkeeper.game.component.CreatureHunger;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureMeleeAttack;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.CreatureSleep;
import toniarts.openkeeper.game.component.CreatureSpell;
import toniarts.openkeeper.game.component.CreatureSpells;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.CreatureTypePenalty;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Fearless;
import toniarts.openkeeper.game.component.FollowTarget;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.JailBreaker;
import toniarts.openkeeper.game.component.Mana;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Objective;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Party;
import toniarts.openkeeper.game.component.Peaceful;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.Regeneration;
import toniarts.openkeeper.game.component.ReturnToHeroLair;
import toniarts.openkeeper.game.component.RoomDestroyer;
import toniarts.openkeeper.game.component.Senses;
import toniarts.openkeeper.game.component.Threat;
import toniarts.openkeeper.game.component.Trigger;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.creature.CreatureController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.creature.IPartyController;
import toniarts.openkeeper.game.controller.creature.PartyController;
import toniarts.openkeeper.game.controller.creature.PartyType;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.controller.room.ICreatureEntrance;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.PrisonController;
import toniarts.openkeeper.game.controller.room.storage.RoomTortureeControl;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.PlayerCreature;
import toniarts.openkeeper.game.event.ServerEvents;
import toniarts.openkeeper.game.logic.PortalCreatureChoice;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.Utils;
import toniarts.openkeeper.utils.WorldUtils;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;

/**
 * This is a controller that controls all the game objects in the world TODO: Hmm, should this be more a
 * factory/loader maybe, or if this offers the ability to load / save, then it is fine
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class CreaturesController implements ICreaturesController {

    private static final Logger logger = System.getLogger(CreaturesController.class.getName());

    /**
     * How many game ticks the anger of the Make Unhappy special lasts
     */
    private static final int ANGRY_SPECIAL_TICKS = 100;

    private final IKwdFile kwdFile;
    private final EntityData entityData;
    private final Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings;
    private final Map<Short, IPartyController> creaturePartiesByPartyId = new HashMap<>();
    /**
     * These are the actual living parties on the map by the generated party ID
     */
    private final Map<Long, IPartyController> creaturePartiesById = new HashMap<>();
    /**
     * These are the map defined parties
     */
    private final Map<Short, Thing.HeroParty> heroParties = new HashMap<>();
    /**
     * I don't know how to design this perfectly in the entity world, we have the state machine running inside
     * an CreatureController. That is probably wrong (should be inside a system instead). But while it is in
     * there, we should share the instances for it to function properly.<br>
     * The value needs to be weak reference also since it references the key
     */
    private final Map<EntityId, WeakReference<ICreatureController>> creatureControllersByEntityId = new WeakHashMap<>();
    private final IGameTimer gameTimer;
    private final IGameController gameController;
    private final IMapController mapController;
    private final ILevelInfo levelInfo;

    private final static int MANA_GENERATION_IMP = -7;  // I don't find in Creature.java

    /**
     * Creature IDs that always die instantly, skipping the unconscious/dying wait, regardless of the
     * {@link Thing.Creature.CreatureFlag2#DIES_INSTANTLY} flag: Lord Of The Land, King Reginald and Stone Knight
     */
    private final static Set<Short> CREATURES_THAT_DIE_INSTANTLY = Set.of((short) 21, (short) 28, (short) 29);

    /**
     * The Hero Lair terrain, the Hero Toolbox creatures stand on it
     */
    final static short HERO_LAIR_TERRAIN_ID = 35;

    /**
     * Load creatures from a KWD file straight (new game)
     *
     * @param kwdFile the KWD file
     * @param entityData the entity controller
     * @param gameSettings the game settings
     * @param gameTimer
     * @param gameController
     * @param mapController
     * @param levelInfo
     */
    public CreaturesController(IKwdFile kwdFile, EntityData entityData, Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings, IGameTimer gameTimer,
            IGameController gameController, IMapController mapController, ILevelInfo levelInfo) {
        this.kwdFile = kwdFile;
        this.entityData = entityData;
        this.gameSettings = gameSettings;
        this.gameTimer = gameTimer;
        this.gameController = gameController;
        this.mapController = mapController;
        this.levelInfo = levelInfo;

        // Load creatures
        loadCreatures();
    }

    private void loadCreatures() {
        for (Thing.GoodCreature creature : kwdFile.getThings(Thing.GoodCreature.class)) {
            try {
                EntityId entityId = spawnCreature(creature, new Vector2f(creature.getPosX(), creature.getPosY()));
                if (creature.getFlags2() != null && creature.getFlags2().contains(Thing.Creature.CreatureFlag2.I_AM_A_TOOL)) {
                    CreatureComponent creatureComponent = new CreatureComponent(entityData.getComponent(entityId, CreatureComponent.class));
                    creatureComponent.tool = true;
                    entityData.setComponent(entityId, creatureComponent);
                }
            } catch (Exception ex) {
                logger.log(Level.WARNING, "Could not load Thing " + creature + "!", ex);
            }
        }
        for (Thing.NeutralCreature creature : kwdFile.getThings(Thing.NeutralCreature.class)) {
            try {
                spawnCreature(creature, new Vector2f(creature.getPosX(), creature.getPosY()));
            } catch (Exception ex) {
                logger.log(Level.WARNING, "Could not load Thing " + creature + "!", ex);
            }
        }
        for (Thing.KeeperCreature creature : kwdFile.getThings(Thing.KeeperCreature.class)) {
            try {
                if (levelInfo.getPlayer(creature.getPlayerId()) == null) {
                    continue;
                }
                spawnCreature(creature, new Vector2f(creature.getPosX(), creature.getPosY()));
            } catch (Exception ex) {
                logger.log(Level.WARNING, "Could not load Thing " + creature + "!", ex);
            }
        }
        for (Thing.DeadBody creature : kwdFile.getThings(Thing.DeadBody.class)) {
            try {
                if (levelInfo.getPlayer(creature.getPlayerId()) == null) {
                    continue;
                }
                spawnCreature(creature, new Vector2f(creature.getPosX(), creature.getPosY()));
            } catch (Exception ex) {
                logger.log(Level.WARNING, "Could not load Thing " + creature + "!", ex);
            }
        }
        for (Thing.HeroParty heroParty : kwdFile.getThings(Thing.HeroParty.class)) {
            try {
                heroParties.put(heroParty.getId(), heroParty);
                creaturePartiesByPartyId.put(heroParty.getId(), new PartyController(heroParty));
            } catch (Exception ex) {
                logger.log(Level.WARNING, "Could not load Thing " + heroParty + "!", ex);
            }
        }
    }

    @Override
    public EntityId spawnCreature(Thing.Creature creature, Vector2f position) {
        return spawnCreature(creature, creature.getCreatureId(), 0, position);
    }

    private EntityId spawnCreature(Thing.Creature creature, short creatureId, int extraLevels, Vector2f position) {
        Integer triggerId = null;
        short ownerId = 0;
        Integer healthPercentage = null;
        int level = 1;
        Thing.HeroParty.Objective objective = null;
        short objectiveTargetPlayerId = 0;
        int objectiveTargetActionPointId = 0;
        boolean diesInstantly = false;
        EnumSet<Thing.Creature.CreatureFlag> flags = null;
        if (creature instanceof Thing.GoodCreature goodCreature) {
            triggerId = goodCreature.getTriggerId();
            healthPercentage = goodCreature.getInitialHealth();
            level = goodCreature.getLevel();
            flags = goodCreature.getFlags();
            ownerId = Player.GOOD_PLAYER_ID;
            objective = goodCreature.getObjective();
            objectiveTargetPlayerId = goodCreature.getObjectiveTargetPlayerId();
            objectiveTargetActionPointId = goodCreature.getObjectiveTargetActionPointId();
            diesInstantly = goodCreature.getFlags2() != null
                    && goodCreature.getFlags2().contains(Thing.Creature.CreatureFlag2.DIES_INSTANTLY);
        } else if (creature instanceof Thing.NeutralCreature neutralCreature) {
            triggerId = neutralCreature.getTriggerId();
            healthPercentage = neutralCreature.getInitialHealth();
            level = neutralCreature.getLevel();
            flags = neutralCreature.getFlags();
            ownerId = Player.NEUTRAL_PLAYER_ID;
        } else if (creature instanceof Thing.KeeperCreature keeperCreature) {
            triggerId = keeperCreature.getTriggerId();
            healthPercentage = keeperCreature.getInitialHealth();
            level = keeperCreature.getLevel();
            flags = keeperCreature.getFlags();
            ownerId = keeperCreature.getPlayerId();
        } else if (creature instanceof Thing.DeadBody deadBody) {
            ownerId = deadBody.getPlayerId();
        }

        // After level 10 comes level 1 again (DKII.EXE 0x519F90)
        level = (level - 1 + extraLevels) % Utils.MAX_CREATURE_LEVEL + 1;

        return spawnCreature(creatureId, ownerId, level, position, healthPercentage, creature.getGoldHeld(),
                triggerId != null && triggerId != 0 ? triggerId : null, objective, objectiveTargetPlayerId, objectiveTargetActionPointId, flags, diesInstantly, isRoomDestroyer(creature));
    }

    @Override
    public EntityId spawnCreature(short creatureId, short playerId, int level, Vector2f position,
            EnumSet<Thing.Creature.CreatureFlag> flags, boolean diesInstantly) {
        return spawnCreature(creatureId, playerId, level, position, 100, 0, null, null, (short) 0, 0, flags, diesInstantly, false);
    }

    private EntityId spawnCreature(short creatureId, short ownerId, int level, Vector2f position, Integer healthPercentage, int money,
            Integer triggerId, Thing.HeroParty.Objective objective, short objectiveTargetPlayerId, int objectiveTargetActionPointId,
            EnumSet<Thing.Creature.CreatureFlag> flags, boolean diesInstantly, boolean destroysRooms) {

        // Only a creature set to act as dropped is taken in by a prison or a torture chamber it stands in
        boolean startsDying = flags != null && flags.contains(Thing.Creature.CreatureFlag.START_AS_DYING);
        SpawnType spawnType = !startsDying && flags != null && flags.contains(Thing.Creature.CreatureFlag.ACT_AS_DROPPED) ? SpawnType.DROP : SpawnType.PLACE;
        EntityId entityId = loadCreature(creatureId, ownerId, level, position.getX(), position.getY(), 0f, healthPercentage, money,
                triggerId, spawnType, objective, objectiveTargetPlayerId, objectiveTargetActionPointId, diesInstantly);
        if (destroysRooms) {
            entityData.setComponent(entityId, new RoomDestroyer());
        }
        if (ownerId == Player.GOOD_PLAYER_ID && flags != null && flags.contains(Thing.Creature.CreatureFlag.FREE_FRIENDS_ON_JAIL_BREAK)) {
            entityData.setComponent(entityId, new JailBreaker());
        }

        if (startsDying) {
            startDying(entityId);
        }

        // The level may place a creature that won't fight (DK II 0x520180, 0x520460, 0x5208B0, 0x519F90)
        if (flags != null && !flags.contains(Thing.Creature.CreatureFlag.WILL_FIGHT)) {
            entityData.setComponent(entityId, new Peaceful());
        }

        // A hero may be set to withdraw to the hero lair when it is badly hurt
        if (ownerId == Player.GOOD_PLAYER_ID && flags != null && flags.contains(Thing.Creature.CreatureFlag.RETURN_TO_HERO_LAIR)) {
            entityData.setComponent(entityId, new ReturnToHeroLair());
        }
        return entityId;
    }

    /**
     * Does the hero wreck the keepers' rooms on its way, i.e. has it the
     * DESTROY_ROOMS flag
     *
     * @param creature the creature placed on the map or in a hero party
     * @return true if the creature destroys rooms
     */
    static boolean isRoomDestroyer(Thing.Creature creature) {
        return creature instanceof Thing.GoodCreature goodCreature && goodCreature.getFlags2() != null
                && goodCreature.getFlags2().contains(Thing.Creature.CreatureFlag2.DESTROY_ROOMS);
    }

    /** Apply the editor's knock-out after level-scaled health has been initialized. */
    private void startDying(EntityId entity) {
        Health health = entityData.getComponent(entity, Health.class);
        if (health == null) {
            return;
        }
        CreatureComponent creature = entityData.getComponent(entity, CreatureComponent.class);
        int remainingHealth = Math.min(health.health, health.maxHealth / 6);
        if (creature.diesInstantly || remainingHealth <= 0) {
            PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_REMOVED, entityData, entity);
            entityData.removeComponent(entity, Health.class);
            entityData.removeComponent(entity, CreatureAi.class);
            entityData.removeComponent(entity, Regeneration.class);
            entityData.setComponent(entity, new Death(gameTimer.getGameTime()));
            entityData.setComponent(entity, new CreatureViewState(creature.creatureId,
                    gameTimer.getGameTime(), Creature.AnimationType.DEATH_POSE));
            return;
        }
        // Native health is the remaining dying time in logic ticks. Seed the
        // existing timer so carrying, rescue and imprisonment retain that budget.
        double duration = gameSettings.get(Variable.MiscVariable.MiscType.CREATURE_DYING_STATE_DURATION_SECONDS).getValue();
        double remainingSeconds = (double) remainingHealth / kwdFile.getGameLevel().getTicksPerSec();
        entityData.setComponents(entity, new Health(remainingHealth, health.maxHealth),
                new Unconscious(gameTimer.getGameTime() + remainingSeconds - duration),
                new CreatureAi(gameTimer.getGameTime(), CreatureState.UNCONSCIOUS, creature.creatureId),
                new CreatureViewState(creature.creatureId, gameTimer.getGameTime(), Creature.AnimationType.DIE));
    }

    @Override
    public EntityId spawnCreature(short creatureId, short playerId, int level, Vector2f position, SpawnType spawnType) {
        return loadCreature(creatureId, playerId, level, position.x, position.y, 0, 100, 0, null, spawnType, null, (short) 0, 0, false);
    }

    private EntityId loadCreature(short creatureId, short ownerId, int level, float x, float y, float rotation, Integer healthPercentage, int money,
            Integer triggerId, SpawnType spawnType, Thing.HeroParty.Objective objective, short objectiveTargetPlayerId, int objectiveTargetActionPointId, boolean diesInstantly) {
        EntityId entity = entityData.createEntity();
        Creature creature = kwdFile.getCreature(creatureId);

        return loadCreature(entity, creature, healthPercentage, money, level, spawnType, x, y, ownerId, rotation, objective, objectiveTargetPlayerId, objectiveTargetActionPointId, triggerId, diesInstantly);
    }

    private EntityId loadCreature(EntityId entity, Creature creature, Integer healthPercentage, int money, int level, SpawnType spawnType, float x, float y, short ownerId, float rotation, Thing.HeroParty.Objective objective, short objectiveTargetPlayerId, int objectiveTargetActionPointId, Integer triggerId, boolean diesInstantly) {

        // The name and the blood type are unique among the owner's creatures
        Set<String> names = new HashSet<>();
        Set<String> bloodTypes = new HashSet<>();
        IPlayerController player = gameController.getPlayerController(ownerId);
        if (player != null) {
            for (Set<EntityId> ownedCreatures : player.getCreatureControl().getAllCreatures().values()) {
                for (EntityId ownedCreature : ownedCreatures) {
                    CreatureComponent creatureComponent = entityData.getComponent(ownedCreature, CreatureComponent.class);
                    names.add(creatureComponent.name);
                    bloodTypes.add(creatureComponent.bloodType);
                }
            }
        }
        String name = Utils.generateCreatureName(names);
        String bloodType = Utils.generateBloodType(bloodTypes);

        return loadCreature(entity, creature, name, bloodType, healthPercentage, money, level, spawnType, x, y, ownerId, rotation, objective, objectiveTargetPlayerId, objectiveTargetActionPointId, triggerId, diesInstantly);
    }

    private EntityId loadCreature(EntityId entity, Creature creature, String name, String bloodType, Integer healthPercentage, int money, int level, SpawnType spawnType, float x, float y, short ownerId, float rotation, Thing.HeroParty.Objective objective, short objectiveTargetPlayerId, int objectiveTargetActionPointId, Integer triggerId) {
        return loadCreature(entity, creature, name, bloodType, healthPercentage, money, level, spawnType, x, y, ownerId, rotation, objective, objectiveTargetPlayerId, objectiveTargetActionPointId, triggerId, false);
    }

    private EntityId loadCreature(EntityId entity, Creature creature, String name, String bloodType, Integer healthPercentage, int money, int level, SpawnType spawnType, float x, float y, short ownerId, float rotation, Thing.HeroParty.Objective objective, short objectiveTargetPlayerId, int objectiveTargetActionPointId, Integer triggerId, boolean diesInstantly) {
        short creatureId = creature.getId();

        // Create health, unless dead body
        Health healthComponent = healthPercentage != null ? new Health(healthPercentage, 100) : null;

        Gold goldComponent = new Gold(money, 0);
        Senses sensesComponent = healthComponent != null ? new Senses(creature.getAttributes().getDistanceCanHear(), creature.getAttributes().getDistanceCanSee()) : null;
        CreatureMeleeAttack creatureMeleeAttack = new CreatureMeleeAttack(creature.getMeleeAttackType().getValue(), creature.getMeleeDamage(), creature.getMeleeRecharge(), creature.getMeleeRange());

        // The creature itself
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.name = name;
        creatureComponent.bloodType = bloodType;
        creatureComponent.creatureId = creatureId;
        creatureComponent.worker = creature.getFlags().contains(Creature.CreatureFlag.IS_WORKER);
        creatureComponent.stunDuration = creature.getAttributes().getStunDuration();
        creatureComponent.diesInstantly = diesInstantly || CREATURES_THAT_DIE_INSTANTLY.contains(creatureId);

        entityData.setComponent(entity, new Owner(ownerId, ownerId));

        // The creature experience
        CreatureExperience creatureExperience = new CreatureExperience();
        creatureExperience.level = level;

        // Threat
        Threat threatComponent = new Threat();

        setFlagDrivenComponents(entity, creature);

        CreatureState creatureState = setCreatureStateAndPosition(entity, spawnType, x, y, ownerId, creatureId);

        // Regeneration
        Regeneration regeneration = new Regeneration();

        // Set every attribute by the level of the created creature
        setAttributesByLevel(creatureComponent, creatureExperience, healthComponent, goldComponent, sensesComponent, threatComponent, creatureMeleeAttack, regeneration);
        goldComponent.gold = getStartingGold(money, goldComponent.maxGold);
        setSpells(entity, creature, level);

        entityData.setComponent(entity, creatureComponent);
        entityData.setComponent(entity, creatureExperience);
        setHealthAndRegeneration(entity, healthComponent, regeneration);
        if (sensesComponent != null) {
            entityData.setComponent(entity, sensesComponent);
        }
        entityData.setComponent(entity, goldComponent);
        entityData.setComponent(entity, threatComponent);

        // Mana generation
        if (kwdFile.getImp().equals(creature)) {
            entityData.setComponent(entity, new Mana(MANA_GENERATION_IMP));
        }

        // Melee attack
        entityData.setComponent(entity, creatureMeleeAttack);

        // I guess the initial efficiency is 80%
        entityData.setComponent(entity, new CreatureEfficiency(80));

        // Native DKII creatures start with all six anger reasons clear
        entityData.setComponent(entity, new CreatureMood());

        // Position
        // FIXME: no floor height
        entityData.setComponent(entity, new Position(rotation, new Vector3f(x, spawnType == SpawnType.CONJURE ? WorldUtils.DROP_HEIGHT : WorldUtils.FLOOR_HEIGHT, y)));

        // Mobility
        entityData.setComponent(entity, new Mobile(creature.getFlags().contains(Creature.CreatureFlag.CAN_FLY),
                creature.getFlags().contains(Creature.CreatureFlag.CAN_WALK_ON_WATER),
                creature.getFlags().contains(Creature.CreatureFlag.CAN_WALK_ON_LAVA), creatureComponent.speed));

        setObjectiveAndTrigger(entity, objective, objectiveTargetPlayerId, objectiveTargetActionPointId, triggerId);

        setInteractionIfApplicable(entity, creature);

        // Visuals
        Creature.AnimationType animationType = getStartingAnimation(healthComponent, creatureState);
        entityData.setComponent(entity, new CreatureViewState(creatureId, gameTimer.getGameTime(), animationType));

        PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_ADDED, entityData, entity);

        // A new creature is heard where it appears, by its keeper only, and not the ones the level starts with:
        // the game tick has to be 2 at least. The Horned Reaper always is, by everyone (DK II 0x4872A0)
        boolean horny = creature.getFlags().contains(Creature.CreatureFlag.IS_HORNY);
        if (horny || Math.round(gameTimer.getGameTime() * kwdFile.getGameLevel().getTicksPerSec()) >= 2) {
            gameController.getGameEventService().emitToPlayer(GameEventType.CREATURE_ARRIVED, entity,
                    horny ? GameEventService.ALL_PLAYERS : ownerId);
        }

        return entity;
    }

    /**
     * The gold a new creature carries. Only a creature placed in the editor
     * carries any: its gold held percentage of its max gold held, like in the
     * original (0x520180, 0x520460, 0x5208B0). Everything else starts with
     * none (0x4872A0 clears it), the "initial gold held" attribute of the
     * creature record is never read
     *
     * @param goldHeldPercent the gold held of the placed creature, in percent
     * @param maxGold the most gold the creature can carry on its level
     * @return the gold the creature starts with
     */
    static int getStartingGold(int goldHeldPercent, int maxGold) {
        return (int) (goldHeldPercent * 0.01 * maxGold);
    }

    private void setFlagDrivenComponents(EntityId entity, Creature creature) {

        // Fearless
        if (creature.getFlags().contains(Creature.CreatureFlag.IS_FEARLESS)) {
            entityData.setComponent(entity, new Fearless(null));
        }

        // Need for sleep
        if (creature.getAttributes().getTimeSleep() > 0) {
            entityData.setComponent(entity, new CreatureSleep(null, gameTimer.getGameTime(), 0, 0));
        }

        // Hunger
        if (creature.getAttributes().getHungerFill() > 0) {
            entityData.setComponent(entity, new CreatureHunger(gameTimer.getGameTime(), 0));
        }
    }

    private CreatureState setCreatureStateAndPosition(EntityId entity, SpawnType spawnType, float x, float y, short ownerId, short creatureId) {
        CreatureState creatureState;
        switch (spawnType) {
            case ENTRANCE -> {
                creatureState = CreatureState.ENTERING_DUNGEON;
            }
            case PLACE -> {
                creatureState = CreatureState.IDLE;
            }
            case DROP -> {
                creatureState = getCreatureStateByMapLocation(WorldUtils.vectorToPoint(x, y), ownerId, entity);
                if (creatureState == CreatureState.IDLE) {

                    // Outside a cell or a torture device it starts like a creature dropped from the hand: it
                    // is already on the ground, so it lands on its first tick, stunned (DKII.EXE 0x46EAB0)
                    creatureState = null;
                    entityData.setComponent(entity, new CreatureFall(CreatureFall.FallType.DROPPED));
                }
            }
            case CONJURE -> {
                creatureState = null;
                entityData.setComponent(entity, new CreatureFall(CreatureFall.FallType.CONJURED));
            }
            default ->
                throw new RuntimeException("SpawnType " + spawnType + " not handled!");
        }
        if (creatureState != null) {
            entityData.setComponent(entity, new CreatureAi(gameTimer.getGameTime(), creatureState, creatureId));
        }
        return creatureState;
    }

    private void setHealthAndRegeneration(EntityId entity, Health healthComponent, Regeneration regeneration) {
        if (healthComponent != null) {
            entityData.setComponent(entity, healthComponent);
        } else {
            entityData.setComponent(entity, new Death(gameTimer.getGameTime()));
        }
        if (regeneration.ownLandHealthIncrease > 0) {
            entityData.setComponent(entity, regeneration);
        }
    }

    private void setObjectiveAndTrigger(EntityId entity, Thing.HeroParty.Objective objective, short objectiveTargetPlayerId, int objectiveTargetActionPointId, Integer triggerId) {

        // Objective
        if (objective != null) {
            entityData.setComponent(entity, new Objective(objective, objectiveTargetPlayerId, objectiveTargetActionPointId));
        }

        // Trigger
        if (triggerId != null) {
            entityData.setComponent(entity, new Trigger(triggerId));
        }
    }

    private void setInteractionIfApplicable(EntityId entity, Creature creature) {

        // Add some interaction properties
        if (creature.getFlags().contains(Creature.CreatureFlag.CAN_BE_SLAPPED) || creature.getFlags().contains(Creature.CreatureFlag.CAN_BE_PICKED_UP)) {
            entityData.setComponent(entity, new Interaction(true,
                    creature.getFlags().contains(Creature.CreatureFlag.CAN_BE_SLAPPED),
                    creature.getFlags().contains(Creature.CreatureFlag.CAN_BE_PICKED_UP),
                    creature.getFlags().contains(Creature.CreatureFlag.IS_WORKER),
                    false));
        }
    }

    private Creature.AnimationType getStartingAnimation(Health healthComponent, CreatureState creatureState) {
        if (healthComponent == null) {
            return Creature.AnimationType.DEATH_POSE;
        }
        if (creatureState == CreatureState.ENTERING_DUNGEON) {
            return Creature.AnimationType.ENTRANCE;
        }
        if (creatureState == CreatureState.TORTURED) {
            return Creature.AnimationType.TORTURED_CHAIR;
        }
        if (creatureState == CreatureState.IMPRISONED) {
            return Creature.AnimationType.ANGRY;
        }

        return Creature.AnimationType.IDLE_1;
    }

    private CreatureState getCreatureStateByMapLocation(Point location, short ownerId, EntityId entityId) {
        IRoomController room = mapController.getRoomControllerByCoordinates(location);
        if (room != null && room.getRoomInstance().getOwnerId() != ownerId) {

            // See if tortured or imprisoned
            // TODO: Capacities? Or maybe at this point we are just populating stuff and everything is ok like this?
            if (room instanceof PrisonController prison && prison.isCageTile(location)) {
                room.getObjectControl(AbstractRoomController.ObjectType.PRISONER).addItem(entityId, location);
                entityData.setComponent(entityId, new CreatureImprisoned(gameTimer.getGameTime(), gameTimer.getGameTime()));
                return CreatureState.IMPRISONED;
            }
            if (room.hasObjectControl(AbstractRoomController.ObjectType.TORTUREE)) {
                RoomTortureeControl torturees = room.getObjectControl(AbstractRoomController.ObjectType.TORTUREE);
                EntityId device = torturees.addItem(entityId, location);
                if (device != null) {
                    Position devicePosition = entityData.getComponent(device, Position.class);
                    entityData.setComponent(entityId, new Position(devicePosition.rotation,
                            new Vector3f(devicePosition.position.x, WorldUtils.FLOOR_HEIGHT, devicePosition.position.z)));
                    entityData.setComponent(entityId, new CreatureTortured(0, gameTimer.getGameTime(), gameTimer.getGameTime(), device));
                    return CreatureState.TORTURED;
                }
            }
        }
        return CreatureState.IDLE;
    }

    @Override
    public void levelUpCreatures(short playerId, int level) {

        // Find all the living creatures of the wanted player
        for (EntityId entityId : getPlayerEntities(playerId, CreatureComponent.class, Health.class)) {
            levelUpCreature(entityId, level, 0);
        }
    }

    @Override
    public void levelUpTools(int level) {

        // The tools still in the Hero Toolbox, i.e. standing on the Hero Lair
        EntitySet entities = entityData.getEntities(new FieldFilter<>(CreatureComponent.class, "tool", true), CreatureComponent.class, CreatureExperience.class, Health.class, Position.class);
        for (Entity entity : entities) {
            Point tile = WorldUtils.vectorToPoint(entity.get(Position.class).position);
            IMapTileController mapTile = mapController.getMapData().getTile(tile);
            if (mapTile != null && mapTile.getTerrainId() == HERO_LAIR_TERRAIN_ID && entity.get(CreatureExperience.class).level != level) {
                levelUpCreature(entity.getId(), level, 0);
            }
        }
        entities.release();
    }

    @Override
    public void increaseLevelOfCreatures(short playerId, int levelIncrease) {

        // Find all the living creatures of the wanted player and bump each one up individually
        for (EntityId entityId : getPlayerEntities(playerId, CreatureComponent.class, CreatureExperience.class, Health.class)) {
            int newLevel = Math.min(entityData.getComponent(entityId, CreatureExperience.class).level + levelIncrease, Utils.MAX_CREATURE_LEVEL);
            levelUpCreature(entityId, newLevel, 0);
        }

        // Like DK II (0x4A42C0), it also heals them all to full health at their new level, the same way as the
        // Heal All special (0x4A4E50)
        healCreatures(playerId);
    }

    @Override
    public void levelUpCreature(EntityId entityId, int level, int experience) {

        // Get all the components needed
        CreatureComponent creatureComponent = entityData.getComponent(entityId, CreatureComponent.class);
        CreatureExperience creatureExperience = entityData.getComponent(entityId, CreatureExperience.class);
        Health health = entityData.getComponent(entityId, Health.class);
        Gold gold = entityData.getComponent(entityId, Gold.class);
        Senses senses = entityData.getComponent(entityId, Senses.class);
        Threat threat = entityData.getComponent(entityId, Threat.class);
        CreatureMeleeAttack creatureMeleeAttack = entityData.getComponent(entityId, CreatureMeleeAttack.class);
        Regeneration regeneration = entityData.getComponent(entityId, Regeneration.class);

        // Create a new versions of them
        creatureComponent = new CreatureComponent(creatureComponent);
        creatureExperience = new CreatureExperience(creatureExperience);
        health = new Health(health);
        gold = new Gold(gold);
        senses = new Senses(senses);
        threat = new Threat(threat);
        creatureMeleeAttack = new CreatureMeleeAttack(creatureMeleeAttack);
        if (regeneration == null) {
            regeneration = new Regeneration(0, null);
        } else {
            regeneration = new Regeneration(regeneration);
        }

        // Set the new stats
        creatureExperience.level = level;
        creatureExperience.experience = experience;

        // Update stats, the gold carried stays
        int carriedGold = gold.gold;
        setAttributesByLevel(creatureComponent, creatureExperience, health, gold, senses, threat, creatureMeleeAttack, regeneration);
        gold.gold = carriedGold;
        setSpells(entityId, kwdFile.getCreature(creatureComponent.creatureId), level);

        // Set the new components to the entity
        entityData.setComponents(entityId, creatureComponent, creatureExperience, health, gold, senses, threat, creatureMeleeAttack);
        if (regeneration.ownLandHealthIncrease > 0) {
            entityData.setComponent(entityId, regeneration);
        } else {
            entityData.removeComponent(entityId, Regeneration.class);
        }

        gameController.getGameEventService().emit(GameEventType.CREATURE_LEVEL_UP, entityId);
    }

    private void setAttributesByLevel(CreatureComponent creatureComponent, CreatureExperience creatureExperience, Health healthComponent, Gold goldComponent, Senses sensesComponent, Threat threatComponent, CreatureMeleeAttack creatureMeleeAttack, Regeneration regeneration) {
        Creature creature = kwdFile.getCreature(creatureComponent.creatureId);
        Map<Variable.CreatureStats.StatType, Variable.CreatureStats> stats = kwdFile.getCreatureStats(creatureExperience.level);
        Creature.Attributes attributes = creature.getAttributes();
        creatureComponent.height = scaleByLevel(attributes.getHeight(), getStatPercent(stats, Variable.CreatureStats.StatType.HEIGHT_TILES));
        if (healthComponent != null) {
            int prevMaxHealth = healthComponent.maxHealth;
            healthComponent.maxHealth = scaleByLevel(attributes.getHp(), getStatPercent(stats, Variable.CreatureStats.StatType.HEALTH));
            healthComponent.health = healthComponent.maxHealth * healthComponent.health / prevMaxHealth;
            regeneration.ownLandHealthIncrease = scaleByLevel(attributes.getOwnLandHealthIncrease(), getStatPercent(stats, Variable.CreatureStats.StatType.OWN_LAND_HEALTH_INCREASE_PER_SECOND));
        }
        creatureComponent.fear = scaleByLevel(attributes.getFear(), getStatPercent(stats, Variable.CreatureStats.StatType.FEAR));
        threatComponent.threat = scaleByLevel(attributes.getThreat(), getStatPercent(stats, Variable.CreatureStats.StatType.THREAT));
        creatureComponent.pay = scaleByLevel(attributes.getPay(), getStatPercent(stats, Variable.CreatureStats.StatType.PAY));
        goldComponent.maxGold = scaleByLevel(attributes.getMaxGoldHeld(), getStatPercent(stats, Variable.CreatureStats.StatType.MAX_GOLD_HELD));
        creatureComponent.hungerFill = scaleByLevel(attributes.getHungerFill(), getStatPercent(stats, Variable.CreatureStats.StatType.HUNGER_FILL_CHICKENS));
        creatureComponent.manaGenPrayer = scaleByLevel(attributes.getManaGenPrayer(), getStatPercent(stats, Variable.CreatureStats.StatType.MANA_GENERATED_BY_PRAYER_PER_SECOND));
        creatureExperience.experienceToNextLevel = scaleByLevel(attributes.getExpForNextLevel(), getStatPercent(stats, Variable.CreatureStats.StatType.EXPERIENCE_POINTS_FOR_NEXT_LEVEL));
        creatureExperience.experiencePerSecond = scaleByLevel(attributes.getExpPerSecond(), getStatPercent(stats, Variable.CreatureStats.StatType.EXPERIENCE_POINTS_PER_SECOND));
        creatureExperience.experiencePerTickTraining = getPointsPerTick(attributes.getExpPerSecondTraining(), getStatPercent(stats, Variable.CreatureStats.StatType.EXPERIENCE_POINTS_FROM_TRAINING_PER_SECOND));
        creatureComponent.researchPerTick = getPointsPerTick(attributes.getResearchPerSecond(), getStatPercent(stats, Variable.CreatureStats.StatType.RESEARCH_POINTS_PER_SECOND));
        creatureComponent.manufacturePerTick = getPointsPerTick(attributes.getManufacturePerSecond(), getStatPercent(stats, Variable.CreatureStats.StatType.MANUFACTURE_POINTS_PER_SECOND));
        creatureComponent.decomposeValue = scaleByLevel(attributes.getDecomposeValue(), getStatPercent(stats, Variable.CreatureStats.StatType.DECOMPOSE_VALUE));

        // The original never reads the level stats of the speeds, a creature walks and runs as fast on every level
        // (CCreature_init 0x4872A0, level up 0x48B120)
        creatureComponent.speed = attributes.getSpeed();
        creatureComponent.runSpeed = attributes.getRunSpeed();
        creatureComponent.tortureTimeToConvert = scaleByLevel(attributes.getTortureTimeToConvert(), getStatPercent(stats, Variable.CreatureStats.StatType.TORTURE_TIME_TO_CONVERT_SECONDS));
        creatureComponent.posessionManaCost = scaleByLevel(attributes.getPossessionManaCost(), getStatPercent(stats, Variable.CreatureStats.StatType.POSSESSION_MANA_COST_PER_SECOND));
        if (sensesComponent != null) {
            sensesComponent.distanceCanHear = scaleByLevel(attributes.getDistanceCanHear(), getStatPercent(stats, Variable.CreatureStats.StatType.DISTANCE_CAN_HEAR_TILES));
        }
        goldComponent.gold = scaleByLevel(attributes.getInitialGoldHeld(), getStatPercent(stats, Variable.CreatureStats.StatType.INITIAL_GOLD_HELD));
        creatureMeleeAttack.damage = scaleByLevel(creature.getMeleeDamage(), getStatPercent(stats, Variable.CreatureStats.StatType.MELEE_DAMAGE));
        creatureMeleeAttack.rechargeTime = scaleByLevel(creature.getMeleeRecharge(), getStatPercent(stats, Variable.CreatureStats.StatType.MELEE_RECHARGE_TIME_SECONDS));

        // FIXME: We should know when we run and when we walk and set the speed
        // Steering
        //setMaxLinearSpeed(speed);
    }

    /**
     * Get the level percentage of a creature stat
     *
     * @param stats the creature stats of the level, may be {@code null}
     * @param statType the stat
     * @return the percentage, 100 if there are no stats for the level
     */
    private static int getStatPercent(Map<Variable.CreatureStats.StatType, Variable.CreatureStats> stats, Variable.CreatureStats.StatType statType) {
        return stats != null ? stats.get(statType).getValue() : 100;
    }

    /**
     * Scale a creature attribute by its level percentage. Multiply first, the
     * percentages are not multiples of 100 (e.g. 125 for level 2 health)
     *
     * @param value the base value from the creature record
     * @param percent the level percentage
     * @return the scaled value
     */
    static int scaleByLevel(int value, int percent) {
        return value * percent / 100;
    }

    /**
     * Scale a creature attribute by its level percentage
     *
     * @param value the base value from the creature record
     * @param percent the level percentage
     * @return the scaled value
     */
    static float scaleByLevel(float value, int percent) {
        return value * percent / 100f;
    }

    /**
     * Turn a per second value of the creature data into the points made on
     * each game tick, like DK II. When the level loads, DK II divides the per
     * second value by the ticks per second, keeping at least 1 if there is
     * anything to divide. The creature's level percentage is applied to that
     * per tick value.
     *
     * @param pointsPerSecond the points per second in the creature data
     * @param levelPercent the level percentage of the creature stat
     * @return the points per tick
     */
    private int getPointsPerTick(int pointsPerSecond, int levelPercent) {
        if (pointsPerSecond <= 0) {
            return 0;
        }
        int pointsPerTick = Math.max(1, pointsPerSecond / Math.max(1, kwdFile.getGameLevel().getTicksPerSec()));
        return scaleByLevel(pointsPerTick, levelPercent);
    }

    @Override
    public void spawnHeroParty(short partyId, PartyType partyType, Vector2f position) {
        /**
         * In the game manual it is said that it is entirely possible to have multiple parties with the same
         * party ID, the old party just isn't controlled anymore
         */
        IPartyController partyController = creaturePartiesByPartyId.get(partyId);
        if (partyController.isCreated()) {
            partyController = new PartyController(heroParties.get(partyId));
            logger.log(Level.DEBUG, "Re-spawning party {0}!", partyId);
        }
        partyController.setType(partyType);
        partyController.create();

        // An invasion party is one level higher each time it comes (DKII.EXE 0x519F90, 0x50FAD0)
        boolean invasion = partyType != PartyType.NONE;
        int extraLevels = invasion ? (int) creaturePartiesById.values().stream().filter(party -> party.getPartyId() == partyId).count() : 0;

        // The whole party walks at the speed of its slowest member
        List<Creature> creatures = getPartyCreatures(partyController, invasion);
        float partySpeed = Float.MAX_VALUE;
        for (Creature creature : creatures) {
            partySpeed = Math.min(partySpeed, creature.getAttributes().getSpeed());
        }
        Iterator<Creature> creatureIterator = creatures.iterator();
        for (Thing.GoodCreature creature : partyController.getMembers()) {
            EntityId entityId = spawnCreature(creature, creatureIterator.next().getCreatureId(), extraLevels, position);
            entityData.setComponent(entityId, new Party(partyController.getId(), true));
            Mobile mobile = entityData.getComponent(entityId, Mobile.class);
            entityData.setComponent(entityId, new Mobile(mobile.canFly, mobile.canWalkOnWater, mobile.canWalkOnLava, partySpeed));

            partyController.addMemberInstance(creature, createController(entityId));
        }
        creaturePartiesByPartyId.put(partyId, partyController);

        // TODO: Hmm, should we clean these up...
        creaturePartiesById.put(partyController.getId(), partyController);

        // TODO: listener, mainly for the PartyTrigger, to replace the party with new instance just in case
    }

    /**
     * Gets what creature each member of a party is. In an invasion party of My
     * Pet Dungeon the first is a Dwarf, to dig the way, and the others are
     * drawn at random from the heroes that can invade there, whatever the level
     * says (DKII.EXE 0x519F90)
     */
    private List<Creature> getPartyCreatures(IPartyController party, boolean invasion) {
        List<Creature> creatures = new ArrayList<>(party.getMembers().size());
        List<Creature> invaders = kwdFile.getCreatureList().stream()
                .filter(creature -> creature.getFlags().contains(Creature.CreatureFlag.MPD_RANDOM_INVADER)).toList();
        for (Thing.GoodCreature member : party.getMembers()) {
            if (!invasion) {
                creatures.add(kwdFile.getCreature(member.getCreatureId()));
            } else if (creatures.isEmpty()) {
                creatures.add(kwdFile.getDwarf());
            } else {
                creatures.add(Utils.getRandomItem(invaders));
            }
        }
        return creatures;
    }

    @Override
    public IPartyController getParty(short partyId) {
        return creaturePartiesByPartyId.get(partyId);
    }

    @Override
    public IPartyController getPartyById(long id) {
        return creaturePartiesById.get(id);
    }

    @Override
    public List<IPartyController> getParties() {
        return new ArrayList<>(creaturePartiesByPartyId.values());
    }

    @Override
    public ICreatureController createController(EntityId entityId) {
        CreatureComponent creatureComponent = entityData.getComponent(entityId, CreatureComponent.class);
        if (creatureComponent == null) {
            throw new RuntimeException("Entity " + entityId + " doesn't represent a creature!");
        }
        ICreatureController creatureController = creatureControllersByEntityId.computeIfAbsent(entityId, (id) -> {
            return new WeakReference<>(createCreatureController(id, creatureComponent));
        }).get();

        // Hmm, the entity IDs seem to be referenced somewhere, they outlast the controllers
        // So maybe this is all very unnecessary...
        if (creatureController == null) {
            creatureController = createCreatureController(entityId, creatureComponent);
            creatureControllersByEntityId.put(entityId, new WeakReference<>(creatureController));
        }

        return creatureController;
    }

    private ICreatureController createCreatureController(EntityId id, CreatureComponent creatureComponent) {
        return new CreatureController(id, entityData, kwdFile.getCreature(creatureComponent.creatureId),
                gameController.getNavigationService(), gameController.getTaskManager(), gameTimer,
                gameSettings, this, gameController.getEntityLookupService(), mapController, levelInfo,
                gameController.getGameWorldController().getObjectsController(),
                gameController.getGameWorldController().getShotsController(), gameController.getGameEventService());
    }

    @Override
    public boolean isValidEntity(EntityId entityId) {
        return entityData.getComponent(entityId, CreatureComponent.class) != null;
    }

    @Override
    public void leaveDungeon(EntityId entityId) {

        // The mentor tells the keeper which creature type left, like DK II (0x45A0D0, message 0x14)
        short playerId = entityData.getComponent(entityId, Owner.class).ownerId;
        short creatureId = entityData.getComponent(entityId, CreatureComponent.class).creatureId;
        gameController.getGameEventService().emitToPlayer(GameEventType.CREATURE_LEFT, GameEvent.ThingFlag.CREATURE,
                creatureId, playerId);

        // Like in DK II, the Portals of the keeper shun the creature type that left for a while
        EntityId penalty = null;
        for (EntityId id : entityData.findEntities(new FieldFilter<>(CreatureTypePenalty.class, "playerId", playerId),
                CreatureTypePenalty.class)) {
            if (entityData.getComponent(id, CreatureTypePenalty.class).creatureId == creatureId) {
                penalty = id;
            }
        }
        entityData.setComponent(penalty != null ? penalty : entityData.createEntity(),
                new CreatureTypePenalty(playerId, creatureId, PortalCreatureChoice.PENALTY_GENERATIONS));

        // Like in DK II, the creature takes the gold it carries with it
        entityData.removeComponent(entityId, Gold.class);
        createController(entityId).remove();
    }

    @Override
    public void turnCreatureIntoAnother(EntityId entityId, short playerId, short creatureId) {

        // Remove all the posession
        createController(entityId).removePossession();

        // Get old properties
        CreatureComponent creatureComponent = entityData.getComponent(entityId, CreatureComponent.class);
        Trigger trigger = entityData.getComponent(entityId, Trigger.class);
        Position position = entityData.getComponent(entityId, Position.class);

        // Remove the entity and create new one, it is the easiest solution for now
        // We could go through all the components via reflection, remove them, and code all controllers to be change aware...
        // But for now, create a new entity
        PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_REMOVED, entityData, entityId);
        entityData.removeEntity(entityId);
        EntityId newEntityId = entityData.createEntity();

        // Load the creature anew
        loadCreature(newEntityId, kwdFile.getCreature(creatureId), creatureComponent.name, creatureComponent.bloodType, 100, 0, 1, SpawnType.PLACE, position.position.x, position.position.z, playerId, position.rotation, null, (short) 0, 0, trigger != null ? trigger.triggerId : null);
    }

    @Override
    public int getCreatureCount(short creatureId) {
        Creature type = creatureId == 0 ? null : kwdFile.getCreature(creatureId);
        int count = 0;
        for (IPlayerController player : gameController.getPlayerControllers().values()) {
            var creatures = player.getCreatureControl();
            // The player's regular total excludes imps, but the level total includes them.
            count += creatureId == 0 ? creatures.getTypeCount() + creatures.getImpCount() : creatures.getTypeCount(type);
        }
        return count;
    }

    @Override

    public int getAngryCreatureCount(short playerId, short creatureId) {
        int count = 0;
        IPlayerController player = gameController.getPlayerController(playerId);
        if (player == null) {
            return count;
        }

        // The player's record already has the living creatures by type, no need to search the entities for them
        for (Map.Entry<Creature, Set<EntityId>> creatures : player.getCreatureControl().getTypes().entrySet()) {
            Creature creature = creatures.getKey();
            if ((creatureId != 0 && creature.getCreatureId() != creatureId)
                    || creature.getFlags().contains(Creature.CreatureFlag.IS_WORKER)) {
                continue;
            }
            int unhappyThreshold = CreatureMood.toRuntimeThreshold(
                    creature.getAttributes().getUnhappyThreshold());
            for (EntityId entityId : creatures.getValue()) {
                CreatureMood mood = entityData.getComponent(entityId, CreatureMood.class);
                if (mood != null && mood.getState(unhappyThreshold) == 2) {
                    count++;
                }
            }
        }
        return count;
    }

    @Override
    public EntityId getPossessedCreature(short playerId) {
        List<EntityId> possessed = getPlayerEntities(playerId, Possessed.class);
        return possessed.isEmpty() ? null : possessed.getFirst();
    }

    public void healCreatures(short playerId) {
        for (EntityId entityId : getPlayerEntities(playerId, CreatureComponent.class, Health.class)) {
            Health health = entityData.getComponent(entityId, Health.class);
            entityData.setComponent(entityId, new Health(health.maxHealth, health.maxHealth));

            // Wake up anyone that was left unconscious, healing them to full wouldn't otherwise revive them
            if (entityData.getComponent(entityId, Unconscious.class) != null) {
                entityData.removeComponent(entityId, Unconscious.class);
                createController(entityId).getStateMachine().changeState(CreatureState.IDLE);
            }
        }
    }

    @Override
    public void makeCreaturesHappy(short playerId) {
        for (EntityId entityId : getPlayerEntities(playerId, CreatureMood.class)) {
            entityData.setComponent(entityId, new CreatureMood());
        }
    }

    @Override
    public void spawnCreatures(short creatureId, short playerId, int level, int amount) {
        IRoomController dungeonHeart = gameController.getPlayerController(playerId).getRoomControl().getDungeonHeart();
        if (!(dungeonHeart instanceof ICreatureEntrance entrance) || entrance.isDestroyed()) {
            logger.log(Level.WARNING, "Player {0} has no dungeon heart to spawn creatures at!", playerId);
            return;
        }

        Point entranceCoordinate = entrance.getEntranceCoordinate();
        Vector2f position = new Vector2f(entranceCoordinate.x, entranceCoordinate.y);
        int creatureLevel = Math.clamp(level, 1, Utils.MAX_CREATURE_LEVEL);
        for (int i = 0; i < amount; i++) {
            spawnCreature(creatureId, playerId, creatureLevel, position, SpawnType.PLACE);
        }
    }
    
    @Override
    public void angerEnemyCreatures(short playerId) {
        for (EntityId entityId : entityData.findEntities(null, CreatureMood.class, Owner.class)) {
            if (entityData.getComponent(entityId, Owner.class).ownerId == playerId) {
                continue;
            }

            // Like DK II, the anger lasts 100 ticks and leaves Skeletons and Jack alone. Their timer is set too
            // (DKII.EXE 0x4A4C90, 0x48B870)
            entityData.setComponent(entityId, new AngrySpecialTimer(ANGRY_SPECIAL_TICKS));
            CreatureComponent creatureComponent = entityData.getComponent(entityId, CreatureComponent.class);
            Creature creature = creatureComponent != null ? kwdFile.getCreature(creatureComponent.creatureId) : null;
            if (creature != null && creature.getFlags3().contains(Creature.CreatureFlag3.IS_IMMUNE_TO_ANGER)) {
                continue;
            }
            entityData.setComponent(entityId, new CreatureMood(CreatureMood.MAX_ANGER, CreatureMood.MAX_ANGER,
                    CreatureMood.MAX_ANGER, CreatureMood.MAX_ANGER, CreatureMood.MAX_ANGER, CreatureMood.MAX_ANGER));
        }
    }

    @Override
    public void stunImps(short playerId) {
        for (EntityId entityId : getPlayerEntities(playerId, CreatureComponent.class, Health.class)) {

            // Every worker, not only the Imp (DKII.EXE 0x4A4870). One that is already down, in the hand, in a cell
            // or on a torture device is left as it is
            ICreatureController creature = createController(entityId);
            if (!entityData.getComponent(entityId, CreatureComponent.class).worker || creature.isIncapacitated()
                    || creature.isImprisoned() || creature.isTortured()) {
                continue;
            }
            creature.unassingCurrentTask();
            creature.stopCreature();
            creature.getStateMachine().changeState(CreatureState.STUNNED);
        }
    }

    /**
     * Gets the player's entities that have all the given components. The owner is compared entity by
     * entity: a filter on the owner goes through the owner of every entity in the game, map tiles
     * included. And no entity set is made, it would keep collecting changes until it is released
     *
     * @param playerId the owner
     * @param types the components the entities need to have, the rarest first
     * @return the player's entities
     */
    private List<EntityId> getPlayerEntities(short playerId, Class... types) {
        List<EntityId> entities = new ArrayList<>();
        for (EntityId entityId : entityData.findEntities(null, types)) {
            Owner owner = entityData.getComponent(entityId, Owner.class);
            if (owner != null && owner.ownerId == playerId) {
                entities.add(entityId);
            }
        }
        return entities;
    }

    @Override
    public int getPossessedGroupSize(short playerId) {
        for (EntityId possessed : entityData.findEntities(null, Possessed.class)) {
            Owner owner = entityData.getComponent(possessed, Owner.class);
            if (owner != null && owner.ownerId == playerId) {
                return entityData.findEntities(new FieldFilter<>(FollowTarget.class, "entityId", possessed), FollowTarget.class).size();
            }
        }
        return -1;
    }

    private void setSpells(EntityId entityId, Creature creature, int level) {

        // Get the spells the creature should have
        Map<Short, toniarts.openkeeper.tools.convert.map.CreatureSpell> availableSpells = creature.getSpells()
                .stream()
                .filter((spell) -> spell.isAvailableAt(level))
                .collect(Collectors.toMap((spell) -> spell.getCreatureSpellId(), (spell) -> kwdFile.getCreatureSpellById(spell.getCreatureSpellId())));
        List<EntityId> creatureSpellIds = new ArrayList<>(availableSpells.size());
        boolean spellsChanged = false;

        // ... and compare it to the list we have
        CreatureSpells creatureSpells = entityData.getComponent(entityId, CreatureSpells.class);
        List<EntityId> ownedSpells = creatureSpells != null ? creatureSpells.creatureSpells : Collections.emptyList();

        // Remove all spells we should not have
        for (EntityId spellEntityId : ownedSpells) {
            CreatureSpell spell = entityData.getComponent(spellEntityId, CreatureSpell.class);
            if (availableSpells.containsKey(spell.creatureSpellId)) {
                availableSpells.remove(spell.creatureSpellId);
                creatureSpellIds.add(spellEntityId);
            } else {
                entityData.removeEntity(spellEntityId);
                spellsChanged = true;
            }
        }

        // All that is left is to add the remaining spells to the creature
        for (toniarts.openkeeper.tools.convert.map.CreatureSpell spell : availableSpells.values()) {
            EntityId spellEntity = entityData.createEntity();
            entityData.setComponent(spellEntity, new CreatureSpell(spell.getCreatureSpellId(), entityId, spell.getRechargeTime(), spell.getRange()));
            creatureSpellIds.add(spellEntity);
            spellsChanged = true;
        }

        // Update the creature spell catalog
        if (creatureSpellIds.isEmpty()) {
            entityData.removeComponent(entityId, CreatureSpells.class);
        } else if (spellsChanged) {
            entityData.setComponent(entityId, new CreatureSpells(creatureSpellIds));
        }
    }

}
