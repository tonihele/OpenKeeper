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

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.RemotePossession;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;

/** A remote possession has no client: only the player's own possession is told to the clients */
class PossessedSystemRemoteTest {

    private final EntityData entityData = new DefaultEntityData();
    private final List<String> calls = new ArrayList<>();

    private <T> T fake(Class<T> type, java.util.function.BiFunction<String, Object[], Object> answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> answer.apply(method.getName(), args)));
    }

    private EntityId possessed(boolean remote) {
        EntityId id = entityData.createEntity();
        entityData.setComponents(id, new Owner((short) 3, (short) 3), new Possessed(0, 0));
        if (remote) {
            entityData.setComponent(id, new RemotePossession());
        }
        return id;
    }

    @Test
    void onlyThePlayersPossessionIsAnnounced() {
        EntityId players = possessed(false);
        possessed(true);
        IGameController game = fake(IGameController.class, (name, args) -> {
            if (name.equals("setPossession")) {
                calls.add("client " + args[0]);
            }
            return null;
        });
        ICreaturesController creatures = fake(ICreaturesController.class, (name, args) -> null);

        new PossessedSystem(List.of(), entityData, game, creatures);

        assertEquals(List.of("client " + players), calls);
    }
}
