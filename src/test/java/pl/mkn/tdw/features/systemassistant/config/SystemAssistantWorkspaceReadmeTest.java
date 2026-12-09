package pl.mkn.tdw.features.systemassistant.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;
import pl.mkn.tdw.agenttools.openapi.OpenApiToolCatalog;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantConfiguration.Skill;
import pl.mkn.tdw.integrations.openapi.service.OpenApiImporter;
import pl.mkn.tdw.integrations.openapi.service.OpenApiSchema;
import pl.mkn.tdw.localworkspace.LocalWorkspaceProperties;
import pl.mkn.tdw.localworkspace.storage.LocalWorkspaceJsonFileStore;
import pl.mkn.tdw.localworkspace.storage.LocalWorkspacePaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

class SystemAssistantWorkspaceReadmeTest {
    @Test
    void installsThePackagedGuideEvenWhenDisabledAndPreservesLocalEdits(@TempDir Path workspace) throws Exception {
        var properties = new LocalWorkspaceProperties();
        properties.setDirectory(workspace.toString());
        var startup = new ApplicationContextRunner()
                .withPropertyValues("system-assistant.enabled=false")
                .withBean(LocalWorkspacePaths.class, () -> new LocalWorkspacePaths(properties))
                .withUserConfiguration(SystemAssistantWorkspaceReadme.class);
        var source = Path.of("src/main/resources/system-assistant/README.md");
        var readme = workspace.resolve("system-assistant/README.md");

        startup.run(context -> assertThat(Files.mismatch(source, readme)).isEqualTo(-1));
        Files.writeString(readme, "Lokalna instrukcja");
        startup.run(context -> assertThat(Files.readString(readme)).isEqualTo("Lokalna instrukcja"));
        Files.delete(readme);
        startup.run(context -> assertThat(Files.mismatch(source, readme)).isEqualTo(-1));
    }

    @Test
    void loadsTheDocumentedFilesAndResolvesTheReadOnlyProfile(@TempDir Path workspace) throws Exception {
        var guide = new ClassPathResource("system-assistant/README.md").getContentAsString(UTF_8);
        for (String path : List.of("catalog.json", "contracts/tickets_read.yaml", "skills/tickets_basics/SKILL.md", "profiles.json")) {
            var file = workspace.resolve("system-assistant").resolve(path);
            Files.createDirectories(file.getParent());
            Files.writeString(file, example(guide, path));
        }

        var properties = new LocalWorkspaceProperties();
        properties.setDirectory(workspace.toString());
        var mapper = new ObjectMapper();
        try (var validators = Validation.buildDefaultValidatorFactory()) {
            var store = new SystemAssistantConfigurationStore(new LocalWorkspacePaths(properties),
                    new LocalWorkspaceJsonFileStore(mapper), validators.getValidator(), mapper);
            var service = new SystemAssistantConfigurationService(new OpenApiImporter(mapper), store, new OpenApiToolCatalog());
            service.load();

            var profile = service.snapshot().forProfile("0a1245cf-b3b3-48bd-a093-95a46336f114");
            assertThat(profile.skills()).extracting(Skill::id).containsExactly("tickets_basics");
            assertThat(profile.executions()).hasSize(1);
            var operation = profile.executions().get(0).operation();
            assertThat(operation.name()).isEqualTo("oa_tickets_read_getTicket");
            assertThat(operation.effect()).isEqualTo("READ_ONLY");
            var response = mapper.readTree("{\"status\":\"OPEN\",\"id\":\"crm-1\"}");
            assertThat(operation.responseProjection().project(200, "application/json", response))
                    .isEqualTo(mapper.readTree("{\"status\":\"OPEN\"}"));
        }
    }

    @Test
    void acceptsTheOptionalStatusChangeExample() throws IOException {
        var guide = new ClassPathResource("system-assistant/README.md").getContentAsString(UTF_8);
        var mapper = new ObjectMapper();
        var operations = new OpenApiImporter(mapper).parse("tickets_write", example(guide, "contracts/tickets_write.yaml"));
        assertThat(operations).hasSize(1);
        var operation = operations.get(0);
        assertThat(operation.name()).isEqualTo("oa_tickets_write_setTicketStatus");
        assertThat(operation.effect()).isEqualTo("MUTATION");
        OpenApiSchema.validate(operation.validationSchema(),
                mapper.readTree("{\"path\":{\"id\":\"crm-1\"},\"body\":{\"status\":\"CLOSED\"}}"), "arguments");
    }

    private static String example(String guide, String path) {
        var section = Pattern.compile("(?ms)^### `" + Pattern.quote(path) + "`\\R\\R```\\w+\\R(.*?)^```\\r?$").matcher(guide);
        assertThat(section.find()).as("example for %s", path).isTrue();
        return section.group(1);
    }
}
