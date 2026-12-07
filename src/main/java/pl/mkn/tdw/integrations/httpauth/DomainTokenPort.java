package pl.mkn.tdw.integrations.httpauth;

import java.net.URI;
import java.util.List;

public interface DomainTokenPort {
    List<String> scriptFiles();
    String token(String connection, String file, URI recipient);
}
