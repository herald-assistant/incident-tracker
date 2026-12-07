package pl.mkn.tdw.integrations.httpauth.adapter.script;

import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthException;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;

public record ScriptToken(String token, Instant expiresAt) {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    public static ScriptToken parse(byte[] stdout, Clock clock) {
        try {
            var value = JSON.readTree(stdout);
            if (value == null || !value.isObject() || !value.path("token").isTextual())
                throw invalid();
            var token = value.get("token").textValue();
            if (!token.matches("[A-Za-z0-9._~+/-]+=*")) throw invalid();
            Instant expiry = null;
            if (value.has("expiresAt")) {
                if (!value.get("expiresAt").isTextual()) throw invalid();
                expiry = Instant.parse(value.get("expiresAt").textValue());
                if (!expiry.isAfter(clock.instant())) throw invalid();
            }
            if (value.size() != (expiry == null ? 1 : 2)) throw invalid();
            return new ScriptToken(token, expiry);
        } catch (IOException | DateTimeParseException ignored) {
            throw invalid();
        }
    }

    private static HttpAuthException invalid() {
        return new HttpAuthException("Metoda domenowa zwróciła niepoprawne dane tokena lub datę ważności.");
    }

    @Override public String toString() { return "ScriptToken[expiresAt=" + expiresAt + "]"; }
}
