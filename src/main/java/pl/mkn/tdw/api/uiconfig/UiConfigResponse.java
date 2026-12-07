package pl.mkn.tdw.api.uiconfig;

public record UiConfigResponse(
        String title,
        String subtitle,
        String defaultTitle,
        String defaultBranch,
        boolean releaseSummaryEnabled,
        boolean systemAssistantEnabled,
        String modelEndpoint
) {
}
