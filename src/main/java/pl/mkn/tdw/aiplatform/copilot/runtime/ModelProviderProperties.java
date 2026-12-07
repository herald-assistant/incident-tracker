package pl.mkn.tdw.aiplatform.copilot.runtime;

import com.github.copilot.rpc.ProviderConfig;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.List;
import java.util.Map;

@Getter
@Setter
@Component
@ConfigurationProperties("analysis.ai.model-provider")
public class ModelProviderProperties {
    public enum Mode { COPILOT, OPENAI_COMPATIBLE }
    public enum WireApi { AUTO, RESPONSES, COMPLETIONS }

    private Mode mode = Mode.COPILOT;
    private WireApi wireApi = WireApi.AUTO;
    private URI baseUrl;
    private String apiKey;
    private String defaultModel;
    private Map<String, Capabilities> models = Map.of();

    public record Capabilities(int contextWindowTokens, int maxPromptTokens, boolean longContext,
                               List<String> reasoningEfforts) {
        public Capabilities {
            reasoningEfforts = reasoningEfforts == null ? List.of() : List.copyOf(reasoningEfforts);
            if (contextWindowTokens < 0 || maxPromptTokens < 0 || maxPromptTokens > contextWindowTokens
                    || longContext && (contextWindowTokens == 0 || maxPromptTokens == 0))
                throw new IllegalArgumentException("Niepoprawne limity kontekstu modelu.");
        }
    }

    public boolean custom() { return mode == Mode.OPENAI_COMPATIBLE; }

    @PostConstruct
    public void validate() {
        if (!custom()) return;
        if (baseUrl == null || baseUrl.getHost() == null || !List.of("http", "https").contains(baseUrl.getScheme())
                || baseUrl.getUserInfo() != null || baseUrl.getQuery() != null || baseUrl.getFragment() != null
                || !StringUtils.hasText(apiKey))
            throw new IllegalStateException("Ustaw analysis.ai.model-provider.base-url (HTTP/S) i api-key.");
        baseUrl = URI.create(baseUrl.normalize().toString().replaceAll("/+$", ""));
    }

    ProviderConfig sdkProvider(String model, String effort) {
        if (!StringUtils.hasText(model))
            throw new IllegalArgumentException("Wybierz model lub ustaw analysis.ai.model-provider.default-model.");
        var metadata = models.get(model);
        if (StringUtils.hasText(effort) && (metadata == null || !metadata.reasoningEfforts().contains(effort)))
            throw new IllegalArgumentException("Brak skonfigurowanego wsparcia dla wybranego reasoning effort modelu " + model);
        var format = switch (wireApi) {
            case RESPONSES -> "responses";
            case COMPLETIONS -> "completions";
            case AUTO -> URI.create("https://api.openai.com/v1").equals(baseUrl) ? "responses" : "completions";
        };
        var config = new ProviderConfig().setType("openai").setWireApi(format)
                .setModelId(model).setWireModel(model).setBaseUrl(baseUrl.toString()).setApiKey(apiKey);
        if (metadata != null && metadata.maxPromptTokens() > 0) config.setMaxPromptTokens(metadata.maxPromptTokens());
        return config;
    }
}
