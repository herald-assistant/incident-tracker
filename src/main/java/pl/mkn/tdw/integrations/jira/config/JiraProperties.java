package pl.mkn.tdw.integrations.jira.config;

import pl.mkn.tdw.integrations.httpauth.contract.DomainAuthSettings;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "analysis.jira")
public class JiraProperties extends DomainAuthSettings {

    private String baseUrl;
    private String tn;
    private List<String> acceptanceCriteriaFieldIds = new ArrayList<>();
    private int maxComments = 20;
    private int maxRemoteLinks = 50;
    private int maxSubTasks = 20;
    private int maxTextCharacters = 12_000;
    private int maxChangelogEntries = 500;
    private int maxStatusLookups = 100;
}
