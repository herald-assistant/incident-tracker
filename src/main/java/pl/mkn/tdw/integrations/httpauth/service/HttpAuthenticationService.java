package pl.mkn.tdw.integrations.httpauth.service;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpHeaders;
import pl.mkn.tdw.integrations.httpauth.DomainTokenPort;
import pl.mkn.tdw.integrations.httpauth.HttpAuthenticationPort;
import pl.mkn.tdw.integrations.httpauth.adapter.rest.HttpAuthProtocolClient;
import pl.mkn.tdw.integrations.httpauth.contract.*;
import pl.mkn.tdw.integrations.httpauth.adapter.script.PowerShellTokenProvider;
import pl.mkn.tdw.integrations.httpauth.ScriptAuthTestPort;
import pl.mkn.tdw.integrations.httpauth.OidcLoginPort;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.net.URI;
import java.time.Instant;
import java.util.List;

import pl.mkn.tdw.integrations.httpauth.adapter.script.DomainScripts;

@Service
public class HttpAuthenticationService implements HttpAuthenticationPort, ScriptAuthTestPort, DomainTokenPort {
    private final HttpAuthProtocolClient protocol;
    private final OidcLoginPort oidc;
    private final DomainScripts catalog;
    private final Clock clock = Clock.systemUTC();
    private final BearerTokenCache tokens = new BearerTokenCache(clock);
    private final PowerShellTokenProvider scripts = new PowerShellTokenProvider();

    public HttpAuthenticationService(HttpAuthProtocolClient protocol, OidcLoginPort oidc, DomainScripts catalog) {
        this.catalog = catalog;
        this.protocol = protocol;
        this.oidc = oidc;
    }

    @Override public List<String> scriptFiles() { return catalog.names(); }

    @Override public Instant testScript(HttpAuthProfile profile) {
        profile.validate();
        if (!"SCRIPT".equals(profile.type())) throw new HttpAuthException("Wybierz zapisany profil uwierzytelniania domenowego.");
        return scripts.obtain(catalog.read(profile.scriptFileName()), clock).expiresAt();
    }

    @Override public String token(String connection, String file, URI recipient) {
        var profile = new HttpAuthProfile("workspace_" + connection, connection, "SCRIPT", null, null, null,
                null, null, null, null, null, null, null, file);
        profile.validate();
        return scriptToken(profile, recipient);
    }

    private String scriptToken(HttpAuthProfile profile, URI target) {
        var source = catalog.read(profile.scriptFileName());
        String origin = target == null ? "" : target.getScheme() + "://" + target.getRawAuthority();
        return tokens.get(profile, source, origin, () -> {
            var result = scripts.obtain(source, clock, Duration.ofSeconds(60), origin);
            return new BearerTokenCache.Token(result.token(), result.expiresAt());
        });
    }

    @Override public String authorization(HttpAuthProfile profile) {
        return authorization(profile, null);
    }

    @Override public String authorization(HttpAuthProfile profile, URI target) {
        if (profile == null) return null;
        profile.validate();
        if (profile.type().equals("BASIC")) return "Basic " + HttpHeaders.encodeBasicAuth(profile.username(), profile.password(), StandardCharsets.UTF_8);
        if (profile.type().equals("BEARER")) return "Bearer " + profile.token();
        if (profile.type().equals("OIDC")) return oidc.authorization(profile);
        if (profile.type().equals("SCRIPT")) return "Bearer " + scriptToken(profile, target);
        try {
            return "Bearer " + tokens.get(profile, () -> {
                var access = protocol.credentials(profile).getAccessToken();
                return new BearerTokenCache.Token(access.getTokenValue(), access.getExpiresAt());
            });
        } catch (RuntimeException failure) {
            throw new HttpAuthException("Nie udało się uzyskać tokenu OAuth2 dla „" + profile.name() + "”. Sprawdź ustawienia i uprawnienia klienta.");
        }
    }

}
