package pl.mkn.tdw.features.systemassistant.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import pl.mkn.tdw.localworkspace.storage.LocalWorkspacePaths;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.StandardCopyOption;

@Slf4j
@Component
@RequiredArgsConstructor
class SystemAssistantWorkspaceReadme {
    private final LocalWorkspacePaths paths;

    @PostConstruct
    void installIfMissing() {
        var directory = paths.root().resolve("system-assistant");
        var readme = directory.resolve("README.md");
        try {
            Files.createDirectories(directory);
            if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Oczekiwano katalogu system-assistant w workspace.");
            }
            if (Files.exists(readme, LinkOption.NOFOLLOW_LINKS)) return;

            var guide = new ClassPathResource("system-assistant/README.md");
            try (var input = guide.getInputStream()) {
                var staged = Files.createTempFile(directory, ".readme-", ".tmp");
                try {
                    Files.copy(input, staged, StandardCopyOption.REPLACE_EXISTING);
                    Files.move(staged, readme);
                } catch (FileAlreadyExistsException ignored) {
                    // Another initializer or the operator supplied the guide.
                } finally {
                    Files.deleteIfExists(staged);
                }
            }
        } catch (IOException failure) {
            log.warn("Nie udało się dołączyć instrukcji System Assistant do {}.", readme, failure);
        }
    }
}
