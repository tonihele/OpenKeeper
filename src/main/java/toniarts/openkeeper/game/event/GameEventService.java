package toniarts.openkeeper.game.event;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import toniarts.openkeeper.utils.Point;

import javax.annotation.Nullable;

public interface GameEventService {

    /**
     * Seen by everyone
     */
    short ALL_PLAYERS = -1;

    /** Emits one finite visual effect at an exact world position, seen by all players. */
    void emitEffect(int effectId, Vector3f position, float yaw);

    /** Emits one finite visual effect at an exact world position, seen only by the specified player. */
    void emitEffectToPlayer(int effectId, Vector3f position, float yaw, short playerId);

    /**
     * Emits one finite visual effect at a control point of an entity's model, such as the strike point of a melee
     * hit, seen by all players. Where the model doesn't have the point, the effect is at the position instead.
     */
    void emitEffect(int effectId, EntityId entity, int controlPointId, Vector3f position, float yaw);

    /**
     * An event about a thing type, seen by everyone
     */
    void emit(GameEventType type, GameEvent.ThingFlag subjectKind, int subjectId,
              @Nullable Point position);

    /**
     * An event about a thing type, seen by everyone
     */
    void emit(GameEventType type, GameEvent.ThingFlag subjectKind, int subjectId,
              Vector3f position);

    /**
     * An event with no subject, seen by everyone
     */
    void emit(GameEventType type, Point position);

    /**
     * An event with no subject, seen by everyone
     */
    void emit(GameEventType type, Vector3f position);

    /**
     * An event about an entity (a creature or an object), seen by everyone. Nothing happens if the entity is
     * neither.
     */
    void emit(GameEventType type, EntityId entity, Vector3f position);

    /**
     * An event about an entity at its current position, seen by everyone. Nothing happens if the entity has no
     * position or is neither a creature nor an object.
     */
    void emit(GameEventType type, EntityId entity);

    /**
     * An event about a thing type that is aimed at an entity (e.g. a hit), seen by everyone
     */
    void emitAt(GameEventType type, GameEvent.ThingFlag subjectKind, int subjectId,
                EntityId target, Vector3f position);

    /**
     * An event only one player gets, with no place
     */
    void emitToPlayer(GameEventType type, short playerId);

    /** An event at a tile, delivered only to the specified player. */
    void emitToPlayer(GameEventType type, Point position, short playerId);

    /** An event about a thing type, delivered only to the specified player. */
    void emitToPlayer(GameEventType type, GameEvent.ThingFlag subjectKind, int subjectId, short playerId);

    /**
     * An event about an entity at its current position, delivered only to the specified player. Nothing happens
     * if the entity has no position or is neither a creature, a door, a trap nor an object.
     */
    void emitToPlayer(GameEventType type, EntityId entity, short playerId);

    /**
     * An event only one player gets, with no place, and with a subject id but no subject kind
     */
    void emitToPlayer(GameEventType type, int subjectId, short playerId);

    /**
     * An event only one player gets, with no place, and with a subject id and a target id but no kinds
     */
    void emitToPlayer(GameEventType type, int subjectId, int targetId, short playerId);
}
