package pl.mkn.tdw.integrations.httpauth.contract;

import org.springframework.http.HttpHeaders;

import java.time.Instant;
import java.util.Map;

/** A credential for one outbound API. Only the request's transport receives its values. */
public sealed interface HttpCredential {
    Instant expiresAt();

    void applyTo(HttpHeaders request, String tokenHeader, String tokenPrefix);

    static HttpCredential authorization(String value) {
        return new Headers(Map.of(HttpHeaders.AUTHORIZATION, value), null);
    }

    record Token(String value, Instant expiresAt) implements HttpCredential {
        @Override public void applyTo(HttpHeaders request, String tokenHeader, String tokenPrefix) {
            request.set(tokenHeader, tokenPrefix + value);
        }

        @Override public String toString() { return "Token[expiresAt=" + expiresAt + "]"; }
    }

    record Headers(Map<String, String> headers, Instant expiresAt) implements HttpCredential {
        public Headers {
            headers = Map.copyOf(headers);
        }

        @Override public void applyTo(HttpHeaders request, String tokenHeader, String tokenPrefix) {
            request.remove(HttpHeaders.AUTHORIZATION);
            request.remove(tokenHeader);
            headers.forEach(request::set);
        }

        @Override public String toString() { return "Headers[expiresAt=" + expiresAt + "]"; }
    }
}
