package dev.processplatform.run.worker.adapters.in.engine;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.SubprocessCalls;
import dev.processplatform.process.graph.domain.model.VersionRef;
import dev.processplatform.run.core.application.service.ApplyEngineResult;
import dev.processplatform.run.core.application.service.ProjectRunEffects;
import dev.processplatform.run.core.application.service.RecordChildRun;
import dev.processplatform.run.core.application.service.RejectDecision;
import dev.processplatform.run.core.application.service.RejectResolution;
import dev.processplatform.run.core.application.service.RejectSignal;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.ChildStart;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.DecisionVerdict;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.ParentRun;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ResolutionVerdict;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.Signal;
import dev.processplatform.run.core.domain.model.SignalVerdict;
import dev.processplatform.run.core.domain.model.TaskId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import dev.processplatform.run.worker.adapters.out.rest.ProcessApi;
import dev.processplatform.run.worker.adapters.out.rest.VersionDocument;
import jakarta.inject.Singleton;

/**
 * As atividades do workflow interpretador: carregam o grafo da versão no
 * {@code process} e gravam a projeção pelos casos de uso do
 * {@code run-core}, com as mensagens na mesma transação (ADR 0040), a
 * execução filha antes de o workflow filho começar (ADR 0043) e leem no
 * {@code process} a conexão da atividade do worker Go (ADR 0044).
 *
 * <p>
 * NOTE: a chave de cada gravação é a causa que o workflow manda, e o resumo do
 * pedido é o do próprio conteúdo: a atividade que roda de novo depois de
 * gravar encontra o recibo e não grava outra vez (ADR 0032).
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
  private static final ObjectMapper JSON = new ObjectMapper();

  private final ProcessApi process;
  private final ProjectRunEffects projectRunEffects;
  private final ApplyEngineResult applyEngineResult;
  private final RejectDecision rejectDecision;
  private final RejectSignal rejectSignal;
  private final RejectResolution rejectResolution;
  private final RecordChildRun recordChildRun;

  public EngineActivities(ProcessApi process,
      ProjectRunEffects projectRunEffects,
      ApplyEngineResult applyEngineResult, RejectDecision rejectDecision,
      RejectSignal rejectSignal, RejectResolution rejectResolution,
      RecordChildRun recordChildRun) {
    this.process = process;
    this.projectRunEffects = projectRunEffects;
    this.applyEngineResult = applyEngineResult;
    this.rejectDecision = rejectDecision;
    this.rejectSignal = rejectSignal;
    this.rejectResolution = rejectResolution;
    this.recordChildRun = recordChildRun;
  }

  /**
   * O documento da versão e os das versões chamadas por subprocesso, em
   * qualquer nível do desenho e das versões chamadas, até o limite de níveis
   * que o compilador lê, com a semântica da versão: o subprocesso embutido
   * roda na semântica da execução que o chama.
   */
  @Override
  public VersionDocuments loadVersions(VersionRequest request) {
    VersionDocument main = read(request.workspaceId(), request.processId(),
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
        VersionDocument found = read(request.workspaceId(),
            call.definitionId(), call.version());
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
    projectRunEffects
        .execute(new ProjectRunEffects.Command(
            new WorkspaceId(projection.workspaceId()),
            new RunId(projection.runId()),
            EffectTranslation.effectsOf(projection.effects()),
            EffectTranslation.stepsOf(projection.steps()),
            context(projection.cause(), projection.correlationId(),
                projection)))
        .await().atMost(CALL_TIMEOUT);
  }

  @Override
  public void applyResult(EngineResult result) {
    applyEngineResult
        .execute(new ApplyEngineResult.Command(
            new WorkspaceId(result.workspaceId()), new RunId(result.runId()),
            EffectTranslation.stateOf(result),
            context(result.key(), result.correlationId(), result)))
        .await().atMost(CALL_TIMEOUT);
  }

  @Override
  public void rejectDecision(Rejection rejection) {
    rejectDecision
        .execute(new RejectDecision.Command(
            new WorkspaceId(rejection.workspaceId()),
            new RunId(rejection.runId()), new TaskId(rejection.taskId()),
            new DecisionVerdict.Rejected(reasonOf(rejection.reason()),
                Optional.ofNullable(rejection.message())),
            context(rejection.cause(), rejection.correlationId(), rejection)))
        .await().atMost(CALL_TIMEOUT);
  }

  @Override
  public void rejectSignal(SignalRejection rejection) {
    rejectSignal
        .execute(new RejectSignal.Command(
            new WorkspaceId(rejection.workspaceId()),
            new RunId(rejection.runId()),
            new Signal(new IdempotencyKey(rejection.signalId()),
                new ActivationId(rejection.activationId()),
                rejection.eventName()),
            new SignalVerdict.Rejected(signalReasonOf(rejection.reason())),
            context(rejection.cause(), rejection.correlationId(), rejection)))
        .await().atMost(CALL_TIMEOUT);
  }

  @Override
  public void rejectResolution(ResolutionRejection rejection) {
    rejectResolution
        .execute(new RejectResolution.Command(
            new WorkspaceId(rejection.workspaceId()),
            new RunId(rejection.runId()),
            new IncidentId(rejection.incidentId()),
            new ResolutionVerdict.Rejected(
                byValue(ResolutionVerdict.Rejected.Reason.values(),
                    rejection.reason()),
                Optional.ofNullable(rejection.message())),
            context(rejection.cause(), rejection.correlationId(), rejection)))
        .await().atMost(CALL_TIMEOUT);
  }

  @Override
  public void recordChild(ChildRecord child) {
    WorkspaceId workspace = new WorkspaceId(child.workspaceId());
    ChildStart start = new ChildStart(workspace,
        new RunId(child.childRunId()),
        new ParentRun(new RunId(child.parentRunId()),
            new ActivationId(child.parentActivationId())),
        new ProcessRef(child.processId(), child.processVersion()));
    recordChildRun
        .execute(new RecordChildRun.Command(start,
            context(child.key(), child.correlationId(), child)))
        .await().atMost(CALL_TIMEOUT);
  }

  @Override
  public ConnectionDocument loadConnection(ConnectionRequest request) {
    return process.connection(request.workspaceId(), request.connectionId())
        .await().atMost(CALL_TIMEOUT);
  }

  private static ResolutionVerdict.Rejected.Reason byValue(
      ResolutionVerdict.Rejected.Reason[] reasons, String reason) {
    for (ResolutionVerdict.Rejected.Reason known : reasons) {
      if (known.value().equals(reason)) {
        return known;
      }
    }
    throw new IllegalArgumentException("motivo de recusa desconhecido: "
        + reason);
  }

  private VersionDocument read(String workspaceId, String processId,
      int version) {
    return process.document(workspaceId, processId, version).await()
        .atMost(CALL_TIMEOUT);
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

  private static DecisionVerdict.Rejected.Reason reasonOf(String reason) {
    for (DecisionVerdict.Rejected.Reason known : DecisionVerdict.Rejected.Reason
        .values()) {
      if (known.value().equals(reason)) {
        return known;
      }
    }
    throw new IllegalArgumentException("motivo de recusa desconhecido: "
        + reason);
  }

  private static SignalVerdict.Rejected.Reason signalReasonOf(String reason) {
    for (SignalVerdict.Rejected.Reason known : SignalVerdict.Rejected.Reason
        .values()) {
      if (known.value().equals(reason)) {
        return known;
      }
    }
    throw new IllegalArgumentException("motivo de recusa desconhecido: "
        + reason);
  }

  private static CommandContext context(String key, String correlationId,
      Object payload) {
    return new CommandContext(Actor.system(), new IdempotencyKey(key),
        digest(payload), correlationId);
  }

  private static String digest(Object payload) {
    try {
      byte[] canonical = JSON.writeValueAsString(payload)
          .getBytes(StandardCharsets.UTF_8);
      byte[] hash = MessageDigest.getInstance("SHA-256").digest(canonical);
      return HexFormat.of().formatHex(hash);
    } catch (JsonProcessingException | NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  private record Level(String document, int depth) {
  }
}
