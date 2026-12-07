package pl.mkn.tdw.api.aioptions;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import pl.mkn.tdw.aiplatform.copilot.runtime.ModelProviderProperties;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotFineGrainedPat;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotPatSource;

@RestController
@RequiredArgsConstructor
public class ModelProviderStatusController {
    private final ModelProviderProperties provider;
    private final CopilotPatSource pat;

    public record Status(boolean configured, String mode, String endpoint, String settingsUrl) {}

    @GetMapping("/api/analysis/ai/provider")
    public Status status() {
        return provider.custom() ? new Status(true, "openai-compatible", provider.getBaseUrl().toString(), "/workspace-settings")
                : new Status(CopilotFineGrainedPat.valid(pat.currentPat()), "copilot", null, "/workspace-settings");
    }
}
