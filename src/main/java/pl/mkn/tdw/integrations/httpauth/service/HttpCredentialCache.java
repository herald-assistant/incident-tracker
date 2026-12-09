package pl.mkn.tdw.integrations.httpauth.service;

import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthProfile;
import pl.mkn.tdw.integrations.httpauth.contract.HttpCredential;
import java.time.Clock;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

final class HttpCredentialCache {
    private record Key(HttpAuthProfile profile, String source, String origin) { }
    private static final class Gate { int users; }
    private final Map<Key, Gate> active = new HashMap<>();
    private final Map<Key, HttpCredential> credentials = new LinkedHashMap<>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key, HttpCredential> entry) {
            return size() > 128;
        }
    };
    private final Clock clock;

    HttpCredentialCache(Clock clock) { this.clock = clock; }

    HttpCredential get(HttpAuthProfile profile, Supplier<HttpCredential> acquire) {
        return get(profile, "", "", acquire);
    }

    HttpCredential get(HttpAuthProfile profile, String source, String origin, Supplier<HttpCredential> acquire) {
        var key = new Key(profile, source, origin);
        Gate gate;
        synchronized (this) {
            gate = active.computeIfAbsent(key, ignored -> new Gate());
            gate.users++;
        }
        try {
            synchronized (gate) {
                synchronized (this) {
                    HttpCredential current = credentials.get(key);
                    if (reusable(current)) return current;
                    credentials.remove(key);
                }
                HttpCredential fresh = acquire.get();
                synchronized (this) {
                    if (reusable(fresh)) credentials.put(key, fresh);
                }
                return fresh;
            }
        } finally {
            synchronized (this) {
                if (--gate.users == 0) active.remove(key);
            }
        }
    }

    private boolean reusable(HttpCredential credential) {
        return credential != null && credential.expiresAt() != null
                && credential.expiresAt().isAfter(clock.instant().plusSeconds(15));
    }
}
