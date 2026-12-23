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

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperDefeatFixtures;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;

/**
 * The synthetic level of the {@link WorldHarness} for the tests outside of
 * this package: everything a whole game needs to start on it (the
 * {@code GameLoopManager} and the states on top of it), without the game files.
 */
public final class WorldLevels {

    /** The imp, the worker of the level */
    public static final short IMP = 1;

    /** A fighting creature of the level */
    public static final short FIGHTER = 22;

    private WorldLevels() {
    }

    /**
     * A new 9x9 level with two keepers that can build treasuries, an imp, a
     * fighting creature and the gold
     *
     * @return the level
     */
    public static IKwdFile level() {
        return level(KeeperDefeatFixtures.level());
    }

    /**
     * A new level like {@link #level()}, with the given level settings
     *
     * @param gameLevel the level settings (name, flags, ticks per second...)
     * @return the level
     */
    public static IKwdFile level(GameLevel gameLevel) {
        IKwdFile kwd = harness().kwd;
        return (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> {
            if (method.getName().equals("getGameLevel")) {
                return gameLevel;
            }
            if (method.getName().equals("equals") && args != null && args.length == 1) {
                return proxy == args[0];
            }
            if (method.getName().equals("hashCode") && (args == null || args.length == 0)) {
                return System.identityHashCode(proxy);
            }
            try {
                method.setAccessible(true);
                return method.invoke(kwd, args);
            } catch (InvocationTargetException ex) {
                throw ex.getCause();
            }
        });
    }

    static WorldHarness harness() {
        WorldHarness w = new WorldHarness();
        w.addCreature(FIGHTER);
        w.availabilities.add(WorldFixtures.availability(0, Variable.Availability.AvailabilityType.ROOM, WorldHarness.TREASURY_ROOM,
                Variable.Availability.AvailabilityValue.AVAILABLE));
        w.settings.put(MiscType.MAXIMUM_MANA_THRESHOLD, VariableFixtures.miscVariable(MiscType.MAXIMUM_MANA_THRESHOLD, 1000));

        // The dungeon heart plug the heart construction animation uses
        GameObject plug = GameObjectFixtures.gameObject((short) FiveByFiveRotatedController.OBJECT_PLUG_ID, new ArtResource());
        w.objects.put((int) FiveByFiveRotatedController.OBJECT_PLUG_ID, plug);
        return w;
    }
}
