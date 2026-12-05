package pl.mkn.tdw.aiplatform.copilot.runtime.execution;

import com.github.copilot.CopilotSession;
import com.github.copilot.SkillProvider;
import com.github.copilot.generated.rpc.SessionCommandsInvokeParams;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Observe the CLI catalog on the open production session before its message is sent. */
public class LiveSkillCatalogProbe {
    public final List<String> sessions = new CopyOnWriteArrayList<>();
    public final List<List<String>> catalogs = new CopyOnWriteArrayList<>();

    public void observe(CopilotSdkExecutionGateway gateway) {
        doAnswer(call -> {
            call.callRealMethod();
            CopilotSession session = call.getArgument(0);
            sessions.add(session.getSessionId());
            var entries = session.getRpc().skills.list().join().skills();
            catalogs.add(entries.stream().map(skill -> skill.name() + "=" + skill.description()).sorted().toList());
            if (catalogs.size() == 3) {
                var invoke = new SessionCommandsInvokeParams(session.getSessionId(), "procedure_a", "", null);
                assertThatThrownBy(() -> session.getRpc().commands.invoke(invoke).join())
                        .hasRootCauseMessage("Request session.commands.invoke failed with message: Unknown slash command: /procedure_a");
            }
            return null;
        }).when(gateway).verifySkillCatalog(any(CopilotSession.class), any(SkillProvider.class));
    }
}
