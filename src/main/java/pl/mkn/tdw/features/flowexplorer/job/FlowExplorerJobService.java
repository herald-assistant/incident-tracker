package pl.mkn.tdw.features.flowexplorer.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import pl.mkn.tdw.aiplatform.copilot.runtime.CopilotRunPreparationService;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotAccessTokenResolver;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotRunAuthMapper;
import pl.mkn.tdw.aiplatform.copilot.runtime.execution.CopilotExecutionResult;
import pl.mkn.tdw.aiplatform.copilot.runtime.execution.CopilotSdkExecutionGateway;
import pl.mkn.tdw.features.flowexplorer.ai.FlowExplorerAiResponse;
import pl.mkn.tdw.features.flowexplorer.ai.FlowExplorerAiResponseParser;
import pl.mkn.tdw.features.flowexplorer.ai.FlowExplorerFollowUpChatRequest;
import pl.mkn.tdw.features.flowexplorer.ai.copilot.preparation.FlowExplorerCopilotRunRequestAssembler;
import pl.mkn.tdw.features.flowexplorer.ai.preparation.FlowExplorerFollowUpPromptPreparationService;
import pl.mkn.tdw.features.flowexplorer.ai.preparation.FlowExplorerPromptPreparationService;
import pl.mkn.tdw.features.flowexplorer.ai.report.FlowExplorerReportMapper;
import pl.mkn.tdw.features.flowexplorer.context.FlowExplorerContextRequest;
import pl.mkn.tdw.features.flowexplorer.context.FlowExplorerContextService;
import pl.mkn.tdw.features.flowexplorer.job.api.FlowExplorerChatMessageRequest;
import pl.mkn.tdw.features.flowexplorer.job.api.FlowExplorerJobStartRequest;
import pl.mkn.tdw.features.flowexplorer.job.api.FlowExplorerJobStateSnapshot;
import pl.mkn.tdw.features.flowexplorer.job.error.FlowExplorerJobNotFoundException;
import pl.mkn.tdw.features.flowexplorer.job.error.FlowExplorerJobChatUnavailableException;
import pl.mkn.tdw.features.flowexplorer.job.localworkspace.FlowExplorerLocalRunPersistence;
import pl.mkn.tdw.features.flowexplorer.job.state.FlowExplorerJobState;
import pl.mkn.tdw.shared.ai.AnalysisAiAuthRef;
import pl.mkn.tdw.shared.ai.AnalysisAiAuthRefResolver;
import pl.mkn.tdw.shared.ai.report.AnalysisReportChangeEvidence;
import pl.mkn.tdw.shared.ai.report.AnalysisReportEditRequest;
import pl.mkn.tdw.shared.ai.report.AnalysisReportEditException;
import pl.mkn.tdw.shared.error.UserFacingErrorType;
import pl.mkn.tdw.localworkspace.analysisruns.LocalAnalysisRunOperationGuard;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
@RequiredArgsConstructor
public class FlowExplorerJobService {

    private final Map<String, FlowExplorerJobState> jobs = new ConcurrentHashMap<>();
    private final FlowExplorerContextService flowExplorerContextService;
    private final FlowExplorerPromptPreparationService promptPreparationService;
    private final FlowExplorerFollowUpPromptPreparationService followUpPromptPreparationService;
    private final FlowExplorerCopilotRunRequestAssembler runRequestAssembler;
    private final CopilotRunPreparationService runPreparationService;
    private final CopilotSdkExecutionGateway executionGateway;
    private final FlowExplorerAiResponseParser responseParser;
    private final FlowExplorerReportMapper reportMapper;
    private final FlowExplorerFollowUpReportProjection followUpReportProjection;
    private final TaskExecutor applicationTaskExecutor;
    private final AnalysisAiAuthRefResolver authRefResolver;
    private final CopilotRunAuthMapper runAuthMapper;
    private final CopilotAccessTokenResolver accessTokenResolver;
    private final FlowExplorerLocalRunPersistence localRunPersistence;
    private final LocalAnalysisRunOperationGuard operationGuard;

    public FlowExplorerJobStateSnapshot startJob(FlowExplorerJobStartRequest request) {
        var authRef = authRefResolver.resolveForCurrentRequest();
        accessTokenResolver.requireReady(runAuthMapper.toRunAuth(authRef));
        var jobId = UUID.randomUUID().toString();
        var job = new FlowExplorerJobState(jobId, request, authRef);
        job.markContextStarted();
        jobs.put(jobId, job);
        persistRunSnapshot(job);
        applicationTaskExecutor.execute(() -> runJob(jobId, job, request, authRef));

        return job.snapshot();
    }

    private void runJob(
            String jobId,
            FlowExplorerJobState job,
            FlowExplorerJobStartRequest request,
            AnalysisAiAuthRef authRef
    ) {
        try {
            var contextSnapshot = flowExplorerContextService.buildContext(new FlowExplorerContextRequest(
                    request.systemId(),
                    request.endpointId(),
                    request.httpMethod(),
                    request.endpointPath(),
                    request.branch(),
                    request.goal(),
                    request.focusAreas()
            ));
            var promptPreparation = promptPreparationService.prepare(request, contextSnapshot);
            job.markAiStarted(contextSnapshot, promptPreparation.prompt());
            persistRunSnapshot(job);

            var runAssembly = runRequestAssembler.assemble(
                    jobId,
                    request,
                    contextSnapshot,
                    promptPreparation,
                    authRef
            );
            var preparedSession = runPreparationService.prepare(runAssembly.runRequest())
                    .withEvidenceSink(section -> {
                        job.markAiToolEvidenceUpdated(section);
                        persistRunSnapshot(job);
                    })
                    .withActivitySink(event -> {
                        job.markAiActivity(event);
                        persistRunSnapshot(job);
                    });
            var executionResult = executionGateway.execute(preparedSession);
            var aiResponse = responseFromReportOrAssistant(executionResult, request);

            job.markAiCompleted(
                    aiResponse,
                    executionResult.usage(),
                    promptPreparation.prompt(),
                    executionResult.sessionId(),
                    executionResult.report()
            );
            var completed = job.snapshot();
            job.replaceReport(followUpReportProjection.normalize(completed.result(), completed.report(),
                    completed.sectionModes(), completed.jobId()));
            persistRunSnapshot(job, authRef, executionResult.sessionId());
        } catch (RuntimeException exception) {
            log.error(
                    "Flow Explorer job failed jobId={} systemId={} endpointId={} message={}",
                    jobId,
                    request.systemId(),
                    request.endpointId(),
                    exception.getMessage(),
                    exception
            );
            job.markFailed(
                    "FLOW_EXPLORER_AI_FAILED",
                    StringUtils.hasText(exception.getMessage())
                            ? exception.getMessage()
                            : "Unexpected Flow Explorer analysis failure."
            );
            persistRunSnapshot(job);
        }
    }

    private FlowExplorerAiResponse responseFromReportOrAssistant(
            CopilotExecutionResult executionResult,
            FlowExplorerJobStartRequest request
    ) {
        return reportMapper.tryMap(
                        executionResult.report(),
                        request.goal(),
                        request.resolvedSectionModes()
                )
                .orElseGet(() -> responseParser.parse(
                        executionResult.content(),
                        request.goal(),
                        request.resolvedSectionModes()
                ));
    }

    public FlowExplorerJobStateSnapshot getJob(String jobId) {
        return jobOrThrow(jobId).snapshot();
    }

    public FlowExplorerJobStateSnapshot editReport(String jobId, AnalysisReportEditRequest edit) {
        var job = jobOrThrow(jobId);
        try (var lease = operationGuard.tryAcquire(jobId).orElseThrow(() ->
                new AnalysisReportEditException("REPORT_EDIT_BUSY", UserFacingErrorType.CONFLICT,
                        "Another operation is in progress for this analysis."))) {
            var before = job.snapshot();
            var updated = job.editReport(edit, candidate -> followUpReportProjection.project(
                    before.result(), before.report(), candidate, before.sectionModes()));
            try {
                localRunPersistence.persistRunSnapshot(updated, job.authRefForChat(), job.copilotSessionId());
            } catch (RuntimeException exception) {
                job.restoreReport(before);
                throw exception;
            }
            return updated;
        }
    }

    public FlowExplorerJobStateSnapshot startChatMessage(String jobId, FlowExplorerChatMessageRequest request) {
        var job = jobOrThrow(jobId);
        var lease = operationGuard.tryAcquire(jobId)
                .orElseThrow(() -> new FlowExplorerJobChatUnavailableException(
                        "FLOW_EXPLORER_CHAT_IN_PROGRESS", "Another operation is already in progress for this Flow Explorer job."));
        try {
        accessTokenResolver.requireReady(runAuthMapper.toRunAuth(job.authRefForChat()));
        var userMessageId = UUID.randomUUID().toString();
        var assistantMessageId = UUID.randomUUID().toString();
        var chatRequest = job.startChatMessage(userMessageId, assistantMessageId, request.message());

        applicationTaskExecutor.execute(() -> runChat(job, assistantMessageId, chatRequest, lease));

        return job.snapshot();
        } catch (RuntimeException exception) {
            lease.close();
            throw exception;
        }
    }

    private void runChat(
            FlowExplorerJobState job,
            String assistantMessageId,
            FlowExplorerFollowUpChatRequest chatRequest,
            LocalAnalysisRunOperationGuard.Lease lease
    ) {
        try {
            var promptPreparation = followUpPromptPreparationService.prepare(chatRequest.message());
            var runAssembly = runRequestAssembler.assembleFollowUp(
                    "flow-explorer-follow-up-" + assistantMessageId,
                    chatRequest.initialRequest(),
                    chatRequest.contextSnapshot(),
                    promptPreparation,
                    chatRequest.copilotSessionId(),
                    chatRequest.authRef(),
                    chatRequest.report()
            );
            var preparedSession = runPreparationService.prepare(runAssembly.runRequest())
                    .withEvidenceSink(section -> job.markChatToolEvidenceUpdated(assistantMessageId, section))
                    .withActivitySink(event -> job.markChatAiActivity(assistantMessageId, event));
            var executionResult = executionGateway.execute(preparedSession);
            var current = job.snapshot();
            var projected = followUpReportProjection.project(current.result(), current.report(),
                    executionResult.report(), current.sectionModes());
            var reportChange = AnalysisReportChangeEvidence.between(current.report(), executionResult.report());
            if (reportChange.hasItems()) job.markChatToolEvidenceUpdated(assistantMessageId, reportChange);
            job.markChatCompleted(
                    assistantMessageId,
                    executionResult.content(),
                    promptPreparation.prompt(),
                    executionResult.sessionId(),
                    executionResult.usage(), executionResult.report(), projected
            );
        } catch (RuntimeException exception) {
            log.error(
                    "Flow Explorer follow-up chat failed systemId={} endpointId={} message={}",
                    chatRequest.initialRequest().systemId(),
                    chatRequest.initialRequest().endpointId(),
                    exception.getMessage(),
                    exception
            );
            job.markChatFailed(
                    assistantMessageId,
                    "FLOW_EXPLORER_CHAT_FAILED",
                    StringUtils.hasText(exception.getMessage())
                            ? exception.getMessage()
                            : "Unexpected Flow Explorer follow-up chat failure."
            );
        } finally {
            persistRunSnapshot(job, chatRequest.authRef(), job.copilotSessionId());
            lease.close();
        }
    }

    private void persistRunSnapshot(FlowExplorerJobState job) {
        persistRunSnapshot(job, null, null);
    }

    private void persistRunSnapshot(
            FlowExplorerJobState job,
            AnalysisAiAuthRef authRef,
            String copilotSessionId
    ) {
        var snapshot = job.snapshot();
        try {
            localRunPersistence.persistRunSnapshot(snapshot, authRef, copilotSessionId);
        } catch (RuntimeException exception) {
            log.warn(
                    "Failed to persist local Flow Explorer run snapshot jobId={} systemId={} endpointId={} status={} reason={}",
                    snapshot.jobId(),
                    snapshot.systemId(),
                    snapshot.endpointId(),
                    snapshot.status(),
                    exception.getMessage()
            );
        }
    }

    private FlowExplorerJobState jobOrThrow(String jobId) {
        var job = jobs.get(jobId);
        if (job == null) {
            throw new FlowExplorerJobNotFoundException(jobId);
        }
        return job;
    }
}
