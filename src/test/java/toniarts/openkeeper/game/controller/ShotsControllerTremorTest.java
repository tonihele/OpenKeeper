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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Tremor;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.tools.convert.map.SpellShotFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShotsControllerTremorTest {

    private static final short TREMOR_SHOT_ID = 24;

    private final EntityData entityData = new DefaultEntityData();
    private final Shot tremorShot = SpellShotFixtures.shot(TREMOR_SHOT_ID, "Tremor", Shot.ProcessType.TREMOR, 10);
    private final List<GameEvent> sent = new ArrayList<>();
    private KeeperSpell spell = SoundFixtures.keeperSpell("CUSTOM_TREMOR_SPELL");

    @AfterEach
    void close() {
        entityData.close();
    }

    @Test
    void castingTremorStartsATremorForShotData1Seconds() {
        ShotsController shotsController = controller();

        // Shot data 1 is the duration in seconds, shot data 2 the radius in tiles
        shotsController.createShot(TREMOR_SHOT_ID, 5, 3, Player.KEEPER1_ID, new Vector3f(12.4f, 0, 7.6f), null, null);

        EntitySet tremors = entityData.getEntities(Tremor.class);
        assertEquals(1, tremors.size());
        Tremor tremor = tremors.iterator().next().get(Tremor.class);
        assertEquals(new Point(12, 8), tremor.centre);
        assertEquals(3, tremor.radius);
        assertEquals(100, tremor.startTime);
        assertEquals(105, tremor.endTime);
        tremors.release();
        assertEquals(1, sent.size());
        GameEvent event = sent.getFirst();
        assertEquals(GameEventType.TREMOR_STARTED, event.type);
        assertEquals(ThingFlag.KEEPER_SPELL, event.subjectKind);
        assertEquals(8, event.subjectId);
        assertEquals(List.of(new GameEventSounds.Sound("CUSTOM_TREMOR_SPELL", 0xFB, new Point(12, 8))),
                GameEventSounds.getSounds(event, kwdFile()));
    }

    @Test
    void eachCastStartsOneCueAtItsOwnCentre() {
        ShotsController controller = controller();
        controller.createShot(TREMOR_SHOT_ID, 5, 3, Player.KEEPER1_ID, new Vector3f(2, 0, 3), null, null);
        controller.createShot(TREMOR_SHOT_ID, 5, 3, Player.KEEPER1_ID, new Vector3f(6, 0, 7), null, null);
        assertEquals(2, sent.size());
        assertEquals(new Point(2, 3), sent.get(0).position);
        assertEquals(new Point(6, 7), sent.get(1).position);
    }

    @Test
    void missingSpellDefinitionDoesNotInventAFallbackCue() {
        spell = null;
        controller().createShot(TREMOR_SHOT_ID, 5, 3, Player.KEEPER1_ID, new Vector3f(2, 0, 3), null, null);
        assertEquals(1, sent.size());
        assertTrue(GameEventSounds.getSounds(sent.getFirst(), kwdFile()).isEmpty());
    }

    @Test
    void aShotRejectedBeforeProcessingDoesNotStartTheCue() {
        controller().createShot(TREMOR_SHOT_ID, 5, 3, Player.KEEPER1_ID, new Vector3f(2, 0, 3),
                null, entityData.createEntity());
        assertTrue(sent.isEmpty());
        assertTrue(entityData.findEntities(null, Tremor.class).isEmpty());
    }

    private ShotsController controller() {
        PlayerService players = (PlayerService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{PlayerService.class}, (proxy, method, args) -> {
                    if (method.getName().equals("sendEvent")) {
                        assertFalse(entityData.findEntities(null, Tremor.class).isEmpty(),
                                "The tremor must exist before its start cue is emitted");
                        assertNull(args[7], "The positional start cue is sent to everyone");
                        sent.add(new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                                (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]));
                    }
                    return null;
                });
        return new ShotsController(kwdFile(), entityData, null, () -> 100,
                null, null, null, null, null, new ServerGameEventService(entityData, players));
    }

    private IKwdFile kwdFile() {
        return (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getShotById") && (short) args[0] == TREMOR_SHOT_ID) {
                        return tremorShot;
                    }
                    if (method.getName().equals("getKeeperSpellById") && (int) args[0] == 8) {
                        return spell;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

}
