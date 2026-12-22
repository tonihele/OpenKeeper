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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
 * A spawned group of heroes. The original roster is retained even when a
 * member loses its party identity through knockout or conversion.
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
    // A former leader keeps its role even after another follower takes over.
    private final Set<ICreatureController> leaders = new HashSet<>();
    private final Map<ICreatureController, Short> changedPartyIds = new HashMap<>();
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

        if (creature.getFlags().contains(Thing.Creature.CreatureFlag.LEADER)) {
            leaders.add(entity);
            if (leader == null) {
                leader = entity;
            }
        }
    }

    @Override
    public int countHeroMembers(short targetPartyId) {
        int count = 0;
        for (ICreatureController member : members.values()) {
            if (member != null && changedPartyIds.getOrDefault(member, partyId) == targetPartyId
                    && !member.isDead() && member.getOwnerId() == Player.GOOD_PLAYER_ID) {
                count++;
            }
        }
        return count;
    }

    @Override
    public void onMemberUnconscious(ICreatureController member) {
        if (partyId == 0 || changedPartyIds.containsKey(member) || member.getOwnerId() != Player.GOOD_PLAYER_ID) {
            return;
        }
        if (!leaders.contains(member)) {
            // DK II clears the party byte to zero even if the hero later recovers.
            changedPartyIds.put(member, (short) 0);
        } else if (member.equals(leader)) {
            checkPartyLeader();
        }
    }

    @Override
    public void onMemberConverted(ICreatureController member) {
        changedPartyIds.put(member, (short) 0xff);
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
     * DK II inserts each creature at the head of its owner's list (0x4B4C61).
     * The first eligible follower in that list (0x4B302D) is the last spawned.
     */
    private void checkPartyLeader() {
        if (partyId != 0 && leader != null && leader.isIncapacitated()) {
            for (Map.Entry<Thing.GoodCreature, ICreatureController> member : members.reversed().entrySet()) {
                ICreatureController candidate = member.getValue();
                if (candidate != null && member.getKey().getFlags().contains(Thing.Creature.CreatureFlag.FOLLOWER)
                        && !leaders.contains(candidate) && !changedPartyIds.containsKey(candidate)
                        && !candidate.isIncapacitated()) {

                    // Swap duties
                    // TODO: this works only when the old leader hasn't already died, so need to signal this somehow (PartySystem?)
                    candidate.setObjectiveTargetActionPointId(leader.getObjectiveTargetActionPointId());
                    candidate.setObjective(leader.getObjective());
                    leaders.add(candidate);
                    leader = candidate;
                    return;
                }
            }
        }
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
            if (!creature.isIncapacitated() && creature.isWorker()) {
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
            if (!creature.isIncapacitated() && !creature.canFly()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean canWalkOnWater() {
        for (ICreatureController creature : getActualMembers()) {
            if (!creature.isIncapacitated() && !creature.canWalkOnWater()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean canWalkOnLava() {
        for (ICreatureController creature : getActualMembers()) {
            if (!creature.isIncapacitated() && !creature.canWalkOnLava()) {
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
