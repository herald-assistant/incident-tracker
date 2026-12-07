package pl.mkn.tdw.localworkspace.settings;

import java.util.Map;

public record LocalWorkspaceSettingsFile(
        String schema,
        int version,
        LocalWorkspaceAppUiSettings appUi,
        LocalWorkspaceCopilotSettings copilot,
        LocalWorkspaceJiraSettings jira,
        LocalWorkspaceConfluenceSettings confluence,
        LocalWorkspaceGitLabSettings gitLab,
        LocalWorkspaceConfigDriftViewerGitLabSettings configDriftViewerGitLab,
        LocalWorkspaceElasticsearchSettings elasticsearch,
        LocalWorkspaceDynatraceSettings dynatrace,
        Map<String, String> authentication
) {

    public static final String SCHEMA = "tdw.workspace-settings";
    public static final int VERSION = 1;

    public LocalWorkspaceSettingsFile {
        authentication = authentication == null ? Map.of() : Map.copyOf(authentication);
        if (appUi == null) {
            appUi = LocalWorkspaceAppUiSettings.empty();
        }
        if (copilot == null) {
            copilot = LocalWorkspaceCopilotSettings.empty();
        }
        if (jira == null) {
            jira = LocalWorkspaceJiraSettings.empty();
        }
        if (confluence == null) {
            confluence = LocalWorkspaceConfluenceSettings.empty();
        }
        if (gitLab == null) {
            gitLab = LocalWorkspaceGitLabSettings.empty();
        }
        if (configDriftViewerGitLab == null) {
            configDriftViewerGitLab = LocalWorkspaceConfigDriftViewerGitLabSettings.empty();
        }
        if (elasticsearch == null) {
            elasticsearch = LocalWorkspaceElasticsearchSettings.empty();
        }
        if (dynatrace == null) {
            dynatrace = LocalWorkspaceDynatraceSettings.empty();
        }
    }

    public static LocalWorkspaceSettingsFile empty() {
        return new LocalWorkspaceSettingsFile(
                SCHEMA,
                VERSION,
                LocalWorkspaceAppUiSettings.empty(),
                LocalWorkspaceCopilotSettings.empty(),
                LocalWorkspaceJiraSettings.empty(),
                LocalWorkspaceConfluenceSettings.empty(),
                LocalWorkspaceGitLabSettings.empty(),
                LocalWorkspaceConfigDriftViewerGitLabSettings.empty(),
                LocalWorkspaceElasticsearchSettings.empty(),
                LocalWorkspaceDynatraceSettings.empty(), Map.of()
        );
    }
}
