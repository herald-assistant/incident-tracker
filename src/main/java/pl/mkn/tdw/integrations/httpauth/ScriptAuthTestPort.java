package pl.mkn.tdw.integrations.httpauth;

import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthProfile;
import java.time.Instant;

public interface ScriptAuthTestPort {
    java.util.List<String> scriptFiles();
    /** Bypass token cache and disclose only the optional expiry time. */
    Instant testScript(HttpAuthProfile profile);
}
