package pl.mkn.tdw.aiplatform.copilot.runtime;

import com.github.copilot.rpc.MessageOptions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CopilotPreparedSessionFactory {

    private final CopilotSessionConfigFactory sessionConfigFactory;

    public CopilotPreparedSession prepare(CopilotRunRequest request) {
        var sessionId = request.sessionTarget().existing()
                ? request.sessionTarget().sessionId()
                : request.sessionConfigRequest().sessionId();
        return new CopilotPreparedSession(
                request.runReference(),
                request.sessionTarget(),
                sessionConfigFactory.clientOptions(request.auth(), sessionId),
                sessionConfigFactory.sessionConfig(request.sessionConfigRequest()),
                sessionConfigFactory.resumeSessionConfig(request.sessionConfigRequest()),
                new MessageOptions().setPrompt(request.prompt()),
                request.prompt(),
                request.artifactContents(),
                request.initialReport(),
                request.evidenceSink(),
                request.activitySink(),
                request.auth(),
                request.sessionConfigRequest().contextTierPreference()
        );
    }
}
