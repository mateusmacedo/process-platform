package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.SubprocessCalls;
import dev.processplatform.process.graph.domain.model.VersionRef;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.application.service.ApplyEngineResult;
import dev.processplatform.run.core.application.service.ArchiveAppliedDeliveries;
import dev.processplatform.run.core.application.service.FindAppliedDelivery;
import dev.processplatform.run.core.application.service.ProjectRunEffects;
import dev.processplatform.run.core.application.service.RecordChildRun;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.domain.model.ChildStart;
import dev.processplatform.run.core.domain.model.ParentRun;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions;
import dev.processplatform.run.worker.adapters.out.rest.ProcessApi;
import dev.processplatform.run.worker.adapters.out.rest.VersionDocument;
import io.temporal.failure.ApplicationFailure;
import jakarta.inject.Singleton;

/**
 * As atividades do workflow interpretador: carregam o grafo da versão no
 * {@code process} e gravam a projeção pelos casos de uso do
 * {@code run-core}, com as mensagens na mesma transação (ADR 0040), a
 * execução filha antes de o workflow filho começar (ADR 0043), leem no
 * {@code process} a conexão da atividade do worker Go (ADR 0044), entregam a
 * mensagem guardada antes de a espera abrir ({@link RetainedDeliveries}) e
 * acham no {@code access} quem recebe a tarefa (ADR 0033).
 *
 * <p>
 * NOTE: a atividade que roda de novo depois de gravar encontra o recibo e não
 * grava outra vez ({@link ActivityContexts}). As recusas moram em
 * {@link EngineRejections}.
 *
 * <p>
 * WHY: {@code Singleton}, e não {@code ApplicationScoped}, porque o Temporal
 * registra a instância e lê as interfaces de atividade da classe dela, e o
 * proxy do CDI esconderia a classe.
 */
@Singleton
public class EngineActivities implements RunActivities {

  // WHY: cabe nos 30 s da atividade, com folga para o Temporal registrar o
  // fim; a falha volta como nova tentativa da atividade.
  private static final Duration CALL_TIMEOUT = Duration.ofSeconds(25);

  private final ProcessApi process;
  private final ProjectRunEffects projectRunEffects;
  private final ApplyEngineResult applyEngineResult;
  private final EngineRejections rejections;
  private final RecordChildRun recordChildRun;
  private final RetainedDeliveries retainedDeliveries;
  private final CandidateLookups candidates;
  private final ArchiveAppliedDeliveries archiveAppliedDeliveries;
  private final FindAppliedDelivery findAppliedDelivery;

  static final String WORKSPACE_DELETED_FAILURE = "WorkspaceDeleted";
  private static final Logger LOG = Logger.getLogger(EngineActivities.class);
  private static final MetricLines METRICS = MetricLines.ofThisApplication();

  public EngineActivities(ProcessApi process,
      ProjectRunEffects projectRunEffects,
      ApplyEngineResult applyEngineResult, EngineRejections rejections,
      RecordChildRun recordChildRun, RetainedDeliveries retainedDeliveries,
      CandidateLookups candidates,
      ArchiveAppliedDeliveries archiveAppliedDeliveries,
      FindAppliedDelivery findAppliedDelivery) {
    this.process = process;
    this.projectRunEffects = projectRunEffects;
    this.applyEngineResult = applyEngineResult;
    this.rejections = rejections;
    this.recordChildRun = recordChildRun;
    this.retainedDeliveries = retainedDeliveries;
    this.candidates = candidates;
    this.archiveAppliedDeliveries = archiveAppliedDeliveries;
    this.findAppliedDelivery = findAppliedDelivery;
  }

  /**
   * O documento da versão e os das versões chamadas por subprocesso, em
   * qualquer nível do desenho e das versões chamadas, até o limite de níveis
   * que o compilador lê, com a semântica da versão: o subprocesso embutido
   * roda na semântica da execução que o chama.
   */
  @Override
  public VersionDocuments loadVersions(VersionRequest request) {
    VersionDocument main = read(request, request.processId(),
        request.version());
    if (main == null) {
      return VersionDocuments.missing();
    }
    List<VersionDocuments.CalledVersion> called = new ArrayList<>();
    Set<VersionRef> seen = new LinkedHashSet<>();
    Deque<Level> pending = new ArrayDeque<>();
    pending.add(new Level(main.document().toString(), 0));
    while (!pending.isEmpty()) {
      Level level = pending.removeFirst();
      for (VersionRef call : callsIn(level)) {
        if (!seen.add(call)) {
          continue;
        }
        VersionDocument found = read(request, call.definitionId(),
            call.version());
        if (found != null) {
          String document = found.document().toString();
          called.add(new VersionDocuments.CalledVersion(call.definitionId(),
              call.version(), document));
          pending.add(new Level(document, level.depth() + 1));
        }
      }
    }
    return new VersionDocuments(main.document().toString(), called,
        main.semantics());
  }

  @Override
  public void project(Projection projection) {
    ProcessRun projected = projectRunEffects
        .execute(new ProjectRunEffects.Command(
            new WorkspaceId(projection.workspaceId()),
            new RunId(projection.runId()),
            EffectTranslation.effectsOf(projection.effects()),
            EffectTranslation.stepsOf(projection.steps()),
            ActivityContexts.of(projection.cause(),
                projection.correlationId(), projection)))
        .await().atMost(CALL_TIMEOUT);
    RunSpan.ofFinished(projection.effects(), projected);
  }

  @Override
  public void applyResult(EngineResult result) {
    ProcessRun applied = applyEngineResult
        .execute(new ApplyEngineResult.Command(
            new WorkspaceId(result.workspaceId()), new RunId(result.runId()),
            EffectTranslation.stateOf(result),
            ActivityContexts.of(result.key(), result.correlationId(),
                result)))
        .await().atMost(CALL_TIMEOUT);
    RunSpan.ofClosed(applied);
  }

  @Override
  public void rejectDecision(Rejection rejection) {
    rejections.save(rejection).await().atMost(CALL_TIMEOUT);
  }

  @Override
  public void rejectSignal(SignalRejection rejection) {
    rejections.save(rejection).await().atMost(CALL_TIMEOUT);
  }

  @Override
  public void rejectMessage(MessageRejection rejection) {
    rejections.save(rejection).await().atMost(CALL_TIMEOUT);
  }

  @Override
  public void rejectResolution(ResolutionRejection rejection) {
    rejections.save(rejection).await().atMost(CALL_TIMEOUT);
  }

  @Override
  public void rejectAdHoc(AdHocRejection rejection) {
    rejections.save(rejection).await().atMost(CALL_TIMEOUT);
  }

  @Override
  public void recordChild(ChildRecord child) {
    WorkspaceId workspace = new WorkspaceId(child.workspaceId());
    ChildStart start = new ChildStart(workspace,
        new RunId(child.childRunId()),
        new ParentRun(new RunId(child.parentRunId()),
            new ActivationId(child.parentActivationId())),
        new ProcessRef(child.processId(), child.processVersion()));
    try {
      recordChildRun
          .execute(new RecordChildRun.Command(start,
              ActivityContexts.of(child.key(), child.correlationId(), child)))
          .await().atMost(CALL_TIMEOUT);
    } catch (RunError refusal) {
      if (refusal.code() != RunError.Code.WORKSPACE_DELETED) {
        throw refusal;
      }
      throw refusedChild(workspace, refusal);
    }
  }

  /** WHY: não repetível, porque a exclusão do workspace não se desfaz. */
  private static ApplicationFailure refusedChild(WorkspaceId workspace,
      RunError refusal) {
    LOG.infof("Effect refused: workspace deleted effect=run workspaceId=%s",
        workspace.value());
    METRICS.count(MetricLines.DELETED_WORKSPACE_REFUSALS, 1,
        Map.of("effect", "run"));
    return ApplicationFailure.newNonRetryableFailure(refusal.getMessage(),
        WORKSPACE_DELETED_FAILURE);
  }

  @Override
  public void archiveDeliveries(DeliveryArchiving archiving) {
    archiveAppliedDeliveries
        .execute(new ArchiveAppliedDeliveries.Command(
            new WorkspaceId(archiving.workspaceId()),
            new RunId(archiving.runId()), archiving.deliveries()))
        .await().atMost(CALL_TIMEOUT);
  }

  @Override
  public AppliedDelivery findDelivery(DeliveryLookup lookup) {
    return findAppliedDelivery
        .execute(new FindAppliedDelivery.Query(
            new WorkspaceId(lookup.workspaceId()), new RunId(lookup.runId()),
            lookup.kind(), lookup.id()))
        .await().atMost(CALL_TIMEOUT).orElse(null);
  }

  @Override
  public void deliverRetained(RetainedLookup lookup) {
    retainedDeliveries.deliver(lookup).await().atMost(CALL_TIMEOUT);
  }

  @Override
  public ConnectionDocument loadConnection(ConnectionRequest request) {
    return process
        .connection(request.workspaceId(), request.connectionId(),
            request.correlationId())
        .await().atMost(CALL_TIMEOUT);
  }

  @Override
  public DirectoryResolutions resolveCandidates(DirectoryLookup lookup) {
    return candidates.resolve(lookup);
  }

  private VersionDocument read(VersionRequest request, String processId,
      int version) {
    return process
        .document(request.workspaceId(), processId, version,
            request.correlationId())
        .await().atMost(CALL_TIMEOUT);
  }

  /**
   * As versões chamadas no documento; o documento ilegível não abre outro
   * nível, e o workflow recusa a execução ao lê-lo.
   */
  private static List<VersionRef> callsIn(Level level) {
    if (level.depth() >= SubprocessCalls.MAX_DEPTH) {
      return List.of();
    }
    try {
      Graph graph = RunDocuments.graphOf(level.document());
      return SubprocessCalls.calledIn(graph);
    } catch (RunDocuments.InvalidVersion unreadable) {
      return List.of();
    }
  }

  private record Level(String document, int depth) {
  }
}
