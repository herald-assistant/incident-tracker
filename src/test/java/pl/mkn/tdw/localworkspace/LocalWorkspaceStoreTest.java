package pl.mkn.tdw.localworkspace;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sun.jna.platform.win32.Crypt32Util;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import pl.mkn.tdw.localworkspace.analysisruns.FileSystemLocalAnalysisRunStore;
import pl.mkn.tdw.localworkspace.analysisruns.LocalAnalysisRunContinuation;
import pl.mkn.tdw.localworkspace.analysisruns.LocalAnalysisRunIndexEntry;
import pl.mkn.tdw.localworkspace.analysisruns.LocalAnalysisRunRecord;
import pl.mkn.tdw.localworkspace.settings.FileSystemLocalWorkspaceSettingsStore;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceAppUiSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceConfluenceSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceCopilotSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceDynatraceSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceElasticsearchSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceGitLabSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceJiraSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceConfigDriftViewerGitLabSettings;
import pl.mkn.tdw.localworkspace.settings.LocalWorkspaceSettingsFile;
import pl.mkn.tdw.localworkspace.settings.WorkspaceSettingsStorageException;
import pl.mkn.tdw.localworkspace.storage.LocalWorkspaceJsonFileStore;
import pl.mkn.tdw.localworkspace.storage.LocalWorkspacePaths;
import pl.mkn.tdw.localworkspace.tokens.FileSystemLocalAccessTokenStore;
import pl.mkn.tdw.localworkspace.tokens.LocalAccessTokenRecord;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalWorkspaceStoreTest {

    private static final Instant CREATED_AT = Instant.parse("2026-06-20T10:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-06-20T10:05:00Z");
    private static final Instant COMPLETED_AT = Instant.parse("2026-06-20T10:06:00Z");

    private final ObjectMapper objectMapper = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    @TempDir
    Path tempDir;

    @Test
    void restoresIndependentPrivateSnapshotsAfterRestartAndPreservesThemAcrossProgressAndReportEdits() throws Exception {
        var first = fixture(true);
        var id = "crm-http-run";
        var index = indexEntry(id, "ux-inspector", "CRM contact");
        first.runStore.save(index, runRecord(id));
        var entries = pl.mkn.tdw.common.HttpHistoryTestFixtures.MAPPER.createArrayNode().add(
                pl.mkn.tdw.common.HttpHistoryTestFixtures.entry(1, objectMapper.createObjectNode().put("notes", "CRM".repeat(40000))));
        var bytes = new byte[50000];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) i;
        entries.add(pl.mkn.tdw.common.HttpHistoryTestFixtures.entry(2, pl.mkn.tdw.common.HttpHistoryTestFixtures.file(bytes)));
        var history = pl.mkn.tdw.common.HttpHistoryTestFixtures.snapshot(entries);
        first.runStore.updateHttpHistorySnapshot(id, history);
        var store = new pl.mkn.tdw.localworkspace.analysisruns.LocalAnalysisRunStoreSnapshot(
                objectMapper.createObjectNode().put("customer", "CRM"), CREATED_AT, "https://crm.example.com", 0);
        first.runStore.updateStoreSnapshot(id, store);
        first.runStore.save(index, runRecord(id));
        var restarted = fixture(true);
        var restored = restarted.runStore.findById(id).orElseThrow();
        assertTrue(history.entries().toString().equals(restored.httpHistorySnapshot().entries().toString()), "Snapshot content changed after restart");
        assertEquals(history.capturedAt(), restored.httpHistorySnapshot().capturedAt());
        assertEquals(store, restored.storeSnapshot());
        assertFalse(restored.exportEnvelope().toString().contains("httpHistorySnapshot"));
        assertFalse(restored.exportEnvelope().toString().contains("CRM".repeat(100)));
        var edited = pl.mkn.tdw.localworkspace.analysisruns.LocalAnalysisRunReportEdit.update(restored, objectMapper, null, null);
        assertEquals(restored.httpHistorySnapshot(), edited.record().httpHistorySnapshot());
        assertEquals(store, edited.record().storeSnapshot());
        var read = new pl.mkn.tdw.localworkspace.analysisruns.tools.RunHttpHistoryTools(restarted.runStore, id)
                .readValue(1L, "responseBody", "/notes", null, null, null);
        assertEquals("ok", read.get("status"));
        assertEquals(true, read.get("hasMore"));
        var tools = new pl.mkn.tdw.localworkspace.analysisruns.tools.RunHttpHistoryTools(restarted.runStore, id);
        assertEquals("\"crm-contacts.bin\"", tools.readValue(2L, "responseBody", "/name", null, null, null).get("content"));
        var restoredFile = restored.httpHistorySnapshot().entries().get(1).at("/response/body/value");
        org.junit.jupiter.api.Assertions.assertArrayEquals(bytes,
                java.util.Base64.getDecoder().decode(restoredFile.at("/content/data").asText()));
        assertEquals(123456789, restoredFile.path("lastModified").asInt());
        restarted.runStore.delete(id);
        assertTrue(fixture(true).runStore.findById(id).isEmpty());
    }

    @Test
    void shouldSaveRunRecordAndKeepIndexLightweight() throws Exception {
        var fixture = fixture(true);

        fixture.runStore.save(indexEntry("analysis-1", "incident-analysis", "corr-123"), runRecord("analysis-1"));

        assertTrue(Files.exists(fixture.paths.indexFile()));
        assertTrue(Files.exists(fixture.paths.runFile("analysis-1")));

        var indexJson = Files.readString(fixture.paths.indexFile(), StandardCharsets.UTF_8);
        assertTrue(indexJson.contains("\"name\" : \"corr-123\""));
        assertFalse(indexJson.contains("very large prepared prompt"));
        assertFalse(indexJson.contains("dev3"));
        assertFalse(indexJson.contains("main"));
        assertFalse(indexJson.contains("gpt-5.4"));

        var runs = fixture.runStore.listRuns();

        assertEquals(1, runs.size());
        assertEquals("analysis-1", runs.get(0).analysisId());
        assertEquals("runs/analysis-1/run.json", runs.get(0).runPath());
        assertEquals("incident-analysis", runs.get(0).feature());
        assertEquals("corr-123", runs.get(0).name());
    }

    @Test
    void shouldListRunsFromIndexWithoutReadingRunJsonFiles() throws Exception {
        var fixture = fixture(true);
        fixture.runStore.save(indexEntry("analysis-1", "incident-analysis", "corr-123"), runRecord("analysis-1"));
        Files.writeString(fixture.paths.runFile("analysis-1"), "{broken-json", StandardCharsets.UTF_8);

        var runs = fixture.runStore.listRuns();

        assertEquals(1, runs.size());
        assertEquals("analysis-1", runs.get(0).analysisId());
        assertTrue(fixture.runStore.findById("analysis-1").isEmpty());
    }

    @Test
    void shouldRenameRunInIndexOnly() throws Exception {
        var fixture = fixture(true);
        fixture.runStore.save(indexEntry("analysis-1", "incident-analysis", "corr-123"), runRecord("analysis-1"));

        fixture.runStore.rename("analysis-1", "Awaria koszyka w dev3");

        var runs = fixture.runStore.listRuns();
        var storedRun = fixture.runStore.findById("analysis-1");
        assertEquals("Awaria koszyka w dev3", runs.get(0).name());
        assertTrue(storedRun.isPresent());
        assertFalse(Files.readString(fixture.paths.runFile("analysis-1"), StandardCharsets.UTF_8)
                .contains("Awaria koszyka w dev3"));
    }

    @Test
    void shouldNotCreateWorkspaceWhenStoreIsDisabled() {
        var fixture = fixture(false);

        fixture.runStore.save(indexEntry("analysis-1", "incident-analysis", "corr-123"), runRecord("analysis-1"));
        fixture.tokenStore.save(new LocalAccessTokenRecord(
                "local-token",
                "ghu_secret_token",
                "Local token",
                UPDATED_AT
        ));

        assertFalse(Files.exists(fixture.paths.root()));
        assertTrue(fixture.runStore.listRuns().isEmpty());
        assertTrue(fixture.tokenStore.listTokens().isEmpty());
        assertFalse(fixture.settingsStore.enabled());
    }

    @Test
    void shouldStoreAccessTokensOnlyInTokensJson() throws Exception {
        var fixture = fixture(true);

        fixture.tokenStore.save(new LocalAccessTokenRecord(
                "local-token",
                "ghu_secret_token",
                "Local token",
                UPDATED_AT
        ));
        fixture.runStore.save(indexEntry("analysis-1", "incident-analysis", "corr-123"), runRecord("analysis-1"));

        var indexJson = Files.readString(fixture.paths.indexFile(), StandardCharsets.UTF_8);
        var runJson = Files.readString(fixture.paths.runFile("analysis-1"), StandardCharsets.UTF_8);
        var tokensJson = Files.readString(fixture.paths.tokensFile(), StandardCharsets.UTF_8);

        assertTrue(tokensJson.contains("ghu_secret_token"));
        assertFalse(indexJson.contains("ghu_secret_token"));
        assertFalse(runJson.contains("ghu_secret_token"));
        assertEquals("ghu_secret_token", fixture.tokenStore.findByRef("local-token").orElseThrow().accessToken());
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void shouldEncryptSettingsAndShareThemAcrossWorkspaces() throws Exception {
        var fixture = fixture(true);
        var saved = new LocalWorkspaceSettingsFile(
                LocalWorkspaceSettingsFile.SCHEMA,
                LocalWorkspaceSettingsFile.VERSION,
                new LocalWorkspaceAppUiSettings("CRM workspace"),
                new LocalWorkspaceCopilotSettings("github_pat_crm_sample"),
                new LocalWorkspaceJiraSettings("https://jira.example.com", "crm-jira-token"),
                new LocalWorkspaceConfluenceSettings("https://confluence.example.com", "crm-confluence-token"),
                new LocalWorkspaceGitLabSettings("https://gitlab.example.com", "CRM/backend", "crm-gitlab-token"),
                new LocalWorkspaceConfigDriftViewerGitLabSettings(
                        "https://runtime-config.example.com", "crm-runtime-config-token"),
                new LocalWorkspaceElasticsearchSettings(
                        "https://elastic.example.com", "default", "logs-*", "Bearer crm-elastic-token"),
                new LocalWorkspaceDynatraceSettings("https://dynatrace.example.com", "crm-dynatrace-token"), java.util.Map.of());

        fixture.settingsStore.save(saved);

        var path = fixture.settingsStore.settingsPath();
        assertEquals(tempDir.resolve("home").resolve(".tdw").resolve("settings"), path);
        assertFalse(Files.exists(fixture.paths.root().resolve("settings.json")));

        var ciphertext = Files.readAllBytes(path);
        var serialized = new String(ciphertext, StandardCharsets.ISO_8859_1);
        assertFalse(serialized.contains("github_pat_crm_sample"));
        assertFalse(serialized.contains("tdw.workspace-settings"));
        var json = objectMapper.readTree(Crypt32Util.cryptUnprotectData(ciphertext));
        assertEquals(1, json.path("version").asInt());

        var otherWorkspace = new LocalWorkspaceProperties();
        otherWorkspace.setDirectory(tempDir.resolve("crm-other").toString());
        var restartedStore = settingsStore(otherWorkspace, new LocalWorkspaceJsonFileStore(objectMapper));
        assertEquals(path, restartedStore.settingsPath());
        assertEquals(saved, restartedStore.read());
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void shouldIgnoreLegacySettingsInTheWorkspaceAndRejectAnUnsupportedEncryptedVersion() throws Exception {
        var fixture = fixture(true);
        var legacyPath = fixture.paths.root().resolve("settings.json");
        Files.createDirectories(legacyPath.getParent());
        var legacy = """
                {
                  "schema": "tdw.workspace-settings",
                  "version": 6,
                  "appUi": { "title": "CRM legacy workspace" }
                }
                """;
        Files.writeString(legacyPath, legacy);
        assertEquals(LocalWorkspaceSettingsFile.empty(), fixture.settingsStore.read());
        var path = fixture.settingsStore.settingsPath();
        assertFalse(Files.exists(path));

        Files.createDirectories(path.getParent());
        Files.write(path, Crypt32Util.cryptProtectData(legacy.getBytes(StandardCharsets.UTF_8)));
        assertThrows(WorkspaceSettingsStorageException.class, fixture.settingsStore::read);
        assertThrows(WorkspaceSettingsStorageException.class,
                () -> fixture.settingsStore.save(LocalWorkspaceSettingsFile.empty()));
        assertEquals(legacy, new String(
                Crypt32Util.cryptUnprotectData(Files.readAllBytes(path)), StandardCharsets.UTF_8));
    }

    @Test
    void shouldKeepIndexConsistentForConcurrentRunSaves() throws Exception {
        var fixture = fixture(true, true);
        var runCount = 24;
        var executor = Executors.newFixedThreadPool(8);
        var startLatch = new CountDownLatch(1);
        var futures = new ArrayList<java.util.concurrent.Future<?>>();

        try {
            for (var index = 0; index < runCount; index++) {
                var runIndex = index;
                futures.add(executor.submit(() -> {
                    startLatch.await();
                    var analysisId = "analysis-" + runIndex;
                    fixture.runStore.save(
                            indexEntry(analysisId, "incident-analysis", "corr-" + runIndex),
                            runRecord(analysisId)
                    );
                    return null;
                }));
            }

            startLatch.countDown();
            for (var future : futures) {
                future.get(5, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS), "Run save workers should terminate");
        }

        var runs = fixture.runStore.listRuns();

        assertEquals(runCount, runs.size());
        for (var index = 0; index < runCount; index++) {
            var analysisId = "analysis-" + index;
            assertTrue(Files.exists(fixture.paths.runFile(analysisId)), "Run file should exist: " + analysisId);
            assertTrue(
                    runs.stream().anyMatch(entry -> entry.analysisId().equals(analysisId)),
                    "Index entry should exist: " + analysisId
            );
        }
    }

    private Fixture fixture(boolean enabled) {
        return fixture(enabled, false);
    }

    private Fixture fixture(boolean enabled, boolean slowIndexWrites) {
        var properties = new LocalWorkspaceProperties();
        properties.setEnabled(enabled);
        properties.setDirectory(tempDir.resolve("tdw-data").toString());
        var paths = new LocalWorkspacePaths(properties);
        var jsonFileStore = slowIndexWrites
                ? new SlowIndexLocalWorkspaceJsonFileStore(objectMapper)
                : new LocalWorkspaceJsonFileStore(objectMapper);
        return new Fixture(
                paths,
                new FileSystemLocalAnalysisRunStore(properties, paths, jsonFileStore),
                new FileSystemLocalAccessTokenStore(properties, paths, jsonFileStore),
                settingsStore(properties, jsonFileStore)
        );
    }

    private FileSystemLocalWorkspaceSettingsStore settingsStore(
            LocalWorkspaceProperties properties, LocalWorkspaceJsonFileStore jsonFileStore
    ) {
        return new FileSystemLocalWorkspaceSettingsStore(
                properties, jsonFileStore, objectMapper, tempDir.resolve("home").toString());
    }

    private LocalAnalysisRunIndexEntry indexEntry(String analysisId, String feature, String name) {
        return new LocalAnalysisRunIndexEntry(
                analysisId,
                LocalAnalysisRunRecord.SCHEMA,
                LocalAnalysisRunRecord.VERSION,
                "runs/" + analysisId + "/run.json",
                feature,
                name,
                "COMPLETED",
                CREATED_AT,
                UPDATED_AT,
                COMPLETED_AT
        );
    }

    private LocalAnalysisRunRecord runRecord(String analysisId) {
        var envelope = objectMapper.createObjectNode();
        envelope.put("schema", "tdw.analysis-export");
        envelope.put("version", 1);
        envelope.put("exportedAt", COMPLETED_AT.toString());
        var payload = envelope.putObject("payload");
        payload.put("type", "analysis-job");
        var job = payload.putObject("job");
        job.put("analysisId", analysisId);
        job.put("correlationId", "corr-123");
        job.put("status", "COMPLETED");
        job.put("environment", "dev3");
        job.put("gitLabBranch", "main");
        job.put("aiModel", "gpt-5.4");
        job.put("preparedPrompt", "very large prepared prompt");

        return LocalAnalysisRunRecord.v1(
                envelope,
                new LocalAnalysisRunContinuation(true, "CRM/runtime", "LOCAL_TOKEN", "local-token")
        );
    }

    private record Fixture(
            LocalWorkspacePaths paths,
            FileSystemLocalAnalysisRunStore runStore,
            FileSystemLocalAccessTokenStore tokenStore,
            FileSystemLocalWorkspaceSettingsStore settingsStore
    ) {
    }

    private static final class SlowIndexLocalWorkspaceJsonFileStore extends LocalWorkspaceJsonFileStore {

        private SlowIndexLocalWorkspaceJsonFileStore(ObjectMapper objectMapper) {
            super(objectMapper);
        }

        @Override
        public void writeAtomic(Path path, Object value) {
            if ("index.json".equals(path.getFileName().toString())) {
                try {
                    Thread.sleep(5);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            }
            super.writeAtomic(path, value);
        }
    }
}
