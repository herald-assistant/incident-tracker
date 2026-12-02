package pl.mkn.tdw.localworkspace.settings;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.jna.Platform;
import com.sun.jna.platform.win32.Crypt32Util;
import com.sun.jna.platform.win32.Win32Exception;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pl.mkn.tdw.localworkspace.LocalWorkspaceProperties;
import pl.mkn.tdw.localworkspace.LocalWorkspaceStorageException;
import pl.mkn.tdw.localworkspace.storage.LocalWorkspaceJsonFileStore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Arrays;

import static com.sun.jna.platform.win32.WinCrypt.CRYPTPROTECT_UI_FORBIDDEN;

@Component
public class FileSystemLocalWorkspaceSettingsStore implements LocalWorkspaceSettingsStore {

    private final LocalWorkspaceProperties properties;
    private final LocalWorkspaceJsonFileStore jsonFileStore;
    private final ObjectMapper objectMapper;
    private final Path settingsPath;

    public FileSystemLocalWorkspaceSettingsStore(
            LocalWorkspaceProperties properties,
            LocalWorkspaceJsonFileStore jsonFileStore,
            ObjectMapper objectMapper,
            @Value("${user.home}") String userHome
    ) {
        this.properties = properties;
        this.jsonFileStore = jsonFileStore;
        this.objectMapper = objectMapper;
        this.settingsPath = Path.of(userHome, ".tdw", "settings").toAbsolutePath().normalize();
    }

    @Override
    public synchronized LocalWorkspaceSettingsFile read() {
        if (!enabled()) {
            return LocalWorkspaceSettingsFile.empty();
        }

        try {
            var protectedData = Files.readAllBytes(settingsPath);
            var json = Crypt32Util.cryptUnprotectData(protectedData, CRYPTPROTECT_UI_FORBIDDEN);
            try {
                var settings = objectMapper.readerFor(LocalWorkspaceSettingsFile.class)
                        .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                        .<LocalWorkspaceSettingsFile>readValue(json);
                if (settings == null || !LocalWorkspaceSettingsFile.SCHEMA.equals(settings.schema())
                        || settings.version() != LocalWorkspaceSettingsFile.VERSION) {
                    throw new WorkspaceSettingsStorageException("Unsupported format of the encrypted TDW settings.");
                }
                return settings;
            } finally {
                Arrays.fill(json, (byte) 0);
            }
        } catch (NoSuchFileException exception) {
            return LocalWorkspaceSettingsFile.empty();
        } catch (Win32Exception | LinkageError exception) {
            throw new WorkspaceSettingsStorageException(
                    "Could not decrypt TDW settings using the current Windows account.");
        } catch (JsonProcessingException exception) {
            throw new WorkspaceSettingsStorageException("Invalid content in the encrypted TDW settings.");
        } catch (IOException exception) {
            throw new WorkspaceSettingsStorageException("Could not read the encrypted TDW settings file.");
        }
    }

    @Override
    public synchronized LocalWorkspaceSettingsFile save(LocalWorkspaceSettingsFile settings) {
        var normalized = settings == null ? LocalWorkspaceSettingsFile.empty() : settings;
        if (!enabled()) {
            return normalized;
        }

        read();
        try {
            var json = objectMapper.writeValueAsBytes(normalized);
            try {
                var protectedData = Crypt32Util.cryptProtectData(json, CRYPTPROTECT_UI_FORBIDDEN);
                jsonFileStore.writeBytesAtomic(settingsPath, protectedData);
                return normalized;
            } finally {
                Arrays.fill(json, (byte) 0);
            }
        } catch (Win32Exception | LinkageError exception) {
            throw new WorkspaceSettingsStorageException("Could not encrypt TDW settings using Windows DPAPI.");
        } catch (JsonProcessingException | LocalWorkspaceStorageException exception) {
            throw new WorkspaceSettingsStorageException("Could not write the encrypted TDW settings file.");
        }
    }

    @Override
    public boolean enabled() {
        return Platform.isWindows() && properties.isEnabled();
    }

    @Override
    public Path settingsPath() {
        return settingsPath;
    }
}
