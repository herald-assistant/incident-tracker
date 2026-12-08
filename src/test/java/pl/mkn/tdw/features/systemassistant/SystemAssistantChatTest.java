package pl.mkn.tdw.features.systemassistant;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import pl.mkn.tdw.agenttools.openapi.OpenApiToolSetFactory;
import pl.mkn.tdw.aiplatform.copilot.tools.CopilotSdkToolFactory;
import pl.mkn.tdw.aiplatform.copilot.tools.CopilotToolInvocationHandler;
import pl.mkn.tdw.features.systemassistant.ai.*;
import pl.mkn.tdw.features.systemassistant.ai.SystemAssistantAiPort.TurnAttachments;
import pl.mkn.tdw.features.systemassistant.chat.SystemAssistantConversationService;
import pl.mkn.tdw.features.systemassistant.config.SystemAssistantConfigurationService;
import pl.mkn.tdw.features.systemassistant.config.SystemAssistantProfileResources;
import pl.mkn.tdw.features.systemassistant.contract.*;
import pl.mkn.tdw.integrations.openapi.contract.OpenApiExecution;
import pl.mkn.tdw.integrations.openapi.service.OpenApiImporter;
import pl.mkn.tdw.shared.ai.*;
import pl.mkn.tdw.shared.evidence.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;

class SystemAssistantChatTest {
    @org.junit.jupiter.api.io.TempDir java.nio.file.Path workspace;
    private SystemAssistantConversationService service(SystemAssistantConfigurationService configurations, SystemAssistantAiPort ai) {
        return new SystemAssistantConversationService(configurations, ai, SystemAssistantTestSupport.history(workspace),
                new pl.mkn.tdw.localworkspace.analysisruns.LocalAnalysisRunOperationGuard(), mock(pl.mkn.tdw.integrations.httpauth.OidcLoginPort.class));
    }

    @Test
    void httpAcceptsOneTurnAndRetainsEvidenceWhenAiFails() throws Exception {
        var entered = new CountDownLatch(1); var release = new CountDownLatch(1);
        var ai = mock(SystemAssistantAiPort.class);
        when(ai.answer(any(), any(), any(), any(), any(), any(), any(), any())).thenAnswer(invocation -> {
            Consumer<AnalysisEvidenceSection> sink = invocation.getArgument(5);
            sink.accept(new AnalysisEvidenceSection("openapi", "call", List.of(new AnalysisEvidenceItem("saved", List.of()))));
            entered.countDown(); release.await(5, TimeUnit.SECONDS);
            throw new IllegalStateException("synthetic failure after tool call");
        });
        var service = service(SystemAssistantTestSupport.configuration((id, yaml) -> List.of()), ai);
        try {
            var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(
                    new pl.mkn.tdw.features.systemassistant.api.SystemAssistantConversationController(service))
                    .setControllerAdvice(new pl.mkn.tdw.api.ApiExceptionHandler()).build();
            var base = "/api/system-assistant/conversations";
            var created = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(base)
                    .contentType("application/json").content("{}"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated()).andReturn();
            var id = new ObjectMapper().readTree(created.getResponse().getContentAsString()).path("id").asText();
            var messages = base + "/" + id + "/messages";
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(messages)
                    .contentType("application/json").content("{\"message\":\"Demo\",\"profileId\":\"test_profile\"}"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isAccepted());
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(messages)
                    .contentType("application/json").content("{\"message\":\"Duplicate\",\"profileId\":\"test_profile\"}"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isConflict());
            release.countDown();
            await().atMost(5, TimeUnit.SECONDS).until(() -> !service.get(id).busy());
            var failed = service.get(id).messages().get(1);
            assertThat(failed.status()).isEqualTo("FAILED");
            assertThat(failed.toolEvidenceSections()).hasSize(1);
            assertThat(failed.errorMessage()).doesNotContain("synthetic failure");
        } finally { release.countDown(); service.close(); }
    }

    private SystemAssistantConfiguration config(String instructions) {
        return SystemAssistantTestSupport.config(List.of(), List.of(new SystemAssistantConfiguration.Skill("demo", "Demo", "Procedura testowa", instructions)));
    }
    private SystemAssistantMessageRequest message(String text) { return new SystemAssistantMessageRequest(text, "test_profile", null, null, null); }

    @Test
    void freezesTheFullPageUrlPerTurnAndPreservesTheOpeningPageInHistory() {
        var seen = new CopyOnWriteArrayList<String>();
        var prompts = new SystemAssistantPrompt(new ObjectMapper());
        var ai = mock(SystemAssistantAiPort.class);
        when(ai.answer(any(), any(), any(), any(), any(), any(), any(), any())).thenAnswer(call -> {
            SystemAssistantMessageRequest turn = call.getArgument(4);
            TurnAttachments files = call.getArgument(7);
            seen.add(prompts.message(call.getArgument(2), turn, files.currentMessage()));
            return new SystemAssistantAiPort.Reply("OK", null);
        });
        var a = new SystemAssistantMessageRequest.CurrentPage("https://crm.example", "/cases/1",
                "https://crm.example/cases/1?tab=one#row", "Ekran A", "2026-11-26T10:00:00Z");
        var b = new SystemAssistantMessageRequest.CurrentPage(a.origin(), "/cases/2",
                "https://crm.example/cases/2?id=a%2Fb&id=c#details", "Ekran B", a.capturedAt());
        var service = service(SystemAssistantTestSupport.configuration((id, yaml) -> List.of()), ai);
        try {
            var id = service.create(a.openingContext()).id();
            for (var page : List.of(a, b)) {
                service.send(id, new SystemAssistantMessageRequest("Opisz ekran", "test_profile", null, null, page));
                await().until(() -> !service.get(id).busy());
            }
            assertThat(seen).hasSize(2);
            assertThat(seen.get(0)).contains(a.url()).doesNotContain(b.url());
            assertThat(seen.get(1)).contains(b.url(), b.title()).doesNotContain(a.url());
            var invalid = new SystemAssistantMessageRequest.CurrentPage(a.origin(), a.pathname(), b.url(), a.title(), a.capturedAt());
            assertThatThrownBy(() -> service.send(id, new SystemAssistantMessageRequest("Dalej", "test_profile", null, null, invalid)))
                    .isInstanceOf(SystemAssistantException.class);
            assertThat(service.get(id).messages()).hasSize(4);
            assertThat(service.get(id).pageContext()).isEqualTo(a.openingContext());
        } finally { service.close(); }
    }

    @Test
    void preservesLongMessagesAndToolEvidenceWithoutReplayingThemInFollowUps() throws Exception {
        var mapper = new ObjectMapper();
        var prompts = new SystemAssistantPrompt(mapper);
        var longMessage = "Pytanie " + "ą".repeat(13_000) + " KONIEC_WIADOMOSCI";
        var longResult = "Wynik " + "ż".repeat(120_000) + " KONIEC_WYNIKU";
        var seenPrompts = new CopyOnWriteArrayList<String>();
        var ai = mock(SystemAssistantAiPort.class);
        when(ai.answer(any(), any(), any(), any(), any(), any(), any(), any())).thenAnswer(invocation -> {
            TurnAttachments files = invocation.getArgument(7);
            seenPrompts.add(prompts.message(invocation.getArgument(2), invocation.getArgument(4), files.currentMessage()));
            Consumer<AnalysisEvidenceSection> sink = invocation.getArgument(5);
            sink.accept(new AnalysisEvidenceSection("openapi", "call", List.of(new AnalysisEvidenceItem("result",
                    List.of(new AnalysisEvidenceAttribute("result", longResult))))));
            return new SystemAssistantAiPort.Reply("Odpowiedź", null);
        });
        var service = service(SystemAssistantTestSupport.configuration((id, yaml) -> List.of()), ai);
        try (var validator = new org.springframework.validation.beanvalidation.LocalValidatorFactoryBean()) {
            validator.afterPropertiesSet();
            var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(
                    new pl.mkn.tdw.features.systemassistant.api.SystemAssistantConversationController(service))
                    .setControllerAdvice(new pl.mkn.tdw.api.ApiExceptionHandler()).setValidator(validator).build();
            var id = service.create(null).id();
            var endpoint = "/api/system-assistant/conversations/" + id + "/messages";
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(endpoint)
                    .contentType("application/json").content(mapper.writeValueAsString(message("   "))))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(endpoint)
                    .contentType("application/json").content(mapper.writeValueAsString(message(longMessage))))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isAccepted());
            await().atMost(5, TimeUnit.SECONDS).until(() -> !service.get(id).busy());
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(endpoint)
                    .contentType("application/json").content(mapper.writeValueAsString(message("Kontynuuj"))))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isAccepted());
            await().atMost(5, TimeUnit.SECONDS).until(() -> !service.get(id).busy());
            assertThat(seenPrompts).containsExactly(longMessage, "Kontynuuj");
            assertThat(service.get(id).messages().get(1).toolEvidenceSections().get(0).items().get(0)
                    .attributes().get(0).value()).isEqualTo(longResult);
            assertThat(service.get(id).messages()).hasSize(4)
                    .allSatisfy(message -> assertThat(message.status()).isEqualTo("COMPLETED"));
        } finally { service.close(); }
    }

    @Test
    void continuesPastTwentyTurnsAfterRestoringConversation() {
        var configurations = SystemAssistantTestSupport.configuration((id, yaml) -> List.of());
        var ai = mock(SystemAssistantAiPort.class);
        when(ai.answer(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new SystemAssistantAiPort.Reply("Odpowiedź", null));
        var service = service(configurations, ai);
        String id;
        try {
            id = service.create(null).id();
            for (var turn = 1; turn <= 20; turn++) {
                service.send(id, message("Tura " + turn));
                await().atMost(5, TimeUnit.SECONDS).until(() -> !service.get(id).busy());
            }
        } finally { service.close(); }
        var restored = service(configurations, ai);
        try {
            assertThat(restored.get(id).messages()).hasSize(40);
            restored.send(id, message("Tura 21"));
            await().atMost(5, TimeUnit.SECONDS).until(() -> !restored.get(id).busy());
            assertThat(restored.get(id).messages()).hasSize(42)
                    .allSatisfy(message -> assertThat(message.status()).isEqualTo("COMPLETED"));
            assertThat(SystemAssistantTestSupport.history(workspace).load(id).conversation().messages()).hasSize(42);
            verify(ai, times(21)).answer(any(), any(), any(), any(), any(), any(), any(), any());
        } finally { restored.close(); }
    }

    @Test
    void freezesAcceptedTurnAndUsesCurrentSkillsOnNextMessage() throws Exception {
        var configurations = SystemAssistantTestSupport.configuration((id, yaml) -> List.of());
        configurations.save(config("FIRST"));
        var entered = new CountDownLatch(1); var release = new CountDownLatch(1);
        var seen = new CopyOnWriteArrayList<String>();
        var sessions = new CopyOnWriteArrayList<SystemAssistantAiPort.SessionTurn>();
        var deleted = new AtomicReference<String>();
        var ai = new SystemAssistantAiPort() {
            public void requireReady() {}
            public void deleteSession(String id) { deleted.set(id); }
            public Reply answer(String turnId, SystemAssistantProfileResources configuration,
                    SystemAssistantConversation.PageContext page, SessionTurn session,
                    SystemAssistantMessageRequest request, Consumer<AnalysisEvidenceSection> evidence,
                    Consumer<AnalysisAiActivityEvent> activity, TurnAttachments attachments) {
                seen.add(configuration.skills().get(0).content()); sessions.add(session);
                entered.countDown();
                try { if (!release.await(5, TimeUnit.SECONDS)) throw new IllegalStateException(); }
                catch (InterruptedException e) { throw new IllegalStateException(e); }
                evidence.accept(new AnalysisEvidenceSection("openapi", "fixture", List.of(new AnalysisEvidenceItem("done", List.of()))));
                return new Reply("Odpowiedź " + request.message(), null);
            }
        };
        var service = service(configurations, ai);
        try {
            var id = service.create(null).id();
            var accepted = service.send(id, message("first"));
            assertThat(accepted.busy()).isTrue();
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> service.send(id, message("duplicate"))).isInstanceOf(SystemAssistantException.class);
            assertThatThrownBy(() -> service.remove(id)).isInstanceOf(SystemAssistantException.class);
            configurations.save(config("SECOND")); release.countDown();
            await().atMost(5, TimeUnit.SECONDS).until(() -> !service.get(id).busy());
            assertThat(service.get(id).messages().get(1).toolEvidenceSections()).hasSize(1);
            assertThat(service.get(id).messages().get(1).prompt()).isNull();
            service.send(id, message("second"));
            await().atMost(5, TimeUnit.SECONDS).until(() -> !service.get(id).busy());
            assertThat(seen).containsExactly("FIRST", "SECOND");
            assertThat(sessions).extracting(SystemAssistantAiPort.SessionTurn::followUp).containsExactly(false, true);
            assertThat(sessions).extracting(SystemAssistantAiPort.SessionTurn::sessionId).containsOnly("system-assistant-" + id);
            service.remove(id);
            assertThat(deleted.get()).isEqualTo(sessions.get(0).sessionId());
            assertThatThrownBy(() -> service.get(id)).isInstanceOf(SystemAssistantException.class);
        } finally { release.countDown(); service.close(); }
    }

    @Test
    void createsNewSessionWithOnDemandProfileSkills() {
        var mapper = new ObjectMapper();
        var sdkTools = new CopilotSdkToolFactory(List.of(), mapper, List.of(), mock(CopilotToolInvocationHandler.class));
        var runner = new SystemAssistantCopilotRunner(auth -> null, sdkTools,
                new OpenApiToolSetFactory((execution, args) -> null, mapper), null, null, new SystemAssistantPrompt(mapper), pl.mkn.tdw.aiplatform.copilot.runtime.CopilotSessionCleanup.NO_OP);
        var session = new SystemAssistantAiPort.SessionTurn("system-assistant-one", false, "user");
        var run = runner.assemble("one", new SystemAssistantProfileResources("PROFILE", config("CURRENT").skills(), List.of()),
                null, session, message("Pytanie"), ignored -> {}, ignored -> {}, TurnAttachments.EMPTY);
        assertThat(run.sessionTarget().existing()).isFalse();
        assertThat(run.sessionConfigRequest().skillsEnabled()).isTrue();
        assertThat(run.sessionConfigRequest().effectiveAvailableToolNames()).containsExactly("skill");
        assertThat(run.sessionConfigRequest().durableSystemInstructions()).contains("PROFILE").doesNotContain("CURRENT");
        assertThat(run.sessionConfigRequest().toolEfficiencyInstructions())
                .contains("USE PARALLEL TOOL CALLING", "jawnie zleconych operacji zmieniających dane");
        assertThat(run.prompt()).contains("Pytanie").doesNotContain("CURRENT");
        var empty = runner.assemble("two", new SystemAssistantProfileResources("UPDATED", List.of(), List.of()),
                null, new SystemAssistantAiPort.SessionTurn(session.sessionId(), true, "user2"),
                message("Dalej"), ignored -> {}, ignored -> {}, TurnAttachments.EMPTY);
        assertThat(empty.sessionTarget().existing()).isTrue();
        assertThat(empty.sessionConfigRequest().skillsEnabled()).isFalse();
        assertThat(empty.sessionConfigRequest().effectiveAvailableToolNames()).doesNotContain("skill");
        assertThat(empty.sessionConfigRequest().skillProvider().listSkills().join()).isEmpty();
        assertThat(empty.sessionConfigRequest().durableSystemInstructions()).contains("UPDATED").doesNotContain("CURRENT");
        assertThat(empty.sessionConfigRequest().toolEfficiencyInstructions())
                .isEqualTo(run.sessionConfigRequest().toolEfficiencyInstructions());
        assertThat(run.initialReport()).isNull();
        assertThat(run.artifactContents()).isEmpty();
    }

    @Test
    void wideProfileExposesDescriptionsAndKeepsBodiesOutOfInitialInstructions() {
        var skills = java.util.stream.IntStream.range(0, 20).mapToObj(index ->
                new SystemAssistantConfiguration.Skill("s" + index, "Skill " + index, "Kiedy " + index,
                        "x".repeat(20_000))).toList();
        var profile = new SystemAssistantProfileResources("Tryb operatora", skills, List.of());
        var empty = new SystemAssistantProfileResources("Tryb operatora", List.of(), List.of());
        var prompts = new SystemAssistantPrompt(new ObjectMapper());
        assertThat(prompts.instructions(profile)).isEqualTo(prompts.instructions(empty)).contains("Tryb operatora");
    }

    @Test
    void exposesOpenApiSchemasImmediatelyUpToFiveAndDefersLargerProfiles() throws Exception {
        var mapper = new ObjectMapper();
        var importer = new OpenApiImporter(mapper);
        org.springframework.ai.tool.ToolCallbackProvider unrelated = () -> {
            throw new AssertionError("A System Assistant turn must not load the global catalog");
        };
        var sdkTools = new CopilotSdkToolFactory(List.of(unrelated), mapper, List.of(), mock(CopilotToolInvocationHandler.class));
        var runner = new SystemAssistantCopilotRunner(auth -> null, sdkTools,
                new OpenApiToolSetFactory((execution, args) -> null, mapper), null, null, new SystemAssistantPrompt(mapper),
                pl.mkn.tdw.aiplatform.copilot.runtime.CopilotSessionCleanup.NO_OP);
        var yaml = java.nio.file.Files.readString(java.nio.file.Path.of("src/test/resources/openapi/crm-api.yaml"));
        var operations = new ArrayList<OpenApiExecution>();
        for (int i = 0; i < 6; i++) {
            operations.add(new OpenApiExecution(importer.parse("crm" + i, yaml).get(0), null));
            if (i < 4) continue;
            var profile = new SystemAssistantProfileResources("", config("PROCEDURE_BODY").skills(), operations);
            var config = runner.assemble("turn", profile, null, new SystemAssistantAiPort.SessionTurn("system-assistant-chat", false, "user"), message("Pytanie"), null, null, TurnAttachments.EMPTY)
                    .sessionConfigRequest();
            var expected = i == 4 ? com.github.copilot.rpc.ToolDefer.NEVER : com.github.copilot.rpc.ToolDefer.AUTO;
            assertThat(config.tools()).hasSize(i + 1).allSatisfy(tool -> assertThat(tool.defer()).isEqualTo(expected));
            assertThat(config.effectiveAvailableToolNames()).contains("skill", operations.get(0).operation().name());
            assertThat(config.durableSystemInstructions()).doesNotContain("PROCEDURE_BODY");
            if (i == 4) assertThat(config.durableSystemInstructions()).doesNotContain("tool_search_tool");
            else assertThat(config.durableSystemInstructions()).contains("tool_search_tool", operations.get(0).operation().name());
        }
    }

    @Test
    void startEventsUseTheLabelFromTheirOwnTurnProfile() throws Exception {
        var mapper = new ObjectMapper();
        var importer = new OpenApiImporter(mapper);
        var sdkTools = new CopilotSdkToolFactory(List.of(), mapper, List.of(), mock(CopilotToolInvocationHandler.class));
        var runner = new SystemAssistantCopilotRunner(auth -> null, sdkTools,
                new OpenApiToolSetFactory((execution, args) -> null, mapper), null, null, new SystemAssistantPrompt(mapper),
                pl.mkn.tdw.aiplatform.copilot.runtime.CopilotSessionCleanup.NO_OP);
        var yaml = java.nio.file.Files.readString(java.nio.file.Path.of("src/test/resources/openapi/crm-api.yaml"));
        var events = new ArrayList<AnalysisAiActivityEvent>();
        for (var label : List.of("Pobieranie zgłoszenia", "Sprawdzanie statusu zgłoszenia")) {
            var operations = importer.parse("crm", yaml.replace("operationId: getTicket",
                    "operationId: getTicket\n      x-tdw-activity-label: " + label));
            var operation = operations.get(0);
            var profile = new SystemAssistantProfileResources("", List.of(), List.of(new OpenApiExecution(operation, null)));
            var run = runner.assemble("turn", profile, null, new SystemAssistantAiPort.SessionTurn("system-assistant-chat", false, "user"), message("Pytanie"),
                    ignored -> {}, events::add, TurnAttachments.EMPTY);
            assertThat(run.sessionConfigRequest().effectiveAvailableToolNames()).contains(operation.name());
            assertThat(run.prompt()).doesNotContain(label);
            run.activitySink().accept(new AnalysisAiActivityEvent("start", null, "tool.execution_start", "TOOL",
                    "STARTED", "", "", null, null, "call", operation.name(), null, Map.of()));
            run.activitySink().accept(new AnalysisAiActivityEvent("other", null, "tool.execution_start", "TOOL",
                    "STARTED", "", "", null, null, "call-other", "oa_other", null, Map.of()));
            run.activitySink().accept(new AnalysisAiActivityEvent("end", null, "tool.execution_complete", "TOOL",
                    "COMPLETED", "", "", null, null, "call", operation.name(), null, Map.of()));
            assertThat(events.get(events.size() - 3).details()).containsEntry("activityLabel", label);
            assertThat(events.get(events.size() - 2).details()).doesNotContainKey("activityLabel");
            assertThat(events.get(events.size() - 1).details()).doesNotContainKey("activityLabel");
        }
    }
}
