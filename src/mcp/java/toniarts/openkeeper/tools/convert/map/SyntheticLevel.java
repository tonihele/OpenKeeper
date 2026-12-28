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

/**
 * The level data of the MCP world that the {@link WorldFixtures} leave out: names and jobs of the creature types.
 * Lives in the data classes' own package because their setters are {@code protected} (parser-only).
 */
public final class SyntheticLevel {

    /** The experience points from level 1 to 2, the game scales them up for the higher levels */
    public static final int EXPERIENCE_FOR_NEXT_LEVEL = 1000;

    private SyntheticLevel() {
    }

    /**
     * A creature type of the synthetic level
     *
     * @param creatureId the id
     * @param name the name the tools show
     * @param worker an imp-like worker
     * @param lairObjectId the bed it makes in a lair, 0 for none
     * @param happyJobs the jobs it looks for when it is idle
     * @return the creature
     */
    public static Creature creature(short creatureId, String name, boolean worker, short lairObjectId, Creature.JobType... happyJobs) {
        Creature creature = worker
                ? WorldFixtures.creature(creatureId, Creature.CreatureFlag.IS_WORKER, Creature.CreatureFlag.CAN_BE_PICKED_UP, Creature.CreatureFlag.CAN_BE_SLAPPED)
                : WorldFixtures.creature(creatureId, Creature.CreatureFlag.CAN_BE_PICKED_UP, Creature.CreatureFlag.CAN_BE_SLAPPED);
        creature.setName(name);
        // Without it the creatures level up to the top on their first tick
        creature.getAttributes().setExpForNextLevel(EXPERIENCE_FOR_NEXT_LEVEL);
        creature.setLairObjectId(lairObjectId);
        Creature.JobPreference[] jobs = new Creature.JobPreference[happyJobs.length];
        for (int i = 0; i < happyJobs.length; i++) {
            Creature.JobPreference job = new Creature.JobPreference();
            job.setJobType(happyJobs[i]);
            job.setChance((short) 100);
            jobs[i] = job;
        }
        creature.setHappyJobs(jobs);
        return creature;
    }

    /**
     * Names a terrain, the tools show the name
     *
     * @param terrain the terrain
     * @param name the name
     */
    public static void name(Terrain terrain, String name) {
        terrain.setName(name);
    }
}
