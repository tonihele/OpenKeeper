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
package toniarts.openkeeper.tools.convert.map;

import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.MapController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.ClientEvents;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.sound.GameEventSoundPlayer;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static toniarts.openkeeper.tools.convert.map.Player.*;

class ManaVaultAnnouncementTest {
    private static final short VAULT = 31;
    private static final short CLAIMED = 32;
    private static final Point FIRST = new Point(0, 0);
    private static final Point SECOND = new Point(1, 0);

    private record Line(short keeper, int speech) {}
    private final List<Line> lines = new ArrayList<>();
    private final DefaultEntityData entities = new DefaultEntityData();

    @AfterEach
    void close() {
        entities.close();
    }

    @Test
    void neutralClaimAnnouncesOnlyOnCompletionAndRepairIsSilent() {
        var map = controller();
        map.applyClaimTile(FIRST, KEEPER1_ID, null);
        assertEquals(List.of(), lines);
        map.applyClaimTile(FIRST, KEEPER1_ID, null);
        assertEquals(List.of(new Line(KEEPER1_ID, 450)), lines);
        map.applyClaimTile(FIRST, KEEPER2_ID, null);
        map.applyClaimTile(FIRST, KEEPER1_ID, null);
        assertEquals(List.of(new Line(KEEPER1_ID, 450)), lines);
    }

    @Test
    void neutralizationWarnsOnlyTheFormerOwnerUntilSomeoneFinishesClaiming() {
        var map = controller();
        map.applyClaimTile(SECOND, KEEPER1_ID, null);
        assertEquals(List.of(), lines);
        map.applyClaimTile(SECOND, KEEPER1_ID, null);
        assertEquals(NEUTRAL_PLAYER_ID, map.getMapData().getTile(SECOND).getOwnerId());
        map.applyClaimTile(SECOND, KEEPER1_ID, null);
        assertEquals(List.of(new Line(KEEPER2_ID, 451)), lines);
        map.applyClaimTile(SECOND, KEEPER1_ID, null);
        assertEquals(List.of(new Line(KEEPER2_ID, 451), new Line(KEEPER1_ID, 450)), lines);
    }

    @Test
    void directTransferAnnouncesBothSidesAndUnchangedOwnershipIsSilent() {
        var map = controller();
        map.alterTerrain(FIRST, CLAIMED, KEEPER2_ID);
        map.alterTerrain(FIRST, CLAIMED, KEEPER2_ID);
        map.alterTerrain(FIRST, CLAIMED, KEEPER1_ID);

        assertEquals(List.of(new Line(KEEPER2_ID, 450), new Line(KEEPER2_ID, 451),
                new Line(KEEPER1_ID, 450)), lines);
    }

    @Test
    void consecutiveLossesRequestTheSameWarningOncePerVault() {
        var map = controller();
        map.alterTerrain(FIRST, CLAIMED, KEEPER2_ID);
        lines.clear();
        map.applyTerrainDamage(FIRST, 10);
        map.applyTerrainDamage(SECOND, 10);
        map.applyTerrainDamage(SECOND, 10);
        assertEquals(List.of(new Line(KEEPER2_ID, 451), new Line(KEEPER2_ID, 451)), lines);
    }

    private MapController controller() {
        var map = TerrainFixtures.map(new short[][]{{VAULT, CLAIMED}}, new short[][]{{NEUTRAL_PLAYER_ID, KEEPER2_ID}});
        var vault = TerrainFixtures.terrain(VAULT, TerrainFixtures.flags(), 0, 0, 10, CLAIMED);
        var claimed = TerrainFixtures.terrain(CLAIMED, TerrainFixtures.flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, CLAIMED);
        claimed.setDestroyedTypeTerrainId(VAULT);
        var data = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" -> map;
            case "getTerrain" -> (short) args[0] == CLAIMED ? claimed : vault;
            case "getGameLevel" -> CreatureSleepFixtures.level(1);
            case "getThings" -> List.of();
            default -> null;
        });
        Map<Short, Keeper> keepers = Map.of(
                KEEPER1_ID, new Keeper(false, KEEPER1_ID), KEEPER2_ID, new Keeper(false, KEEPER2_ID));
        var level = proxy(ILevelInfo.class, (name, args) -> name.equals("getPlayer") ? keepers.get((short) args[0]) : keepers);
        var events = proxy(GameEventService.class, (name, args) -> {
            if (name.equals("emitToPlayer")) {
                short recipient = (short) args[1];
                var player = new GameEventSoundPlayer(data, speech -> lines.add(new Line(recipient, speech)));
                player.newEvent(ClientEvents.GAME_EVENT, new GameEvent((GameEventType) args[0], null, 0, null, 0, null, null));
            }
            return null;
        });
        var controller = new MapController(data, null, Map.of(
                MiscType.CLAIM_TILE_HEALTH, CreatureSleepFixtures.variable(MiscType.CLAIM_TILE_HEALTH, 5),
                MiscType.ATTACK_TILE_HEALTH, CreatureSleepFixtures.variable(MiscType.ATTACK_TILE_HEALTH, 5),
                MiscType.REPAIR_TILE_HEALTH, CreatureSleepFixtures.variable(MiscType.REPAIR_TILE_HEALTH, 5)),
                null, entities, level, events);
        controller.setEntityPositionLookup(proxy(IEntityPositionLookup.class, (name, args) -> List.of()));
        return controller;
    }

    private interface Handler { Object handle(String name, Object[] args); }

    private static <T> T proxy(Class<T> type, Handler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.handle(method.getName(), args)));
    }
}
