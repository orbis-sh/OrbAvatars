package sh.orbis.orbavatars.selection;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public final class AvatarSelectionService {
    private final ConcurrentMap<UUID, AvatarSelectionSession> sessions = new ConcurrentHashMap<>();

    public AvatarSelectionSession start(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        AvatarSelectionSession session = new AvatarSelectionSession(playerId);
        return sessions.putIfAbsent(playerId, session) == null ? session : null;
    }

    public AvatarSelectionSession get(UUID playerId) {
        return sessions.get(playerId);
    }

    public boolean close(AvatarSelectionSession session) {
        Objects.requireNonNull(session, "session");
        synchronized (session) {
            if (!sessions.remove(session.getPlayerId(), session)) return false;
            session.close();
            return true;
        }
    }
}
