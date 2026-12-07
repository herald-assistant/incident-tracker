package pl.mkn.tdw.integrations.elasticsearch.internal;

import pl.mkn.tdw.integrations.httpauth.contract.DomainMethod;

public record ElasticConnectionDetails(
        String baseUrl,
        String authorizationHeader,
        DomainMethod domainMethod
) {
    public ElasticConnectionDetails(String baseUrl, String authorizationHeader) {
        this(baseUrl, authorizationHeader, null);
    }
}
