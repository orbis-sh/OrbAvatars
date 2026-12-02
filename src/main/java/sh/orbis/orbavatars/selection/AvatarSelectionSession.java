package sh.orbis.orbavatars.selection;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class AvatarSelectionSession {
    public enum State {
        LOADING,
        SELECTING,
        RETURNING,
        PLAYING,
        CLOSED
    }

    private final UUID playerId;
    private final String instanceName;
    private State state = State.LOADING;
    private UUID instanceWorldId;
    private List<Ref<EntityStore>> previewEntities = List.of();

    AvatarSelectionSession(UUID playerId) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.instanceName = "player-selection-" + playerId + "-" + UUID.randomUUID();
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public String getInstanceName() {
        return instanceName;
    }

    public synchronized State getState() {
        return state;
    }

    public synchronized UUID getInstanceWorldId() {
        return instanceWorldId;
    }

    public synchronized boolean setInstanceWorldId(UUID worldId) {
        Objects.requireNonNull(worldId, "worldId");
        if (state != State.LOADING || instanceWorldId != null) return false;
        instanceWorldId = worldId;
        return true;
    }

    public synchronized boolean startSelecting(UUID worldId) {
        if (state != State.LOADING || instanceWorldId == null || !instanceWorldId.equals(worldId)) {
            return false;
        }
        state = State.SELECTING;
        return true;
    }

    public synchronized boolean startReturning() {
        if (state != State.SELECTING) return false;
        state = State.RETURNING;
        return true;
    }

    public synchronized boolean cancelReturning() {
        if (state != State.RETURNING) return false;
        state = State.SELECTING;
        return true;
    }

    public synchronized boolean finishReturning() {
        if (state != State.RETURNING) return false;
        state = State.PLAYING;
        return true;
    }

    public synchronized List<Ref<EntityStore>> getPreviewEntities() {
        return previewEntities;
    }

    public synchronized void setPreviewEntities(List<Ref<EntityStore>> previews) {
        this.previewEntities = previews == null ? List.of() : List.copyOf(previews);
    }

    synchronized void close() {
        state = State.CLOSED;
        previewEntities = List.of();
    }
}
