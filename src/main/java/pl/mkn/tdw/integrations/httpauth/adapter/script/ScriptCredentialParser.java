package pl.mkn.tdw.integrations.httpauth.adapter.script;

import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthException;
import pl.mkn.tdw.integrations.httpauth.contract.HttpCredential;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.TreeMap;
import java.util.regex.Pattern;

public final class ScriptCredentialParser {
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    private static final Pattern HEADER_NAME = Pattern.compile("[!#$%&'*+.^_`|~0-9A-Za-z-]+");
    private static final int MAX_HEADER_VALUE_LENGTH = 16_384;

    private ScriptCredentialParser() { }

    public static HttpCredential parse(byte[] stdout, Clock clock) {
        try {
            var value = JSON.readTree(stdout);
            if (value == null || !value.isObject() || value.has("headers") == value.has("token"))
                throw invalid();
            Instant expiry = null;
            if (value.has("expiresAt")) {
                if (!value.get("expiresAt").isTextual()) throw invalid();
                expiry = Instant.parse(value.get("expiresAt").textValue());
                if (!expiry.isAfter(clock.instant())) throw invalid();
            }
            if (value.size() != (expiry == null ? 1 : 2)) throw invalid();
            if (value.has("headers")) return parseHeaders(value.get("headers"), expiry);
            String token = value.path("token").textValue();
            if (token == null || !token.matches("[A-Za-z0-9._~+/-]+=*")) throw invalid();
            return new HttpCredential.Token(token, expiry);
        } catch (IOException | DateTimeParseException ignored) {
            throw invalid();
        }
    }

    private static HttpCredential.Headers parseHeaders(JsonNode node, Instant expiry) {
        if (expiry == null || !node.isObject() || node.isEmpty()) throw invalid();
        var headers = new TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);
        var fields = node.fields();
        while (fields.hasNext()) {
            var field = fields.next();
            String name = field.getKey();
            String value = field.getValue().textValue();
            if (!HEADER_NAME.matcher(name).matches()
                    || value == null || value.isBlank() || value.length() > MAX_HEADER_VALUE_LENGTH
                    || value.chars().anyMatch(c -> c < 0x20 || c > 0x7e)) throw invalid();
            if (headers.putIfAbsent(name, value) != null) throw invalid();
        }
        return new HttpCredential.Headers(headers, expiry);
    }

    private static HttpAuthException invalid() {
        return new HttpAuthException("Metoda domenowa zwróciła niepoprawne poświadczenia lub datę ważności.");
    }
}
