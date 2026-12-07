package pl.mkn.tdw.integrations.httpauth.contract;

import lombok.Getter;
import lombok.Setter;

public class DomainAuthSettings {
    @Getter @Setter private String domainScriptFileName;
    @Getter private volatile DomainMethod domainMethod;

    public void useDomainMethod(DomainMethod method) { domainMethod = method; }
}
