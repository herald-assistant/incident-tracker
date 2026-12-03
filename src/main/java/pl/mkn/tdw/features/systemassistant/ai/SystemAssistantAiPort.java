package pl.mkn.tdw.features.systemassistant.ai;

import pl.mkn.tdw.features.systemassistant.config.SystemAssistantProfileResources;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantAttachment;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantConversation;
import pl.mkn.tdw.features.systemassistant.contract.SystemAssistantMessageRequest;
import pl.mkn.tdw.integrations.openapi.contract.OpenApiFile;
import pl.mkn.tdw.shared.ai.AnalysisAiActivityEvent;
import pl.mkn.tdw.shared.ai.AnalysisAiUsage;
import pl.mkn.tdw.shared.evidence.AnalysisEvidenceSection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

public interface SystemAssistantAiPort {
    void requireReady();
    void deleteSession(String sessionId);

    Reply answer(String turnId, SystemAssistantProfileResources profile, SystemAssistantConversation.PageContext page,
                 SessionTurn session, SystemAssistantMessageRequest request,
                 Consumer<AnalysisEvidenceSection> evidence, Consumer<AnalysisAiActivityEvent> activity,
                 TurnAttachments attachments);

    record SessionTurn(String sessionId, boolean followUp, String userMessageId) { }

    record TurnAttachments(List<SystemAssistantAttachment> currentMessage, Function<String, OpenApiFile> originalById) {
        public static final TurnAttachments EMPTY = new TurnAttachments(List.of(), id -> null);
    }
    record Reply(String content, AnalysisAiUsage usage) {}
}
