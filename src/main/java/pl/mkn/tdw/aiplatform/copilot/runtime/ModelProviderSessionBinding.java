package pl.mkn.tdw.aiplatform.copilot.runtime;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

/** A session may send its conversation only to the backend that created it. */
public final class ModelProviderSessionBinding {
    private ModelProviderSessionBinding() {}

    static Path file(CopilotSdkProperties sdk, String id) {
        return sdk.resolvedCopilotHome().resolve("model-provider-bindings")
                .resolve(UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8)).toString());
    }

    public static void verify(CopilotSdkProperties sdk, String id, boolean resume) {
        var provider = sdk.modelProvider();
        if (id == null || id.isBlank()) {
            if (provider.custom()) throw new IllegalStateException("Własny dostawca wymaga identyfikatora sesji.");
            return;
        }
        var binding = file(sdk, id);
        var target = provider.custom() ? provider.getBaseUrl().toString() : "copilot";
        try {
            if (!resume) {
                if (provider.custom() && Files.notExists(binding)
                        && Files.exists(sdk.resolvedCopilotHome().resolve("session-state").resolve(id)))
                    throw new IllegalStateException("Sesja należy do innego dostawcy. Rozpocznij nową analizę.");
                Files.createDirectories(binding.getParent());
                try {
                    Files.writeString(binding, target, StandardOpenOption.CREATE_NEW);
                    return;
                } catch (FileAlreadyExistsException existing) {
                    // A retry must respect the original destination.
                }
            }
            if (resume && !provider.custom() && Files.notExists(binding)) return;
            if (Files.exists(binding) && Files.readString(binding).equals(target)) return;
            throw new IllegalStateException("Zmieniono dostawcę tej sesji. Rozpocznij nową rozmowę lub analizę.");
        } catch (IOException e) {
            throw new IllegalStateException("Nie udało się potwierdzić dostawcy zapisanej sesji.", e);
        }
    }
}
