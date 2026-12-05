package pl.mkn.tdw.features.systemassistant.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantConfiguration;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantConfiguration.*;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantException;
import pl.mkn.tdw.integrations.httpauth.contract.HttpAuthProfile;
import pl.mkn.tdw.localworkspace.storage.*;
import pl.mkn.tdw.shared.error.UserFacingErrorType;

import java.io.IOException;
import java.nio.file.Files;
import java.util.*;

import static java.nio.charset.StandardCharsets.UTF_8;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "system-assistant.enabled", havingValue = "true")
public class SystemAssistantConfigurationStore {
    private final LocalWorkspacePaths paths;
    private final LocalWorkspaceJsonFileStore files;
    private final Validator validator;
    private final ObjectMapper mapper;

    private record Entry(String id, String name) {}
    private record Catalog(int version, List<Entry> apis, List<Entry> skills) {}
    private record Profiles(int version, List<Profile> profiles) {}
    private record Auth(int version, List<HttpAuthProfile> authProfiles) {}

    private AssistantStorageTransaction transaction() {
        return new AssistantStorageTransaction(paths.root().resolve("system-assistant"), files, mapper);
    }

    public synchronized SystemAssistantConfiguration read() {
        try {
            var disk = transaction();
            disk.recover();
            var index = disk.current("catalog.json");
            var profiles = disk.current("profiles.json");
            var encrypted = disk.current("store");
            if (index == null && profiles == null && encrypted == null) return SystemAssistantConfiguration.empty();
            var catalog = mapper.readValue(index, Catalog.class);
            var assignments = mapper.readValue(profiles, Profiles.class);
            checkVersion(catalog.version());
            checkVersion(assignments.version());
            var apis = new ArrayList<ApiDefinition>();
            for (var entry : catalog.apis()) {
                var yaml = Files.readString(disk.path(contractPath(entry.id())));
                apis.add(new ApiDefinition(entry.id(), entry.name(), yaml));
            }
            var skills = new ArrayList<Skill>();
            for (var entry : catalog.skills()) {
                var text = Files.readString(disk.path(skillPath(entry.id())));
                skills.add(AssistantSkillDocument.parse(entry.id(), entry.name(), text));
            }
            var value = new SystemAssistantConfiguration(apis, skills, assignments.profiles(), readAuth(encrypted));
            if (!validator.validate(value).isEmpty()) throw new IOException("Invalid configuration");
            return value;
        } catch (IOException | RuntimeException | LinkageError failure) {
            throw new SystemAssistantException("CONFIGURATION_UNAVAILABLE", UserFacingErrorType.SERVICE_UNAVAILABLE,
                    "Bieżąca konfiguracja jest uszkodzona, niedostępna lub ma nieobsługiwany format.");
        }
    }

    public synchronized void write(SystemAssistantConfiguration value) {
        try {
            var disk = transaction();
            disk.recover();
            var desired = new LinkedHashMap<String, byte[]>();
            var apis = new ArrayList<Entry>();
            for (var api : value.apis()) {
                apis.add(new Entry(api.id(), api.name()));
                desired.put(contractPath(api.id()), api.yaml().getBytes(UTF_8));
            }
            var skills = new ArrayList<Entry>();
            for (var skill : value.skills()) {
                skills.add(new Entry(skill.id(), skill.name()));
                desired.put(skillPath(skill.id()), AssistantSkillDocument.render(skill).getBytes(UTF_8));
            }
            boolean empty = value.equals(SystemAssistantConfiguration.empty());
            desired.put("catalog.json", empty ? null : json(new Catalog(1, apis, skills)));
            desired.put("profiles.json", empty ? null : json(new Profiles(1, value.profiles())));
            if (value.authProfiles().isEmpty()) desired.put("store", null);
            else {
                var previous = disk.current("store");
                if (!sameAuth(previous, value.authProfiles())) {
                    var plain = json(new Auth(1, value.authProfiles()));
                    try {
                        desired.put("store", WindowsDataProtection.protect(plain));
                    } finally {
                        Arrays.fill(plain, (byte) 0);
                    }
                }
            }
            markRemoved(disk.current("catalog.json"), desired);
            disk.apply(desired);
        } catch (IOException | RuntimeException | LinkageError failure) {
            throw new SystemAssistantException("CONFIGURATION_SAVE_FAILED", UserFacingErrorType.SERVICE_UNAVAILABLE,
                    "Nie udało się zapisać konfiguracji. Sprawdź dostęp do workspace i konta Windows dla Auth.");
        }
    }

    private void markRemoved(byte[] previous, Map<String, byte[]> desired) throws IOException {
        if (previous == null) return;
        Catalog catalog;
        try {
            catalog = mapper.readValue(previous, Catalog.class);
        } catch (JsonProcessingException malformed) {
            // A full PUT can repair a corrupt catalog. Unidentified files are not ours to delete.
            return;
        }
        if (catalog == null || catalog.version() != 1) return;
        if (catalog.apis() != null) for (var api : catalog.apis()) {
            if (api != null && validId(api.id(), 24)) desired.putIfAbsent(contractPath(api.id()), null);
        }
        if (catalog.skills() != null) for (var skill : catalog.skills()) {
            if (skill != null && validId(skill.id(), 40)) desired.putIfAbsent(skillPath(skill.id()), null);
        }
    }

    private List<HttpAuthProfile> readAuth(byte[] encrypted) throws IOException {
        if (encrypted == null) return List.of();
        var plain = WindowsDataProtection.unprotect(encrypted);
        try {
            var auth = mapper.readValue(plain, Auth.class);
            checkVersion(auth.version());
            return Objects.requireNonNull(auth.authProfiles());
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }

    private boolean sameAuth(byte[] previous, List<HttpAuthProfile> desired) {
        try {
            return readAuth(previous).equals(desired);
        } catch (IOException | RuntimeException invalid) {
            // Full replacement can repair an unreadable prior Auth file.
            return false;
        }
    }

    private byte[] json(Object value) throws JsonProcessingException {
        return mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(value);
    }

    private static void checkVersion(int version) throws IOException {
        if (version != 1) throw new IOException("Unsupported storage version");
    }

    private static String contractPath(String id) { return "contracts/" + filename(id, 24) + ".yaml"; }
    private static String skillPath(String id) { return "skills/" + filename(id, 40) + "/SKILL.md"; }
    private static boolean validId(String id, int limit) {
        return id != null && id.length() <= limit && id.matches("[a-z][a-z0-9_]*");
    }

    private static String filename(String id, int limit) {
        if (!validId(id, limit)) throw new IllegalArgumentException("Invalid entry ID");
        return id.matches("con|prn|aux|nul|com[1-9]|lpt[1-9]") ? "~" + id : id;
    }
}
