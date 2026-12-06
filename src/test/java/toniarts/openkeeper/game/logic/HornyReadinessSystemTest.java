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

import com.jme3.export.binary.BinaryExporter;
import com.jme3.export.binary.BinaryImporter;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.player.PlayerSpellControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.KeeperSpellFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.*;

class HornyReadinessSystemTest {

    private final KeeperSpell spell = KeeperSpellFixtures.keeperSpell((short) 5, 100000, 0, (short) 46, 0);
    private final IKwdFile level = proxy(IKwdFile.class, (method, args) -> {
        if (method.equals("getKeeperSpellById")) {
            assertEquals(5, args[0]);
            return spell;
        }
        return null;
    });
    private final DefaultEntityData entityData = new DefaultEntityData();
    private final List<Delivery> deliveries = new ArrayList<>();
    private final ServerGameEventService events = new ServerGameEventService(entityData,
            proxy(PlayerService.class, (method, args) -> {
                if (method.equals("sendEvent")) {
                    deliveries.add(new Delivery(new GameEvent((GameEventType) args[0],
                            (GameEvent.ThingFlag) args[1], (int) args[2], (GameEvent.ThingFlag) args[3],
                            (int) args[4], (EntityId) args[5], (Point) args[6]), (Short) args[7]));
                }
                return null;
            }));

    @AfterEach
    void close() {
        entityData.close();
    }

    @Test
    void exactManaCostAnnouncesOnceWithoutChargingManaOrUsingIncomeForecast() {
        Keeper keeper = keeper((short) 3);
        PlayerSpellControl spells = spells(keeper);
        spells.setTypeAvailable(spell, true, true);
        HornyReadinessSystem system = system(player(keeper, spells));
        keeper.setMana(99999);
        keeper.setManaGain(500);
        system.processTick(0.25f);
        assertTrue(deliveries.isEmpty());
        assertFalse(keeper.isHornyReadyAnnounced());

        keeper.setMana(100000);
        keeper.setManaLoose(500);
        keeper.setManaGain(0);
        system.processTick(0.25f);
        system.processTick(0.25f);
        assertEquals(100000, keeper.getMana());
        assertTrue(keeper.isHornyReadyAnnounced());
        assertEquals(1, deliveries.size());
        Delivery delivery = deliveries.getFirst();
        assertEquals(Short.valueOf((short) 3), delivery.recipient());
        assertEquals(GameEventType.HORNY_READY, delivery.event().type);
        assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_HORNY, 1, null)),
                GameEventSounds.getSounds(delivery.event(), level));
    }

    @Test
    void waitsForTheSpellToBecomeDiscoveredAndAvailable() {
        Keeper keeper = keeper((short) 3);
        keeper.setMana(100000);
        PlayerSpellControl spells = spells(keeper);
        HornyReadinessSystem system = system(player(keeper, spells));
        system.processTick(0.25f);
        spells.setTypeAvailable(spell, true, false);
        system.processTick(0.25f);
        assertTrue(deliveries.isEmpty());
        spells.setSpellDiscovered(spell, true);
        system.processTick(0.25f);
        assertEquals(1, deliveries.size());
    }

    @Test
    void droppingManaAndLosingOrUpgradingTheSpellDoesNotRearmTheAnnouncement() {
        Keeper keeper = keeper((short) 3);
        keeper.setMana(100000);
        PlayerSpellControl spells = spells(keeper);
        spells.setTypeAvailable(spell, true, true);
        HornyReadinessSystem system = system(player(keeper, spells));
        system.processTick(0.25f);
        keeper.setMana(0);
        spells.setTypeAvailable(spell, false, false);
        system.processTick(0.25f);
        keeper.setMana(200000);
        spells.setTypeAvailable(spell, true, true);
        spells.onResearchResultsAdded(spell);
        system.processTick(0.25f);
        system(player(keeper, spells)).processTick(0.25f);
        assertEquals(1, deliveries.size());
    }

    @Test
    void eachHumanKeeperGetsOnlyTheirOwnAnnouncement() {
        Keeper first = keeper((short) 3);
        Keeper second = keeper((short) 4);
        first.setMana(100000);
        second.setMana(99999);
        PlayerSpellControl firstSpells = spells(first);
        PlayerSpellControl secondSpells = spells(second);
        firstSpells.setTypeAvailable(spell, true, true);
        secondSpells.setTypeAvailable(spell, true, true);
        HornyReadinessSystem system = system(player(first, firstSpells), player(second, secondSpells));
        system.processTick(0.25f);
        assertEquals(List.of((short) 3), deliveries.stream().map(Delivery::recipient).toList());
        assertFalse(second.isHornyReadyAnnounced());
        second.setMana(100000);
        system.processTick(0.25f);
        assertEquals(List.of((short) 3, (short) 4), deliveries.stream().map(Delivery::recipient).toList());
    }

    @Test
    void aiAndDestroyedKeepersStaySilent() {
        Keeper ai = new Keeper(true, (short) 3);
        Keeper destroyed = keeper((short) 4);
        destroyed.setDestroyed((short) 3);
        PlayerSpellControl aiSpells = spells(ai);
        PlayerSpellControl destroyedSpells = spells(destroyed);
        aiSpells.setTypeAvailable(spell, true, true);
        destroyedSpells.setTypeAvailable(spell, true, true);
        ai.setMana(100000);
        destroyed.setMana(100000);
        system(player(ai, aiSpells), player(destroyed, destroyedSpells)).processTick(0.25f);
        assertTrue(deliveries.isEmpty());
        assertFalse(ai.isHornyReadyAnnounced());
        assertFalse(destroyed.isHornyReadyAnnounced());
    }

    @Test
    void endedGameDoesNotAnnounceReadiness() {
        Keeper keeper = keeper((short) 3);
        keeper.setMana(100000);
        PlayerSpellControl spells = spells(keeper);
        spells.setTypeAvailable(spell, true, true);
        keeper.claimResult();
        system(player(keeper, spells)).processTick(0.25f);
        assertTrue(deliveries.isEmpty());
        assertFalse(keeper.isHornyReadyAnnounced());
    }

    @Test
    void missingSpellDefinitionStaysSilent() {
        new HornyReadinessSystem(proxy(IKwdFile.class, (method, args) -> null),
                List.of(player(keeper((short) 3), null)), events).processTick(0.25f);
        assertTrue(deliveries.isEmpty());
    }

    @Test
    void savedAnnouncementDoesNotReplayAfterLoading() throws IOException {
        Keeper original = keeper((short) 3);
        original.setMana(100000);
        PlayerSpellControl spells = spells(original);
        spells.setTypeAvailable(spell, true, true);
        system(player(original, spells)).processTick(0.25f);

        Keeper loaded = reload(original);
        assertTrue(loaded.isHornyReadyAnnounced());
        system(player(loaded, spells(loaded))).processTick(0.25f);
        assertEquals(1, deliveries.size());
    }

    @Test
    void savedKeeperWithoutAnAnnouncementCanStillBecomeReady() throws IOException {
        Keeper original = keeper((short) 3);
        original.setMana(99999);
        PlayerSpellControl spells = spells(original);
        spells.setTypeAvailable(spell, true, true);
        system(player(original, spells)).processTick(0.25f);

        Keeper loaded = reload(original);
        assertFalse(loaded.isHornyReadyAnnounced());
        loaded.setMana(100000);
        system(player(loaded, spells(loaded))).processTick(0.25f);
        assertEquals(1, deliveries.size());
    }

    private static Keeper reload(Keeper keeper) throws IOException {
        ByteArrayOutputStream saved = new ByteArrayOutputStream();
        BinaryExporter.getInstance().save(keeper, saved);
        return (Keeper) BinaryImporter.getInstance().load(new ByteArrayInputStream(saved.toByteArray()));
    }

    private static Keeper keeper(short id) {
        return new Keeper(false, id);
    }

    private PlayerSpellControl spells(Keeper keeper) {
        return new PlayerSpellControl(keeper, List.of(spell));
    }

    private HornyReadinessSystem system(IPlayerController... players) {
        return new HornyReadinessSystem(level, List.of(players), events);
    }

    private static IPlayerController player(Keeper keeper, PlayerSpellControl spells) {
        return proxy(IPlayerController.class, (method, args) -> switch (method) {
            case "getKeeper" -> keeper;
            case "getSpellControl" -> spells;
            default -> null;
        });
    }

    private record Delivery(GameEvent event, Short recipient) {
    }

    private interface Call {
        Object invoke(String method, Object[] args);
    }

    private static <T> T proxy(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> call.invoke(method.getName(), args)));
    }
}
