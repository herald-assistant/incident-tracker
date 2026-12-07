package pl.mkn.tdw.aiplatform.copilot.runtime.auth;

public interface CopilotAccessTokenResolver {

    default void requireReady(CopilotRunAuth auth) { resolve(auth); }

    CopilotAccessToken resolve(CopilotRunAuth auth);
}
