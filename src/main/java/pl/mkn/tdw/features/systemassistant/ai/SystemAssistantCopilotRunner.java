package pl.mkn.tdw.features.systemassistant.ai;

import com.github.copilot.rpc.ToolDefer;
import com.github.copilot.rpc.ToolDefinition;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import pl.mkn.tdw.agenttools.openapi.OpenApiToolSetFactory;
import pl.mkn.tdw.aiplatform.copilot.runtime.*;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotLocalTokenMissingException;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotPatSource;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotRunAuth;
import pl.mkn.tdw.aiplatform.copilot.runtime.execution.CopilotSdkExecutionGateway;
import pl.mkn.tdw.aiplatform.copilot.tools.CopilotSdkToolFactory;
import pl.mkn.tdw.aiplatform.copilot.tools.context.CopilotToolSessionContext;
import pl.mkn.tdw.aiplatform.copilot.tools.description.CopilotToolDescriptionContext;
import pl.mkn.tdw.features.systemassistant.config.SystemAssistantProfileResources;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantConversation;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantMessageRequest;
import pl.mkn.tdw.shared.ai.AnalysisAiActivityEvent;
import pl.mkn.tdw.shared.evidence.AnalysisEvidenceSection;

import java.util.Map;
import java.util.LinkedHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "system-assistant.enabled", havingValue = "true")
public class SystemAssistantCopilotRunner implements SystemAssistantAiPort {
    private final CopilotPatSource patSource;
    private final CopilotSdkToolFactory sdkTools;
    private final OpenApiToolSetFactory tools;
    private final CopilotRunPreparationService preparation;
    private final CopilotSdkExecutionGateway gateway;
    private final SystemAssistantPrompt prompts;
    private final CopilotSessionCleanup cleanup;

    @Override
    public void requireReady() {
        if (patSource.currentPat() == null || patSource.currentPat().isBlank())
            throw new CopilotLocalTokenMissingException();
    }

    public CopilotRunRequest assemble(String turnId, SystemAssistantProfileResources profile,
                                      SystemAssistantConversation.PageContext page, SessionTurn sessionTurn,
                                      SystemAssistantMessageRequest request, Consumer<AnalysisEvidenceSection> evidence,
                                      Consumer<AnalysisAiActivityEvent> activity, TurnAttachments attachments) {
        var callbacks = tools.create(profile.executions(), new AtomicBoolean(), attachments.originalById());
        var session = new CopilotToolSessionContext(turnId, sessionTurn.sessionId(), Map.of());
        var defer = profile.usesToolSearch() ? ToolDefer.AUTO : ToolDefer.NEVER;
        var definitions = sdkTools.createSessionToolDefinitions(session,
                CopilotToolDescriptionContext.profile("system-assistant"), callbacks).stream()
                .map(tool -> tool.defer(defer)).toList();
        var names = definitions.stream().map(ToolDefinition::name).toList();
        var config = new CopilotSessionConfigRequest(session.copilotSessionId(), definitions, names,
                new CopilotModelSelection(request.model(), request.reasoningEffort()),
                "Używaj narzędzi udostępnionych w tej turze.", false)
                .withSkillProvider(new SystemAssistantSkillProvider(profile.skills()), !profile.skills().isEmpty())
                .withDurableSystemInstructions(prompts.instructions(profile));
        var target = sessionTurn.followUp() ? CopilotSessionTarget.existing(sessionTurn.sessionId()) : CopilotSessionTarget.newSession();
        var prompt = prompts.message(sessionTurn.followUp() ? null : page, request, attachments.currentMessage());
        return new CopilotRunRequest(turnId, CopilotRunAuth.localToken(), target,
                prompt, config, Map.of(), null, evidence,
                activityWithLabels(profile, activity));
    }

    private Consumer<AnalysisAiActivityEvent> activityWithLabels(
            SystemAssistantProfileResources profile, Consumer<AnalysisAiActivityEvent> activity) {
        if (activity == null) return null;
        var labels = new LinkedHashMap<String, String>();
        for (var execution : profile.executions()) {
            var operation = execution.operation();
            if (operation.activityLabel() != null) labels.put(operation.name(), operation.activityLabel());
        }
        return event -> {
            var label = labels.get(event.toolName());
            if (label == null || !"tool.execution_start".equals(event.type())) {
                activity.accept(event);
                return;
            }
            var details = new LinkedHashMap<>(event.details());
            details.put("activityLabel", label);
            activity.accept(new AnalysisAiActivityEvent(event.eventId(), event.parentEventId(), event.type(),
                    event.category(), event.status(), event.title(), event.summary(), event.turnId(),
                    event.interactionId(), event.toolCallId(), event.toolName(), event.timestamp(), details));
        };
    }

    @Override
    public Reply answer(String turnId, SystemAssistantProfileResources profile,
                        SystemAssistantConversation.PageContext page, SessionTurn sessionTurn,
                        SystemAssistantMessageRequest request, Consumer<AnalysisEvidenceSection> evidence,
                        Consumer<AnalysisAiActivityEvent> activity, TurnAttachments attachments) {
        var run = assemble(turnId, profile, page, sessionTurn, request, evidence, activity, attachments);
        var prepared = preparation.prepare(run);
        if (!attachments.currentMessage().isEmpty())
            prepared.messageOptions().setAttachments(SystemAssistantAttachments.prepare(attachments));
        var result = gateway.execute(prepared);
        return new Reply(result.content(), result.usage());
    }

    @Override
    public void deleteSession(String sessionId) {
        cleanup.deleteSession(sessionId, CopilotRunAuth.localToken());
    }
}
