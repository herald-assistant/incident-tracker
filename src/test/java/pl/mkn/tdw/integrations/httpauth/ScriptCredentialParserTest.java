package pl.mkn.tdw.integrations.httpauth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import pl.mkn.tdw.integrations.httpauth.adapter.script.ScriptCredentialParser;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthException;
import pl.mkn.tdw.integrations.httpauth.contract.HttpCredential;
import java.nio.charset.StandardCharsets;
import java.time.*;
import static org.assertj.core.api.Assertions.*;

class ScriptCredentialParserTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);
    private static final String EXPIRY = "\"expiresAt\":\"2026-01-01T11:00:00Z\"";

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

    @Test void appliesSessionHeadersOnceAndHidesSecretsInDiagnostics() {
        var result = read("{\"headers\":{\"cOoKiE\":\"crm=a=b; crm_route=west\",\"X-Csrf-Token\":\"crm-check\"}," + EXPIRY + "}");
        var headers = new HttpHeaders();
        headers.setBearerAuth("previous");
        headers.set("PRIVATE-TOKEN", "previous");
        headers.set("Cookie", "previous");
        result.applyTo(headers, "PRIVATE-TOKEN", "");
        assertThat(headers.get("Cookie")).containsExactly("crm=a=b; crm_route=west");
        assertThat(headers.get("X-CSRF-Token")).containsExactly("crm-check");
        assertThat(headers.containsKey(HttpHeaders.AUTHORIZATION)).isFalse();
        assertThat(headers.containsKey("PRIVATE-TOKEN")).isFalse();
        assertThat(result.expiresAt()).isEqualTo(Instant.parse("2026-01-01T11:00:00Z"));
        assertThat(result.toString()).doesNotContain("crm", "west");
    }

    @Test void appliesAuthorSelectedHeadersWithoutCookieAndReplacesExistingValues() {
        var result = read("""
                {"headers":{"authorization":"Crm signed-proof","X-API-Key":"crm-key",
                            "Accept":"application/vnd.crm+json","Tenant":"crm-west"},
                 "expiresAt":"2026-01-01T11:00:00Z"}
                """);
        var headers = new HttpHeaders();
        headers.setBearerAuth("previous");
        headers.add("X-Api-Key", "previous");
        headers.add("Accept", "application/json");
        result.applyTo(headers, HttpHeaders.AUTHORIZATION, "Bearer ");
        assertThat(headers.get("Authorization")).containsExactly("Crm signed-proof");
        assertThat(headers.get("X-Api-Key")).containsExactly("crm-key");
        assertThat(headers.get("Accept")).containsExactly("application/vnd.crm+json");
        assertThat(headers.get("Tenant")).containsExactly("crm-west");
        assertThat(headers.getFirst("Cookie")).isNull();
        assertThat(result.toString()).doesNotContain("signed-proof", "crm-key", "crm-west");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}", "[]", "null", "{\"Cookie\":null}", "{\"Cookie\":123}", "{\"Cookie\":\" \"}",
            "{\"Cookie\":\"crm\\r\\nsecret\"}", "{\"Cookie\":\"crm\\tsecret\"}", "{\"Cookie\":\"crm\\u007f\"}",
            "{\"Cookie\":\"crm\",\"cookie\":\"other\"}", "{\"Cookie\":\"crm\",\"Cookie\":\"other\"}",
            "{\"X-Api-Key\":\"crm\",\"x-api-key\":\"other\"}", "{\"\":\"secret\"}",
            "{\"Bad Name\":\"secret\"}", "{\"Bad:Name\":\"secret\"}",
            "{\"Bad\\r\\nName\":\"secret\"}", "{\"NazwaŁ\":\"secret\"}"
    })
    void rejectsMalformedHeaders(String headers) {
        assertInvalid("{\"headers\":" + headers + "," + EXPIRY + "}");
    }

    @Test void requiresOneCredentialAndFutureExpiryForHeaders() {
        var session = "\"headers\":{\"Cookie\":\"crm=secret\"}";
        assertInvalid("{" + session + "}");
        assertInvalid("{" + session + ",\"expiresAt\":\"2026-01-01T10:00:00Z\"}");
        assertInvalid("{" + session + ",\"token\":\"secret\"," + EXPIRY + "}");
        assertInvalid("{" + session + ",\"extra\":true," + EXPIRY + "}");
        assertInvalid("{\"headers\":{\"Cookie\":\"" + "x".repeat(16_385) + "\"}," + EXPIRY + "}");
    }

    private void assertInvalid(String json) {
        assertThatThrownBy(() -> read(json)).isInstanceOf(HttpAuthException.class)
                .hasMessageNotContaining("crm").hasMessageNotContaining("secret").hasNoCause();
    }

    private HttpCredential read(String json) {
        return ScriptCredentialParser.parse(json.getBytes(StandardCharsets.UTF_8), clock);
    }
}
