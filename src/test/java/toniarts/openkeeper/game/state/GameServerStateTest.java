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
package toniarts.openkeeper.game.state;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.session.GameSessionServerService;
import toniarts.openkeeper.game.state.session.GameSessionServiceListener;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * The server end of a game that fails to load
 */
class GameServerStateTest {

    @Test
    void testFailedLoadDoesNotLeaveTheStartWaiting() {
        GameSessionServiceListener[] listener = new GameSessionServiceListener[1];
        GameSessionServerService gameService = (GameSessionServerService) Proxy.newProxyInstance(GameSessionServerService.class.getClassLoader(),
                new Class<?>[]{GameSessionServerService.class}, (proxy, method, args) -> {
                    if (method.getName().equals("addGameSessionServiceListener")) {
                        listener[0] = (GameSessionServiceListener) args[0];
                    }
                    return null;
                });

        // A level that has nothing in it, building the game on it fails
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> {
                    throw new IllegalStateException("Broken level");
                });

        GameServerState state = new GameServerState(level, List.of(new Keeper(false, (short) 3)), false, gameService, null);

        // The loader thread catches the failure, so the start doesn't wait for a game that never comes
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> listener[0].onStartGame());
        assertFalse(state.isGameLoaded());
    }
}
