package pl.mkn.tdw.integrations.gitlab.config;

import pl.mkn.tdw.integrations.gitlab.GitLabSettingsPort;

import pl.mkn.tdw.integrations.httpauth.contract.DomainAuthSettings;
import org.springframework.util.StringUtils;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "analysis.gitlab")
public class GitLabProperties extends DomainAuthSettings implements GitLabSettingsPort {

    @Override
    public boolean hasAuthentication() {
        return getDomainMethod() != null || StringUtils.hasText(tn);
    }

    private String baseUrl;
    private String group;
    private String tn;
    private int searchResultsPerTerm = 20;
    private int maxCandidateCount = 10;
    private int maxMergeRequests = 10;
    private int maxMergeRequestCommits = 50;
    private int maxMergeRequestChangedFiles = 1000;

}
