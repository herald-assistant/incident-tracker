package pl.mkn.tdw.api.workspacesettings;

import java.util.List;
import java.util.Map;

public final class WorkspaceSettingsDtos {

    private WorkspaceSettingsDtos() {
    }

    public enum WorkspaceSettingsSource {
        APPLICATION_PROPERTIES,
        WORKSPACE_SETTINGS
    }

    public record WorkspaceSettingsResponse(
            boolean workspaceEnabled,
            String settingsPath,
            WorkspaceSettingsValuesResponse values,
            List<String> domainMethods,
            Map<String, DomainSource> authentication
    ) {
    }

    public record DomainSource(String selection, String defaultMethod, String activeMethod) { }

    public record WorkspaceSettingsValuesResponse(
            WorkspaceSettingsAppUiResponse appUi,
            WorkspaceSettingsCopilotResponse copilot,
            WorkspaceSettingsJiraResponse jira,
            WorkspaceSettingsConfluenceResponse confluence,
            WorkspaceSettingsGitLabResponse gitLab,
            WorkspaceSettingsConfigDriftViewerGitLabResponse configDriftViewerGitLab,
            WorkspaceSettingsElasticsearchResponse elasticsearch,
            WorkspaceSettingsDynatraceResponse dynatrace
    ) {
    }

    public record WorkspaceSettingsAppUiResponse(
            WorkspaceSettingsFieldResponse title
    ) {
    }

    public record WorkspaceSettingsCopilotResponse(
            WorkspaceSettingsFieldResponse localGithubToken
    ) {
    }

    public record WorkspaceSettingsJiraResponse(
            WorkspaceSettingsFieldResponse baseUrl,
            WorkspaceSettingsFieldResponse token
    ) {
    }

    public record WorkspaceSettingsConfluenceResponse(
            WorkspaceSettingsFieldResponse baseUrl,
            WorkspaceSettingsFieldResponse token
    ) {
    }

    public record WorkspaceSettingsGitLabResponse(
            WorkspaceSettingsFieldResponse baseUrl,
            WorkspaceSettingsFieldResponse group,
            WorkspaceSettingsFieldResponse token
    ) {
    }

    public record WorkspaceSettingsConfigDriftViewerGitLabResponse(
            WorkspaceSettingsFieldResponse baseUrl,
            WorkspaceSettingsFieldResponse token
    ) {
    }

    public record WorkspaceSettingsElasticsearchResponse(
            WorkspaceSettingsFieldResponse baseUrl,
            WorkspaceSettingsFieldResponse kibanaSpaceId,
            WorkspaceSettingsFieldResponse indexPattern,
            WorkspaceSettingsFieldResponse authorizationHeader
    ) {
    }

    public record WorkspaceSettingsDynatraceResponse(
            WorkspaceSettingsFieldResponse baseUrl,
            WorkspaceSettingsFieldResponse apiToken
    ) {
    }

    public record WorkspaceSettingsFieldResponse(
            String propertyKey,
            String value,
            String applicationValue,
            String workspaceValue,
            WorkspaceSettingsSource source,
            boolean secret
    ) {
    }

    public record WorkspaceSettingsUpdateRequest(
            WorkspaceSettingsAppUiUpdate appUi,
            WorkspaceSettingsCopilotUpdate copilot,
            WorkspaceSettingsJiraUpdate jira,
            WorkspaceSettingsConfluenceUpdate confluence,
            WorkspaceSettingsGitLabUpdate gitLab,
            WorkspaceSettingsConfigDriftViewerGitLabUpdate configDriftViewerGitLab,
            WorkspaceSettingsElasticsearchUpdate elasticsearch,
            WorkspaceSettingsDynatraceUpdate dynatrace,
            Map<String, String> authentication
    ) {
    }

    public record WorkspaceSettingsAppUiUpdate(
            String title
    ) {
    }

    public record WorkspaceSettingsCopilotUpdate(
            String localGithubToken
    ) {
    }

    public record WorkspaceSettingsJiraUpdate(
            String baseUrl,
            String token
    ) {
    }

    public record WorkspaceSettingsConfluenceUpdate(
            String baseUrl,
            String token
    ) {
    }

    public record WorkspaceSettingsGitLabUpdate(
            String baseUrl,
            String group,
            String token
    ) {
    }

    public record WorkspaceSettingsConfigDriftViewerGitLabUpdate(
            String baseUrl,
            String token
    ) {
    }

    public record WorkspaceSettingsElasticsearchUpdate(
            String baseUrl,
            String kibanaSpaceId,
            String indexPattern,
            String authorizationHeader
    ) {
    }

    public record WorkspaceSettingsDynatraceUpdate(
            String baseUrl,
            String apiToken
    ) {
    }
}
