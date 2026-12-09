package pl.mkn.tdw.integrations.httpauth.service;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import pl.mkn.tdw.integrations.httpauth.DomainCredentialPort;
import pl.mkn.tdw.integrations.httpauth.HttpAuthenticationPort;
import pl.mkn.tdw.integrations.httpauth.OidcLoginPort;
import pl.mkn.tdw.integrations.httpauth.ScriptAuthTestPort;
import pl.mkn.tdw.integrations.httpauth.adapter.rest.HttpAuthProtocolClient;
import pl.mkn.tdw.integrations.httpauth.adapter.script.DomainScripts;
import pl.mkn.tdw.integrations.httpauth.adapter.script.PowerShellCredentialProvider;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthException;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthProfile;
import pl.mkn.tdw.integrations.httpauth.contract.HttpCredential;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class HttpAuthenticationService implements HttpAuthenticationPort, ScriptAuthTestPort, DomainCredentialPort {
    private final HttpAuthProtocolClient protocol;
    private final OidcLoginPort oidc;
    private final DomainScripts catalog;
    private final Clock clock = Clock.systemUTC();
    private final HttpCredentialCache credentials = new HttpCredentialCache(clock);
    private final PowerShellCredentialProvider scripts = new PowerShellCredentialProvider();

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

    @Override public HttpCredential credential(String connection, String file, URI recipient) {
        var profile = new HttpAuthProfile("workspace_" + connection, connection, "SCRIPT", null, null, null,
                null, null, null, null, null, null, null, file);
        profile.validate();
        return scriptCredential(profile, recipient);
    }

    private HttpCredential scriptCredential(HttpAuthProfile profile, URI target) {
        var source = catalog.read(profile.scriptFileName());
        String origin = HttpAuthProfile.endpoint(target.getScheme() + "://" + target.getRawAuthority()).toString();
        return credentials.get(profile, source, origin, () -> scripts.obtain(source, clock, Duration.ofSeconds(60), origin));
    }

    @Override public HttpCredential credential(HttpAuthProfile profile, URI target) {
        if (profile == null) return null;
        profile.validate();
        return switch (profile.type()) {
            case "BASIC" -> HttpCredential.authorization("Basic " + HttpHeaders.encodeBasicAuth(
                    profile.username(), profile.password(), StandardCharsets.UTF_8));
            case "BEARER" -> new HttpCredential.Token(profile.token(), null);
            case "OIDC" -> HttpCredential.authorization(oidc.authorization(profile));
            case "SCRIPT" -> scriptCredential(profile, target);
            case "OAUTH2" -> oauthCredential(profile);
            default -> throw new HttpAuthException("Nieobsługiwany typ uwierzytelniania.");
        };
    }

    private HttpCredential oauthCredential(HttpAuthProfile profile) {
        try {
            return credentials.get(profile, () -> {
                var access = protocol.credentials(profile).getAccessToken();
                return new HttpCredential.Token(access.getTokenValue(), access.getExpiresAt());
            });
        } catch (RuntimeException failure) {
            throw new HttpAuthException("Nie udało się uzyskać tokenu OAuth2 dla „" + profile.name() + "”. Sprawdź ustawienia i uprawnienia klienta.");
        }
    }

}
