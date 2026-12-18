/*
 * Copyright (C) 2014-2016 OpenKeeper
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
package toniarts.openkeeper.game.trigger.creature;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.event.EventBus;
import com.simsilica.event.EventListener;
import java.util.HashMap;
import java.util.Map;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.event.CreatureAnger;
import toniarts.openkeeper.game.event.CreatureScriptEvent;
import toniarts.openkeeper.game.event.ServerEvents;
import toniarts.openkeeper.game.logic.CreatureMoodSystem;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Trigger;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.game.trigger.AbstractThingTriggerControl;
import toniarts.openkeeper.game.trigger.AbstractThingTriggerLogicController;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric.TargetType;

/**
 * A state for handling creature triggers
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class CreatureTriggerLogicController extends AbstractThingTriggerLogicController<ICreatureController> {

    private final EventListener<CreatureScriptEvent> scriptListener = (type, event) -> onScriptEvent(event);
    private final EventListener<CreatureAnger> angerListener = (type, event) -> onAngerIncreased(event);
    private final IKwdFile levelData;
    private final EntityData entityData;
    private final ICreaturesController creaturesController;

    public CreatureTriggerLogicController(final IGameController gameController, final ILevelInfo levelInfo, final IGameTimer gameTimer, final IMapController mapController,
            final ICreaturesController creaturesController, final PlayerService playerService, final EntityData entityData) {
        super(initTriggers(levelInfo.getLevelData(), gameController, levelInfo, gameTimer, mapController,
                creaturesController, playerService),
                entityData.getEntities(CreatureComponent.class, Trigger.class),
                creaturesController);
        this.levelData = levelInfo.getLevelData();
        this.entityData = entityData;
        this.creaturesController = creaturesController;
        EventBus.addListener(ServerEvents.CREATURE_ANGER_INCREASED, angerListener);
        EventBus.addListener(ServerEvents.CREATURE_SCRIPT_EVENT, scriptListener);
    }

    @Override
    public void stop() {
        EventBus.removeListener(ServerEvents.CREATURE_ANGER_INCREASED, angerListener);
        EventBus.removeListener(ServerEvents.CREATURE_SCRIPT_EVENT, scriptListener);
        super.stop();
    }

    private void onAngerIncreased(CreatureAnger event) {
        if (event.data() != entityData) {
            return;
        }
        CreatureComponent component = entityData.getComponent(event.entityId(), CreatureComponent.class);
        if (component == null) {
            return;
        }
        Creature creature = levelData.getCreature(component.creatureId);
        if (creature == null || CreatureMoodSystem.isEmotionless(creature)) {
            return;
        }
        int threshold = CreatureMood.toRuntimeThreshold(creature.getAttributes().getUnhappyThreshold());
        if (event.previous().getState(threshold) != 2 && event.updated().getState(threshold) == 2) {
            dispatch(event.entityId(), TargetType.CREATURE_ANGRY);
        }
    }

    private void onScriptEvent(CreatureScriptEvent event) {
        if (event.data() == entityData && entityData.getComponent(event.entityId(), CreatureComponent.class) != null) {
            dispatch(event.entityId(), event.type());
        }
    }

    private void dispatch(EntityId entityId, TargetType type) {
        Trigger binding = entityData.getComponent(entityId, Trigger.class);
        if (binding == null) {
            return;
        }
        CreatureTriggerControl control = (CreatureTriggerControl) getTriggerControl(binding.triggerId);
        if (control != null) {
            control.onEvent(type, creaturesController.createController(entityId));
        }
    }

    private static Map<Integer, AbstractThingTriggerControl<ICreatureController>> initTriggers(IKwdFile kwdFile, final IGameController gameController, final ILevelInfo levelInfo, final IGameTimer gameTimer, final IMapController mapController,
            final ICreaturesController creaturesController, final PlayerService playerService) {
        Map<Integer, AbstractThingTriggerControl<ICreatureController>> creatureTriggers = new HashMap<>();
        for (Thing.GoodCreature creature : kwdFile.getThings(Thing.GoodCreature.class)) {
            if (creature.getTriggerId() != 0) {
                creatureTriggers.put(creature.getTriggerId(), new CreatureTriggerControl(gameController, levelInfo, gameTimer, mapController,
                        creaturesController, creature.getTriggerId(), Player.GOOD_PLAYER_ID, playerService, false));
            }
        }
        for (Thing.KeeperCreature creature : kwdFile.getThings(Thing.KeeperCreature.class)) {
            if (creature.getTriggerId() != 0) {
                creatureTriggers.put(creature.getTriggerId(), new CreatureTriggerControl(gameController, levelInfo, gameTimer, mapController,
                        creaturesController, creature.getTriggerId(), creature.getPlayerId(), playerService, false));
            }
        }
        for (Thing.NeutralCreature creature : kwdFile.getThings(Thing.NeutralCreature.class)) {
            if (creature.getTriggerId() != 0) {
                creatureTriggers.put(creature.getTriggerId(), new CreatureTriggerControl(gameController, levelInfo, gameTimer, mapController,
                        creaturesController, creature.getTriggerId(), Player.NEUTRAL_PLAYER_ID, playerService, false));
            }
        }
        for (Thing.HeroParty heroParty : kwdFile.getThings(Thing.HeroParty.class)) {
            for (Thing.GoodCreature creature : heroParty.getHeroPartyMembers()) {
                if (creature.getTriggerId() != 0) {
                    creatureTriggers.put(creature.getTriggerId(), new CreatureTriggerControl(gameController, levelInfo, gameTimer, mapController,
                            creaturesController, creature.getTriggerId(), Player.GOOD_PLAYER_ID, playerService, true));
                }
            }
        }
        return creatureTriggers;
    }

}
