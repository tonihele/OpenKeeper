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

import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.filter.FieldFilter;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import toniarts.openkeeper.game.component.CallToArms;
import toniarts.openkeeper.game.component.ChickenAi;
import toniarts.openkeeper.game.component.Crate;
import toniarts.openkeeper.game.component.Decay;
import toniarts.openkeeper.game.component.Food;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.LevelIndicator;
import toniarts.openkeeper.game.component.Mana;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Placeable;
import toniarts.openkeeper.game.component.PortalGem;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Regeneration;
import toniarts.openkeeper.game.component.Slapped;
import toniarts.openkeeper.game.component.Spellbook;
import toniarts.openkeeper.game.component.Trigger;
import toniarts.openkeeper.game.controller.chicken.ChickenController;
import toniarts.openkeeper.game.controller.chicken.ChickenState;
import toniarts.openkeeper.game.controller.chicken.IChickenController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.controller.object.ObjectController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import static toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController.OBJECT_HEART_ID;
import toniarts.openkeeper.game.controller.room.TempleController;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.data.ResearchableType;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Utils;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * This is a controller that controls all the game objects in the world TODO:
 * Hmm, should this be more a factory/loader maybe, or if this offers the
 * ability to load / save, then it is fine
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class ObjectsController implements IObjectsController {

    private static final Logger logger = System.getLogger(ObjectsController.class.getName());
    
    public final static short OBJECT_GOLD_ID = 1;
    //public final static short OBJECT_GOLD_BAG_ID = 2;
    public final static short OBJECT_GOLD_PILE_ID = 3;
    public final static short OBJECT_SPELL_BOOK_ID = 4;
    public final static short OBJECT_HERO_BED_ID = 6;
    public final static short OBJECT_CHICKEN_ID = 9;
    public final static short OBJECT_CALL_TO_ARMS_ID = 10;
    public final static short OBJECT_EGG_ID = 47;
    public final static short OBJECT_BOULDER_ID = 74;
    public final static short OBJECT_SPECIAL_INCREASE_LEVEL_ID = 117;
    public final static short OBJECT_SPECIAL_REVEAL_MAP_ID = 118;
    public final static short OBJECT_SPECIAL_MAKE_SAFE_ID = 119;
    public final static short OBJECT_SPECIAL_DESTROY_WALLS_ID = 120;
    public final static short OBJECT_SPECIAL_INCREASE_GOLD_ID = 121;
    public final static short OBJECT_SPECIAL_MANA_BOOST_ID = 122;
    public final static short OBJECT_SPECIAL_STUN_IMPS_ID = 123;
    public final static short OBJECT_SPECIAL_RECEIVE_IMPS_ID = 124;
    public final static short OBJECT_SPECIAL_MAKE_HAPPY_ID = 125;
    public final static short OBJECT_SPECIAL_MAKE_UNHAPPY_ID = 126;
    public final static short OBJECT_SPECIAL_KILL_CREATURES_ID = 127;
    public final static short OBJECT_SPECIAL_HEAL_ALL_ID = 128;
    public final static short OBJECT_SPECIAL_LOCATE_HIDDEN_LAND_ID = 129;
    public final static short OBJECT_SPECIAL_TRANSFER_CREATURE_ID = 140; // unused in base game

    /**
     * Some objects have these die over time, I'm not sure what variable governs
     * these so.. here we go for now
     */
    public static final double OBJECT_TIME_TO_LIVE = 60;

    private IKwdFile kwdFile;
    private EntityData entityData;
    private Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings;
    private IGameTimer gameTimer;
    private IGameController gameController;
    private ILevelInfo levelInfo;

    /**
     * I don't know how to design this perfectly in the entity world, we have
     * the state machine running inside an CreatureController. That is probably
     * wrong (should be inside a system instead). But while it is in there, we
     * should share the instances for it to function properly.<br>
     * The value needs to be weak reference also since it references the key
     */
    private final Map<EntityId, WeakReference<IChickenController>> chickenControllersByEntityId = new WeakHashMap<>();

    public ObjectsController() {
        // For serialization
    }

    /**
     * Load objects from a KWD file straight (new game)
     *
     * @param kwdFile the KWD file
     * @param entityData the entity controller
     * @param gameSettings the game settings
     * @param gameTimer
     * @param gameController
     * @param levelInfo
     */
    public ObjectsController(IKwdFile kwdFile, EntityData entityData, Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings,
            IGameTimer gameTimer, IGameController gameController, ILevelInfo levelInfo) {
        this.kwdFile = kwdFile;
        this.entityData = entityData;
        this.gameSettings = gameSettings;
        this.gameTimer = gameTimer;
        this.gameController = gameController;
        this.levelInfo = levelInfo;

        // Load objects
        loadObjects();
    }

    private void loadObjects() {
        for (Thing.Object object : kwdFile.getThings(Thing.Object.class)) {
            try {
                if (levelInfo.getPlayer(object.getPlayerId()) == null) {
                    continue;
                }
                loadObject(object);
            } catch (Exception ex) {
                logger.log(Level.WARNING, "Could not load Thing.", ex);
            }
        }
    }

    private void loadObject(Thing.Object objectThing) {
        loadObject(objectThing.getObjectId(), objectThing.getPlayerId(), objectThing.getPosX(), objectThing.getPosY(),
                0, objectThing.getMoneyAmount(), ResearchableType.SPELL, (short) objectThing.getKeeperSpellId(), objectThing.getTriggerId() != 0 ? objectThing.getTriggerId() : null, null);
    }

    @Override
    public EntityId loadObject(short objectId, short ownerId, int x, int y) {
        return loadObject(objectId, ownerId, x, y, 0, null, null, null, null, null);
    }

    @Override
    public EntityId loadObject(short objectId, short ownerId, int x, int y, float rotation) {
        return loadObject(objectId, ownerId, x, y, rotation, null, null, null, null, null);
    }

    @Override
    public EntityId loadObject(short objectId, short ownerId, Vector3f pos, float rotation) {
        return loadObject(objectId, ownerId, pos, rotation, null, null, null, null, null);
    }

    @Override
    public EntityId dropPortalGem(EntityId carrier) {
        Position position = entityData.getComponent(carrier, Position.class);
        if (position == null) {
            return null;
        }
        entityData.removeComponent(carrier, PortalGem.class);
        GameObject gem = kwdFile.getLevelGem();
        if (gem == null) {
            return null;
        }

        // On the floor in the middle of the carrier's tile, owned by the carrier's keeper: in DK II the gem is made
        // with the owner of the creature it is attached to (DKII.EXE 0x49AC80) and dropping it keeps that owner (0x48B3A0)
        Owner owner = entityData.getComponent(carrier, Owner.class);
        return loadObject(gem.getObjectId(), owner != null ? owner.ownerId : 0,
                WorldUtils.pointToVector2f(WorldUtils.vectorToPoint(position.position)), 0);
    }

    @Override
    public EntityId loadObject(short objectId, short ownerId, Vector2f pos, float rotation) {
        return loadObject(objectId, ownerId, new Vector3f(pos.x, WorldUtils.FLOOR_HEIGHT, pos.y), rotation);
    }

    @Override
    public EntityId loadObject(short objectId, short ownerId, int x, int y, Integer money, ResearchableType researchableType, Short researchTypeId) {
        return loadObject(objectId, ownerId, x, y, 0, money, researchableType, researchTypeId, null, null);
    }

    private EntityId loadObject(short objectId, short ownerId, int x, int y, float rotation, Integer money, ResearchableType researchableType, Short researchTypeId, Integer triggerId, Integer maxMoney) {
        Vector3f pos = WorldUtils.pointToVector3f(x, y);
        return loadObject(objectId, ownerId, pos, rotation, money, researchableType, researchTypeId, triggerId, maxMoney);
    }

    private EntityId loadObject(short objectId, short ownerId, Vector3f pos, float rotation, Integer money, ResearchableType researchableType, Short researchTypeId, Integer triggerId, Integer maxMoney) {
        EntityId entity = entityData.createEntity();
        loadObject(entity, objectId, ownerId, pos, rotation, money, maxMoney, researchableType, researchTypeId, triggerId);

        return entity;
    }

    private void loadObject(EntityId entity, short objectId, short ownerId, Vector3f pos, float rotation, Integer money, Integer maxMoney, ResearchableType researchableType, Short researchTypeId, Integer triggerId) {
        GameObject obj = kwdFile.getObject(objectId);
        entityData.setComponent(entity, new ObjectComponent(objectId, getObjectType(obj)));
        entityData.setComponent(entity, new Owner(ownerId, ownerId));

        // Move to the center of the tile
        pos.y = (objectId == OBJECT_HEART_ID || objectId == FiveByFiveRotatedController.OBJECT_BIG_STEPS_ID || objectId == FiveByFiveRotatedController.OBJECT_ARCHES_ID || objectId == TempleController.OBJECT_TEMPLE_HAND_ID ? WorldUtils.UNDERFLOOR_HEIGHT : WorldUtils.FLOOR_HEIGHT); // FIXME: no
        entityData.setComponent(entity, new Position(rotation, pos));

        // Add additional components
        if (obj.getFlags().contains(GameObject.ObjectFlag.OBJECT_TYPE_GOLD)) {
            entityData.setComponent(entity, new Gold(money, (maxMoney == null ? (int) gameSettings.get(Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY).getValue() : maxMoney)));
        }
        if (obj.getFlags().contains(GameObject.ObjectFlag.OBJECT_TYPE_SPELL_BOOK)) {
            entityData.setComponent(entity, new Spellbook(researchableType, researchTypeId));

            // Hmm
            pos.y++;
        }
        if (obj.getFlags().contains(GameObject.ObjectFlag.OBJECT_TYPE_FOOD)) {
            entityData.setComponent(entity, new Food());
        }
        if (obj.getFlags().contains(GameObject.ObjectFlag.OBJECT_TYPE_LEVEL_GEM)) {
            entityData.setComponent(entity, new PortalGem());
        }
        if (obj.getFlags().contains(GameObject.ObjectFlag.OBJECT_TYPE_CRATE) && researchableType != null) {
            entityData.setComponent(entity, new Crate(researchableType, researchTypeId));
        }
        if (obj.getHp() > 0) {
            entityData.setComponent(entity, new Health(
                    objectId == OBJECT_HEART_ID ? (int) gameSettings.get(Variable.MiscVariable.MiscType.DUNGEON_HEART_OBJECT_HEALTH).getValue() : obj.getHp(),
                    objectId == OBJECT_HEART_ID ? (int) gameSettings.get(Variable.MiscVariable.MiscType.DUNGEON_HEART_OBJECT_HEALTH).getValue() : obj.getHp()));

            // Regeneration
            int regen = objectId == OBJECT_HEART_ID ? (int) gameSettings.get(Variable.MiscVariable.MiscType.DUNGEON_HEART_HEALTH_REGENERATION_PER_SECOND).getValue() : 0;
            if (regen > 0) {
                entityData.setComponent(entity, new Regeneration(regen, null));
            }
        }
        if (obj.getSpeed() > 0) {
            entityData.setComponent(entity, new Mobile(false, false, false, obj.getSpeed()));
        }
        if (obj.getFlags().contains(GameObject.ObjectFlag.PLACEABLE)) {
            entityData.setComponent(entity, new Placeable());
        }
        if (obj.getStartState() == GameObject.State.MY_PET_DUNGEON_LEVEL_INDICATOR) {
            entityData.setComponent(entity, new LevelIndicator(1));
        }

        // Mana flow
        if (objectId == OBJECT_HEART_ID) {
            entityData.setComponent(entity, new Mana((int) gameSettings.get(Variable.MiscVariable.MiscType.DUNGEON_HEART_MANA_GENERATION_INCREASE_PER_SECOND).getValue()));
        }

        // Trigger
        if (triggerId != null) {
            entityData.setComponent(entity, new Trigger(triggerId));
        }

        // Add some interaction properties
        if (obj.getFlags().contains(GameObject.ObjectFlag.CAN_BE_SLAPPED) || obj.getFlags().contains(GameObject.ObjectFlag.CAN_BE_PICKED_UP)) {
            entityData.setComponent(entity, new Interaction(obj.getFlags().contains(GameObject.ObjectFlag.HIGHLIGHTABLE),
                    obj.getFlags().contains(GameObject.ObjectFlag.CAN_BE_SLAPPED), obj.getFlags().contains(GameObject.ObjectFlag.CAN_BE_PICKED_UP),
                    obj.getFlags().contains(GameObject.ObjectFlag.CAN_BE_DROPPED_ON_ANY_LAND),
                    obj.getFlags().contains(GameObject.ObjectFlag.DIE_WHEN_SLAPPED)));
        }

        // The visual state
        entityData.setComponent(entity, new ObjectViewState(objectId, obj.getStartState(), ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true));
    }

    @Override
    public EntityId addRoomGold(short ownerId, int x, int y, int money, int maxMoney) {
        // DKII chooses a full-turn yaw once, when the container is created.
        float rotation = Utils.getRandom().nextInt(2048) * (FastMath.TWO_PI / 2048);
        EntityId entity = loadObject(OBJECT_GOLD_PILE_ID, ownerId, x, y, rotation, money, null, null, null, maxMoney);
        StoredGoldVisuals.update(entityData, entity, new Gold(money, maxMoney), kwdFile.getObject(OBJECT_GOLD_PILE_ID));
        return entity;
    }

    @Override
    public EntityId addLooseGold(int x, int y, int money, int maxMoney) {
        Vector3f pos = WorldUtils.pointToVector3f(x, y);

        // Add a slight offset to make things look nicer, stuff not clumping together
        pos.x = pos.x + Utils.getRandom().nextFloat(WorldUtils.TILE_WIDTH) - (WorldUtils.TILE_WIDTH / 2f);
        pos.z = pos.z + Utils.getRandom().nextFloat(WorldUtils.TILE_WIDTH) - (WorldUtils.TILE_WIDTH / 2f);
        return loadObject(OBJECT_GOLD_ID, Player.NEUTRAL_PLAYER_ID, pos, 0, money, null, null, null, maxMoney);
    }

    @Override
    public EntityId addRoomSpellBook(short ownerId, int x, int y, ResearchableEntity researchableEntity) {
        return loadObject(OBJECT_SPELL_BOOK_ID, ownerId, x, y, null, researchableEntity.getResearchableType(), researchableEntity.getId());
    }

    @Override
    public void setOwner(EntityId entityId, short playerId) {
        Owner previous = entityData.getComponent(entityId, Owner.class);
        if (previous == null || entityData.getComponent(entityId, ObjectComponent.class) == null) {
            return;
        }
        if (previous.ownerId != playerId && previous.ownerId == Player.NEUTRAL_PLAYER_ID) {
            gameController.onObjectClaimed(entityId);
        }
        // An event action may remove its object; do not recreate components afterward.
        if (entityData.getComponent(entityId, ObjectComponent.class) != null) {
            entityData.setComponent(entityId, new Owner(playerId, playerId));
        }
    }

    @Override
    public EntityId addRoomCrate(short crateObjectId, short ownerId, int x, int y, ResearchableType type, short typeId) {
        return loadObject(crateObjectId, ownerId, x, y, null, type, typeId);
    }

    @Override
    public IObjectController createController(EntityId entityId) {
        ObjectComponent objectComponent = entityData.getComponent(entityId, ObjectComponent.class);
        if (objectComponent == null) {
            throw new RuntimeException("Entity " + entityId + " doesn't represent a object!");
        }
        return new ObjectController(entityId, entityData, kwdFile.getObject(objectComponent.objectId), this, gameController.getGameWorldController().getMapController(),
                gameTimer, kwdFile.getGameLevel().getTicksPerSec());
    }

    @Override
    public boolean isValidEntity(EntityId entityId) {
        return entityData.getComponent(entityId, ObjectComponent.class) != null;
    }

    @Override
    public void cancelCallToArms(short playerId) {
        double now = gameTimer.getGameTime();
        for (EntityId banner : entityData.findEntities(new FieldFilter<>(Owner.class, "ownerId", playerId), CallToArms.class, Owner.class, Position.class)) {
            CallToArms callToArms = entityData.getComponent(banner, CallToArms.class);
            if (callToArms != null && callToArms.isUp() && now >= callToArms.waveTime) {
                entityData.setComponent(banner, new Slapped(now));
            }
        }
    }

    @Override
    public EntityId spawnChicken(short ownerId, Vector3f pos) {

        // Yeah, chicken & egg, two different objects
        // Current design is that the state machine handles the transformation then
        // I don't know could we make it anymore generic or easy
        EntityId entity = loadObject(OBJECT_EGG_ID, ownerId, pos, 0);

        // Add the chicken AI :)
        entityData.setComponent(entity, new ChickenAi(gameTimer.getGameTime(), ChickenState.HATCHING_START));

        return entity;
    }

    @Override
    public EntityId spawnFreerangeChicken(short ownerId, Vector3f pos, double gameTime) {
        EntityId entity = spawnChicken(ownerId, pos);

        entityData.setComponent(entity, new Decay(gameTime, OBJECT_TIME_TO_LIVE));

        return entity;
    }

    @Override
    public void transformToChicken(EntityId entityId) {
        Owner owner = entityData.getComponent(entityId, Owner.class);
        Position position = entityData.getComponent(entityId, Position.class);
        loadObject(entityId, OBJECT_CHICKEN_ID, owner.ownerId, position.position, position.rotation, null, null, null, null, null);
    }

    @Override
    public IChickenController createChickenController(EntityId entityId) {
        ChickenAi chickenAi = entityData.getComponent(entityId, ChickenAi.class);
        if (chickenAi == null) {
            throw new RuntimeException("Entity " + entityId + " doesn't represent a chicken!");
        }
        IChickenController chickenController = chickenControllersByEntityId.computeIfAbsent(entityId, (id) -> {
            return new WeakReference<>(createChickenControllerInternal(id));
        }).get();

        if (chickenController == null) {
            chickenController = createChickenControllerInternal(entityId);
            chickenControllersByEntityId.put(entityId, new WeakReference<>(chickenController));
        }

        return chickenController;
    }

    private IChickenController createChickenControllerInternal(EntityId id) {
        return new ChickenController(id, entityData, kwdFile.getObject(OBJECT_EGG_ID), kwdFile.getObject(OBJECT_CHICKEN_ID), gameController.getNavigationService(), gameTimer, this, gameController.getGameWorldController().getMapController(),
                gameController.getEntityLookupService());
    }

    private static AbstractRoomController.ObjectType getObjectType(GameObject obj) {
        if (obj.getFlags().contains(GameObject.ObjectFlag.OBJECT_TYPE_GOLD)) {
            return AbstractRoomController.ObjectType.GOLD;
        }
        if (obj.getFlags().contains(GameObject.ObjectFlag.OBJECT_TYPE_SPELL_BOOK)) {
            return AbstractRoomController.ObjectType.SPELL_BOOK;
        }
        if (obj.getFlags().contains(GameObject.ObjectFlag.OBJECT_TYPE_SPECIAL)) {
            return AbstractRoomController.ObjectType.SPECIAL;
        }
        if (obj.getFlags().contains(GameObject.ObjectFlag.OBJECT_TYPE_FOOD)) {
            return AbstractRoomController.ObjectType.FOOD;
        }
        if (obj.getFlags().contains(GameObject.ObjectFlag.OBJECT_TYPE_CRATE)) {
            return AbstractRoomController.ObjectType.CRATE;
        }

        return null;
    }

}
