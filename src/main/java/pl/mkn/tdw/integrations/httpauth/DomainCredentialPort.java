package pl.mkn.tdw.integrations.httpauth;

import pl.mkn.tdw.integrations.httpauth.contract.HttpCredential;

import java.net.URI;
import java.util.List;

public interface DomainCredentialPort {
    List<String> scriptFiles();
    HttpCredential credential(String connection, String file, URI recipient);
}
