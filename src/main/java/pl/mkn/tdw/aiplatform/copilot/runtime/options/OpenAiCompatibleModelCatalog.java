package pl.mkn.tdw.aiplatform.copilot.runtime.options;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import pl.mkn.tdw.aiplatform.copilot.runtime.CopilotSdkProperties;
import pl.mkn.tdw.aiplatform.copilot.runtime.ModelProviderProperties;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotRunAuth;
import pl.mkn.tdw.shared.error.UserFacingApplicationException;
import pl.mkn.tdw.shared.error.UserFacingErrorType;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Instant;
import java.util.List;
import java.util.TreeSet;

@Component
public class OpenAiCompatibleModelCatalog implements CopilotModelOptionsProvider {
    private final ModelProviderProperties provider;
    private final CopilotSdkProperties sdk;
    private final RestClient client;
    private Instant expires = Instant.MIN;
    private CopilotModelOptionsResponse cached;

    public OpenAiCompatibleModelCatalog(ModelProviderProperties provider, CopilotSdkProperties sdk) {
        this.provider = provider;
        this.sdk = sdk;
        var transport = HttpClient.newBuilder().connectTimeout(sdk.getModelOptionsTimeout()).build();
        var factory = new JdkClientHttpRequestFactory(transport);
        factory.setReadTimeout(sdk.getModelOptionsTimeout());
        client = RestClient.builder().requestFactory(factory).build();
    }

    @Bean
    @Primary
    static CopilotModelOptionsProvider activeModelCatalog(ModelProviderProperties properties,
                                                          CopilotSdkModelOptionsProvider copilot,
                                                          OpenAiCompatibleModelCatalog custom) {
        return properties.custom() ? custom : copilot;
    }

    @Override public synchronized CopilotModelOptionsResponse modelOptions(CopilotRunAuth auth) {
        if (Instant.now().isBefore(expires)) return cached;
        JsonNode response;
        try {
            response = client.get().uri(URI.create(provider.getBaseUrl() + "/models"))
                    .headers(h -> h.setBearerAuth(provider.getApiKey())).retrieve().body(JsonNode.class);
        } catch (RestClientException e) {
            throw new CatalogException("Nie udało się pobrać modeli. Sprawdź endpoint i klucz dostawcy.");
        }
        var ids = new TreeSet<String>();
        if (response != null && response.path("data").isArray()) {
            for (var entry : response.path("data")) {
                var id = entry.path("id").textValue();
                if (id != null && !id.isBlank()) ids.add(id);
            }
        }
        if (ids.isEmpty()) throw new CatalogException("Dostawca nie zwrócił dostępnych modeli.");
        var fallback = provider.getDefaultModel();
        if (fallback != null && !fallback.isBlank() && !ids.contains(fallback))
            throw new CatalogException("Skonfigurowany model domyślny nie występuje w katalogu dostawcy.");
        cached = new CopilotModelOptionsResponse(fallback, "", List.of(), ids.stream().map(this::option).toList());
        expires = Instant.now().plus(sdk.getModelOptionsCacheTtl());
        return cached;
    }

    private CopilotModelOption option(String id) {
        var meta = provider.getModels().get(id);
        var efforts = meta == null ? List.<String>of() : meta.reasoningEfforts();
        return new CopilotModelOption(id, id, !efforts.isEmpty(), efforts, "", meta == null ? 0 : meta.contextWindowTokens(),
                0, "", null, meta == null ? 0 : meta.maxPromptTokens(), 0);
    }

    private static class CatalogException extends UserFacingApplicationException {
        CatalogException(String message) { super("MODEL_CATALOG_UNAVAILABLE", UserFacingErrorType.SERVICE_UNAVAILABLE, message); }
    }
}
