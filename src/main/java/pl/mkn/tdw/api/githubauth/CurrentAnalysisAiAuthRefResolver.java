package pl.mkn.tdw.api.githubauth;

import org.springframework.stereotype.Component;
import pl.mkn.tdw.shared.ai.AnalysisAiAuthRef;
import pl.mkn.tdw.shared.ai.AnalysisAiAuthRefResolver;

@Component
@lombok.RequiredArgsConstructor
public class CurrentAnalysisAiAuthRefResolver implements AnalysisAiAuthRefResolver {

    private final pl.mkn.tdw.aiplatform.copilot.runtime.ModelProviderProperties provider;

    @Override
    public AnalysisAiAuthRef resolveForCurrentRequest() {
        if (provider.custom())
            return new AnalysisAiAuthRef("openai-compatible", "MODEL_PROVIDER", provider.getBaseUrl().toString(),
                    provider.getBaseUrl().toString(), false);
        return AnalysisAiAuthRef.localToken("Workspace fine-grained PAT");
    }
}
