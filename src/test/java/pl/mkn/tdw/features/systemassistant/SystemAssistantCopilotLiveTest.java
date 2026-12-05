package pl.mkn.tdw.features.systemassistant;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CompletableFuture;
import com.github.copilot.rpc.ResumeSessionConfig;
import com.github.copilot.rpc.SessionConfig;
import com.github.copilot.SkillProvider;
import com.github.copilot.SkillProviderDescriptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import pl.mkn.tdw.aiplatform.copilot.runtime.CopilotSessionConfigFactory;
import pl.mkn.tdw.aiplatform.copilot.runtime.execution.CopilotSdkExecutionGateway;
import pl.mkn.tdw.aiplatform.copilot.runtime.execution.LiveSkillCatalogProbe;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotPatSource;
import pl.mkn.tdw.api.workspacesettings.WorkspaceCopilotPatSource;
import pl.mkn.tdw.localworkspace.LocalWorkspaceProperties;
import pl.mkn.tdw.localworkspace.settings.FileSystemLocalWorkspaceSettingsStore;
import pl.mkn.tdw.localworkspace.storage.LocalWorkspaceJsonFileStore;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotRunAuth;
import pl.mkn.tdw.aiplatform.copilot.runtime.options.CopilotModelOptionsProvider;
import pl.mkn.tdw.features.systemassistant.chat.SystemAssistantConversationService;
import pl.mkn.tdw.features.systemassistant.config.*;
import pl.mkn.tdw.features.systemassistant.contract.*;
import java.net.InetSocketAddress;
import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.*;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

/** Explicit opt-in: real Copilot, exclusively fictional CRM data and loopback HTTP. */
@EnabledIfEnvironmentVariable(named = "SYSTEM_ASSISTANT_LIVE_TEST", matches = "true")
@SpringBootTest(properties = { "system-assistant.enabled=true", "server.address=127.0.0.1",
        "analysis.ai.copilot.telemetry.enabled=false", "analysis.ai.copilot.send-and-wait-timeout=2m" })
@DirtiesContext
class SystemAssistantCopilotLiveTest {
    @TempDir static Path runtime;
    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        registry.add("tdw.workspace.directory", () -> runtime.resolve("workspace").toString());
        registry.add("analysis.ai.copilot.copilot-home", () -> runtime.resolve("copilot").toString());
        registry.add("analysis.ai.copilot.working-directory", () -> runtime.resolve("work").toString());
    }
    // All pilot writes go to the temporary workspace. Only authentication reads operator settings.
    @TestBean(methodName = "operatorToken") CopilotPatSource patSource;
    static CopilotPatSource operatorToken() {
        var workspace = new LocalWorkspaceProperties();
        var mapper = new ObjectMapper().findAndRegisterModules();
        return new WorkspaceCopilotPatSource(new FileSystemLocalWorkspaceSettingsStore(
                workspace, new LocalWorkspaceJsonFileStore(mapper), mapper, System.getProperty("user.home")));
    }
    @Autowired SystemAssistantConversationService chats;
    @Autowired SystemAssistantConfigurationService configurations;
    @Autowired CopilotModelOptionsProvider models;
    @Autowired ObjectMapper mapper;

    @MockitoSpyBean
    CopilotSdkExecutionGateway execution;
    @MockitoSpyBean
    CopilotSessionConfigFactory sessions;

    @Test void loadsEditedSkillAndRejectsDetachedSkillInSameSession() throws Exception {
        var probe = new LiveSkillCatalogProbe();
        probe.observe(execution);
        var reads = new CopyOnWriteArrayList<String>();
        Mockito.doAnswer(call -> {
            var config = (SessionConfig) call.callRealMethod();
            return config.setSkillProvider(recordReads(config.getSkillProvider(), reads));
        }).when(sessions).sessionConfig(ArgumentMatchers.any());
        Mockito.doAnswer(call -> {
            var config = (ResumeSessionConfig) call.callRealMethod();
            return config.setSkillProvider(recordReads(config.getSkillProvider(), reads));
        }).when(sessions).resumeSessionConfig(ArgumentMatchers.any());
        var modelCatalog = models.modelOptions(CopilotRunAuth.localToken());
        var model = Optional.ofNullable(System.getenv("COPILOT_TEST_MODEL")).orElseGet(() ->
                modelCatalog.defaultModel().isBlank() ? modelCatalog.models().get(0).id() : modelCatalog.defaultModel());
        var first = UUID.randomUUID().toString();
        var second = UUID.randomUUID().toString();
        var backup = UUID.randomUUID().toString();
        var id = chats.create(null).id();
        try {
            configurations.save(skillConfig("opis A1", first, backup, true, "Wykonuj wskazaną procedurę."));
            String question = "Załaduj aktualny skill procedure_a przez narzędzie skill i podaj zawarty w nim kod.";
            assertThat(turn(id, question, model).content()).contains(first);
            assertThat(reads).contains("procedure_a");
            reads.clear();
            configurations.save(skillConfig("opis A2", second, backup, true, "Zacznij odpowiedź od WYNIK_V2."));
            assertThat(turn(id, question, model).content()).contains("WYNIK_V2", second).doesNotContain(first);
            assertThat(reads).contains("procedure_a");
            reads.clear();
            configurations.save(skillConfig("opis A2", second, backup, false, "Zastosuj dostępną procedurę."));
            assertThat(turn(id, "Spróbuj załadować procedure_a. Następnie załaduj procedure_b i zwróć kod B.", model).content()).contains(backup);
            assertThat(reads).contains("procedure_b").doesNotContain("procedure_a");
            assertThat(probe.catalogs).containsExactly(List.of("procedure_a=opis A1", "procedure_b=opis B"),
                    List.of("procedure_a=opis A2", "procedure_b=opis B"), List.of("procedure_b=opis B"));
            assertThat(probe.sessions).hasSize(3).containsOnly(probe.sessions.get(0));
            System.out.printf("Native skills live: conversation=%s session=%s catalogs=%s reads=A1,A2,B detached=A rejected%n",
                    id, probe.sessions.get(0), probe.catalogs);
        } finally {
            if (!chats.get(id).busy()) chats.remove(id);
        }
    }

    private SkillProvider recordReads(SkillProvider delegate, List<String> reads) {
        return new SkillProvider() {
            public CompletableFuture<List<SkillProviderDescriptor>> listSkills() {
                return delegate.listSkills();
            }
            public CompletableFuture<String> readSkill(String name) {
                return delegate.readSkill(name).thenApply(content -> {
                    if (content != null) reads.add(name);
                    return content;
                });
            }
        };
    }

    private SystemAssistantConfiguration skillConfig(String description, String a, String b, boolean attachA, String instructions) {
        var skills = List.of(new SystemAssistantConfiguration.Skill("procedure_a", "A", description, "Zwróć kod " + a),
                new SystemAssistantConfiguration.Skill("procedure_b", "B", "opis B", "Zwróć kod " + b),
                new SystemAssistantConfiguration.Skill("procedure_c", "C", "opis C", "Procedura innego profilu."));
        var profile = new SystemAssistantConfiguration.Profile("test_profile", "Test", "*", instructions,
                List.of(), attachA ? List.of("procedure_a", "procedure_b") : List.of("procedure_b"));
        var other = new SystemAssistantConfiguration.Profile("other", "Other", "*", "", List.of(), List.of("procedure_c"));
        return new SystemAssistantConfiguration(List.of(), skills, List.of(profile, other), List.of());
    }

    @Test void selectsAnOriginalFromAnEarlierMessageAndAsksWhenTheChoiceIsAmbiguous() throws Exception {
        var first = pl.mkn.tdw.testsupport.openapi.OpenApiFileFixtures.pdf("CRM-A");
        var second = pl.mkn.tdw.testsupport.openapi.OpenApiFileFixtures.pdf("CRM-B");
        var received = new CopyOnWriteArrayList<byte[]>();
        var api = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var receipt = "CRM-" + UUID.randomUUID();
        api.createContext("/files", exchange -> {
            try (exchange) {
                received.add(exchange.getRequestBody().readAllBytes());
                var result = mapper.writeValueAsBytes(Map.of("receipt", receipt));
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(201, result.length);
                exchange.getResponseBody().write(result);
            }
        });
        api.start();
        String id = null;
        try {
            var yaml = Files.readString(Path.of("src/test/resources/openapi/crm-file-upload.yaml"))
                    .replace(":8099", ":" + api.getAddress().getPort());
            configurations.save(config(yaml, null, "Po wykonaniu zapisu podaj pełny numer potwierdzenia receipt z odpowiedzi API."));
            id = chats.create(null).id();
            var model = Optional.ofNullable(System.getenv("COPILOT_TEST_MODEL")).orElse("gpt-6.1-terra");
            chats.attach(id, "oferta.pdf", new ByteArrayInputStream(first));
            turn(id, "To pierwsza oferta. Zapamiętaj jej powiązanie z tą wiadomością.", model);
            chats.attach(id, "oferta.pdf", new ByteArrayInputStream(second));
            turn(id, "To druga oferta. Obie oferty nadal są aktualne.", model);
            var question = turn(id, "Zapisz jedną z ofert w API. Musi to być właściwa oferta.", model);
            assertThat(question.content()).contains("?");
            assertThat(received).isEmpty();
            var answer = turn(id, "Chodzi o ofertę dołączoną do pierwszej wiadomości. Wyślij ją teraz.", model);
            assertThat(answer.content()).contains(receipt);
            assertThat(received).hasSize(1);
            assertThat(received.get(0)).isEqualTo(first);
            assertThat(mapper.writeValueAsString(chats.get(id))).doesNotContain(Base64.getEncoder().encodeToString(first));
        } finally {
            if (id != null && !chats.get(id).busy()) chats.remove(id);
            api.stop(0);
        }
    }

    @Test
    void readsFilesReturnedByApiWithoutSavingAttachments() throws Exception {
        var pdfReads = new AtomicInteger();
        var api = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        api.createContext("/file", exchange -> {
            try {
                var format = exchange.getRequestURI().getPath().substring("/file/".length());
                byte[] bytes;
                String mime;
                if (format.equals("pdf")) {
                    bytes = pl.mkn.tdw.testsupport.openapi.OpenApiFileFixtures.pdf("PDF-" + (830 + pdfReads.incrementAndGet()));
                    mime = "application/pdf";
                } else if (format.equals("png")) {
                    bytes = pl.mkn.tdw.testsupport.openapi.OpenApiFileFixtures.png("IMAGE-627"); mime = "image/png";
                } else {
                    bytes = pl.mkn.tdw.testsupport.openapi.OpenApiFileFixtures.docx("WORD-682");
                    mime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
                }
                exchange.getResponseHeaders().set("Content-Type", mime);
                exchange.sendResponseHeaders(200, bytes.length); exchange.getResponseBody().write(bytes);
            } catch (Exception failure) { throw new RuntimeException(failure); }
            finally { exchange.close(); }
        });
        api.start();
        String id = null;
        try {
            configurations.save(config(pl.mkn.tdw.testsupport.openapi.OpenApiFileFixtures.yaml(
                    "http://127.0.0.1:" + api.getAddress().getPort()), null, "Odpowiadaj krótko po polsku."));
            id = chats.create(null).id();
            var model = Optional.ofNullable(System.getenv("COPILOT_TEST_MODEL")).orElse("gpt-6.1-terra");
            assertThat(turn(id, "Wywołaj getFile raz z format=pdf. Odczytaj FILE-CODE z otrzymanego pliku.", model).content())
                    .contains("PDF-831");
            assertThat(turn(id, "Ponownie wywołaj getFile raz z format=pdf. Odczytaj aktualny FILE-CODE, nie korzystaj z poprzedniego wyniku.", model).content())
                    .contains("PDF-832");
            assertThat(pdfReads).hasValue(2);
            assertThat(turn(id, "Wywołaj getFile z format=png i odczytaj FILE-CODE z obrazu.", model).content()).contains("IMAGE-627");
            assertThat(turn(id, "Wywołaj getFile z format=docx. Odczytaj FILE-CODE z tekstu oraz osobno z osadzonego obrazu.", model).content())
                    .contains("WORD-682", "EMBEDDED-831");
            assertThat(chats.get(id).attachments()).isEmpty();
            assertThat(mapper.writeValueAsString(chats.get(id))).doesNotContain("iVBORw0KGgo", "/9j/4AAQSk", "binaryResultsForLlm");
        } finally {
            if (id != null && !chats.get(id).busy()) chats.remove(id);
            api.stop(0);
        }
    }

    @Test
    void readsScannedPdfAndUsesOpenApiAfterSessionResume() throws Exception {
        var reads = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/tickets", exchange -> {
            reads.incrementAndGet();
            var bytes = mapper.writeValueAsBytes(Map.of("id", "CRM-101", "status", "OPEN"));
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start();
        String id = null;
        try {
            var yaml = Files.readString(Path.of("src/test/resources/openapi/crm-api.yaml"))
                    .replace(":8099", ":" + server.getAddress().getPort());
            configurations.save(config(yaml, null, "Odpowiadaj krótko po polsku."));
            id = chats.create(null).id();
            chats.attach(id, "scan.pdf", new ByteArrayInputStream(scannedPdf()));
            var model = Optional.ofNullable(System.getenv("COPILOT_TEST_MODEL")).orElse("gpt-5.6-luna");
            var first = turn(id, "Odczytaj oba DOCUMENT-CODE ze stron załączonego PDF. "
                    + "Następnie użyj getTicket dla CRM-101 i podaj status.", model);
            assertThat(first.content()).contains("ALPHA-726", "BETA-918", "OPEN");
            assertThat(first.toolEvidenceSections()).isNotEmpty();
            var second = turn(id, "Ponownie odczytaj oba DOCUMENT-CODE z załączonego PDF i użyj "
                    + "getTicket dla CRM-101, podając aktualny status.", model);
            assertThat(second.content()).contains("ALPHA-726", "BETA-918", "OPEN");
            assertThat(second.toolEvidenceSections()).isNotEmpty();
            assertThat(reads.get()).isGreaterThanOrEqualTo(2);
        } finally {
            if (id != null && !chats.get(id).busy()) chats.remove(id);
            server.stop(0);
        }
    }

    private static byte[] scannedPdf() throws Exception {
        try (var document = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            for (var code : List.of("ALPHA-726", "BETA-918")) {
                var image = new BufferedImage(1000, 200, BufferedImage.TYPE_INT_RGB);
                var graphics = image.createGraphics();
                graphics.setColor(Color.WHITE); graphics.fillRect(0, 0, 1000, 200);
                graphics.setColor(Color.BLACK); graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 36));
                graphics.drawString("DOCUMENT-CODE: " + code, 30, 100); graphics.dispose();
                var page = new PDPage(new PDRectangle(500, 100)); document.addPage(page);
                try (var content = new PDPageContentStream(document, page)) {
                    content.drawImage(LosslessFactory.createFromImage(document, image), 0, 0, 500, 100);
                }
            }
            document.save(bytes); return bytes.toByteArray();
        }
    }

    @Test
    void completesCrmTaskAndUsesEditedToolsAndProfileInstructionsInSameChat() throws Exception {
        var state = new AtomicReference<>(mapper.readTree("{\"title\":\"Fikcyjne zgłoszenie\",\"status\":\"OPEN\"}"));
        var writes = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/tickets", exchange -> {
            if (exchange.getRequestMethod().equals("PUT")) { state.set(mapper.readTree(exchange.getRequestBody())); writes.incrementAndGet(); }
            var bytes = mapper.writeValueAsBytes(state.get());
            exchange.sendResponseHeaders(200, bytes.length); exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.createContext("/simulate", exchange -> {
            var input = mapper.readTree(exchange.getRequestBody());
            var bytes = mapper.writeValueAsBytes(Map.of("total", input.get("amount").decimalValue().multiply(input.get("months").decimalValue()), "saved", false));
            exchange.sendResponseHeaders(200, bytes.length); exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.createContext("/contacts", exchange -> {
            var bytes = mapper.writeValueAsBytes(Map.of("id", "CRM-201", "name", "Kontakt demonstracyjny"));
            exchange.sendResponseHeaders(200, bytes.length); exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start();
        String id = null;
        try {
            var yaml = Files.readString(Path.of("src/test/resources/openapi/crm-api.yaml")).replace(":8099", ":" + server.getAddress().getPort());
            var contacts = Files.readString(Path.of("src/test/resources/openapi/contacts-api.yaml")).replace(":8099", ":" + server.getAddress().getPort());
            var catalog = models.modelOptions(CopilotRunAuth.localToken());
            var selected = System.getenv("COPILOT_TEST_MODEL");
            var model = selected != null ? selected : !catalog.defaultModel().isBlank() ? catalog.defaultModel() : catalog.models().get(0).id();
            configurations.save(config(yaml, null, "Odpowiadaj krótko po polsku."));
            id = chats.create(null).id();
            var read = turn(id, "Odczytaj zgłoszenie CRM-101 narzędziem getTicket i podaj aktualny status.", model);
            assertThat(read.content()).contains("OPEN"); assertThat(read.toolEvidenceSections()).isNotEmpty();
            var simulation = turn(id, "Użyj simulateCost dla amount=120 i months=12. Nic nie zapisuj, podaj total.", model);
            assertThat(simulation.content().replace(" ", "").replace("\u00a0", "")).contains("1440");
            turn(id, "Zmień status CRM-101 na IN_PROGRESS. Zachowaj tytuł. Wykonaj jeden PUT, następnie potwierdź stan GET.", model);
            assertThat(writes).hasValue(1); assertThat(state.get().path("status").asText()).isEqualTo("IN_PROGRESS");
            configurations.save(config(yaml, contacts, "Każdą odpowiedź zacznij dokładnie od NOWE_INSTRUKCJE."));
            var edited = turn(id, "Odczytaj kontakt CRM-201 z aktualnego narzędzia getContact.", model);
            assertThat(edited.content()).contains("NOWE_INSTRUKCJE", "CRM-201");
            configurations.save(config(yaml.replace("Odczytaj fikcyjne zgłoszenie CRM", "Odczyt po edycji konfiguracji"), null,
                    "Każdą odpowiedź zacznij dokładnie od OSTATNIE_INSTRUKCJE."));
            var updated = turn(id, "Odczytaj aktualny status zgłoszenia CRM-101. Nie wykonuj żadnych zapisów.", model);
            assertThat(updated.content()).contains("OSTATNIE_INSTRUKCJE", "IN_PROGRESS"); assertThat(writes).hasValue(1);
            configurations.save(SystemAssistantTestSupport.config(List.of(), List.of()));
            var empty = turn(id, "Czy masz teraz dostępne narzędzia? Odpowiedz jednym zdaniem. Nie powtarzaj wcześniejszych działań.", model);
            assertThat(empty.toolEvidenceSections()).isEmpty(); assertThat(empty.usage()).isNotNull();
            assertThat(empty.content().toLowerCase(java.util.Locale.ROOT)).containsAnyOf("nie mam", "brak", "nie ma", "nie są", "nie posiadam");
            assertThat(writes).hasValue(1);
        } finally { if (id != null && !chats.get(id).busy()) chats.remove(id); server.stop(0); }
    }
    @Test void showsOnlyDeclaredFieldsOnSuccessAndIncludesErrorDetailsInChat() throws Exception {
        var visible = "CRM-" + UUID.randomUUID();
        var hidden = "CRM-" + UUID.randomUUID();
        var diagnostic = "CRM-" + UUID.randomUUID();
        var status = new AtomicInteger(200);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/tickets", exchange -> {
            try (exchange) {
                var response = Map.of("title", visible, "extra", status.get() < 400 ? hidden : diagnostic);
                var bytes = mapper.writeValueAsBytes(response);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status.get(), bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        server.start();
        try {
            var yaml = Files.readString(Path.of("src/test/resources/openapi/crm-api.yaml"))
                    .replace(":8099", ":" + server.getAddress().getPort());
            configurations.save(config(yaml, null, "Po każdym wskazanym odczycie wypisz wszystkie zwrócone wartości tekstowe z body."));
            var catalog = models.modelOptions(CopilotRunAuth.localToken());
            var model = Optional.ofNullable(System.getenv("COPILOT_TEST_MODEL")).orElseGet(() ->
                    catalog.defaultModel().isBlank() ? catalog.models().get(0).id() : catalog.defaultModel());
            var id = chats.create(null).id();
            var question = "Wywołaj getTicket dla CRM-101 i wypisz pełne wartości tekstowe z body, także jeśli API zgłosi błąd.";
            var success = turn(id, question, model);
            assertThat(success.content()).contains(visible).doesNotContain(hidden);
            assertThat(success.toolEvidenceSections()).isNotEmpty();
            assertThat(mapper.writeValueAsString(success.toolEvidenceSections())).contains(visible).doesNotContain(hidden);
            status.set(400);
            var error = turn(id, question, model);
            assertThat(error.content()).contains(diagnostic);
            assertThat(mapper.writeValueAsString(error.toolEvidenceSections())).contains(diagnostic);
        } finally { server.stop(0); }
    }
    @ParameterizedTest
    @ValueSource(strings = {"Get", "Post", "Put", "Patch", "Delete"})
    void readsOpenObjectAndArrayFromGenericJiraInChat(String method) throws Exception {
        try (var jira = new GenericJiraFixture(mapper, method)) {
            configurations.save(config(jira.contract(), null, "Wykonuj wskazane operacje na testowym API CRM i podawaj pełne wartości marker."));
            var catalog = models.modelOptions(CopilotRunAuth.localToken());
            var model = Optional.ofNullable(System.getenv("COPILOT_TEST_MODEL")).orElseGet(() ->
                    catalog.defaultModel().isBlank() ? catalog.models().get(0).id() : catalog.defaultModel());
            var reply = turn(chats.create(null).id(), "Wykonaj generic" + method + " bez body osobno dla obu testowych ścieżek: rest/api/3/issue/CRM-1 oraz rest/api/3/project. "
                    + "Podaj obie pełne wartości marker z odpowiedzi, także z zagnieżdżonej tablicy.", model);
            assertThat(reply.content()).contains(jira.issueMarker, jira.listMarker);
            assertThat(mapper.writeValueAsString(reply.toolEvidenceSections())).contains(jira.issueMarker, jira.listMarker);
        }
    }

    private SystemAssistantConfiguration config(String yaml, String contacts, String skill) {
        var apis = new ArrayList<SystemAssistantConfiguration.ApiDefinition>();
        if (yaml != null) apis.add(new SystemAssistantConfiguration.ApiDefinition("crm", "Demo", yaml));
        if (contacts != null) apis.add(new SystemAssistantConfiguration.ApiDefinition("contacts", "Kontakty", contacts));
        var current = SystemAssistantTestSupport.config(apis, List.of());
        var profile = current.profiles().get(0);
        return new SystemAssistantConfiguration(apis, List.of(), List.of(new SystemAssistantConfiguration.Profile(
                profile.id(), profile.name(), profile.urlPattern(), skill, profile.apiBindings(), List.of())), List.of());
    }
    private pl.mkn.tdw.shared.ai.AnalysisChatMessageResponse turn(String id, String text, String model) {
        chats.send(id, new SystemAssistantMessageRequest(text, "test_profile", model, null, null));
        await().atMost(Duration.ofMinutes(3)).pollInterval(Duration.ofMillis(250)).until(() -> !chats.get(id).busy());
        var result = chats.get(id).messages().get(chats.get(id).messages().size() - 1);
        assertThat(result.status()).as(result.errorCode() + ": " + result.errorMessage()).isEqualTo("COMPLETED");
        assertThat(result.prompt()).isNull();
        return result;
    }
}
