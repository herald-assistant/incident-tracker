package pl.mkn.tdw.integrations.httpauth.service;

import org.junit.jupiter.api.Test;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthProfile;
import java.time.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

class BearerTokenCacheTest {
    private final Instant now = Instant.parse("2026-01-01T10:00:00Z");
    private final BearerTokenCache cache = new BearerTokenCache(Clock.fixed(now, ZoneOffset.UTC));

    @Test void nearExpiryAndUndatedTokensAreEachUsedOnce() {
        var profile = profile("first");
        assertThat(cache.get(profile, () -> token("one", null))).isEqualTo("one");
        assertThat(cache.get(profile, () -> token("two", now.plusSeconds(15)))).isEqualTo("two");
        assertThat(cache.get(profile, () -> token("three", now.plusSeconds(16)))).isEqualTo("three");
        assertThat(cache.get(profile, () -> { throw new AssertionError(); })).isEqualTo("three");
        assertThat(cache.get(profile("edited"), () -> token("four", null))).isEqualTo("four");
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
            assertThat(another.get(3, TimeUnit.SECONDS)).isEqualTo("two");
            release.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo("one");
            assertThat(same.get(5, TimeUnit.SECONDS)).isEqualTo("one");
        } finally {
            release.countDown();
            workers.shutdownNow();
        }
    }

    private BearerTokenCache.Token token(String value, Instant expiry) {
        return new BearerTokenCache.Token(value, expiry);
    }

    private HttpAuthProfile profile(String script) {
        return new HttpAuthProfile("demo", "Demo", "SCRIPT", null, null, null,
                null, null, null, null, null, null, null, script);
    }
}
