package pl.mkn.tdw.api.workspacesettings;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import pl.mkn.tdw.api.uiconfig.UiConfigProperties;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotFineGrainedPat;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotPatInvalidException;
import pl.mkn.tdw.integrations.confluence.config.ConfluenceProperties;
import pl.mkn.tdw.integrations.dynatrace.config.DynatraceProperties;
import pl.mkn.tdw.integrations.elasticsearch.config.ElasticProperties;
import pl.mkn.tdw.integrations.gitlab.config.GitLabNamedConnectionsProperties;
import pl.mkn.tdw.integrations.gitlab.config.GitLabProperties;
import pl.mkn.tdw.integrations.jira.config.JiraProperties;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceAppUiSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceConfluenceSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceCopilotSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceDynatraceSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceElasticsearchSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceGitLabSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceJiraSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceConfigDriftViewerGitLabSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceSettingsFile;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceSettingsStore;
import pl.mkn.tdw.localworkspace.settings.WorkspaceSettingsStorageException;

import java.util.*;
import pl.mkn.tdw.integrations.httpauth.DomainCredentialPort;
import pl.mkn.tdw.integrations.httpauth.contract.*;
import pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.DomainSource;

import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsAppUiResponse;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsAppUiUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsCopilotResponse;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsCopilotUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsConfluenceResponse;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsConfluenceUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsDynatraceResponse;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsDynatraceUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsElasticsearchResponse;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsElasticsearchUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsFieldResponse;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsGitLabResponse;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsGitLabUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsJiraResponse;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsJiraUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsConfigDriftViewerGitLabResponse;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsConfigDriftViewerGitLabUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsResponse;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsSource;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsUpdateRequest;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsValuesResponse;

@Service
@RequiredArgsConstructor
@Slf4j
public class WorkspaceSettingsService {

    private static final String CONFIG_DRIFT_VIEWER_CONNECTION_ID = "runtime-config";

    private final LocalWorkspaceSettingsStore settingsStore;
    private final UiConfigProperties uiConfigProperties;
    private final JiraProperties jiraProperties;
    private final ConfluenceProperties confluenceProperties;
    private final GitLabProperties gitLabProperties;
    private final GitLabNamedConnectionsProperties gitLabNamedConnectionsProperties;
    private final ElasticProperties elasticProperties;
    private final DynatraceProperties dynatraceProperties;

    private final DomainCredentialPort domainCredentials;
    private static final Set<String> CONNECTIONS = Set.of("jira", "confluence", "gitLab",
            "configDriftViewerGitLab", "elasticsearch", "dynatrace");
    private final Set<String> observedDefaults = new HashSet<>();
    private WorkspaceSettingsValues applicationValues;

    @PostConstruct
    void initialize() {
        applicationValues = snapshotApplicationValues();
        try {
            var file = settingsStore.read();
            applySettings(file);
            configureDomainSources(file, domainCredentials.scriptFiles());
        } catch (WorkspaceSettingsStorageException exception) {
            log.warn("TDW settings unavailable at startup: {}", exception.getMessage());
        }
    }

    public synchronized WorkspaceSettingsResponse currentSettings() {
        var settings = settingsStore.read();
        return toResponse(settings, domainCredentials.scriptFiles());
    }

    public synchronized WorkspaceSettingsResponse saveSettings(WorkspaceSettingsUpdateRequest request) {
        if (!settingsStore.enabled()) {
            return toResponse(settingsStore.read(), domainCredentials.scriptFiles());
        }

        var previous = settingsStore.read();
        var appUi = request != null && request.appUi() != null
                ? request.appUi()
                : new WorkspaceSettingsAppUiUpdate(previous.appUi().title());
        var copilot = request != null && request.copilot() != null
                ? request.copilot()
                : new WorkspaceSettingsCopilotUpdate(previous.copilot().localGithubToken());
        if (StringUtils.hasText(copilot.localGithubToken())
                && !CopilotFineGrainedPat.valid(copilot.localGithubToken())) {
            throw new CopilotPatInvalidException();
        }
        var jira = request != null && request.jira() != null
                ? request.jira()
                : new WorkspaceSettingsJiraUpdate(previous.jira().baseUrl(), previous.jira().token());
        var confluence = request != null && request.confluence() != null
                ? request.confluence()
                : new WorkspaceSettingsConfluenceUpdate(previous.confluence().baseUrl(), previous.confluence().token());
        var gitLab = request != null && request.gitLab() != null
                ? request.gitLab()
                : new WorkspaceSettingsGitLabUpdate(previous.gitLab().baseUrl(), previous.gitLab().group(), previous.gitLab().token());
        var configDriftViewerGitLab = request != null && request.configDriftViewerGitLab() != null
                ? request.configDriftViewerGitLab()
                : new WorkspaceSettingsConfigDriftViewerGitLabUpdate(previous.configDriftViewerGitLab().baseUrl(), previous.configDriftViewerGitLab().token());
        var elasticsearch = request != null && request.elasticsearch() != null
                ? request.elasticsearch()
                : new WorkspaceSettingsElasticsearchUpdate(previous.elasticsearch().baseUrl(), previous.elasticsearch().kibanaSpaceId(), previous.elasticsearch().indexPattern(), previous.elasticsearch().authorizationHeader());
        var dynatrace = request != null && request.dynatrace() != null
                ? request.dynatrace()
                : new WorkspaceSettingsDynatraceUpdate(previous.dynatrace().baseUrl(), previous.dynatrace().apiToken());

        var choices = new HashMap<>(previous.authentication());
        if (request != null && request.authentication() != null) {
            request.authentication().forEach((id, choice) -> {
                if (!CONNECTIONS.contains(id) || !("AUTO".equals(choice) || "MANUAL".equals(choice)
                        || HttpAuthProfile.validScriptFileName(choice))) {
                    throw new HttpAuthException("Niepoprawny wybór źródła uwierzytelniania.");
                }
                if ("AUTO".equals(choice)) choices.remove(id);
                else choices.put(id, choice);
            });
        }
        var settings = new LocalWorkspaceSettingsFile(
                LocalWorkspaceSettingsFile.SCHEMA,
                LocalWorkspaceSettingsFile.VERSION,
                new LocalWorkspaceAppUiSettings(overrideValue(appUi.title(), application().appUi().title())),
                new LocalWorkspaceCopilotSettings(
                        overrideValue(
                                copilot.localGithubToken(),
                                application().copilot().localGithubToken()
                        )
                ),
                new LocalWorkspaceJiraSettings(
                        overrideValue(jira.baseUrl(), application().jira().baseUrl()),
                        manualOverride(request, "jira", jira.token(), application().jira().token())
                ),
                new LocalWorkspaceConfluenceSettings(
                        overrideValue(confluence.baseUrl(), application().confluence().baseUrl()),
                        manualOverride(request, "confluence", confluence.token(), application().confluence().token())
                ),
                new LocalWorkspaceGitLabSettings(
                        overrideValue(gitLab.baseUrl(), application().gitLab().baseUrl()),
                        overrideValue(gitLab.group(), application().gitLab().group()),
                        manualOverride(request, "gitLab", gitLab.token(), application().gitLab().token())
                ),
                new LocalWorkspaceConfigDriftViewerGitLabSettings(
                        overrideValue(
                                configDriftViewerGitLab.baseUrl(),
                                application().configDriftViewerGitLab().baseUrl()
                        ),
                        manualOverride(request, "configDriftViewerGitLab", configDriftViewerGitLab.token(), application().configDriftViewerGitLab().token())
                ),
                new LocalWorkspaceElasticsearchSettings(
                        overrideValue(elasticsearch.baseUrl(), application().elasticsearch().baseUrl()),
                        overrideValue(elasticsearch.kibanaSpaceId(), application().elasticsearch().kibanaSpaceId()),
                        overrideValue(elasticsearch.indexPattern(), application().elasticsearch().indexPattern()),
                        manualOverride(request, "elasticsearch", elasticsearch.authorizationHeader(), application().elasticsearch().authorizationHeader())
                ),
                new LocalWorkspaceDynatraceSettings(
                        overrideValue(dynatrace.baseUrl(), application().dynatrace().baseUrl()),
                        manualOverride(request, "dynatrace", dynatrace.apiToken(), application().dynatrace().apiToken())
                ), choices
        );

        var methods = domainCredentials.scriptFiles();
        var saved = settingsStore.save(settings);
        applySettings(saved);
        return toResponse(saved, methods);
    }

    private WorkspaceSettingsResponse toResponse(LocalWorkspaceSettingsFile settings, List<String> methods) {
        var app = application();
        var file = settings == null ? LocalWorkspaceSettingsFile.empty() : settings;

        var sources = configureDomainSources(file, methods);
        return new WorkspaceSettingsResponse(
                settingsStore.enabled(),
                settingsStore.settingsPath().toString(),
                new WorkspaceSettingsValuesResponse(
                        new WorkspaceSettingsAppUiResponse(field(
                                "app.ui.title",
                                app.appUi().title(),
                                file.appUi().title(),
                                false
                        )),
                        new WorkspaceSettingsCopilotResponse(field(
                                "workspace.copilot.fine-grained-pat",
                                app.copilot().localGithubToken(),
                                file.copilot().localGithubToken(),
                                true
                        )),
                        new WorkspaceSettingsJiraResponse(
                                field("analysis.jira.base-url", app.jira().baseUrl(), file.jira().baseUrl(), false),
                                field("analysis.jira.tn", app.jira().token(), file.jira().token(), true)
                        ),
                        new WorkspaceSettingsConfluenceResponse(
                                field(
                                        "analysis.confluence.base-url",
                                        app.confluence().baseUrl(),
                                        file.confluence().baseUrl(),
                                        false
                                ),
                                field(
                                        "analysis.confluence.tn",
                                        app.confluence().token(),
                                        file.confluence().token(),
                                        true
                                )
                        ),
                        new WorkspaceSettingsGitLabResponse(
                                field("analysis.gitlab.base-url", app.gitLab().baseUrl(), file.gitLab().baseUrl(), false),
                                field("analysis.gitlab.group", app.gitLab().group(), file.gitLab().group(), false),
                                field("analysis.gitlab.tn", app.gitLab().token(), file.gitLab().token(), true)
                        ),
                        new WorkspaceSettingsConfigDriftViewerGitLabResponse(
                                field(
                                        "integrations.gitlab.named.connections.runtime-config.base-url",
                                        app.configDriftViewerGitLab().baseUrl(),
                                        file.configDriftViewerGitLab().baseUrl(),
                                        false
                                ),
                                field(
                                        "integrations.gitlab.named.connections.runtime-config.tn",
                                        app.configDriftViewerGitLab().token(),
                                        file.configDriftViewerGitLab().token(),
                                        true
                                )
                        ),
                        new WorkspaceSettingsElasticsearchResponse(
                                field(
                                        "analysis.elasticsearch.base-url",
                                        app.elasticsearch().baseUrl(),
                                        file.elasticsearch().baseUrl(),
                                        false
                                ),
                                field(
                                        "analysis.elasticsearch.kibana-space-id",
                                        app.elasticsearch().kibanaSpaceId(),
                                        file.elasticsearch().kibanaSpaceId(),
                                        false
                                ),
                                field(
                                        "analysis.elasticsearch.index-pattern",
                                        app.elasticsearch().indexPattern(),
                                        file.elasticsearch().indexPattern(),
                                        false
                                ),
                                field(
                                        "analysis.elasticsearch.authorization-header",
                                        app.elasticsearch().authorizationHeader(),
                                        file.elasticsearch().authorizationHeader(),
                                        true
                                )
                        ),
                        new WorkspaceSettingsDynatraceResponse(
                                field(
                                        "analysis.dynatrace.base-url",
                                        app.dynatrace().baseUrl(),
                                        file.dynatrace().baseUrl(),
                                        false
                                ),
                                field(
                                        "analysis.dynatrace.api-tn",
                                        app.dynatrace().apiToken(),
                                        file.dynatrace().apiToken(),
                                        true
                                )
                        )
                ),
                methods,
                sources
        );
    }

    private WorkspaceSettingsFieldResponse field(
            String propertyKey,
            String applicationValue,
            String workspaceValue,
            boolean secret
    ) {
        var normalizedApplicationValue = valueOrEmpty(applicationValue);
        var normalizedWorkspaceValue = normalize(workspaceValue);
        var hasWorkspaceValue = StringUtils.hasText(normalizedWorkspaceValue);
        return new WorkspaceSettingsFieldResponse(
                propertyKey,
                hasWorkspaceValue ? normalizedWorkspaceValue : normalizedApplicationValue,
                normalizedApplicationValue,
                hasWorkspaceValue ? normalizedWorkspaceValue : null,
                hasWorkspaceValue
                        ? WorkspaceSettingsSource.WORKSPACE_SETTINGS
                        : WorkspaceSettingsSource.APPLICATION_PROPERTIES,
                secret
        );
    }

    private void applySettings(LocalWorkspaceSettingsFile settings) {
        var app = application();
        var file = settings == null ? LocalWorkspaceSettingsFile.empty() : settings;

        uiConfigProperties.setTitle(effectiveValue(file.appUi().title(), app.appUi().title()));
        jiraProperties.setBaseUrl(effectiveValue(file.jira().baseUrl(), app.jira().baseUrl()));
        jiraProperties.setTn(effectiveValue(file.jira().token(), app.jira().token()));
        confluenceProperties.setBaseUrl(effectiveValue(
                file.confluence().baseUrl(),
                app.confluence().baseUrl()
        ));
        confluenceProperties.setTn(effectiveValue(file.confluence().token(), app.confluence().token()));
        gitLabProperties.setBaseUrl(effectiveValue(file.gitLab().baseUrl(), app.gitLab().baseUrl()));
        gitLabProperties.setGroup(effectiveValue(file.gitLab().group(), app.gitLab().group()));
        gitLabProperties.setTn(effectiveValue(file.gitLab().token(), app.gitLab().token()));
        var configDriftViewerConnection = configDriftViewerGitLabConnection();
        configDriftViewerConnection.setBaseUrl(effectiveValue(
                file.configDriftViewerGitLab().baseUrl(),
                app.configDriftViewerGitLab().baseUrl()
        ));
        configDriftViewerConnection.setTn(effectiveValue(
                file.configDriftViewerGitLab().token(),
                app.configDriftViewerGitLab().token()
        ));
        elasticProperties.setBaseUrl(effectiveValue(file.elasticsearch().baseUrl(), app.elasticsearch().baseUrl()));
        elasticProperties.setKibanaSpaceId(effectiveValue(
                file.elasticsearch().kibanaSpaceId(),
                app.elasticsearch().kibanaSpaceId()
        ));
        elasticProperties.setIndexPattern(effectiveValue(
                file.elasticsearch().indexPattern(),
                app.elasticsearch().indexPattern()
        ));
        elasticProperties.setAuthorizationHeader(effectiveValue(
                file.elasticsearch().authorizationHeader(),
                app.elasticsearch().authorizationHeader()
        ));
        dynatraceProperties.setBaseUrl(effectiveValue(file.dynatrace().baseUrl(), app.dynatrace().baseUrl()));
        dynatraceProperties.setApiTn(effectiveValue(file.dynatrace().apiToken(), app.dynatrace().apiToken()));
    }

    private Map<String, DomainSource> configureDomainSources(LocalWorkspaceSettingsFile file, List<String> methods) {
        var sources = new LinkedHashMap<String, DomainSource>();
        var app = application();
        sources.put("jira", configureDomainSource("jira", jiraProperties, app.jira().baseUrl(),
                file.jira().token(), file.authentication(), methods));
        sources.put("confluence", configureDomainSource("confluence", confluenceProperties, app.confluence().baseUrl(),
                file.confluence().token(), file.authentication(), methods));
        sources.put("gitLab", configureDomainSource("gitLab", gitLabProperties, app.gitLab().baseUrl(),
                file.gitLab().token(), file.authentication(), methods));
        sources.put("configDriftViewerGitLab", configureDomainSource("configDriftViewerGitLab", configDriftViewerGitLabConnection(), app.configDriftViewerGitLab().baseUrl(),
                file.configDriftViewerGitLab().token(), file.authentication(), methods));
        sources.put("elasticsearch", configureDomainSource("elasticsearch", elasticProperties, app.elasticsearch().baseUrl(),
                file.elasticsearch().authorizationHeader(), file.authentication(), methods));
        sources.put("dynatrace", configureDomainSource("dynatrace", dynatraceProperties, app.dynatrace().baseUrl(),
                file.dynatrace().apiToken(), file.authentication(), methods));
        return Map.copyOf(sources);
    }

    private DomainSource configureDomainSource(String id, DomainAuthSettings settings, String trustedBase,
                                               String localToken, Map<String, String> choices, List<String> methods) {
        String configured = normalize(settings.getDomainScriptFileName());
        String defaultMethod = methods.stream().filter(name -> name.equalsIgnoreCase(configured)).findFirst().orElse(null);
        String selection = choices.getOrDefault(id, StringUtils.hasText(localToken) ? "MANUAL" : "AUTO");
        // Keep a previously active inherited method selected if its file disappears.
        if (!"AUTO".equals(selection)) observedDefaults.remove(id);
        else if (defaultMethod != null) observedDefaults.add(id);
        else if (observedDefaults.contains(id)) defaultMethod = configured;
        String active = switch (selection) {
            case "AUTO" -> defaultMethod;
            case "MANUAL" -> null;
            default -> selection;
        };
        settings.useDomainMethod(active == null ? null : new DomainMethod(active, trustedBase,
                target -> domainCredentials.credential(id, active, target)));
        return new DomainSource(selection, defaultMethod, active);
    }

    private WorkspaceSettingsValues application() {
        if (applicationValues == null) {
            applicationValues = snapshotApplicationValues();
        }
        return applicationValues;
    }

    private WorkspaceSettingsValues snapshotApplicationValues() {
        var configDriftViewerConnection = gitLabNamedConnectionsProperties.getConnections()
                .get(CONFIG_DRIFT_VIEWER_CONNECTION_ID);
        return new WorkspaceSettingsValues(
                new AppUiSettings(normalize(uiConfigProperties.getTitle())),
                new CopilotSettings(null),
                new JiraSettings(
                        normalize(jiraProperties.getBaseUrl()),
                        normalize(jiraProperties.getTn())
                ),
                new ConfluenceSettings(
                        normalize(confluenceProperties.getBaseUrl()),
                        normalize(confluenceProperties.getTn())
                ),
                new GitLabSettings(
                        normalize(gitLabProperties.getBaseUrl()),
                        normalize(gitLabProperties.getGroup()),
                        normalize(gitLabProperties.getTn())
                ),
                new ConfigDriftViewerGitLabSettings(
                        normalize(configDriftViewerConnection != null ? configDriftViewerConnection.getBaseUrl() : null),
                        normalize(configDriftViewerConnection != null ? configDriftViewerConnection.getTn() : null)
                ),
                new ElasticsearchSettings(
                        normalize(elasticProperties.getBaseUrl()),
                        normalize(elasticProperties.getKibanaSpaceId()),
                        normalize(elasticProperties.getIndexPattern()),
                        normalize(elasticProperties.getAuthorizationHeader())
                ),
                new DynatraceSettings(
                        normalize(dynatraceProperties.getBaseUrl()),
                        normalize(dynatraceProperties.getApiTn())
                )
        );
    }

    private String manualOverride(WorkspaceSettingsUpdateRequest request, String id, String token, String applicationToken) {
        var selection = request == null || request.authentication() == null ? null : request.authentication().get(id);
        if (selection != null && !"MANUAL".equals(selection)) return null;
        return overrideValue(token, applicationToken);
    }

    private String overrideValue(String value, String applicationValue) {
        var normalized = normalize(value);
        if (!StringUtils.hasText(normalized)) {
            return null;
        }
        return Objects.equals(normalized, normalize(applicationValue)) ? null : normalized;
    }

    private String effectiveValue(String workspaceValue, String applicationValue) {
        var normalizedWorkspaceValue = normalize(workspaceValue);
        return StringUtils.hasText(normalizedWorkspaceValue)
                ? normalizedWorkspaceValue
                : normalize(applicationValue);
    }

    private String valueOrEmpty(String value) {
        var normalized = normalize(value);
        return normalized == null ? "" : normalized;
    }

    private GitLabNamedConnectionsProperties.Connection configDriftViewerGitLabConnection() {
        return gitLabNamedConnectionsProperties.getConnections().computeIfAbsent(
                CONFIG_DRIFT_VIEWER_CONNECTION_ID,
                ignored -> new GitLabNamedConnectionsProperties.Connection()
        );
    }

    private String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private record WorkspaceSettingsValues(
            AppUiSettings appUi,
            CopilotSettings copilot,
            JiraSettings jira,
            ConfluenceSettings confluence,
            GitLabSettings gitLab,
            ConfigDriftViewerGitLabSettings configDriftViewerGitLab,
            ElasticsearchSettings elasticsearch,
            DynatraceSettings dynatrace
    ) {
    }

    private record AppUiSettings(
            String title
    ) {
    }

    private record CopilotSettings(
            String localGithubToken
    ) {
    }

    private record JiraSettings(
            String baseUrl,
            String token
    ) {
    }

    private record ConfluenceSettings(
            String baseUrl,
            String token
    ) {
    }

    private record GitLabSettings(
            String baseUrl,
            String group,
            String token
    ) {
    }

    private record ConfigDriftViewerGitLabSettings(
            String baseUrl,
            String token
    ) {
    }

    private record ElasticsearchSettings(
            String baseUrl,
            String kibanaSpaceId,
            String indexPattern,
            String authorizationHeader
    ) {
    }

    private record DynatraceSettings(
            String baseUrl,
            String apiToken
    ) {
    }
}
