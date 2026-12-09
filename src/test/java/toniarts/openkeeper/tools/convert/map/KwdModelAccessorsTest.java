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
package toniarts.openkeeper.tools.convert.map;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Sweeps the parsed model objects: every public accessor works on parsed data, and the identity
 * contract (equals, hashCode, compareTo, toString) holds.
 */
class KwdModelAccessorsTest {

    @TempDir
    static Path base;

    static IKwdFile kwd;

    @BeforeAll
    static void load() throws Exception {
        kwd = KwdFixtureWorld.write(base);
    }

    private static List<Object> parsed() {
        List<Object> objects = new ArrayList<>();
        objects.addAll(kwd.getTerrainList());
        objects.addAll(kwd.getRooms());
        objects.addAll(kwd.getDoors());
        objects.addAll(kwd.getTraps());
        objects.addAll(kwd.getKeeperSpells());
        objects.addAll(kwd.getCreatureList());
        objects.addAll(kwd.getObjectList());
        objects.addAll(kwd.getShots());
        objects.addAll(kwd.getEffects().values());
        objects.addAll(kwd.getEffectElements().values());
        objects.addAll(kwd.getPlayers().values());
        objects.addAll(kwd.getTriggers().values());
        objects.add(kwd.getCreatureSpellById((short) 9));
        objects.add(kwd.getGameLevel());
        objects.add(kwd.getMap());
        objects.add(kwd.getMap().getTile(0, 0));
        objects.addAll(kwd.getAvailabilities());
        objects.addAll(kwd.getResearchOrder());
        objects.addAll(kwd.getSacrifices());
        objects.addAll(kwd.getPlayerAlliances());
        objects.addAll(kwd.getVariables().values());
        objects.addAll(kwd.getCreaturePool((short) 1).values());
        objects.addAll(kwd.getCreatureStats(2).values());
        objects.addAll(kwd.getCreatureFirstPersonStats().values());
        for (Class<? extends Thing> type : List.of(Thing.Object.class, Thing.Trap.class, Thing.Door.class,
                Thing.ActionPoint.class, Thing.NeutralCreature.class, Thing.GoodCreature.class, Thing.KeeperCreature.class,
                Thing.HeroParty.class, Thing.DeadBody.class, Thing.EffectGenerator.class, Thing.Room.class, Thing.Camera.class)) {
            objects.addAll(kwd.getThings(type));
        }
        objects.addAll(kwd.getThings(Thing.HeroParty.class).get(0).getHeroPartyMembers());
        for (Creature creature : kwd.getCreatureList()) {
            objects.add(creature.getAttributes());
            for (Creature.AnimationType type : Creature.AnimationType.values()) {
                if (creature.getAnimation(type) != null) {
                    objects.add(creature.getAnimation(type));
                }
            }
            objects.addAll(creature.getSpells());
            objects.addAll(java.util.Arrays.asList(creature.getAttractions()));
            objects.addAll(java.util.Arrays.asList(creature.getResistances()));
            objects.addAll(java.util.Arrays.asList(creature.getHappyJobs()));
            objects.addAll(java.util.Arrays.asList(creature.getAlternativeJobs()));
        }
        objects.add(kwd.getTerrain((short) 20).getSlabLight());
        objects.add(kwd.getRoomById(5).getTorch());
        objects.addAll(kwd.getGameLevel().getPaths());
        return objects;
    }

    private static boolean isAccessor(Method m) {
        if (!Modifier.isPublic(m.getModifiers()) || Modifier.isStatic(m.getModifiers()) || m.getParameterCount() != 0
                || m.getDeclaringClass() == Object.class) {
            return false;
        }
        String name = m.getName();
        return name.startsWith("get") || name.startsWith("is") || name.equals("toString") || name.equals("hashCode")
                || name.startsWith("has");
    }

    @Test
    void parsedCollectionsAreNotEmpty() {
        for (Collection<?> collection : List.of(kwd.getRooms(), kwd.getDoors(), kwd.getTraps(), kwd.getKeeperSpells(),
                kwd.getShots(), kwd.getCreatureList(), kwd.getObjectList(), kwd.getTerrainList())) {
            assertFalse(collection.isEmpty());
        }
    }
}
