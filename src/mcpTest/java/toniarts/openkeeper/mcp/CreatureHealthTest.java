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
package toniarts.openkeeper.mcp;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import static org.junit.jupiter.api.Assertions.*;

/**
 * level_creatures lists a creature that has died with a number as health. The game removes its Health
 * (and CreatureAi) component when it dies and leaves a Death component, so the field was null.
 */
class CreatureHealthTest {

    private final EntityData data = new DefaultEntityData();

    private WorldSource world() {
        InvocationHandler handler = (proxy, method, args) -> switch (method.getName()) {
            case "entityData" ->
                data;
            case "level" ->
                Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class}, (p, m, a) -> null);
            case "read" ->
                ((Supplier<?>) args[0]).get();
            default ->
                method.isDefault() ? InvocationHandler.invokeDefault(proxy, method, args) : null;
        };
        return (WorldSource) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{WorldSource.class}, handler);
    }

    private EntityId creature(boolean dead) {
        EntityId id = data.createEntity();
        CreatureComponent component = new CreatureComponent();
        component.creatureId = 1;
        data.setComponents(id, component, new Owner((short) 3, (short) 3));
        if (dead) {
            data.setComponent(id, new Death(1.0));
        } else {
            data.setComponent(id, new Health(40, 100));
        }
        return id;
    }

    @Test
    void aLivingCreatureHasItsHealth() {
        Map<String, Object> info = LevelReadTools.creatureInfo(world(), creature(false));
        assertEquals(40, info.get("health"));
        assertEquals(100, info.get("maxHealth"));
    }

    @Test
    void aDeadCreatureHasHealthZeroNotNull() {
        Map<String, Object> info = LevelReadTools.creatureInfo(world(), creature(true));
        assertEquals(0, info.get("health"), info.toString());
    }
}
