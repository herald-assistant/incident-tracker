package pl.mkn.tdw.integrations.httpauth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pl.mkn.tdw.integrations.httpauth.adapter.script.ScriptToken;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthException;
import java.nio.charset.StandardCharsets;
import java.time.*;
import static org.assertj.core.api.Assertions.*;

class ScriptTokenTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);

    @Test void acceptsTokenWithOptionalOffsetExpiry() {
        assertThat(read("{\"token\":\"sample\"}").expiresAt()).isNull();
        var result = read("{\"token\":\"sample\",\"expiresAt\":\"2026-01-01T12:00:00+01:00\"}");
        assertThat(result.expiresAt()).isEqualTo(Instant.parse("2026-01-01T11:00:00Z"));
        assertThat(result.toString()).doesNotContain("sample");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "[]", "{\"token\":\"Bearer sample\"}", "{\"token\":3}",
            "{\"token\":\"sample\",\"expiresAt\":null}", "{\"token\":\"sample\",\"expiresAt\":\"2025-01-01T00:00:00Z\"}",
            "{\"token\":\"sample\"} {}", "{\"token\":\"sample\",\"token\":\"another\"}", "{\"token\":\"sample\"}log"})
    void rejectsMalformedOutputWithoutIncludingContent(String json) {
        assertThatThrownBy(() -> read(json)).isInstanceOf(HttpAuthException.class)
                .hasMessageNotContaining("sample").hasNoCause();
    }

    private ScriptToken read(String json) {
        return ScriptToken.parse(json.getBytes(StandardCharsets.UTF_8), clock);
    }
}
