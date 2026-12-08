package pl.mkn.tdw.features.systemassistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.copilot.CopilotClient;
import java.net.URI;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import pl.mkn.tdw.agenttools.openapi.OpenApiToolSetFactory;
import pl.mkn.tdw.aiplatform.copilot.runtime.*;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotAccessToken;
import pl.mkn.tdw.aiplatform.copilot.tools.CopilotSdkToolFactory;
import pl.mkn.tdw.aiplatform.copilot.tools.output.CopilotToolOutputReader;
import pl.mkn.tdw.features.systemassistant.ai.SystemAssistantAiPort.SessionTurn;
import pl.mkn.tdw.features.systemassistant.ai.SystemAssistantAiPort.TurnAttachments;
import pl.mkn.tdw.features.systemassistant.ai.SystemAssistantCopilotRunner;
import pl.mkn.tdw.features.systemassistant.ai.SystemAssistantPrompt;
import pl.mkn.tdw.features.systemassistant.config.SystemAssistantProfileResources;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantConfiguration.Skill;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantMessageRequest;
import pl.mkn.tdw.integrations.openapi.contract.OpenApiExecution;
import pl.mkn.tdw.integrations.openapi.service.OpenApiImporter;

import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "TDW_COPILOT_TELEMETRY_CLI_TEST", matches = "(?i)true")
class SystemAssistantTelemetryCliTest {
    @TempDir Path workspace;
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void resumesOneSessionAcrossClientsAndIsolatesIndependentConversations() throws Exception {
        var properties = new CopilotSdkProperties();
        properties.setWorkingDirectory(workspace.toString());
        properties.setCopilotHome(workspace.resolve("copilot").toString());
        var directory = workspace.resolve("telemetry");
        properties.getTelemetry().setEnabled(true);
        properties.getTelemetry().setCaptureContent(true);
        properties.getTelemetry().setDirectory(directory);
        var factory = new CopilotSessionConfigFactory(properties,
                auth -> { throw new AssertionError("Unexpected GitHub credential lookup"); }, null,
                new CopilotCliExecutableResolver(), new CopilotToolOutputReader(properties, mapper));
        var sessions = new CopilotPreparedSessionFactory(factory);
        var runner = new SystemAssistantCopilotRunner(auth -> null,
                new CopilotSdkToolFactory(List.of(), mapper, List.of(), null),
                new OpenApiToolSetFactory((operation, args) -> null, mapper), null, null,
                new SystemAssistantPrompt(mapper), CopilotSessionCleanup.NO_OP);
        var yaml = Files.readString(Path.of("src/test/resources/openapi/crm-api.yaml"));
        var operation = new OpenApiImporter(mapper).parse("crm", yaml).get(0);
        var contactDescription = "Odczyt kontaktów testowego CRM.";
        var updatedDescription = "Weryfikacja uprawnień testowego CRM.";
        var profile = new SystemAssistantProfileResources("PROFILE_MARKER", List.of(new Skill("crm", "CRM", contactDescription, "SKILL_MARKER")),
                List.of(new OpenApiExecution(operation, null)));
        var withoutSkills = new SystemAssistantProfileResources("PROFILE_MARKER", List.of(), profile.executions());
        var requests = new ConcurrentLinkedQueue<JsonNode>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            try (exchange) {
                if (!"Bearer local-crm".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                    exchange.sendResponseHeaders(401, -1);
                    return;
                }
                requests.add(mapper.readTree(exchange.getRequestBody()));
                var response = mapper.writeValueAsBytes(Map.of("id", "completion", "object", "chat.completion",
                        "created", 123, "model", "tdw-private-chat", "choices", List.of(Map.of("index", 0,
                                "message", Map.of("role", "assistant", "content", "CRM_OK"), "finish_reason", "stop")),
                        "usage", Map.of("prompt_tokens", 100, "completion_tokens", 10, "total_tokens", 110)));
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        server.start();
        try {
            var provider = properties.modelProvider();
            provider.setMode(ModelProviderProperties.Mode.OPENAI_COMPATIBLE);
            provider.setBaseUrl(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1"));
            provider.setApiKey("local-crm");
            provider.validate();
            var first = "system-assistant-" + UUID.randomUUID();
            var second = "system-assistant-" + UUID.randomUUID();
            var jobs = List.of(
                    CompletableFuture.runAsync(() -> runTurn("CRM_TURN_A", first, false, profile, runner, sessions)),
                    CompletableFuture.runAsync(() -> runTurn("CRM_TURN_C", second, false, withoutSkills, runner, sessions)));
            CompletableFuture.allOf(jobs.toArray(CompletableFuture[]::new)).get(100, TimeUnit.SECONDS);
            runTurn("CRM_TURN_B", first, true, profile, runner, sessions);
            var editedProfile = new SystemAssistantProfileResources("UPDATED_PROFILE_MARKER",
                    List.of(new Skill("crm", "CRM", updatedDescription, "UPDATED_SKILL_MARKER")), List.of());
            runTurn("CRM_TURN_D", first, true, editedProfile, runner, sessions);
            try (var files = Files.list(directory)) {
                assertThat(files.map(path -> path.getFileName().toString())).containsExactlyInAnyOrder(first + ".jsonl", second + ".jsonl");
            }
            assertThat(chatInputs(directory.resolve(first + ".jsonl"))).hasSize(3).anyMatch(s -> s.contains("CRM_TURN_A"))
                    .anyMatch(s -> s.contains("CRM_TURN_B")).anyMatch(s -> s.contains("CRM_TURN_D"))
                    .noneMatch(s -> s.contains("CRM_TURN_C"));
            assertThat(chatInputs(directory.resolve(second + ".jsonl"))).singleElement().asString().contains("CRM_TURN_C");
            assertThat(Files.readString(directory.resolve(first + ".jsonl"))).doesNotContain("local-crm");
            var lastRequest = requests.stream().filter(r -> r.path("messages").toString().contains("CRM_TURN_D")).findFirst().orElseThrow();
            var messages = lastRequest.path("messages").toString();
            assertThat(messages).containsOnlyOnce("CRM_TURN_A").containsOnlyOnce("CRM_TURN_B")
                    .containsOnlyOnce("CRM_TURN_D").doesNotContain("CRM_TURN_C");
            assertThat(requests).hasSize(4).allSatisfy(wire -> {
                assertThat(wire.path("model").asText()).isEqualTo("tdw-private-chat");
                var system = wire.path("messages").get(0).path("content").toString();
                assertThat(system).containsOnlyOnce("PROFILE_MARKER").containsOnlyOnce("USE PARALLEL TOOL CALLING")
                        .containsOnlyOnce("OUTCOME_UNKNOWN").containsOnlyOnce(CopilotToolOutputReader.instructions(null))
                        .doesNotContain("SKILL_MARKER", "100 words or less", "You are GitHub Copilot",
                                "<code_change_instructions>", "<task_completion>");
                var toolNames = wire.path("tools").findValuesAsText("name");
                if (wire == lastRequest) {
                    assertThat(system).contains("UPDATED_PROFILE_MARKER").containsOnlyOnce(updatedDescription)
                            .doesNotContain(contactDescription);
                    assertThat(toolNames).contains("skill").doesNotContain(operation.name());
                } else {
                    assertThat(toolNames).contains(operation.name()).doesNotContain("tool_search_tool");
                    if (wire.path("messages").toString().contains("CRM_TURN_C")) {
                        assertThat(toolNames).doesNotContain("skill");
                        assertThat(system).doesNotContain(contactDescription, updatedDescription);
                    } else {
                        assertThat(toolNames).contains("skill");
                        assertThat(system).containsOnlyOnce(contactDescription).doesNotContain(updatedDescription);
                    }
                }
            });
        } finally {
            server.stop(0);
        }
    }

    private void runTurn(String text, String sessionId, boolean followUp, SystemAssistantProfileResources profile, SystemAssistantCopilotRunner runner,
                         CopilotPreparedSessionFactory sessions) {
        var turn = new SessionTurn(sessionId, followUp, text);
        var request = new SystemAssistantMessageRequest(text, "crm", "tdw-private-chat", null, null);
        var prepared = sessions.prepare(runner.assemble(text, profile, null, turn, request, null, null, TurnAttachments.EMPTY));
        assertThat(prepared.prompt()).isEqualTo(text);
        assertThat(prepared.sessionTarget().existing()).isEqualTo(followUp);
        try (var client = new CopilotClient(prepared.clientOptions())) {
            client.start().get(30, TimeUnit.SECONDS);
            var opening = prepared.sessionTarget().existing()
                    ? client.resumeSession(prepared.sessionTarget().sessionId(), prepared.resumeSessionConfig())
                    : client.createSession(prepared.sessionConfig());
            try (var session = opening.get(30, TimeUnit.SECONDS)) {
                assertThat(session.getSessionId()).isEqualTo(turn.sessionId());
                var reply = session.sendAndWait(prepared.messageOptions(), 30_000).get(35, TimeUnit.SECONDS);
                assertThat(reply.getData().content()).isEqualTo("CRM_OK");
            }
            client.stop().get(20, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private List<String> chatInputs(Path file) throws Exception {
        var inputs = new ArrayList<String>();
        for (var line : Files.readAllLines(file)) {
            var attributes = mapper.readTree(line).path("attributes");
            if ("chat".equals(attributes.path("gen_ai.operation.name").asText()) && attributes.has("gen_ai.output.messages")) {
                assertThat(file.getFileName().toString()).isEqualTo(attributes.path("gen_ai.conversation.id").asText() + ".jsonl");
                assertThat(attributes.path("gen_ai.output.messages").asText()).contains("CRM_OK");
                assertThat(attributes.path("gen_ai.system_instructions").asText()).doesNotContain("SKILL_MARKER").containsOnlyOnce("PROFILE_MARKER");
                inputs.add(attributes.path("gen_ai.input.messages").asText());
            }
        }
        return inputs;
    }
}
