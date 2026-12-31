/*
 * Copyright (C) 2026 OpenKeeper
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
package toniarts.openkeeper.game.state;

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.sound.MentorType;
import toniarts.openkeeper.tools.convert.map.Creature.AnimationType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The mentor's lines for a keeper who leaves the mouse alone (DKII.EXE
 * 0x407380)
 */
class IdleKeeperStateTest {

    private static final short PLAYER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final short MISTRESS_ID = 4;
    private static final short GOBLIN_ID = 7;

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final Vector2f pointer = new Vector2f(400, 300);
    private final List<MentorType> speech = new ArrayList<>();
    private boolean watchingTortureChamber;
    private int roomsShown;
    private final IdleKeeperState state = new IdleKeeperState(PLAYER_ID, entityData, () -> pointer,
            () -> watchingTortureChamber, speech::add, () -> roomsShown++);

    @BeforeEach
    void seeThePointer() {
        state.update(1);
    }

    @Test
    void aKeeperIsTeasedOnceUntilTheMouseMovesAgain() {
        idle(160);
        assertEquals(List.of(), speech);
        idle(1);
        assertEquals(List.of(MentorType.SILLY006), speech);
        idle(1000);
        assertEquals(List.of(MentorType.SILLY006), speech);

        pointer.x++;
        idle(161);
        assertEquals(List.of(MentorType.SILLY006), speech, "The second that saw the move doesn't count");
        idle(1);
        assertEquals(List.of(MentorType.SILLY006, MentorType.SILLY006), speech);
    }

    @Test
    void movingTheMouseStartsTheTimeAgain() {
        for (int i = 0; i < 10; i++) {
            idle(159);
            pointer.y++;
        }

        assertEquals(List.of(), speech);
    }

    @Test
    void theViewToursTheRoomsUntilTheMouseMoves() {
        idle(180);
        assertEquals(0, roomsShown);
        idle(1);
        assertEquals(1, roomsShown, "The first room comes at once");
        idle(15);
        assertEquals(1, roomsShown);
        idle(1);
        assertEquals(2, roomsShown);

        pointer.x++;
        idle(181);
        assertEquals(2, roomsShown, "The second that saw the move doesn't count");
        idle(1);
        assertEquals(3, roomsShown);
    }

    @Test
    void theTimeStandsStillWhileTheGameIsPaused() {
        assertTrue(state.isPauseable());
    }

    @Test
    void aKeeperWatchingMoreThanFourOfItsMistressesTorturedHearsAnotherLine() {
        watchingTortureChamber = true;
        addCreature(MISTRESS_ID, PLAYER_ID, AnimationType.TORTURED_WHEEL);
        addCreature(MISTRESS_ID, PLAYER_ID, AnimationType.TORTURED_WHEEL);
        addCreature(MISTRESS_ID, PLAYER_ID, AnimationType.TORTURED_CHAIR);
        addCreature(MISTRESS_ID, PLAYER_ID, AnimationType.TORTURED_CHAIR_SKELETON);
        EntityId whipping = addCreature(MISTRESS_ID, PLAYER_ID, AnimationType.SPECIAL_1);
        addCreature(MISTRESS_ID, ENEMY_ID, AnimationType.TORTURED_WHEEL);
        addCreature(GOBLIN_ID, PLAYER_ID, AnimationType.TORTURED_WHEEL);

        idle(161);
        assertEquals(List.of(MentorType.SILLY006), speech, "Only 4 count");

        entityData.setComponent(whipping, new CreatureViewState(MISTRESS_ID, 0, AnimationType.TORTURED_WHEEL));
        pointer.x++;
        idle(162);
        assertEquals(List.of(MentorType.SILLY006, MentorType.SILLY013), speech);

        watchingTortureChamber = false;
        pointer.x++;
        idle(162);
        assertEquals(MentorType.SILLY006, speech.getLast(), "The view is elsewhere");
    }

    private void idle(int seconds) {
        for (int i = 0; i < seconds; i++) {
            state.update(1);
        }
    }

    private EntityId addCreature(short creatureId, short ownerId, AnimationType animation) {
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new CreatureViewState(creatureId, 0, animation), new Owner(ownerId, ownerId));
        return creature;
    }

}
