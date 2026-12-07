package pl.mkn.tdw.integrations.confluence.config;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import pl.mkn.tdw.integrations.support.http.IntegrationRestClientBuilderFactory;

@Component
@RequiredArgsConstructor
public class ConfluenceRestClientFactory {

    private final ConfluenceProperties properties;
    private final IntegrationRestClientBuilderFactory restClientBuilderFactory;

    public RestClient create() {
        var domain = properties.getDomainMethod();
        var builder = (domain == null ? restClientBuilderFactory.newBuilder() : restClientBuilderFactory.newDomainBuilder())
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);

        if (domain != null) {
            domain.configure(builder, HttpHeaders.AUTHORIZATION, "Bearer ");
        } else if (StringUtils.hasText(properties.getTn())) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getTn().trim());
        }

        return builder.build();
    }
}
