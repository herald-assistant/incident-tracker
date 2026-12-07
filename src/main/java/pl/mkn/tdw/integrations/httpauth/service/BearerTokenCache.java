package pl.mkn.tdw.integrations.httpauth.service;

import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthProfile;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

final class BearerTokenCache {
    record Token(String value, Instant expiresAt) {
        @Override public String toString() { return "Token[expiresAt=" + expiresAt + "]"; }
    }

    private record Key(HttpAuthProfile profile, String source, String origin) { }
    private static final class Gate { int users; }
    private final Map<Key, Gate> active = new HashMap<>();
    private final Map<Key, Token> tokens = new LinkedHashMap<>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key, Token> entry) {
            return size() > 128;
        }
    };
    private final Clock clock;

    BearerTokenCache(Clock clock) { this.clock = clock; }

    String get(HttpAuthProfile profile, Supplier<Token> acquire) {
        return get(profile, "", "", acquire);
    }

    String get(HttpAuthProfile profile, String source, String origin, Supplier<Token> acquire) {
        var key = new Key(profile, source, origin);
        Gate gate;
        synchronized (this) {
            gate = active.computeIfAbsent(key, ignored -> new Gate());
            gate.users++;
        }
        try {
            synchronized (gate) {
                synchronized (this) {
                    Token current = tokens.get(key);
                    if (reusable(current)) return current.value();
                    tokens.remove(key);
                }
                Token fresh = acquire.get();
                synchronized (this) {
                    if (reusable(fresh)) tokens.put(key, fresh);
                }
                return fresh.value();
            }
        } finally {
            synchronized (this) {
                if (--gate.users == 0) active.remove(key);
            }
        }
    }

    private boolean reusable(Token token) {
        return token != null && token.expiresAt() != null
                && token.expiresAt().isAfter(clock.instant().plusSeconds(15));
    }
}
