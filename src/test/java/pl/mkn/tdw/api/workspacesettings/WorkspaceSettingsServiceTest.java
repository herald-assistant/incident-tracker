package pl.mkn.tdw.api.workspacesettings;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.web.client.RestClient;
import pl.mkn.tdw.integrations.confluence.config.ConfluenceRestClientFactory;
import pl.mkn.tdw.integrations.dynatrace.config.DynatraceRestClientFactory;
import pl.mkn.tdw.integrations.elasticsearch.config.ElasticRestClientFactory;
import pl.mkn.tdw.integrations.elasticsearch.internal.ElasticConnectionDetails;
import pl.mkn.tdw.integrations.gitlab.config.GitLabNamedConnectionRegistry;
import pl.mkn.tdw.integrations.gitlab.config.GitLabRestClientFactory;
import pl.mkn.tdw.integrations.httpauth.DomainCredentialPort;
import pl.mkn.tdw.integrations.httpauth.adapter.script.DomainScripts;
import pl.mkn.tdw.integrations.httpauth.service.HttpAuthenticationService;
import pl.mkn.tdw.integrations.jira.config.JiraRestClientFactory;
import pl.mkn.tdw.testsupport.integrations.IntegrationRestClientBuilderFactoryTestCreator;
import org.junit.jupiter.api.Test;
import pl.mkn.tdw.api.uiconfig.UiConfigProperties;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotPatInvalidException;
import pl.mkn.tdw.integrations.confluence.config.ConfluenceProperties;
import pl.mkn.tdw.integrations.dynatrace.config.DynatraceProperties;
import pl.mkn.tdw.integrations.elasticsearch.config.ElasticProperties;
import pl.mkn.tdw.integrations.gitlab.config.GitLabNamedConnectionsProperties;
import pl.mkn.tdw.integrations.gitlab.config.GitLabProperties;
import pl.mkn.tdw.integrations.jira.config.JiraProperties;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceConfluenceSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceSettingsFile;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceSettingsStore;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsAppUiUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsConfluenceUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsCopilotUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsDynatraceUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsElasticsearchUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsGitLabUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsJiraUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsConfigDriftViewerGitLabUpdate;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsSource;
import static pl.mkn.tdw.api.workspacesettings.WorkspaceSettingsDtos.WorkspaceSettingsUpdateRequest;

class WorkspaceSettingsServiceTest {

    @Test
    void shouldRejectClassicPatWithoutSavingWorkspaceSettings() {
        var fixture = fixture();
        fixture.service.initialize();

        assertThrows(CopilotPatInvalidException.class, () -> fixture.service.saveSettings(
                new WorkspaceSettingsUpdateRequest(null, new WorkspaceSettingsCopilotUpdate("ghp_crm_classic_token"),
                        null, null, null, null, null, null, Map.of())));

        assertThat(fixture.store.saved).isEqualTo(LocalWorkspaceSettingsFile.empty());
    }

    @Test
    void shouldExposeApplicationPropertiesWhenWorkspaceSettingsAreEmpty() {
        var fixture = fixture();

        fixture.service.initialize();

        var response = fixture.service.currentSettings();

        assertThat(response.values().appUi().title().value()).isEqualTo("App workspace");
        assertThat(response.values().appUi().title().source()).isEqualTo(WorkspaceSettingsSource.APPLICATION_PROPERTIES);
        assertThat(response.values().copilot().localGithubToken().value()).isEmpty();
        assertThat(response.values().copilot().localGithubToken().secret()).isTrue();
        assertThat(response.values().jira().baseUrl().value()).isEqualTo("https://jira.crm.example.invalid");
        assertThat(response.values().jira().token().value()).isEqualTo("jira-app-token");
        assertThat(response.values().jira().token().secret()).isTrue();
        assertThat(response.values().confluence().baseUrl().value()).isEqualTo("https://confluence.crm.example.invalid");
        assertThat(response.values().confluence().token().value()).isEqualTo("confluence-app-token");
        assertThat(response.values().confluence().token().secret()).isTrue();
        assertThat(response.values().gitLab().baseUrl().value()).isEqualTo("https://gitlab.crm.example.invalid");
        assertThat(response.values().gitLab().group().value()).isEqualTo("app/group");
        assertThat(response.values().gitLab().token().value()).isEqualTo("app-token");
        assertThat(response.values().configDriftViewerGitLab().baseUrl().value())
                .isEqualTo("https://runtime-config.crm.example.invalid");
        assertThat(response.values().configDriftViewerGitLab().token().value())
                .isEqualTo("runtime-config-app-token");
        assertThat(response.values().configDriftViewerGitLab().token().secret()).isTrue();
        assertThat(response.values().elasticsearch().baseUrl().value()).isEqualTo("https://elastic.crm.example.invalid");
        assertThat(response.values().elasticsearch().kibanaSpaceId().value()).isEqualTo("default");
        assertThat(response.values().elasticsearch().indexPattern().value()).isEqualTo("logs-*");
        assertThat(response.values().elasticsearch().authorizationHeader().value()).isEqualTo("Bearer app-token");
        assertThat(response.values().elasticsearch().authorizationHeader().secret()).isTrue();
        assertThat(response.values().dynatrace().baseUrl().value()).isEqualTo("https://dynatrace.crm.example.invalid");
        assertThat(response.values().dynatrace().apiToken().value()).isEqualTo("dt0c01.app-token");
        assertThat(response.values().dynatrace().apiToken().secret()).isTrue();
        assertThat(fixture.jiraProperties.getBaseUrl()).isEqualTo("https://jira.crm.example.invalid");
        assertThat(fixture.jiraProperties.getTn()).isEqualTo("jira-app-token");
        assertThat(fixture.confluenceProperties.getBaseUrl()).isEqualTo("https://confluence.crm.example.invalid");
        assertThat(fixture.confluenceProperties.getTn()).isEqualTo("confluence-app-token");
        assertThat(fixture.gitLabProperties.getBaseUrl()).isEqualTo("https://gitlab.crm.example.invalid");
        assertThat(fixture.configDriftViewerConnection().getBaseUrl()).isEqualTo("https://runtime-config.crm.example.invalid");
        assertThat(fixture.elasticProperties.getBaseUrl()).isEqualTo("https://elastic.crm.example.invalid");
        assertThat(fixture.dynatraceProperties.getBaseUrl()).isEqualTo("https://dynatrace.crm.example.invalid");
    }

    @Test
    void shouldApplyStoredConfluenceOverridesDuringInitialization() {
        var fixture = fixture();
        fixture.store.save(new LocalWorkspaceSettingsFile(
                LocalWorkspaceSettingsFile.SCHEMA,
                LocalWorkspaceSettingsFile.VERSION,
                null,
                null,
                null,
                new LocalWorkspaceConfluenceSettings(
                        "https://confluence.workspace.example.invalid",
                        "confluence-workspace-token"
                ),
                null,
                null,
                null,
                null, Map.of()));

        fixture.service.initialize();
        var response = fixture.service.currentSettings();

        assertThat(fixture.confluenceProperties.getBaseUrl()).isEqualTo("https://confluence.workspace.example.invalid");
        assertThat(fixture.confluenceProperties.getTn()).isEqualTo("confluence-workspace-token");
        assertThat(response.values().confluence().baseUrl().applicationValue())
                .isEqualTo("https://confluence.crm.example.invalid");
        assertThat(response.values().confluence().baseUrl().source())
                .isEqualTo(WorkspaceSettingsSource.WORKSPACE_SETTINGS);
        assertThat(response.values().confluence().token().source())
                .isEqualTo(WorkspaceSettingsSource.WORKSPACE_SETTINGS);
    }

    @Test
    void shouldSaveOnlyValuesDifferentFromApplicationPropertiesAndApplyEffectiveProperties() {
        var fixture = fixture();
        fixture.service.initialize();

        var response = fixture.service.saveSettings(new WorkspaceSettingsUpdateRequest(
                new WorkspaceSettingsAppUiUpdate("Workspace override"),
                new WorkspaceSettingsCopilotUpdate("github_pat_crm_workspace_token"),
                new WorkspaceSettingsJiraUpdate(
                        "https://jira.crm.example.invalid",
                        "jira-workspace-token"
                ),
                new WorkspaceSettingsConfluenceUpdate(
                        "https://confluence.workspace.example.invalid",
                        "confluence-workspace-token"
                ),
                new WorkspaceSettingsGitLabUpdate(
                        "https://gitlab.crm.example.invalid",
                        "workspace/group",
                        "workspace-token"
                ),
                new WorkspaceSettingsConfigDriftViewerGitLabUpdate(
                        "https://runtime-config.workspace.example.invalid",
                        "runtime-config-workspace-token"
                ),
                new WorkspaceSettingsElasticsearchUpdate(
                        "https://elastic.workspace.example.invalid",
                        "default",
                        "logs-platform-*",
                        "Bearer workspace-token"
                ),
                new WorkspaceSettingsDynatraceUpdate(
                        "https://dynatrace.crm.example.invalid",
                        "dt0c01.workspace-token"
                ), Map.of()));

        assertThat(fixture.store.saved.copilot().localGithubToken()).isEqualTo("github_pat_crm_workspace_token");
        assertThat(fixture.store.saved.jira().baseUrl()).isNull();
        assertThat(fixture.store.saved.jira().token()).isEqualTo("jira-workspace-token");
        assertThat(fixture.store.saved.confluence().baseUrl()).isEqualTo("https://confluence.workspace.example.invalid");
        assertThat(fixture.store.saved.confluence().token()).isEqualTo("confluence-workspace-token");
        assertThat(fixture.store.saved.gitLab().baseUrl()).isNull();
        assertThat(fixture.store.saved.gitLab().group()).isEqualTo("workspace/group");
        assertThat(fixture.store.saved.gitLab().token()).isEqualTo("workspace-token");
        assertThat(fixture.store.saved.configDriftViewerGitLab().baseUrl())
                .isEqualTo("https://runtime-config.workspace.example.invalid");
        assertThat(fixture.store.saved.configDriftViewerGitLab().token())
                .isEqualTo("runtime-config-workspace-token");
        assertThat(fixture.store.saved.elasticsearch().baseUrl()).isEqualTo("https://elastic.workspace.example.invalid");
        assertThat(fixture.store.saved.elasticsearch().kibanaSpaceId()).isNull();
        assertThat(fixture.store.saved.elasticsearch().indexPattern()).isEqualTo("logs-platform-*");
        assertThat(fixture.store.saved.elasticsearch().authorizationHeader()).isEqualTo("Bearer workspace-token");
        assertThat(fixture.store.saved.dynatrace().baseUrl()).isNull();
        assertThat(fixture.store.saved.dynatrace().apiToken()).isEqualTo("dt0c01.workspace-token");
        assertThat(response.values().gitLab().baseUrl().source()).isEqualTo(WorkspaceSettingsSource.APPLICATION_PROPERTIES);
        assertThat(response.values().copilot().localGithubToken().source())
                .isEqualTo(WorkspaceSettingsSource.WORKSPACE_SETTINGS);
        assertThat(response.values().jira().baseUrl().source()).isEqualTo(WorkspaceSettingsSource.APPLICATION_PROPERTIES);
        assertThat(response.values().jira().token().source()).isEqualTo(WorkspaceSettingsSource.WORKSPACE_SETTINGS);
        assertThat(response.values().confluence().baseUrl().source())
                .isEqualTo(WorkspaceSettingsSource.WORKSPACE_SETTINGS);
        assertThat(response.values().confluence().token().source())
                .isEqualTo(WorkspaceSettingsSource.WORKSPACE_SETTINGS);
        assertThat(response.values().gitLab().group().source()).isEqualTo(WorkspaceSettingsSource.WORKSPACE_SETTINGS);
        assertThat(response.values().configDriftViewerGitLab().baseUrl().source())
                .isEqualTo(WorkspaceSettingsSource.WORKSPACE_SETTINGS);
        assertThat(response.values().configDriftViewerGitLab().token().source())
                .isEqualTo(WorkspaceSettingsSource.WORKSPACE_SETTINGS);
        assertThat(response.values().elasticsearch().baseUrl().source()).isEqualTo(WorkspaceSettingsSource.WORKSPACE_SETTINGS);
        assertThat(response.values().elasticsearch().kibanaSpaceId().source())
                .isEqualTo(WorkspaceSettingsSource.APPLICATION_PROPERTIES);
        assertThat(response.values().dynatrace().baseUrl().source())
                .isEqualTo(WorkspaceSettingsSource.APPLICATION_PROPERTIES);
        assertThat(response.values().dynatrace().apiToken().source())
                .isEqualTo(WorkspaceSettingsSource.WORKSPACE_SETTINGS);
        assertThat(fixture.uiConfigProperties.getTitle()).isEqualTo("Workspace override");
        assertThat(fixture.jiraProperties.getBaseUrl()).isEqualTo("https://jira.crm.example.invalid");
        assertThat(fixture.jiraProperties.getTn()).isEqualTo("jira-workspace-token");
        assertThat(fixture.confluenceProperties.getBaseUrl()).isEqualTo("https://confluence.workspace.example.invalid");
        assertThat(fixture.confluenceProperties.getTn()).isEqualTo("confluence-workspace-token");
        assertThat(fixture.gitLabProperties.getBaseUrl()).isEqualTo("https://gitlab.crm.example.invalid");
        assertThat(fixture.gitLabProperties.getGroup()).isEqualTo("workspace/group");
        assertThat(fixture.gitLabProperties.getTn()).isEqualTo("workspace-token");
        assertThat(fixture.configDriftViewerConnection().getBaseUrl())
                .isEqualTo("https://runtime-config.workspace.example.invalid");
        assertThat(fixture.configDriftViewerConnection().getTn())
                .isEqualTo("runtime-config-workspace-token");
        assertThat(fixture.elasticProperties.getBaseUrl()).isEqualTo("https://elastic.workspace.example.invalid");
        assertThat(fixture.elasticProperties.getKibanaSpaceId()).isEqualTo("default");
        assertThat(fixture.elasticProperties.getIndexPattern()).isEqualTo("logs-platform-*");
        assertThat(fixture.elasticProperties.getAuthorizationHeader()).isEqualTo("Bearer workspace-token");
        assertThat(fixture.dynatraceProperties.getBaseUrl()).isEqualTo("https://dynatrace.crm.example.invalid");
        assertThat(fixture.dynatraceProperties.getApiTn()).isEqualTo("dt0c01.workspace-token");
    }

    @Test
    void shouldClearOverrideWhenSavedValueMatchesApplicationProperties() {
        var fixture = fixture();
        fixture.service.initialize();
        fixture.service.saveSettings(new WorkspaceSettingsUpdateRequest(
                new WorkspaceSettingsAppUiUpdate("Workspace override"),
                new WorkspaceSettingsCopilotUpdate("github_pat_crm_workspace_token"),
                new WorkspaceSettingsJiraUpdate(
                        "https://jira.workspace.example.invalid",
                        "jira-workspace-token"
                ),
                new WorkspaceSettingsConfluenceUpdate(
                        "https://confluence.workspace.example.invalid",
                        "confluence-workspace-token"
                ),
                new WorkspaceSettingsGitLabUpdate("https://gitlab.workspace.example.invalid", "workspace/group", "workspace-token"),
                new WorkspaceSettingsConfigDriftViewerGitLabUpdate(
                        "https://runtime-config.workspace.example.invalid",
                        "runtime-config-workspace-token"
                ),
                new WorkspaceSettingsElasticsearchUpdate(
                        "https://elastic.workspace.example.invalid",
                        "observability",
                        "logs-platform-*",
                        "Bearer workspace-token"
                ),
                new WorkspaceSettingsDynatraceUpdate(
                        "https://dynatrace.workspace.example.invalid",
                        "dt0c01.workspace-token"
                ), Map.of()));

        var response = fixture.service.saveSettings(new WorkspaceSettingsUpdateRequest(
                new WorkspaceSettingsAppUiUpdate("App workspace"),
                new WorkspaceSettingsCopilotUpdate(""),
                new WorkspaceSettingsJiraUpdate(
                        "https://jira.crm.example.invalid",
                        "jira-app-token"
                ),
                new WorkspaceSettingsConfluenceUpdate(
                        "https://confluence.crm.example.invalid",
                        "confluence-app-token"
                ),
                new WorkspaceSettingsGitLabUpdate("https://gitlab.crm.example.invalid", "app/group", "app-token"),
                new WorkspaceSettingsConfigDriftViewerGitLabUpdate(
                        "https://runtime-config.crm.example.invalid",
                        "runtime-config-app-token"
                ),
                new WorkspaceSettingsElasticsearchUpdate(
                        "https://elastic.crm.example.invalid",
                        "default",
                        "logs-*",
                        "Bearer app-token"
                ),
                new WorkspaceSettingsDynatraceUpdate(
                        "https://dynatrace.crm.example.invalid",
                        "dt0c01.app-token"
                ), Map.of()));

        assertThat(fixture.store.saved.appUi().title()).isNull();
        assertThat(fixture.store.saved.copilot().localGithubToken()).isNull();
        assertThat(fixture.store.saved.jira().baseUrl()).isNull();
        assertThat(fixture.store.saved.jira().token()).isNull();
        assertThat(fixture.store.saved.confluence().baseUrl()).isNull();
        assertThat(fixture.store.saved.confluence().token()).isNull();
        assertThat(fixture.store.saved.gitLab().baseUrl()).isNull();
        assertThat(fixture.store.saved.gitLab().group()).isNull();
        assertThat(fixture.store.saved.gitLab().token()).isNull();
        assertThat(fixture.store.saved.configDriftViewerGitLab().baseUrl()).isNull();
        assertThat(fixture.store.saved.configDriftViewerGitLab().token()).isNull();
        assertThat(fixture.store.saved.elasticsearch().baseUrl()).isNull();
        assertThat(fixture.store.saved.elasticsearch().kibanaSpaceId()).isNull();
        assertThat(fixture.store.saved.elasticsearch().indexPattern()).isNull();
        assertThat(fixture.store.saved.elasticsearch().authorizationHeader()).isNull();
        assertThat(fixture.store.saved.dynatrace().baseUrl()).isNull();
        assertThat(fixture.store.saved.dynatrace().apiToken()).isNull();
        assertThat(response.values().appUi().title().source()).isEqualTo(WorkspaceSettingsSource.APPLICATION_PROPERTIES);
        assertThat(response.values().copilot().localGithubToken().source())
                .isEqualTo(WorkspaceSettingsSource.APPLICATION_PROPERTIES);
        assertThat(response.values().jira().token().source())
                .isEqualTo(WorkspaceSettingsSource.APPLICATION_PROPERTIES);
        assertThat(response.values().confluence().baseUrl().source())
                .isEqualTo(WorkspaceSettingsSource.APPLICATION_PROPERTIES);
        assertThat(response.values().confluence().token().source())
                .isEqualTo(WorkspaceSettingsSource.APPLICATION_PROPERTIES);
        assertThat(response.values().elasticsearch().indexPattern().source())
                .isEqualTo(WorkspaceSettingsSource.APPLICATION_PROPERTIES);
        assertThat(fixture.uiConfigProperties.getTitle()).isEqualTo("App workspace");
        assertThat(fixture.jiraProperties.getTn()).isEqualTo("jira-app-token");
        assertThat(fixture.confluenceProperties.getBaseUrl()).isEqualTo("https://confluence.crm.example.invalid");
        assertThat(fixture.confluenceProperties.getTn()).isEqualTo("confluence-app-token");
        assertThat(fixture.gitLabProperties.getGroup()).isEqualTo("app/group");
        assertThat(fixture.configDriftViewerConnection().getBaseUrl()).isEqualTo("https://runtime-config.crm.example.invalid");
        assertThat(fixture.configDriftViewerConnection().getTn()).isEqualTo("runtime-config-app-token");
        assertThat(fixture.elasticProperties.getIndexPattern()).isEqualTo("logs-*");
        assertThat(fixture.dynatraceProperties.getApiTn()).isEqualTo("dt0c01.app-token");
    }

    @Test
    void selectsInstalledMethodsAndPreservesInheritanceAcrossCopilotOnlySaveAndRestart() {
        var tokens = Mockito.mock(DomainCredentialPort.class);
        Mockito.when(tokens.scriptFiles()).thenReturn(List.of("jira.ps1"));
        var fixture = fixture(tokens);
        fixture.jiraProperties.setDomainScriptFileName("jira.ps1");
        fixture.confluenceProperties.setDomainScriptFileName("missing.ps1");
        fixture.service.initialize();
        assertThat(fixture.jiraProperties.getDomainMethod().fileName()).isEqualTo("jira.ps1");
        assertThat(fixture.confluenceProperties.getDomainMethod()).isNull();
        var result = fixture.service.saveSettings(new WorkspaceSettingsUpdateRequest(null,
                new WorkspaceSettingsCopilotUpdate("github_pat_crm_workspace_token"), null, null, null, null, null, null, Map.of()));
        assertThat(result.authentication().get("jira").selection()).isEqualTo("AUTO");
        assertThat(fixture.store.saved.authentication()).isEmpty();
        assertThat(fixture.store.saved.jira().token()).isNull();

        var restarted = fixture(tokens);
        restarted.store.save(fixture.store.saved);
        restarted.jiraProperties.setDomainScriptFileName("jira.ps1");
        restarted.service.initialize();
        assertThat(restarted.jiraProperties.getDomainMethod().fileName()).isEqualTo("jira.ps1");
        restarted.service.saveSettings(new WorkspaceSettingsUpdateRequest(null, null,
                new WorkspaceSettingsJiraUpdate(null, "manual"), null, null, null, null, null, Map.of("jira", "MANUAL")));
        assertThat(restarted.jiraProperties.getTn()).isEqualTo("manual");
        assertThat(restarted.jiraProperties.getDomainMethod()).isNull();
        restarted.service.saveSettings(new WorkspaceSettingsUpdateRequest(null, null,
                new WorkspaceSettingsJiraUpdate(null, "manual"), null, null, null, null, null, Map.of("jira", "AUTO")));
        assertThat(restarted.jiraProperties.getDomainMethod().fileName()).isEqualTo("jira.ps1");
        assertThat(restarted.store.saved.jira().token()).isNull();
        Mockito.verify(tokens, Mockito.never()).credential(ArgumentMatchers.anyString(),
                ArgumentMatchers.anyString(), ArgumentMatchers.any());
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void allSixClientsSendTokensOrScriptHeadersToTheirConfiguredApi(@TempDir Path workspace) throws Exception {
        var scripts = new DomainScripts(workspace);
        var tokens = new HttpAuthenticationService(null, null, scripts);
        var fixture = fixture(tokens);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        record Received(String path, Map<String, String> auth) {}
        var calls = new CopyOnWriteArrayList<Received>();
        server.createContext("/", exchange -> {
            try (exchange) {
                var auth = new java.util.HashMap<String, String>();
                for (String name : List.of("Authorization", "PRIVATE-TOKEN", "Cookie", "X-CSRF-Token", "X-CRM-Tenant")) {
                    var value = exchange.getRequestHeaders().getFirst(name);
                    if (value != null) auth.put(name, value);
                }
                calls.add(new Received(exchange.getRequestURI().getPath(), auth));
                exchange.sendResponseHeaders(204, -1);
            }
        });
        server.start();
        try {
            String origin = "http://127.0.0.1:" + server.getAddress().getPort();
            fixture.jiraProperties.setBaseUrl(origin);
            fixture.confluenceProperties.setBaseUrl(origin);
            fixture.gitLabProperties.setBaseUrl(origin);
            fixture.configDriftViewerConnection().setBaseUrl(origin);
            fixture.elasticProperties.setBaseUrl(origin);
            fixture.dynatraceProperties.setBaseUrl(origin);
            var connections = Map.of("jira", fixture.jiraProperties, "confluence", fixture.confluenceProperties,
                    "gitlab", fixture.gitLabProperties, "runtime", fixture.configDriftViewerConnection(),
                    "elastic", fixture.elasticProperties, "dynatrace", fixture.dynatraceProperties);
            var directory = workspace.resolve("system-assistant/domain-scripts");
            for (var entry : connections.entrySet()) {
                String name = entry.getKey();
                entry.getValue().setDomainScriptFileName(name + ".ps1");
                Files.writeString(directory.resolve(name + ".ps1"),
                        "@{token='" + name + "'; expiresAt='2099-01-01T00:00:00Z'} | ConvertTo-Json -Compress");
            }
            fixture.service.initialize();
            var builder = RestClient.builder();
            var transport = IntegrationRestClientBuilderFactoryTestCreator.create(builder);
            var git = new GitLabRestClientFactory(fixture.gitLabProperties, transport);
            var named = new GitLabNamedConnectionRegistry(fixture.gitLabNamedConnectionsProperties);
            var jira = new JiraRestClientFactory(fixture.jiraProperties, transport).create();
            var clients = Map.of("jira", jira,
                    "confluence", new ConfluenceRestClientFactory(fixture.confluenceProperties, transport).create(),
                    "gitlab", git.create(), "runtime", git.create(named.require("runtime-config")),
                    "elastic", new ElasticRestClientFactory(builder).create(
                            new ElasticConnectionDetails(origin, null, fixture.elasticProperties.getDomainMethod())),
                    "dynatrace", new DynatraceRestClientFactory(transport).create(fixture.dynatraceProperties));
            Assertions.assertThatThrownBy(() -> jira.get().uri("http://localhost:" + server.getAddress().getPort() + "/jira").retrieve().toBodilessEntity())
                    .hasMessageContaining("base-url");
            assertThat(calls).isEmpty();
            clients.forEach((id, client) -> client.get().uri(origin + "/" + id).retrieve().toBodilessEntity());
            assertThat(calls).containsExactlyInAnyOrder(
                    new Received("/jira", Map.of("Authorization", "Bearer jira")),
                    new Received("/confluence", Map.of("Authorization", "Bearer confluence")),
                    new Received("/gitlab", Map.of("PRIVATE-TOKEN", "gitlab")),
                    new Received("/runtime", Map.of("PRIVATE-TOKEN", "runtime")),
                    new Received("/elastic", Map.of("Authorization", "Bearer elastic")),
                    new Received("/dynatrace", Map.of("Authorization", "Api-Token dynatrace")));
            calls.clear();
            for (String id : clients.keySet()) {
                var script = """
                        @{
                            headers = @{ Cookie = 'crm_session=%s'; 'X-CSRF-Token' = 'crm-check'; 'X-CRM-Tenant' = 'crm-demo' }
                            expiresAt = '2099-01-01T00:00:00Z'
                        } | ConvertTo-Json -Compress
                        """;
                Files.writeString(directory.resolve(id + ".ps1"), script.formatted(id));
            }
            clients.forEach((id, client) -> client.get().uri(origin + "/" + id).retrieve().toBodilessEntity());
            assertThat(calls).containsExactlyInAnyOrderElementsOf(clients.keySet().stream().map(id ->
                    new Received("/" + id, Map.of("Cookie", "crm_session=" + id, "X-CSRF-Token", "crm-check",
                            "X-CRM-Tenant", "crm-demo"))).toList());
            Files.writeString(directory.resolve("jira.ps1"), "@{token='updated'} | ConvertTo-Json -Compress");
            jira.get().uri(origin + "/jira").retrieve().toBodilessEntity();
            assertThat(calls.get(6)).isEqualTo(new Received("/jira", Map.of("Authorization", "Bearer updated")));
            Files.delete(directory.resolve("jira.ps1"));
            Assertions.assertThatThrownBy(() -> jira.get().uri(origin + "/jira").retrieve().toBodilessEntity())
                    .hasMessageContaining("Niedostępna metoda domenowa");
            assertThat(calls).hasSize(7);
        } finally { server.stop(0); }
    }

    private Fixture fixture() {
        return fixture(Mockito.mock(DomainCredentialPort.class));
    }

    private Fixture fixture(DomainCredentialPort tokens) {
        var uiConfigProperties = new UiConfigProperties();
        uiConfigProperties.setTitle("App workspace");
        var jiraProperties = new JiraProperties();
        jiraProperties.setBaseUrl("https://jira.crm.example.invalid");
        jiraProperties.setTn("jira-app-token");
        var confluenceProperties = new ConfluenceProperties();
        confluenceProperties.setBaseUrl("https://confluence.crm.example.invalid");
        confluenceProperties.setTn("confluence-app-token");
        var gitLabProperties = new GitLabProperties();
        gitLabProperties.setBaseUrl("https://gitlab.crm.example.invalid");
        gitLabProperties.setGroup("app/group");
        gitLabProperties.setTn("app-token");
        var gitLabNamedConnectionsProperties = new GitLabNamedConnectionsProperties();
        var configDriftViewerConnection = new GitLabNamedConnectionsProperties.Connection();
        configDriftViewerConnection.setBaseUrl("https://runtime-config.crm.example.invalid");
        configDriftViewerConnection.setTn("runtime-config-app-token");
        gitLabNamedConnectionsProperties.getConnections().put("runtime-config", configDriftViewerConnection);
        var elasticProperties = new ElasticProperties();
        elasticProperties.setBaseUrl("https://elastic.crm.example.invalid");
        elasticProperties.setKibanaSpaceId("default");
        elasticProperties.setIndexPattern("logs-*");
        elasticProperties.setAuthorizationHeader("Bearer app-token");
        var dynatraceProperties = new DynatraceProperties();
        dynatraceProperties.setBaseUrl("https://dynatrace.crm.example.invalid");
        dynatraceProperties.setApiTn("dt0c01.app-token");
        var store = new InMemoryLocalWorkspaceSettingsStore();
        return new Fixture(
                uiConfigProperties,
                jiraProperties,
                confluenceProperties,
                gitLabProperties,
                gitLabNamedConnectionsProperties,
                elasticProperties,
                dynatraceProperties,
                store,
                new WorkspaceSettingsService(
                        store,
                        uiConfigProperties,
                        jiraProperties,
                        confluenceProperties,
                        gitLabProperties,
                        gitLabNamedConnectionsProperties,
                        elasticProperties,
                        dynatraceProperties, tokens)
        );
    }

    private record Fixture(
            UiConfigProperties uiConfigProperties,
            JiraProperties jiraProperties,
            ConfluenceProperties confluenceProperties,
            GitLabProperties gitLabProperties,
            GitLabNamedConnectionsProperties gitLabNamedConnectionsProperties,
            ElasticProperties elasticProperties,
            DynatraceProperties dynatraceProperties,
            InMemoryLocalWorkspaceSettingsStore store,
            WorkspaceSettingsService service
    ) {

        private GitLabNamedConnectionsProperties.Connection configDriftViewerConnection() {
            return gitLabNamedConnectionsProperties.getConnections().get("runtime-config");
        }
    }

    private static final class InMemoryLocalWorkspaceSettingsStore implements LocalWorkspaceSettingsStore {

        private LocalWorkspaceSettingsFile saved = LocalWorkspaceSettingsFile.empty();

        @Override
        public LocalWorkspaceSettingsFile read() {
            return saved;
        }

        @Override
        public LocalWorkspaceSettingsFile save(LocalWorkspaceSettingsFile settings) {
            saved = settings;
            return saved;
        }

        @Override
        public boolean enabled() {
            return true;
        }

        @Override
        public Path settingsPath() {
            return Path.of(".tdw/settings");
        }
    }
}
