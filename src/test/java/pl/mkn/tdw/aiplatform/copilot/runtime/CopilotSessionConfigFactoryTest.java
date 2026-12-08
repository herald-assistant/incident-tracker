package pl.mkn.tdw.aiplatform.copilot.runtime;

import com.github.copilot.SystemMessageMode;
import com.github.copilot.rpc.PermissionHandler;
import com.github.copilot.rpc.PermissionRequest;
import com.github.copilot.rpc.PermissionRequestResultKind;
import com.github.copilot.rpc.PreToolUseHookInput;
import com.github.copilot.rpc.SectionOverrideAction;
import com.github.copilot.rpc.SystemMessageSections;
import com.github.copilot.rpc.ToolDefinition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.mkn.tdw.aiplatform.copilot.tools.output.CopilotToolOutputReader;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import pl.mkn.tdw.testsupport.copilot.CopilotSessionConfigFactoryTestCreator;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CopilotSessionConfigFactoryTest {

    @TempDir
    Path crmWorkspace;

    @Test
    void shouldRegisterSharedOutputReaderInCreateAndResumeWithoutSkills() throws Exception {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);
        var request = new CopilotSessionConfigRequest("crm-output-session", List.of(), List.of(),
                CopilotModelSelection.DEFAULT, null, false).withDurableSystemInstructions("Analyze CRM contacts.");
        var create = factory.sessionConfig(request);
        var resume = factory.resumeSessionConfig(request);
        var name = CopilotToolOutputReader.TOOL_NAME;

        assertEquals(List.of(name), create.getAvailableTools());
        assertEquals(create.getAvailableTools(), resume.getAvailableTools());
        assertEquals(name, create.getTools().get(0).name());
        assertEquals(name, resume.getTools().get(0).name());
        assertNull(create.getLargeOutput().getMaxSizeBytes());
        assertNull(resume.getLargeOutput().getMaxSizeBytes());
        assertNull(create.getLargeOutput().getEnabled());
        assertNull(resume.getLargeOutput().getEnabled());
        assertEquals(properties.resolvedToolOutputDirectory().toString(), create.getLargeOutput().getOutputDirectory());
        assertEquals(create.getLargeOutput().getOutputDirectory(), resume.getLargeOutput().getOutputDirectory());
        assertEquals("allow", resume.getHooks().getOnPreToolUse()
                .handle(new PreToolUseHookInput().setToolName(name), null).join().permissionDecision());
        assertEquals("deny", create.getHooks().getOnPreToolUse()
                .handle(new PreToolUseHookInput().setToolName("view"), null).join().permissionDecision());
        assertTrue(create.getSystemMessage().getContent().contains("\n\nAnalyze CRM contacts.\n\n"));
        assertTrue(create.getSystemMessage().getContent().contains(name));
        assertEquals(create.getSystemMessage().getContent(), resume.getSystemMessage().getContent());
    }

    @Test
    void shouldBuildClientOptionsAndSessionConfig() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        properties.setWorkingDirectory("C:\\workspace");
        properties.setCliPath("C:\\tools\\copilot.exe");
        properties.setGithubHost("crm.ghe.com");
        properties.setClientName("incidenttracker-test");
        properties.setModel("gpt-5.4");
        properties.setReasoningEffort("medium");
        properties.setDisabledSkills(List.of("incident-code-grounding"));
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);
        var tools = tools("gitlab_find_flow_context", "gitlab_read_repository_file_chunk");

        var clientOptions = factory.clientOptions();
        var sessionConfigRequest = new CopilotSessionConfigRequest(
                sessionId(),
                tools,
                List.of("gitlab_find_flow_context"),
                CopilotModelSelection.DEFAULT,
                "Use only the enabled test tools."
        );
        var sessionConfig = factory.sessionConfig(sessionConfigRequest);
        var resumeSessionConfig = factory.resumeSessionConfig(sessionConfigRequest);

        assertEquals(List.of("gitlab_find_flow_context", "skill"), sessionConfigRequest.effectiveAvailableToolNames());
        assertEquals(true, sessionConfigRequest.skillToolAvailable());
        assertEquals("C:\\tools\\copilot.exe", clientOptions.getCliPath());
        assertEquals("C:\\workspace", clientOptions.getCwd());
        assertEquals(crmWorkspace.toString(), clientOptions.getCopilotHome());
        assertEquals(Boolean.FALSE, clientOptions.getUseLoggedInUser().orElseThrow());
        assertEquals("github_pat_crm_test_token", clientOptions.getGithubToken());
        assertEquals("crm.ghe.com", clientOptions.getEnvironment().get("GH_HOST"));
        assertEquals("crm.ghe.com", clientOptions.getEnvironment().get("COPILOT_GH_HOST"));
        System.getenv().forEach((name, value) -> {
            if (!name.equals("GH_HOST") && !name.equals("COPILOT_GH_HOST")) {
                assertTrue(Objects.equals(value, clientOptions.getEnvironment().get(name)),
                        () -> "Inherited environment variable changed: " + name);
            }
        });
        assertNull(clientOptions.getTelemetry());
        assertEquals("analysis-123", sessionConfig.getSessionId());
        assertEquals("incidenttracker-test", sessionConfig.getClientName());
        assertEquals("C:\\workspace", sessionConfig.getWorkingDirectory());
        assertFalse(sessionConfig.isStreaming());
        assertEquals(tools, sessionConfig.getTools().subList(0, tools.size()));
        assertEquals(List.of("gitlab_find_flow_context", "skill", CopilotToolOutputReader.TOOL_NAME),
                sessionConfig.getAvailableTools());
        assertEquals(
                List.of(properties.resolvedSkillDirectory().toString()),
                sessionConfig.getSkillDirectories()
        );
        assertEquals(List.of("incident-code-grounding"), sessionConfig.getDisabledSkills());
        assertEquals("gpt-5.4", sessionConfig.getModel());
        assertEquals("medium", sessionConfig.getReasoningEffort());
        assertEquals(SystemMessageMode.REPLACE, sessionConfig.getSystemMessage().getMode());
        var content = sessionConfig.getSystemMessage().getContent();
        assertTrue(content.startsWith("Działaj w zakresie zadania"));
        assertTrue(content.contains("wstrzymaj operację"));
        assertTrue(content.contains("Nie ujawniaj poświadczeń"));
        assertTrue(content.endsWith(CopilotToolOutputReader.instructions(null)));
        assertEquals(true, sessionConfig.getInfiniteSessions().getEnabled().orElseThrow());
        assertEquals(0.95D, sessionConfig.getInfiniteSessions()
                .getBackgroundCompactionThreshold().orElseThrow());
        assertEquals(0.98D, sessionConfig.getInfiniteSessions()
                .getBufferExhaustionThreshold().orElseThrow());
        assertEquals(PermissionHandler.APPROVE_ALL, sessionConfig.getOnPermissionRequest());
        assertNotNull(sessionConfig.getHooks());
        assertEquals("incidenttracker-test", resumeSessionConfig.getClientName());
        assertEquals("C:\\workspace", resumeSessionConfig.getWorkingDirectory());
        assertFalse(resumeSessionConfig.isStreaming());
        assertEquals(tools, resumeSessionConfig.getTools().subList(0, tools.size()));
        assertEquals(sessionConfig.getAvailableTools(), resumeSessionConfig.getAvailableTools());
        assertEquals(
                List.of(properties.resolvedSkillDirectory().toString()),
                resumeSessionConfig.getSkillDirectories()
        );
        assertEquals(List.of("incident-code-grounding"), resumeSessionConfig.getDisabledSkills());
        assertEquals("gpt-5.4", resumeSessionConfig.getModel());
        assertEquals("medium", resumeSessionConfig.getReasoningEffort());
        assertEquals(SystemMessageMode.REPLACE, resumeSessionConfig.getSystemMessage().getMode());
        assertEquals(sessionConfig.getSystemMessage().getContent(), resumeSessionConfig.getSystemMessage().getContent());
        assertEquals(true, resumeSessionConfig.getInfiniteSessions().getEnabled().orElseThrow());
        assertEquals(0.95D, resumeSessionConfig.getInfiniteSessions()
                .getBackgroundCompactionThreshold().orElseThrow());
        assertEquals(0.98D, resumeSessionConfig.getInfiniteSessions()
                .getBufferExhaustionThreshold().orElseThrow());
        assertEquals(PermissionHandler.APPROVE_ALL, resumeSessionConfig.getOnPermissionRequest());
        assertNotNull(resumeSessionConfig.getHooks());

        var allowedToolDecision = sessionConfig.getHooks().getOnPreToolUse()
                .handle(new PreToolUseHookInput().setToolName("gitlab_find_flow_context"), null)
                .join();
        var deniedToolDecision = sessionConfig.getHooks().getOnPreToolUse()
                .handle(new PreToolUseHookInput().setToolName("read_file"), null)
                .join();
        var skillToolDecision = sessionConfig.getHooks().getOnPreToolUse()
                .handle(new PreToolUseHookInput().setToolName("skill"), null)
                .join();
        var resumeDeniedToolDecision = resumeSessionConfig.getHooks().getOnPreToolUse()
                .handle(new PreToolUseHookInput().setToolName("read_file"), null)
                .join();

        assertEquals("allow", allowedToolDecision.permissionDecision());
        assertEquals("deny", deniedToolDecision.permissionDecision());
        assertEquals("allow", skillToolDecision.permissionDecision());
        assertEquals("deny", resumeDeniedToolDecision.permissionDecision());
    }

    @Test
    void shouldReplaceCliInstructionsWithFeatureAndPlatformInstructionsForCreateAndResume() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        properties.setWorkingDirectory("C:\\workspace");
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);
        var instructions = "Synthetic CRM response contract that must survive session compaction.";
        var request = new CopilotSessionConfigRequest(
                sessionId(),
                List.of(),
                List.of(),
                CopilotModelSelection.DEFAULT,
                null
        ).withDurableSystemInstructions(instructions);

        var sessionConfig = factory.sessionConfig(request);
        var resumeSessionConfig = factory.resumeSessionConfig(request);

        assertEquals(SystemMessageMode.REPLACE, sessionConfig.getSystemMessage().getMode());
        assertTrue(sessionConfig.getSystemMessage().getContent().endsWith("\n\n" + instructions + "\n\n" + CopilotToolOutputReader.instructions(null)));
        assertEquals(SystemMessageMode.REPLACE, resumeSessionConfig.getSystemMessage().getMode());
        assertEquals(sessionConfig.getSystemMessage().getContent(), resumeSessionConfig.getSystemMessage().getContent());
    }

    @Test
    void usesNativeToolInstructionsAndExplicitPolicyOnCreateAndResume() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);
        var standard = new CopilotSessionConfigRequest("crm-contact", List.of(), List.of(),
                CopilotModelSelection.DEFAULT, null, false).withDurableSystemInstructions("Work with CRM contacts.");
        var efficiency = "Batch independent CRM operations.";
        var request = standard.withNativeToolInstructions(efficiency);
        var expectedRuntime = CopilotSessionConfigFactory.systemMessage(standard).getContent();

        for (var system : List.of(factory.sessionConfig(request).getSystemMessage(),
                factory.resumeSessionConfig(request).getSystemMessage())) {
            assertEquals(SystemMessageMode.CUSTOMIZE, system.getMode());
            assertNull(system.getContent());
            var sections = system.getSections();
            assertFalse(sections.containsKey(SystemMessageSections.TOOL_INSTRUCTIONS));
            var runtime = sections.get(SystemMessageSections.RUNTIME_INSTRUCTIONS);
            assertEquals(SectionOverrideAction.REPLACE, runtime.getAction());
            assertEquals(expectedRuntime, runtime.getContent());
            var toolEfficiency = sections.get(SystemMessageSections.TOOL_EFFICIENCY);
            assertEquals(SectionOverrideAction.REPLACE, toolEfficiency.getAction());
            assertEquals(efficiency, toolEfficiency.getContent());
            for (var section : List.of(SystemMessageSections.IDENTITY, SystemMessageSections.ENVIRONMENT_CONTEXT,
                    SystemMessageSections.CODE_CHANGE_RULES, SystemMessageSections.GUIDELINES, SystemMessageSections.SAFETY,
                    SystemMessageSections.CUSTOM_INSTRUCTIONS, SystemMessageSections.LAST_INSTRUCTIONS)) {
                assertEquals(SectionOverrideAction.REMOVE, sections.get(section).getAction(), section);
            }
        }
    }

    @Test
    void shouldDisableSkillDirectoriesWithoutRemovingOtherFeatureTools() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        properties.setWorkingDirectory("C:\\workspace");
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);
        var request = new CopilotSessionConfigRequest(
                sessionId(),
                List.of(),
                List.of("gitlab_read_repository_file"),
                CopilotModelSelection.DEFAULT,
                "Only the feature allowlist is available.",
                false
        );

        var sessionConfig = factory.sessionConfig(request);
        var resumeSessionConfig = factory.resumeSessionConfig(request);
        var deniedSkillDecision = sessionConfig.getHooks().getOnPreToolUse()
                .handle(new PreToolUseHookInput().setToolName("skill"), null)
                .join();
        var resumeDeniedSkillDecision = resumeSessionConfig.getHooks().getOnPreToolUse()
                .handle(new PreToolUseHookInput().setToolName("skill"), null)
                .join();

        assertEquals(List.of("gitlab_read_repository_file"), request.effectiveAvailableToolNames());
        assertFalse(request.skillToolAvailable());
        assertEquals(List.of("gitlab_read_repository_file", CopilotToolOutputReader.TOOL_NAME), sessionConfig.getAvailableTools());
        assertEquals(List.of(), sessionConfig.getSkillDirectories());
        assertEquals(sessionConfig.getAvailableTools(), resumeSessionConfig.getAvailableTools());
        assertEquals(List.of(), resumeSessionConfig.getSkillDirectories());
        assertEquals("deny", deniedSkillDecision.permissionDecision());
        assertEquals("deny", resumeDeniedSkillDecision.permissionDecision());
    }

    @Test
    void shouldEnableToolSearchOnlyWhenToolsRequestDeferral() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        properties.getToolSearch().setDeferThreshold(3);
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);
        var deferred = tools("crm_find_contact").stream()
                .map(tool -> tool.defer(com.github.copilot.rpc.ToolDefer.AUTO)).toList();
        var request = new CopilotSessionConfigRequest("crm-defer-session", deferred, List.of("crm_find_contact"),
                CopilotModelSelection.DEFAULT, null, false);
        var plain = new CopilotSessionConfigRequest("crm-plain-session", tools("crm_find_contact"),
                List.of("crm_find_contact"), CopilotModelSelection.DEFAULT, null, false);

        var create = factory.sessionConfig(request);
        var resume = factory.resumeSessionConfig(request);

        for (var toolSearch : List.of(create.getToolSearch(), resume.getToolSearch())) {
            assertTrue(toolSearch.getEnabled());
            assertEquals(3, toolSearch.getDeferThreshold());
        }
        assertTrue(create.getAvailableTools().contains("tool_search_tool"));
        assertEquals(create.getAvailableTools(), resume.getAvailableTools());
        assertEquals("allow", create.getHooks().getOnPreToolUse()
                .handle(new PreToolUseHookInput().setToolName("tool_search_tool"), null).join().permissionDecision());
        assertEquals(com.github.copilot.rpc.ToolDefer.AUTO, create.getTools().get(0).defer());

        var plainConfig = factory.sessionConfig(plain);
        assertNull(plainConfig.getToolSearch());
        assertFalse(plainConfig.getAvailableTools().contains("tool_search_tool"));
    }

    @Test
    void shouldRejectNegativeToolSearchDeferThreshold() {
        var properties = new CopilotSdkProperties();
        properties.getToolSearch().setDeferThreshold(-1);

        assertThrows(IllegalStateException.class, properties::validateContextManagementConfiguration);
    }

    @Test
    void shouldRejectBlankCopilotHome() {
        var properties = new CopilotSdkProperties();
        properties.setWorkingDirectory("C:\\workspace");
        properties.setCopilotHome(" ");
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);

        assertThrows(IllegalStateException.class, factory::clientOptions);
    }

    @Test
    void shouldRejectCompactionThresholdThatDoesNotLeaveRoomForRuntimeUpgrade() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        properties.setWorkingDirectory("C:\\workspace");
        properties.getContextTier().setRuntimeUsageThreshold(0.95D);
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);

        var failure = assertThrows(IllegalStateException.class, () -> factory.sessionConfig(
                new CopilotSessionConfigRequest(
                        sessionId(),
                        List.of(),
                        List.of(),
                        CopilotModelSelection.DEFAULT,
                        null
                )
        ));

        assertEquals(
                "analysis.ai.copilot.context-tier.runtime-usage-threshold must be lower than "
                        + "analysis.ai.copilot.infinite-sessions.background-compaction-threshold",
                failure.getMessage()
        );
    }

    @Test
    void shouldRejectBufferThresholdThatDoesNotFollowBackgroundCompaction() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        properties.setWorkingDirectory("C:\\workspace");
        properties.getInfiniteSessions().setBufferExhaustionThreshold(0.95D);
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);

        var failure = assertThrows(IllegalStateException.class, () -> factory.resumeSessionConfig(
                new CopilotSessionConfigRequest(
                        sessionId(),
                        List.of(),
                        List.of(),
                        CopilotModelSelection.DEFAULT,
                        null
                )
        ));

        assertEquals(
                "analysis.ai.copilot.infinite-sessions.background-compaction-threshold must be lower than "
                        + "analysis.ai.copilot.infinite-sessions.buffer-exhaustion-threshold",
                failure.getMessage()
        );
    }

    @Test
    void shouldPreferRequestAiOptionsOverConfiguredDefaults() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        properties.setWorkingDirectory("C:\\workspace");
        properties.setModel("gpt-5.4");
        properties.setReasoningEffort("medium");
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);

        var sessionConfig = factory.sessionConfig(new CopilotSessionConfigRequest(
                sessionId(),
                List.of(),
                List.of(),
                new CopilotModelSelection("gpt-5.3-codex", "high"),
                null
        ));

        assertEquals("gpt-5.3-codex", sessionConfig.getModel());
        assertEquals("high", sessionConfig.getReasoningEffort());
    }

    @Test
    void shouldNotApplyConfiguredReasoningEffortToExplicitModelWithoutOverride() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        properties.setWorkingDirectory("C:\\workspace");
        properties.setModel("gpt-5.4");
        properties.setReasoningEffort("medium");
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);
        var request = new CopilotSessionConfigRequest(
                sessionId(),
                List.of(),
                List.of(),
                new CopilotModelSelection("gpt-basic", null),
                null
        );

        var sessionConfig = factory.sessionConfig(request);
        var resumeSessionConfig = factory.resumeSessionConfig(request);

        assertEquals("gpt-basic", sessionConfig.getModel());
        assertNull(sessionConfig.getReasoningEffort());
        assertEquals("gpt-basic", resumeSessionConfig.getModel());
        assertNull(resumeSessionConfig.getReasoningEffort());
    }

    @Test
    void shouldUseGithubTokenWhenProvided() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        properties.setWorkingDirectory("C:\\workspace");
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties, "github_pat_crm_selected_token");

        var clientOptions = factory.clientOptions();

        assertEquals("github_pat_crm_selected_token", clientOptions.getGithubToken());
        assertEquals(Boolean.FALSE, clientOptions.getUseLoggedInUser().orElseThrow());
    }

    @Test
    void usesSessionIdAsTheExportFilenameAndSkipsClientsWithoutASession() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        var settings = properties.getTelemetry();
        var directory = crmWorkspace.resolve("telemetry");
        settings.setDirectory(directory);
        settings.setEnabled(true);
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);
        var auth = pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotRunAuth.localToken();
        var sessionId = "system-assistant-" + java.util.UUID.randomUUID();
        assertEquals(directory.resolve(sessionId + ".jsonl").toString(),
                factory.clientOptions(auth, sessionId).getTelemetry().getFilePath());
        for (var unsafe : List.of("../outside", "NUL", "COM1.trace", "x".repeat(250))) {
            var path = settings.fileForSession(unsafe);
            assertEquals(directory, path.getParent());
            assertTrue(path.getFileName().toString().startsWith("~"));
            assertEquals(path, settings.fileForSession(unsafe));
        }
        var administrative = factory.clientOptions(auth);
        assertNull(administrative.getTelemetry());
        assertEquals("false", administrative.getEnvironment().get("COPILOT_OTEL_ENABLED"));
        settings.setEnabled(false);
        var disabled = factory.clientOptions(auth, sessionId);
        assertNull(disabled.getTelemetry());
        assertEquals("false", disabled.getEnvironment().get("COPILOT_OTEL_ENABLED"));
    }

    @Test
    void shouldConfigureOptInCliOtlpExportWithoutContentCapture() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        properties.setWorkingDirectory("C:\\workspace");
        properties.getTelemetry().setEnabled(true);
        properties.getTelemetry().setExporterType(CopilotSdkProperties.Telemetry.ExporterType.OTLP_HTTP);
        properties.getTelemetry().setOtlpEndpoint("  http://127.0.0.1:8081  ");
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);

        var telemetry = factory.clientOptions().getTelemetry();

        assertNotNull(telemetry);
        assertEquals("http://127.0.0.1:8081", telemetry.getOtlpEndpoint());
        assertEquals("otlp-http", telemetry.getExporterType());
        assertEquals("team-delivery-workspace", telemetry.getSourceName());
        assertEquals(false, telemetry.getCaptureContent().orElseThrow());
    }

    @Test
    void shouldCaptureContentOnlyWhenExplicitlyEnabled() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        properties.setWorkingDirectory("C:\\workspace");
        properties.getTelemetry().setEnabled(true);
        properties.getTelemetry().setExporterType(CopilotSdkProperties.Telemetry.ExporterType.OTLP_HTTP);
        properties.getTelemetry().setOtlpEndpoint("http://127.0.0.1:8081");
        properties.getTelemetry().setCaptureContent(true);

        var telemetry = CopilotSessionConfigFactoryTestCreator.create(properties)
                .clientOptions().getTelemetry();

        assertNotNull(telemetry);
        assertEquals(true, telemetry.getCaptureContent().orElseThrow());
    }

    @Test
    void shouldRejectMissingOrInvalidOtlpBaseUrlWhenEnabled() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        properties.setWorkingDirectory("C:\\workspace");
        properties.getTelemetry().setEnabled(true);
        properties.getTelemetry().setExporterType(CopilotSdkProperties.Telemetry.ExporterType.OTLP_HTTP);
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);

        assertThrows(IllegalStateException.class, factory::clientOptions);
        for (var endpoint : List.of(
                "ftp://127.0.0.1:8081",
                "http://user:password@127.0.0.1:8081",
                "http://127.0.0.1:8081?token=value",
                "http://127.0.0.1:8081/v1/traces"
        )) {
            properties.getTelemetry().setOtlpEndpoint(endpoint);
            assertThrows(IllegalStateException.class, factory::clientOptions);
        }
    }

    @Test
    void shouldConfigureDenyAllPermissionHandlerWhenRequested() {
        var properties = new CopilotSdkProperties();
        properties.setCopilotHome(crmWorkspace.toString());
        properties.setWorkingDirectory("C:\\workspace");
        properties.setPermissionMode(CopilotSdkProperties.PermissionMode.DENY_ALL);
        var factory = CopilotSessionConfigFactoryTestCreator.create(properties);

        var sessionConfig = factory.sessionConfig(new CopilotSessionConfigRequest(
                sessionId(),
                List.of(),
                List.of(),
                CopilotModelSelection.DEFAULT,
                null
        ));

        var decision = sessionConfig.getOnPermissionRequest()
                .handle(new PermissionRequest(), null)
                .join();

        assertEquals(PermissionRequestResultKind.DENIED_BY_RULES.toString(), decision.getKind());
        assertEquals(List.of("skill", CopilotToolOutputReader.TOOL_NAME), sessionConfig.getAvailableTools());
        assertEquals(
                List.of(properties.resolvedSkillDirectory().toString()),
                sessionConfig.getSkillDirectories()
        );
        assertEquals(List.of(), sessionConfig.getDisabledSkills());
    }

    private String sessionId() {
        return "analysis-123";
    }

    private List<ToolDefinition> tools(String... names) {
        return List.of(names).stream().map(name -> ToolDefinition.createSkipPermission(
                name,
                name,
                Map.of("type", "object", "properties", Map.of()),
                invocation -> CompletableFuture.completedFuture(Map.of("status", "ok"))
        )).toList();
    }

}
