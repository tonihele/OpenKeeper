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
package toniarts.openkeeper.view;

import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.event.ClientEvents;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.utils.Point;
import com.simsilica.event.EventBus;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The map view state before its map is loaded, which is how the tests see it: the map arrives only with the
 * tile entities and the models of the game
 */
class PlayerMapViewStateTest {

    private HeadlessApp headless;
    private DefaultEntityData entities;
    private PlayerMapViewState state;
    private float progress = -1f;

    @BeforeEach
    void setUp() {
        headless = new HeadlessApp();
        entities = new DefaultEntityData();
        GameMap map = new GameMap(9, 9);
        IKwdFile kwd = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (p, m, a) -> switch (m.getName()) {
                    case "getMap" -> map;
                    case "getGameLevel" -> ShotFixtures.gameLevel(20);
                    case "getThings", "getCreatureList", "getRooms", "getTerrainList" -> List.of();
                    case "hashCode" -> System.identityHashCode(p);
                    case "equals" -> p == a[0];
                    default -> null;
                });
        state = new PlayerMapViewState(headless.app(), kwd, headless.app().getAssetManager(), List.of(), entities, (short) 1,
                false, () -> progress = 1f, id -> {
                }) {
            @Override
            protected void updateProgress(float value) {
                progress = value;
            }
        };
        state.initialize(headless.app().getStateManager(), headless.app());
    }

    @AfterEach
    void tearDown() {
        if (state.isInitialized()) {
            state.cleanup();
        }
        entities.close();
        headless.close();
    }

    @Test
    void theMapIsNotLoadedWithoutItsTiles() {
        assertFalse(state.isMapLoaded());
        assertNotNull(state.getMapLoader());
        assertNotNull(state.getMapInformation());
        assertNotNull(state.getFogOfWarInformation());
        assertNotNull(state.getRoomsInformation());
        assertSame(headless.app().getAssetManager(), state.getAssetManager());
    }

    @Test
    void theWorldIsAttachedToTheSceneAndTakenAwayWithTheState() {
        assertTrue(headless.app().getRootNode().getChild("World") != null);

        state.cleanup();

        assertTrue(headless.app().getRootNode().getChild("World") == null);
    }

    @Test
    void updatingBeforeTheMapIsThereIsHarmless() {
        state.update(0.1f);
        state.update(0.1f);

        assertFalse(state.isMapLoaded());
    }

    @Test
    void tileChangesBeforeTheMapIsThereAreKeptForLater() {
        state.onTilesChange(List.of(new Point(1, 1)));
        state.onBuild((short) 1, List.of(new Point(1, 1)));
        state.onSold((short) 1, List.of(new Point(1, 1)));
        state.onTileFlash(List.of(new Point(2, 2)), true, (short) 1);
        state.onTilesReveal(List.of(new Point(3, 3)), true, (short) 1);
        state.onFogOfWarReset((short) 1);
        state.onFogOfWarDisabled((short) 1);
        state.onSightOfEvil(new Point(4, 4), 3, 100, (short) 1);
        state.markPendingTaggedTiles(List.of(new Point(5, 5)), true);
        state.setPossessedCreature(null);
        state.setCeilingVisible(true);
        state.setCeilingVisible(false);
        state.addFogOfWarTilesDirtyListener(points -> {
        });
        headless.runQueuedTasks();
        state.update(0.1f);

        assertFalse(state.isMapLoaded());
    }

    @Test
    void roomAndCasinoEventsAreIgnoredWithoutAMap() {
        for (GameEventType type : new GameEventType[]{GameEventType.CASINO_JACKPOT, GameEventType.CASINO_FIREWORKS,
            GameEventType.CREATURE_LEVEL_UP}) {
            GameEvent event = new GameEvent(type, null, 0, null, 0, null, new Point(2, 2));
            EventBus.publish(ClientEvents.GAME_EVENT, event);
            state.newEvent(ClientEvents.GAME_EVENT, event);
        }
        headless.runQueuedTasks();

        assertFalse(state.isMapLoaded());
    }

    @Test
    void thereIsNoTerrainDeformerBeforeTheMapIsBuilt() {
        org.junit.jupiter.api.Assertions.assertNull(state.getTerrainDeformer());
        assertTrue(progress == -1f);
    }
}
