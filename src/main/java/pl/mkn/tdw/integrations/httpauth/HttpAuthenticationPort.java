package pl.mkn.tdw.integrations.httpauth;

import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthProfile;
import pl.mkn.tdw.integrations.httpauth.contract.HttpCredential;

import java.net.URI;

public interface HttpAuthenticationPort {
    /** Resolves credentials for this request. A null profile means No Auth and returns null. */
    HttpCredential credential(HttpAuthProfile profile, URI target);
}
