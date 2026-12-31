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

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import de.lessvoid.nifty.controls.Label;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.gui.nifty.CreaturePortraitScrollControl;
import toniarts.openkeeper.gui.nifty.WorkerAmountControl;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The creature tab counts every creature of the keeper, also the ones that do
 * not change
 */
class CreatureTabCountTest {

    private static final short PLAYER = 3;
    private static final short IMP_ID = 1;

    private final EntityData entityData = new DefaultEntityData();
    private final Map<String, String> labels = new HashMap<>();

    @Test
    void impsThatStandStillWhenTheHudStartsAreCounted() throws Exception {
        addIdleImp();
        Object manager = createManager();

        update(manager);

        assertEquals("1", labels.get("total"));
        assertEquals("1", labels.get("idle"));
    }

    @Test
    void anImpThatArrivesAndStandsStillIsCounted() throws Exception {
        Object manager = createManager();
        addIdleImp();

        update(manager);
        update(manager);

        assertEquals("1", labels.get("total"));
        assertEquals("1", labels.get("idle"));
    }

    private void addIdleImp() {
        EntityId imp = entityData.createEntity();
        CreatureComponent creature = new CreatureComponent();
        creature.creatureId = IMP_ID;
        entityData.setComponents(imp, new Owner(PLAYER, PLAYER), creature, new Health(), new Position(),
                new CreatureAi(0, CreatureState.IDLE, IMP_ID));
    }

    /**
     * The HUD's creature card manager, with a worker counter that only records
     * the numbers
     */
    private Object createManager() throws Exception {
        Creature imp = new Creature();
        set(Creature.class, imp, "creatureId", IMP_ID);
        set(Creature.class, imp, "flags", EnumSet.noneOf(Creature.CreatureFlag.class));
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getImp", "getCreature" -> imp;
                    default -> throw new UnsupportedOperationException(method.getName());
                });

        WorkerAmountControl workers = new WorkerAmountControl();
        for (String name : new String[]{"total", "idle", "busy", "fight"}) {
            Label label = (Label) Proxy.newProxyInstance(Label.class.getClassLoader(), new Class<?>[]{Label.class},
                    (proxy, method, args) -> {
                        if (method.getName().equals("setText")) {
                            labels.put(name, (String) args[0]);
                        }
                        return null;
                    });
            set(WorkerAmountControl.class, workers, name, label);
        }

        Class<?> type = Class.forName(PlayerScreenController.class.getName() + "$CreatureCardManager");
        Constructor<?> constructor = type.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        return constructor.newInstance(new PlayerScreenController(null, null), kwdFile, entityData, null,
                new CreaturePortraitScrollControl(), workers, null, PLAYER);
    }

    private static void update(Object manager) throws Exception {
        Method update = manager.getClass().getDeclaredMethod("update", float.class);
        update.setAccessible(true);
        update.invoke(manager, 0f);
    }

    private static void set(Class<?> type, Object target, String fieldName, Object value) throws Exception {
        Field field = type.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
