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

import java.util.Collection;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;

/** Announces the first time a keeper can afford the available Summon Horny spell. */
public final class HornyReadinessSystem implements IGameLogicUpdatable {

    private static final short SUMMON_HORNY_SPELL_ID = 5;

    private final KeeperSpell summonHorny;
    private final Collection<IPlayerController> players;
    private final GameEventService events;

    public HornyReadinessSystem(IKwdFile level, Collection<IPlayerController> players, GameEventService events) {
        summonHorny = level.getKeeperSpellById(SUMMON_HORNY_SPELL_ID);
        this.players = players;
        this.events = events;
    }

    @Override
    public void processTick(float tpf) {
        if (summonHorny == null) {
            return;
        }
        for (IPlayerController player : players) {
            Keeper keeper = player.getKeeper();
            if (keeper.isAi() || keeper.isDestroyed() || keeper.hasResult() || keeper.isHornyReadyAnnounced()
                    || keeper.getAvailableSpells().stream().noneMatch(spell ->
                            spell.getId() == SUMMON_HORNY_SPELL_ID && spell.isDiscovered())
                    || keeper.getMana() < summonHorny.getManaCost()) {
                continue;
            }
            // Readiness is announced once per game, including across saves and spell availability changes.
            keeper.setHornyReadyAnnounced(true);
            events.emitToPlayer(GameEventType.HORNY_READY, keeper.getId());
        }
    }

    @Override
    public void start() {
    }

    @Override
    public void stop() {
    }
}
