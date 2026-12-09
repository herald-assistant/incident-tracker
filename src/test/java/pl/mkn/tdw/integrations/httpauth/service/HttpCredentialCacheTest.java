package pl.mkn.tdw.integrations.httpauth.service;

import org.junit.jupiter.api.Test;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthProfile;
import pl.mkn.tdw.integrations.httpauth.contract.HttpCredential;
import java.time.*;
import java.util.Map;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class HttpCredentialCacheTest {
    private final Instant now = Instant.parse("2026-01-01T10:00:00Z");
    private final HttpCredentialCache cache = new HttpCredentialCache(Clock.fixed(now, ZoneOffset.UTC));

    @Test void nearExpiryAndUndatedTokensAreEachUsedOnce() {
        var profile = profile("first");
        var undated = token("one", null);
        var nearExpiry = token("two", now.plusSeconds(15));
        var reusable = token("three", now.plusSeconds(16));
        var edited = token("four", null);
        assertThat(cache.get(profile, () -> undated)).isSameAs(undated);
        assertThat(cache.get(profile, () -> nearExpiry)).isSameAs(nearExpiry);
        assertThat(cache.get(profile, () -> reusable)).isSameAs(reusable);
        assertThat(cache.get(profile, () -> { throw new AssertionError(); })).isSameAs(reusable);
        assertThat(cache.get(profile("edited"), () -> edited)).isSameAs(edited);
    }

    @Test void renewsSessionAtTheReuseDeadline() {
        var clock = mock(Clock.class);
        when(clock.instant()).thenReturn(now);
        var cache = new HttpCredentialCache(clock);
        var profile = profile("crm.ps1");
        var first = new HttpCredential.Headers(Map.of("Cookie", "crm=first"), now.plusSeconds(60));
        var next = new HttpCredential.Headers(Map.of("Cookie", "crm=next"), now.plusSeconds(120));
        String origin = "https://crm.example.com";
        assertThat(cache.get(profile, "source", origin, () -> first)).isSameAs(first);
        when(clock.instant()).thenReturn(now.plusSeconds(44));
        assertThat(cache.get(profile, "source", origin, () -> { throw new AssertionError(); })).isSameAs(first);
        when(clock.instant()).thenReturn(now.plusSeconds(45));
        assertThat(cache.get(profile, "source", origin, () -> next)).isSameAs(next);
    }

    @Test void slowAcquisitionBlocksOnlyItsOwnDefinition() throws Exception {
        var workers = Executors.newFixedThreadPool(3);
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try {
            var first = workers.submit(() -> cache.get(profile("first"), () -> {
                started.countDown();
                try { if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("timeout"); }
                catch (InterruptedException interrupted) { throw new AssertionError(interrupted); }
                return token("one", now.plusSeconds(30));
            }));
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            var same = workers.submit(() -> cache.get(profile("first"), () -> { throw new AssertionError(); }));
            var another = workers.submit(() -> cache.get(profile("second"), () -> token("two", null)));
            assertThat(another.get(3, TimeUnit.SECONDS)).isEqualTo(token("two", null));
            release.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo(token("one", now.plusSeconds(30)));
            assertThat(same.get(5, TimeUnit.SECONDS)).isSameAs(first.get());
        } finally {
            release.countDown();
            workers.shutdownNow();
        }
    }

    private HttpCredential.Token token(String value, Instant expiry) {
        return new HttpCredential.Token(value, expiry);
    }

    private HttpAuthProfile profile(String script) {
        return new HttpAuthProfile("demo", "Demo", "SCRIPT", null, null, null,
                null, null, null, null, null, null, null, script);
    }
}
