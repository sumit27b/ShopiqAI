package com.shopiqai.assistant;

import com.shopiqai.config.AppProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory, per-session state: a bounded conversation window and a request counter (cost cap).
 * Nothing is persisted, matching the PRD's "no persistent chat history" rule. Restarting the app
 * clears every session.
 */
@Component
public class SessionStore {

    private final int maxSessions;
    private final int historyWindow;
    private final int maxRequestsPerSession;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    public SessionStore(AppProperties properties) {
        this.maxSessions = properties.assistant().maxSessions();
        this.historyWindow = properties.assistant().historyWindow();
        this.maxRequestsPerSession = properties.assistant().maxRequestsPerSession();
    }

    /** Reserves one request for the session. Returns {@code false} once the session's budget is spent. */
    public boolean tryReserveRequest(String sessionId) {
        return session(sessionId).reserve(maxRequestsPerSession);
    }

    /** The most recent turns, oldest first, limited to the history window. */
    public List<ChatTurn> recentTurns(String sessionId) {
        return session(sessionId).recent(historyWindow);
    }

    public void recordExchange(String sessionId, String userMessage, String assistantReply) {
        session(sessionId).append(ChatTurn.user(userMessage), ChatTurn.assistant(assistantReply), historyWindow * 2);
    }

    int size() {
        return sessions.size();
    }

    private Session session(String id) {
        Session existing = sessions.get(id);
        if (existing != null) {
            return existing;
        }
        if (sessions.size() >= maxSessions) {
            // Arbitrary eviction keeps memory bounded for a single-user local app.
            sessions.keySet().stream().findFirst().ifPresent(sessions::remove);
        }
        return sessions.computeIfAbsent(id, k -> new Session());
    }

    private static final class Session {
        private int requests;
        private final Deque<ChatTurn> turns = new ArrayDeque<>();

        synchronized boolean reserve(int limit) {
            if (requests >= limit) {
                return false;
            }
            requests++;
            return true;
        }

        synchronized List<ChatTurn> recent(int window) {
            List<ChatTurn> all = new ArrayList<>(turns);
            int from = Math.max(0, all.size() - window * 2);
            return List.copyOf(all.subList(from, all.size()));
        }

        synchronized void append(ChatTurn user, ChatTurn assistant, int maxTurns) {
            turns.addLast(user);
            turns.addLast(assistant);
            while (turns.size() > maxTurns) {
                turns.removeFirst();
            }
        }
    }
}
