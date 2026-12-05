package pl.mkn.tdw.features.systemassistant.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import pl.mkn.tdw.agenttools.openapi.OpenApiToolCatalog;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantConfiguration;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantConfiguration.*;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthProfile;
import pl.mkn.tdw.localworkspace.LocalWorkspaceProperties;
import pl.mkn.tdw.localworkspace.storage.*;

import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class AssistantStorageTransactionTest {
    @TempDir Path workspace;
    private final ObjectMapper mapper = new ObjectMapper();
    private final LocalWorkspaceJsonFileStore files = mock(LocalWorkspaceJsonFileStore.class, org.mockito.AdditionalAnswers.delegatesTo(new LocalWorkspaceJsonFileStore(mapper)));

    @Test void resumesInterruptedRollbackAndPreservesUnmanagedFiles() throws Exception {
        Path root = workspace.resolve("system-assistant");
        var disk = new AssistantStorageTransaction(root, files, mapper);
        disk.apply(Map.of("catalog.json", "old".getBytes(UTF_8)));
        Files.writeString(root.resolve("notes.txt"), "mine");
        var changed = new LinkedHashMap<String, byte[]>();
        changed.put("catalog.json", "new".getBytes(UTF_8));
        changed.put("skills/new.md", "added".getBytes(UTF_8));
        changed.put("profiles.json", "last".getBytes(UTF_8));
        doThrow(new AssertionError("power loss")).when(files).writeBytesAtomic(eq(root.resolve("profiles.json")), any());
        assertThatThrownBy(() -> disk.apply(changed)).isInstanceOf(AssertionError.class);
        assertThat(Files.readString(root.resolve("catalog.json"))).isEqualTo("new");
        assertThat(root.resolve("skills/new.md")).exists();
        doThrow(new IllegalStateException("disk unavailable")).when(files).writeBytesAtomic(eq(root.resolve("catalog.json")), any());
        assertThatThrownBy(disk::recover).isInstanceOf(IllegalStateException.class);
        assertThat(root.resolve(".work/undo.json")).exists();
        var restarted = new AssistantStorageTransaction(root, new LocalWorkspaceJsonFileStore(mapper), mapper);
        restarted.recover();
        restarted.recover();
        assertThat(Files.readString(root.resolve("catalog.json"))).isEqualTo("old");
        assertThat(root.resolve("skills/new.md")).doesNotExist();
        assertThat(root.resolve(".work/undo.json")).doesNotExist();
        assertThat(Files.readString(root.resolve("notes.txt"))).isEqualTo("mine");
        var staging = Files.writeString(root.resolve(".work/undo.json.tmp-" + UUID.randomUUID()), "incomplete");
        restarted.recover();
        assertThat(staging).doesNotExist();
        assertThat(Files.readString(root.resolve("catalog.json"))).isEqualTo("old");
    }

    @Test void ioFailureDuringSaveRollsBackBeforePublishingAnyProfile() throws Exception {
        var props = new LocalWorkspaceProperties();
        props.setDirectory(workspace.toString());
        var root = workspace.resolve("system-assistant");
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var store = new SystemAssistantConfigurationStore(new LocalWorkspacePaths(props), files, factory.getValidator(), mapper);
            var catalog = new OpenApiToolCatalog();
            var service = new SystemAssistantConfigurationService((id, yaml) -> List.of(), store, catalog);
            var original = new SystemAssistantConfiguration(List.of(), List.of(new Skill("s", "S", "before")),
                    List.of(new Profile("old", "Old", "*", List.of(), List.of("s"))), List.of());
            service.save(original);
            var accepted = service.snapshot().forProfile("old");
            var update = new SystemAssistantConfiguration(List.of(), List.of(new Skill("s", "S", "after")),
                    List.of(new Profile("next", "Next", "*", List.of(), List.of("s"))), List.of());
            doThrow(new IllegalStateException("write failed")).doAnswer(call -> {
                new LocalWorkspaceJsonFileStore(mapper).writeBytesAtomic(call.getArgument(0), call.getArgument(1));
                return null;
            }).when(files).writeBytesAtomic(eq(root.resolve("profiles.json")), any());
            assertThatThrownBy(() -> service.save(update)).hasMessageContaining("zapisać");
            assertThat(root.resolve("skills/s.md")).hasContent("before");
            assertThat(root.resolve(".work/undo.json")).doesNotExist();
            assertThat(service.current()).isEqualTo(original);
            assertThat(catalog.current()).containsOnlyKeys("old");
            service.save(update);
            assertThat(store.read()).isEqualTo(update);
            assertThat(catalog.current()).containsOnlyKeys("next");
            assertThat(accepted.skills()).isEqualTo(original.skills());
        }
    }

    @Test @EnabledOnOs(OS.WINDOWS)
    void failedDeletionRestoresPreviousSetOnNextAccess() throws Exception {
        var disk = new AssistantStorageTransaction(workspace, files, mapper);
        disk.apply(Map.of("catalog.json", bytes("old"), "skills/old.md", bytes("before")));
        var changes = new LinkedHashMap<String, byte[]>();
        changes.put("catalog.json", bytes("changed"));
        changes.put("skills/old.md", null);
        try (var lock = FileChannel.open(workspace.resolve("skills/old.md"), StandardOpenOption.READ,
                com.sun.nio.file.ExtendedOpenOption.NOSHARE_DELETE)) {
            assertThatThrownBy(() -> disk.apply(changes)).isInstanceOf(java.io.IOException.class);
            assertThat(workspace.resolve(".work/undo.json")).exists();
        }
        disk.recover();
        assertThat(disk.current("catalog.json")).isEqualTo(bytes("old"));
        assertThat(disk.current("skills/old.md")).isEqualTo(bytes("before"));
        disk.apply(changes);
        assertThat(disk.current("skills/old.md")).isNull();
        assertThat(disk.current("catalog.json")).isEqualTo(bytes("changed"));
    }

    @Test void fullSavesWriteOnlyTheExpectedFilesAndSerializeConcurrentRequests() throws Exception {
        var props = new LocalWorkspaceProperties();
        props.setDirectory(workspace.toString());
        var root = workspace.resolve("system-assistant");
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var store = new SystemAssistantConfigurationStore(new LocalWorkspacePaths(props), files, factory.getValidator(), mapper);
            var service = new SystemAssistantConfigurationService((id, yaml) -> List.of(), store, new OpenApiToolCatalog());
            var api = new ApiDefinition("con", "First", "a\r\nb\n");
            var first = new Skill("nul", "First", "# Żółć\r\n");
            var second = new Skill("second", "Second", "text");
            var start = new SystemAssistantConfiguration(List.of(api), List.of(second, first), List.of(), List.of());
            service.save(start);
            assertThat(store.read()).isEqualTo(start);
            assertThat(root.resolve("contracts/~con.yaml")).hasBinaryContent(bytes(api.yaml()));
            assertThat(root.resolve("skills/~nul.md")).hasBinaryContent(bytes(first.content()));
            clearInvocations(files);
            service.save(start);
            verifyNoInteractions(files);
            var renamed = new SystemAssistantConfiguration(List.of(new ApiDefinition("con", "New", api.yaml())),
                    List.of(first, second), List.of(), List.of());
            service.save(renamed);
            assertOnlyWrites(root, "catalog.json");
            var edit = new SystemAssistantConfiguration(renamed.apis(), List.of(new Skill("nul", "First", "edit"), second), List.of(), List.of());
            service.save(edit);
            assertOnlyWrites(root, "skills/~nul.md");
            var assigned = new SystemAssistantConfiguration(edit.apis(), edit.skills(),
                    List.of(new Profile("p", "P", "*", List.of(new ApiBinding("con", null)), List.of("nul"))), List.of());
            service.save(assigned);
            assertOnlyWrites(root, "profiles.json");
            Files.writeString(root.resolve("skills/local.md"), "other");
            var gate = new CountDownLatch(1);
            var pool = Executors.newFixedThreadPool(2);
            try {
                var a = pool.submit(() -> { gate.await(); return service.save(start); });
                var b = pool.submit(() -> { gate.await(); return service.save(assigned); });
                gate.countDown();
                a.get(10, TimeUnit.SECONDS);
                b.get(10, TimeUnit.SECONDS);
            } finally {
                pool.shutdownNow();
            }
            assertThat(store.read()).isIn(start, assigned).isEqualTo(service.current());
            service.save(SystemAssistantConfiguration.empty());
            assertThat(store.read()).isEqualTo(SystemAssistantConfiguration.empty());
            assertThat(root.resolve("catalog.json")).doesNotExist();
            assertThat(root.resolve("profiles.json")).doesNotExist();
            assertThat(root.resolve("contracts/~con.yaml")).doesNotExist();
            assertThat(root.resolve("skills/second.md")).doesNotExist();
            assertThat(root.resolve("skills/local.md")).hasContent("other");
        }
    }

    @Test void failedProtectionDoesNotActivateOrWriteSecrets() throws Exception {
        var props = new LocalWorkspaceProperties();
        props.setDirectory(workspace.toString());
        try (var factory = Validation.buildDefaultValidatorFactory(); var dpapi = mockStatic(WindowsDataProtection.class)) {
            var store = new SystemAssistantConfigurationStore(new LocalWorkspacePaths(props), files, factory.getValidator(), mapper);
            var catalog = new OpenApiToolCatalog();
            var service = new SystemAssistantConfigurationService((id, yaml) -> List.of(), store, catalog);
            var profile = new Profile("old", "Old", "*", List.of(), List.of());
            var old = new SystemAssistantConfiguration(List.of(), List.of(), List.of(profile), List.of());
            service.save(old);
            clearInvocations(files);
            var secret = new HttpAuthProfile("a","A","BEARER",null,null,"test-token",null,null,null,null,null,null,null);
            dpapi.when(() -> WindowsDataProtection.protect(any())).thenThrow(new UnsupportedOperationException());
            assertThatThrownBy(() -> service.save(new SystemAssistantConfiguration(List.of(), List.of(), List.of(), List.of(secret))))
                    .hasMessageContaining("zapisać");
            assertThat(service.current()).isEqualTo(old);
            assertThat(catalog.current()).containsOnlyKeys("old");
            assertThat(store.read()).isEqualTo(old);
            verifyNoInteractions(files);
        }
    }

    @Test @EnabledOnOs(OS.WINDOWS)
    void rotatingCredentialsJournalsOnlyTheOldCiphertext() throws Exception {
        var props = new LocalWorkspaceProperties();
        props.setDirectory(workspace.toString());
        var root = workspace.resolve("system-assistant");
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var store = new SystemAssistantConfigurationStore(new LocalWorkspacePaths(props), files, factory.getValidator(), mapper);
            var old = bearerConfiguration("first-secret");
            var replacement = bearerConfiguration("second-secret");
            store.write(old);
            var originalBytes = Files.readAllBytes(root.resolve("store"));
            doThrow(new AssertionError("power loss")).when(files).writeBytesAtomic(eq(root.resolve("store")), any());
            assertThatThrownBy(() -> store.write(replacement)).isInstanceOf(AssertionError.class);
            var journal = mapper.readTree(Files.readAllBytes(root.resolve(".work/undo.json")));
            var entries = journal.required("originals");
            assertThat(entries.size()).isOne();
            assertThat(entries.get(0).required("path").asText()).isEqualTo("store");
            assertThat(entries.get(0).required("bytes").binaryValue()).isEqualTo(originalBytes);
            var restarted = new SystemAssistantConfigurationStore(new LocalWorkspacePaths(props),
                    new LocalWorkspaceJsonFileStore(mapper), factory.getValidator(), mapper);
            assertThat(restarted.read()).isEqualTo(old);
            restarted.write(replacement);
            assertThat(restarted.read()).isEqualTo(replacement);
            assertThat(Files.readAllBytes(root.resolve("store"))).isNotEqualTo(originalBytes);
        }
    }

    private SystemAssistantConfiguration bearerConfiguration(String token) {
        var auth = new HttpAuthProfile("auth", "Auth", "BEARER", null, null, token,
                null, null, null, null, null, null, null);
        return new SystemAssistantConfiguration(List.of(), List.of(), List.of(), List.of(auth));
    }

    private void assertOnlyWrites(Path root, String file) {
        verify(files).writeBytesAtomic(eq(root.resolve(".work/undo.json")), any());
        verify(files).writeBytesAtomic(eq(root.resolve(file)), any());
        verifyNoMoreInteractions(files);
        clearInvocations(files);
    }

    private static byte[] bytes(String value) { return value.getBytes(UTF_8); }
}
