package pl.mkn.tdw.integrations.confluence.config;

import pl.mkn.tdw.integrations.httpauth.contract.DomainAuthSettings;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "analysis.confluence")
public class ConfluenceProperties extends DomainAuthSettings {

    private String baseUrl;
    private String tn;
    private String urlPattern;
    private int maxTextCharacters = 20_000;
}
