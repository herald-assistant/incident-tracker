package pl.mkn.tdw.features.incidentanalysis.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotAccessTokenResolver;
import pl.mkn.tdw.aiplatform.copilot.runtime.auth.CopilotRunAuthMapper;
import pl.mkn.tdw.features.incidentanalysis.ai.chat.AnalysisAiChatProvider;
import pl.mkn.tdw.features.incidentanalysis.ai.chat.AnalysisAiChatRequest;
import pl.mkn.tdw.features.incidentanalysis.ai.initial.InitialAnalysisRequest;
import pl.mkn.tdw.features.incidentanalysis.evidence.AnalysisLogInput;
import pl.mkn.tdw.features.incidentanalysis.flow.AnalysisDataNotFoundException;
import pl.mkn.tdw.features.incidentanalysis.flow.AnalysisExecution;
import pl.mkn.tdw.features.incidentanalysis.flow.AnalysisOrchestrator;
import pl.mkn.tdw.features.incidentanalysis.job.api.AnalysisChatMessageRequest;
import pl.mkn.tdw.features.incidentanalysis.job.api.AnalysisJobInputOptionsResponse;
import pl.mkn.tdw.features.incidentanalysis.job.api.AnalysisJobStateSnapshot;
import pl.mkn.tdw.features.incidentanalysis.job.api.AnalysisJobStartRequest;
import pl.mkn.tdw.features.incidentanalysis.job.error.AnalysisJobNotFoundException;
import pl.mkn.tdw.features.incidentanalysis.job.error.AnalysisJobChatUnavailableException;
import pl.mkn.tdw.features.incidentanalysis.job.localworkspace.IncidentAnalysisLocalRunPersistence;
import pl.mkn.tdw.features.incidentanalysis.job.state.AnalysisJobState;
import pl.mkn.tdw.features.incidentanalysis.job.state.AnalysisJobStateListener;
import pl.mkn.tdw.features.incidentanalysis.job.validation.AnalysisJobStartValidationService;
import pl.mkn.tdw.shared.ai.AnalysisAiAuthRef;
import pl.mkn.tdw.shared.ai.AnalysisAiAuthRefResolver;
import pl.mkn.tdw.shared.ai.AnalysisAiOptions;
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
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class AnalysisJobFacade {

    private final AnalysisOrchestrator analysisOrchestrator;
    private final AnalysisAiChatProvider analysisAiChatProvider;
    private final IncidentFollowUpReportProjection reportProjection;
    private final TaskExecutor applicationTaskExecutor;
    private final AnalysisAiAuthRefResolver authRefResolver;
    private final CopilotRunAuthMapper runAuthMapper;
    private final CopilotAccessTokenResolver accessTokenResolver;
    private final IncidentAnalysisLocalRunPersistence localRunPersistence;
    private final AnalysisJobInputOptionsService inputOptionsService;
    private final AnalysisJobStartValidationService startValidationService;
    private final LocalAnalysisRunOperationGuard operationGuard;

    private final Map<String, AnalysisJobState> jobs = new ConcurrentHashMap<>();

    public AnalysisJobStateSnapshot startAnalysis(AnalysisJobStartRequest request) {
        var logInput = startValidationService.validateAndResolveLogInput(request);
        var authRef = authRefResolver.resolveForCurrentRequest();
        accessTokenResolver.requireReady(runAuthMapper.toRunAuth(authRef));
        var analysisId = UUID.randomUUID().toString();
        var job = new AnalysisJobState(
                analysisId,
                logInput.correlationId(),
                request.aiOptions(),
                authRef,
                analysisOrchestrator.providerDescriptors()
        );

        jobs.put(analysisId, job);
        persistRunSnapshot(job);
        applicationTaskExecutor.execute(() -> runAnalysis(
                job,
                logInput,
                request.aiOptions(),
                authRef,
                request.problemDescription()
        ));

        return job.snapshot();
    }

    public AnalysisJobStateSnapshot getAnalysis(String analysisId) {
        return jobOrThrow(analysisId).snapshot();
    }

    public AnalysisJobStateSnapshot editReport(String analysisId, AnalysisReportEditRequest edit) {
        var job = jobOrThrow(analysisId);
        try (var lease = operationGuard.tryAcquire(analysisId).orElseThrow(() ->
                new AnalysisReportEditException("REPORT_EDIT_BUSY", UserFacingErrorType.CONFLICT,
                        "Another operation is in progress for this analysis."))) {
            var before = job.snapshot();
            var updated = job.editReport(edit,
                    candidate -> reportProjection.project(before.result(), before.report(), candidate));
            try {
                localRunPersistence.persistRunSnapshot(updated, job.completedAiRequestForEdit(),
                        job.copilotSessionIdForEdit());
            } catch (RuntimeException exception) {
                job.restoreReport(before);
                throw exception;
            }
            return updated;
        }
    }

    public AnalysisJobStateSnapshot startChatMessage(String analysisId, AnalysisChatMessageRequest request) {
        var job = jobOrThrow(analysisId);
        var lease = operationGuard.tryAcquire(analysisId)
                .orElseThrow(() -> new AnalysisJobChatUnavailableException(
                        "ANALYSIS_CHAT_IN_PROGRESS", "Another operation is already in progress for this analysis."));
        try {
        accessTokenResolver.requireReady(runAuthMapper.toRunAuth(job.completedAuthRefForChat()));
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

    public AnalysisJobInputOptionsResponse inputOptions() {
        return inputOptionsService.currentOptions();
    }

    private void runAnalysis(
            AnalysisJobState job,
            AnalysisLogInput logInput,
            AnalysisAiOptions options,
            AnalysisAiAuthRef authRef,
            String problemDescription
    ) {
        try {
            var execution = analysisOrchestrator.analyze(
                    logInput,
                    options,
                    authRef,
                    problemDescription,
                    new AnalysisJobStateListener(job, () -> persistRunSnapshot(job))
            );
            job.markCompleted(execution);
            var completed = job.snapshot();
            job.replaceReport(reportProjection.normalize(completed.result(), completed.report(), completed.analysisId()));
            persistCompletedRunSnapshot(job, execution);
        } catch (AnalysisDataNotFoundException exception) {
            job.markNotFound("ANALYSIS_DATA_NOT_FOUND", exception.getMessage());
            persistRunSnapshot(job);
        } catch (RuntimeException exception) {
            log.error(
                    "Analysis job failed correlationId={} errorCode=ANALYSIS_FAILED message={}",
                    logInput.correlationId(),
                    exception.getMessage(),
                    exception
            );
            job.markFailed(
                    "ANALYSIS_FAILED",
                    StringUtils.hasText(exception.getMessage())
                            ? exception.getMessage()
                            : "Unexpected analysis failure."
            );
            persistRunSnapshot(job);
        }
    }

    private void persistRunSnapshot(AnalysisJobState job) {
        var snapshot = job.snapshot();
        try {
            localRunPersistence.persistRunSnapshot(snapshot);
        } catch (RuntimeException exception) {
            log.warn(
                    "Failed to persist local analysis run snapshot analysisId={} correlationId={} status={} reason={}",
                    snapshot.analysisId(),
                    snapshot.correlationId(),
                    snapshot.status(),
                    exception.getMessage()
            );
        }
    }

    private void persistCompletedRunSnapshot(AnalysisJobState job, AnalysisExecution execution) {
        var snapshot = job.snapshot();
        try {
            localRunPersistence.persistRunSnapshot(
                    snapshot,
                    execution.aiRequest(),
                    execution.aiResponse() != null ? execution.aiResponse().copilotSessionId() : null
            );
        } catch (RuntimeException exception) {
            log.warn(
                    "Failed to persist completed local analysis run analysisId={} correlationId={} reason={}",
                    snapshot.analysisId(),
                    snapshot.correlationId(),
                    exception.getMessage()
            );
        }
    }

    private void runChat(
            AnalysisJobState job,
            String assistantMessageId,
            AnalysisAiChatRequest request,
            LocalAnalysisRunOperationGuard.Lease lease
    ) {
        try {
            var response = analysisAiChatProvider.chat(
                    request,
                    section -> job.markChatToolEvidenceUpdated(assistantMessageId, section),
                    event -> job.markChatAiActivity(assistantMessageId, event)
            );
            var current = job.snapshot();
            var projected = reportProjection.project(current.result(), current.report(), response.report());
            var reportChange = AnalysisReportChangeEvidence.between(current.report(), response.report());
            if (reportChange.hasItems()) job.markChatToolEvidenceUpdated(assistantMessageId, reportChange);
            job.markChatCompleted(
                    assistantMessageId,
                    response.content(),
                    response.prompt(),
                    response.copilotSessionId(),
                    response.usage(), response.report(), projected
            );
        } catch (RuntimeException exception) {
            log.error(
                    "Analysis chat failed correlationId={} errorCode=ANALYSIS_CHAT_FAILED message={}",
                    request.correlationId(),
                    exception.getMessage(),
                    exception
            );
            job.markChatFailed(
                    assistantMessageId,
                    "ANALYSIS_CHAT_FAILED",
                    StringUtils.hasText(exception.getMessage())
                            ? exception.getMessage()
                            : "Unexpected follow-up chat failure."
            );
        } finally {
            persistChatSnapshot(job, request);
            lease.close();
        }
    }

    private void persistChatSnapshot(AnalysisJobState job, AnalysisAiChatRequest request) {
        var initialRequest = new InitialAnalysisRequest(
                request.correlationId(), request.environment(), request.gitLabBranch(), request.gitLabGroup(),
                request.evidenceSections(), request.options(), request.authRef()
        );
        try {
            localRunPersistence.persistRunSnapshot(job.snapshot(), initialRequest, request.copilotSessionId());
        } catch (RuntimeException exception) {
            log.warn("Failed to persist incident follow-up analysisId={} reason={}",
                    job.snapshot().analysisId(), exception.getMessage());
        }
    }

    private AnalysisJobState jobOrThrow(String analysisId) {
        var job = jobs.get(analysisId);
        if (job == null) {
            throw new AnalysisJobNotFoundException(analysisId);
        }
        return job;
    }

}
