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
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.controls.Label;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.ListResourceBundle;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.gui.nifty.CreaturePortraitScrollControl;
import toniarts.openkeeper.gui.nifty.WorkerAmountControl;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The HUD is taken down when the level ends, but the level still runs and its
 * speeches still show their texts
 */
public class PlayerScreenControllerTest {

    @Test
    public void levelTextsStayAfterTheHudIsTakenDown() {
        Nifty nifty = nifty();
        nifty.addResourceBundle("level", new ListResourceBundle() {
            @Override
            protected Object[][] getContents() {
                return new Object[][]{{"7", "Sweet victory is yours"}};
            }
        });

        new PlayerScreenController(null, nifty).cleanup();

        assertEquals("Sweet victory is yours", nifty.specialValuesReplace("${level.7}"));
    }

    /**
     * The creature cards come in the order of the creatures the card manager
     * holds
     */
    @Test
    public void creaturesThatAreThereFromTheStartAreHeldInTheOrderTheyArrived() throws Exception {
        DefaultEntityData entityData = new DefaultEntityData();
        List<EntityId> creatures = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            EntityId entity = entityData.createEntity();
            if (i % 15 == 0) {
                entityData.setComponents(entity, new CreatureComponent(), new Health(), new Owner(Player.KEEPER1_ID, Player.KEEPER1_ID));
                creatures.add(entity);
            }
        }
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getImp", "getCreature" -> CreatureSleepFixtures.worker();
                    default -> null;
                });

        // The creatures are counted right away, the counts go to the worker labels
        WorkerAmountControl workers = new WorkerAmountControl();
        for (String name : new String[]{"total", "idle", "busy", "fight"}) {
            Field label = WorkerAmountControl.class.getDeclaredField(name);
            label.setAccessible(true);
            label.set(workers, stub(Label.class));
        }

        Class<?> managerClass = Class.forName(PlayerScreenController.class.getName() + "$CreatureCardManager");
        Constructor<?> constructor = managerClass.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        Object manager = constructor.newInstance(new PlayerScreenController(null, nifty()), kwdFile, (EntityData) entityData,
                null, new CreaturePortraitScrollControl(), workers, null, Player.KEEPER1_ID);

        Field field = managerClass.getDeclaredField("creatureEntities");
        field.setAccessible(true);
        assertEquals(creatures, List.copyOf(((Map<?, ?>) field.get(manager)).keySet()));
    }

    private static Nifty nifty() {
        return new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class), new AccurateTimeProvider());
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Class<?> returnType = method.getReturnType();
            if (returnType == boolean.class) {
                return false;
            }
            if (returnType == int.class) {
                return 0;
            }
            return null;
        });
    }
}
