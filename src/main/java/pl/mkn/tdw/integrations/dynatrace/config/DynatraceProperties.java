package pl.mkn.tdw.integrations.dynatrace.config;

import pl.mkn.tdw.integrations.httpauth.contract.DomainAuthSettings;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "analysis.dynatrace")
public class DynatraceProperties extends DomainAuthSettings {

    private String baseUrl;
    private String apiTn;
    private int entityPageSize = 200;
    private int entityFetchMaxPages = 5;
    private int entityCandidateLimit = 3;
    private int problemPageSize = 10;
    private int problemLimit = 3;
    private int problemEvidenceLimit = 3;
    private int metricEntityLimit = 2;
    private String metricResolution = "1m";
    private Duration queryPaddingBefore = Duration.ofMinutes(15);
    private Duration queryPaddingAfter = Duration.ofMinutes(15);

    public boolean isConfigured() {
        return StringUtils.hasText(baseUrl) && (getDomainMethod() != null || StringUtils.hasText(apiTn));
    }

}
