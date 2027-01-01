/*
 * Copyright (C) 2014-2015 OpenKeeper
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
package toniarts.openkeeper.game.controller.creature;

import com.simsilica.es.EntityId;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Thing;

/**
 * Represents a party, a group of creatures. When the Leader is incapacitated, a
 * new Leader is chosen at random. Any triggers and actions which hung off the
 * old Leader are transferred to the new.
 *
 * @author ArchDemon
 */
public final class PartyController implements IPartyController {

    private static final AtomicLong PARTY_ID_GENERATOR = new AtomicLong(1);

    private long id;
    private final short partyId;
    private final int triggerId;
    private final String name;
    private final SequencedMap<Thing.GoodCreature, ICreatureController> members;
    private PartyType type;
    private ICreatureController leader;
    private boolean created = false;

    public PartyController(Thing.HeroParty heroParty) {
        partyId = heroParty.getId();
        name = heroParty.getName();
        triggerId = heroParty.getTriggerId();
        members = LinkedHashMap.newLinkedHashMap(heroParty.getHeroPartyMembers().size());
        for (Thing.GoodCreature creature : heroParty.getHeroPartyMembers()) {
            members.put(creature, null);
        }
    }

    @Override
    public void create() {
        id = PARTY_ID_GENERATOR.getAndIncrement();
        created = true;
    }

    /**
     * Sets a created party back to the way it was saved
     *
     * @param id the unique ID, the members' Party components refer to it
     * @param type the party type
     * @param members the member instances, in the order of the party members
     * in the level
     * @param leader the leader
     */
    public void restore(long id, PartyType type, List<ICreatureController> members, ICreatureController leader) {
        this.id = id;
        this.type = type;
        this.leader = leader;
        created = true;
        PARTY_ID_GENERATOR.accumulateAndGet(id + 1, Math::max);

        Iterator<ICreatureController> iter = members.iterator();
        for (Map.Entry<Thing.GoodCreature, ICreatureController> member : this.members.entrySet()) {
            member.setValue(iter.hasNext() ? iter.next() : null);
        }
    }

    @Override
    public boolean isCreated() {
        return created;
    }

    @Override
    public long getId() {
        return id;
    }

    @Override
    public short getPartyId() {
        return partyId;
    }

    @Override
    public int getTriggerId() {
        return triggerId;
    }

    @Override
    public PartyType getType() {
        return type;
    }

    @Override
    public void setType(PartyType type) {
        this.type = type;
    }

    /**
     * Get members
     *
     * @see #getActualMembers()
     * @return the members
     */
    @Override
    public Set<Thing.GoodCreature> getMembers() {
        return members.keySet();
    }

    @Override
    public void addMemberInstance(Thing.GoodCreature creature, ICreatureController entity) {
        members.put(creature, entity);

        if (leader == null && creature.getFlags().contains(Thing.Creature.CreatureFlag.LEADER)) {
            leader = entity;
        }
    }

    @Override
    public Collection<ICreatureController> getActualMembers() {
        return members.values();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public ICreatureController getPartyLeader() {
        checkPartyLeader();
        return leader;
    }

    @Override
    public ICreatureController getLeader() {
        return leader;
    }

    /**
     * Test if the given creature is the party leader
     *
     * @param creature the creature to test
     * @return true if the creature is the party leader
     */
    @Override
    public boolean isPartyLeader(ICreatureController creature) {
        return creature.equals(getPartyLeader());
    }

    /**
     * The party leader is incapacitated or has left the party. The first member
     * in party order that has the follower flag and is still standing takes
     * over the duties and objectives (DKII.EXE 0x4B2CE0). Without such a member
     * the party stays leaderless.
     */
    private void checkPartyLeader() {
        if (leader != null && !isStanding(leader)) {
            for (Map.Entry<Thing.GoodCreature, ICreatureController> member : members.entrySet()) {
                ICreatureController candidate = member.getValue();
                if (candidate != null && member.getKey().getFlags().contains(Thing.Creature.CreatureFlag.FOLLOWER)
                        && isStanding(candidate)) {

                    // Swap duties. A leader that has left has none to hand over, the new one keeps its own
                    // TODO: this works only when the old leader hasn't already died, so need to signal this somehow (PartySystem?)
                    if (leader.getParty() != null) {
                        candidate.setObjectiveTargetActionPointId(leader.getObjectiveTargetActionPointId());
                        candidate.setObjective(leader.getObjective());
                    }
                    leader = candidate;
                    return;
                }
            }
        }
    }

    /**
     * Whether the member can act for the party. One that was converted has left
     * it for good, even if it returns to the heroes later (DKII.EXE 0x48D050)
     */
    private static boolean isStanding(ICreatureController member) {
        return !member.isIncapacitated() && member.getParty() != null;
    }

    /**
     * Whether this party has access to workers. Defines the tactic we can use
     * to go kill the enemy.
     *
     * @return does the party contain workers
     */
    @Override
    public boolean isWorkersAvailable() {
        for (ICreatureController creature : getActualMembers()) {
            if (isStanding(creature) && creature.isWorker()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public short getOwnerId() {
        return Player.GOOD_PLAYER_ID; // Always good player
    }

    @Override
    public boolean canFly() {
        for (ICreatureController creature : getActualMembers()) {
            if (isStanding(creature) && !creature.canFly()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean canWalkOnWater() {
        for (ICreatureController creature : getActualMembers()) {
            if (isStanding(creature) && !creature.canWalkOnWater()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean canWalkOnLava() {
        for (ICreatureController creature : getActualMembers()) {
            if (isStanding(creature) && !creature.canWalkOnLava()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public Float getCost(IMapTileInformation from, IMapTileInformation to, IMapController mapController, IEntityPositionLookup entityPositionLookup) {
        Float cost = IPartyController.super.getCost(from, to, mapController, entityPositionLookup);
        if (cost == null) {

            // No path by ordinary means, but we might want to tunnel our way through
            Terrain terrain = mapController.getTerrain(to);
            if (isWorkersAvailable()) {
                Float tunnelCost = Tunneller.getTunnelCost(terrain);
                if (tunnelCost != null) {
                    return tunnelCost;
                }
            }
        }
        return cost;
    }

    /**
     * The party takes the way its leader takes, so it breaks the doors its
     * leader breaks
     *
     * @param door the door entity
     * @return true if the leader breaks the door down when it is in the way
     */
    @Override
    public boolean canBreakDoor(EntityId door) {
        ICreatureController partyLeader = getPartyLeader();
        return partyLeader != null && partyLeader.canBreakDoor(door);
    }

    @Override
    public boolean canMoveDiagonally() {

        // Maybe not a perfect solution, but if workers don't allow diagonal paths so that we don't dig diagonally
        return !isWorkersAvailable();
    }

    @Override
    public int hashCode() {
        int hash = 7;
        hash = 79 * hash + (int) (this.id ^ (this.id >>> 32));
        return hash;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null) {
            return false;
        }
        if (getClass() != obj.getClass()) {
            return false;
        }
        final PartyController other = (PartyController) obj;
        if (this.id != other.id) {
            return false;
        }
        return true;
    }

}
