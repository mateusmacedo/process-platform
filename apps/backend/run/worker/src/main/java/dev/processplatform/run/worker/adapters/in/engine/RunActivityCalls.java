package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;

import dev.processplatform.process.graph.domain.model.ActivityBlocks;
import dev.processplatform.process.graph.domain.model.ActivityInput;
import dev.processplatform.process.graph.domain.model.ActivityRef;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.run.core.domain.model.AdHocVerdict;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.worker.adapters.in.engine.RetainedLookup.RetainedWait;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryReferences.Reference;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions.Resolution;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.CancellationScope;
import io.temporal.workflow.Promise;
import io.temporal.workflow.Workflow;

/**
 * As chamadas do {@link InterpreterWorkflow} às atividades, com a identidade
 * da execução (workspace, execução e correlação) e os ids de entrega, que
 * saem do id da execução, da causa e de contadores, nunca do relógio; e a
 * atividade do bloco que o worker Go executa (ADR 0044), com a chave do
 * efeito, que sai da ativação e da tentativa. Guarda também os campos que
 * passaram sem conferência ({@link UncheckedMarks}), que só a projeção leva, e
 * a procura dos candidatos de cada tarefa ({@link CandidateDirectory}).
 *
 * <p>
 * INVARIANT: roda na thread do workflow; cada método que chama uma atividade
 * faz uma chamada só, na ordem em que o workflow chama, menos o da projeção:
 * sem efeitos, nenhuma; no passo grande, uma por lote
 * ({@link ProjectionBatches}).
 */
final class RunActivityCalls {

  private static final String CHILD_RECORDED = "/recorded";
  static final String ACTIVITY_QUEUE = "activity-standard";

  // WHY: a atividade tenta de novo sem limite (o motor é a verdade, e a
  // projeção só falta enquanto o DynamoDB ou o process estiverem fora), com a
  // espera crescendo até 1 min entre as tentativas.
  private static final ActivityOptions ACTIVITY_OPTIONS = ActivityOptions
      .newBuilder().setStartToCloseTimeout(Duration.ofSeconds(30))
      .setRetryOptions(RetryOptions.newBuilder()
          .setInitialInterval(Duration.ofSeconds(1)).setBackoffCoefficient(2)
          .setMaximumInterval(Duration.ofMinutes(1)).build())
      .build();

  private final Logger log = Workflow.getLogger(RunActivityCalls.class);
  private final RunActivities activities = Workflow
      .newActivityStub(RunActivities.class, ACTIVITY_OPTIONS);
  private final DirectoryConsultation directory = new DirectoryConsultation(
      ACTIVITY_OPTIONS);
  private final UncheckedMarks unchecked = new UncheckedMarks();
  private final Map<String, CancellationScope> scheduled = new HashMap<>();
  private final RunInput input;
  private final CandidateDirectory candidates;
  private int interventions;

  RunActivityCalls(RunInput input) {
    this.input = input;
    this.candidates = new CandidateDirectory(input, this);
    if (input.resume() != null) {
      unchecked.resumed(input.resume());
    }
    RunContinuation carried = input.continuation();
    if (carried != null) {
      interventions = carried.counters().interventions();
      unchecked.restore(carried.unchecked(), carried.state());
    }
  }

  /** Quantas vezes o estado do motor foi informado, para o id da próxima. */
  int interventions() {
    return interventions;
  }

  /** Quem recebe cada tarefa que abre, procurado no diretório. */
  CandidateDirectory candidates() {
    return candidates;
  }

  /** Os campos sem conferência, para o histórico seguinte. */
  RunContinuation.Unchecked uncheckedIn(RunState state) {
    return unchecked.carriedFrom(state);
  }

  /** O documento da versão e o das versões que os subprocessos chamam. */
  VersionDocuments loadVersions() {
    return activities.loadVersions(new VersionRequest(input.workspaceId(),
        input.processId(), input.processVersion(), input.runId(),
        input.correlationId()));
  }

  /**
   * Guarda, para as projeções seguintes, os campos que a decisão aceita levou
   * sem conferência (ADR 0054); {@code decided} é o estado depois dela.
   */
  void keepUnchecked(DecisionInput decision, RunOpenStep step,
      RunState decided) {
    unchecked.decided(decision, step, decided);
  }

  /**
   * O mesmo para a resolução do incidente que encerra a etapa;
   * {@code resolved} é o estado depois dela.
   */
  void keepUnchecked(ResolutionInput resolution, RunOpenStep step,
      RunState resolved) {
    unchecked.resolved(resolution, step, resolved);
  }

  /**
   * Grava o passo na projeção, com o estado de cada etapa em {@code state} e
   * quem escuta cada sinal ({@link SignalOrigins}); sem efeitos, não há o
   * que gravar. O passo que não cabe numa gravação sai em lotes, um depois do
   * outro.
   */
  void project(List<EffectView> effects, String cause, RunLevel plan,
      RunState state) {
    if (effects.isEmpty()) {
      return;
    }
    Projection step = new Projection(input.workspaceId(), input.runId(),
        SignalOrigins.describedIn(plan, effects), cause,
        input.correlationId(), StepStatesView.of(plan, state, unchecked));
    List<Projection> batches = ProjectionBatches.of(step,
        ProjectionBatches::onInThisRun);
    if (batches.size() > 1) {
      log.info("Passo projetado em lotes run={} causa={} fatos={} lotes={}"
          + " operação={}", step.runId(), cause, step.effects().size(),
          batches.size(), step.correlationId());
    }
    for (Projection batch : batches) {
      activities.project(batch);
    }
  }

  /**
   * Procura a mensagem guardada de cada espera que a projeção gravou; a que
   * serve chega pelo update {@code message}, como as outras.
   */
  void deliverRetained(List<RetainedWait> waits) {
    activities.deliverRetained(new RetainedLookup(input.workspaceId(),
        input.runId(), input.correlationId(), waits));
  }

  /** Encerra a execução com a causa e o motivo, se houver. */
  void close(String cause, String reason) {
    activities.applyResult(new EngineResult(input.workspaceId(),
        input.runId(), EngineResult.CLOSED, cause, reason,
        input.runId() + "/" + cause, input.correlationId()));
  }

  /** Informa o estado do motor (pausa, retomada), com id próprio a cada vez. */
  void reportState(String engineState) {
    activities.applyResult(new EngineResult(input.workspaceId(),
        input.runId(), engineState, null, null,
        input.runId() + "/" + engineState + "-" + (++interventions),
        input.correlationId()));
  }

  void rejectDecision(DecisionInput decision, String reason, String message) {
    activities.rejectDecision(new Rejection(input.workspaceId(),
        input.runId(), decision.taskId(), reason, message, decision.eventId(),
        input.correlationId()));
  }

  void rejectSignal(SignalInput signal, String reason) {
    activities.rejectSignal(new SignalRejection(input.workspaceId(),
        input.runId(), signal.activationId(), signal.eventName(),
        signal.signalId(), reason, signal.deliveryId(),
        input.correlationId()));
  }

  /** NOTE: a recusa não leva os valores da carga. */
  void rejectMessage(AddressedMessage message,
      MessageVerdict.Rejected.Reason reason) {
    activities.rejectMessage(new MessageRejection(input.workspaceId(),
        input.runId(), message.activationId(), message.messageName(),
        message.messageId(), reason.value(), message.deliveryId(),
        input.correlationId()));
  }

  void rejectResolution(ResolutionInput resolution, String reason,
      String message) {
    activities.rejectResolution(new ResolutionRejection(input.workspaceId(),
        input.runId(), resolution.incidentId(), reason, message,
        resolution.deliveryId(), input.correlationId()));
  }

  void rejectAdHoc(AdHocOpening asked, AdHocVerdict.Rejected.Reason reason) {
    activities.rejectAdHoc(new AdHocRejection(input.workspaceId(),
        input.runId(), asked.requestId(), asked.name(), null, reason.value(),
        asked.deliveryId(), input.correlationId()));
  }

  void rejectAdHoc(AdHocCancellation asked,
      AdHocVerdict.Rejected.Reason reason) {
    activities.rejectAdHoc(new AdHocRejection(input.workspaceId(),
        input.runId(), asked.requestId(), null, asked.activationId(),
        reason.value(), asked.deliveryId(), input.correlationId()));
  }

  /**
   * A chave do efeito da tentativa da ativação (ADR 0044):
   * {@code <workspace>/<execução>/<ativação>/<n>}.
   */
  String effectKey(String activation, int attempt) {
    return input.workspaceId() + "/" + input.runId() + "/" + activation + "/"
        + attempt;
  }

  /**
   * Por que a atividade do bloco não sai do workflow (ADR 0044): fora do
   * catálogo ou com a entrada que não se calcula; vazio quando ela pode sair.
   */
  Optional<Incident.Detail> refusalOf(Node node, ActivityInput values) {
    Optional<ActivityRef> ref = ActivityBlocks.activityOf(node);
    if (ref.flatMap(ActivityCatalog.BUILT_IN::policyOf).isEmpty()) {
      return Optional.of(ActivityFailures.unknownActivity());
    }
    if (!values.problems().isEmpty()) {
      return Optional.of(ActivityFailures.invalidInput(values.problems()));
    }
    return Optional.empty();
  }

  /**
   * Quem as referências são no diretório, na ordem delas, com a espera de
   * {@link DirectoryConsultation} pelo {@code access}.
   */
  List<Resolution> resolveCandidates(List<Reference> references) {
    return directory.resolve(new DirectoryLookup(input.workspaceId(),
        input.runId(), input.correlationId(), references));
  }

  /** A conexão do bloco, lida no {@code process}; {@code null} sem ela. */
  ConnectionDocument loadConnection(Node node) {
    return activities.loadConnection(new ConnectionRequest(
        input.workspaceId(), node.data().text(NodeField.CONNECTION_ID),
        input.runId(), input.correlationId()));
  }

  /**
   * Agenda a atividade do bloco pelo nome versionado na fila
   * {@code activity-standard} do worker Go (ADR 0044), com a política do
   * catálogo, a conexão lida, a operação da etapa guiada e a chave do efeito da
   * tentativa; o fim chega pela promessa. Ela roda num escopo próprio, que
   * {@link #cancelActivity} cancela.
   */
  Promise<ActivityReply> runActivity(RunStep step, String activation,
      int attempt, ConnectionDocument connection, ActivityInput values) {
    ActivityRef activity = ActivityBlocks.activityOf(step.node())
        .orElseThrow();
    ActivityCatalog.Policy policy = ActivityCatalog.BUILT_IN
        .policyOf(activity).orElseThrow();
    ActivityCall call = new ActivityCall(input.workspaceId(), input.runId(),
        activation, effectKey(activation, attempt),
        new ActivityCall.Activity(activity.name(), activity.version()),
        viewOf(connection), values.values(),
        new ActivityCall.Origin(input.startedBy()),
        ActivityOperation.of(step.call()));
    List<Promise<ActivityReply>> started = new ArrayList<>(1);
    CancellationScope scope = Workflow.newCancellationScope(() -> started
        .add(Workflow.newUntypedActivityStub(optionsOf(policy))
            .executeAsync(activity.text(), ActivityReply.class, call)));
    scope.run();
    scheduled.put(activation, scope);
    return started.getFirst();
  }

  /** Se a atividade da ativação saiu do workflow e ainda não terminou. */
  boolean isInCourse(String activation) {
    return scheduled.containsKey(activation);
  }

  /** A atividade da ativação terminou, com a saída ou com a falha. */
  void activityEnded(String activation) {
    scheduled.remove(activation);
  }

  /**
   * Pede ao worker Go o cancelamento da atividade da ativação e diz se ela
   * tinha saído do workflow. O pedido chega pelo heartbeat, e o efeito pode já
   * ter ocorrido.
   */
  boolean cancelActivity(String activation) {
    CancellationScope scope = scheduled.remove(activation);
    if (scope == null) {
      return false;
    }
    scope.cancel();
    return true;
  }

  private static ConnectionView viewOf(ConnectionDocument connection) {
    return new ConnectionView(connection.connectionId(),
        connection.type(), connection.destination(), connection.capacity(),
        connection.idempotencyHeader(), connection.authHeader(),
        connection.secretConfigured(), connection.ratePerMinute(),
        connection.allowedRecipientDomains());
  }

  /**
   * As opções da atividade pela política do catálogo; a falha permanente e o
   * efeito incerto nunca se repetem sozinhos (viram incidente).
   */
  private static ActivityOptions optionsOf(ActivityCatalog.Policy policy) {
    return ActivityOptions.newBuilder().setTaskQueue(ACTIVITY_QUEUE)
        .setStartToCloseTimeout(policy.timeout())
        .setHeartbeatTimeout(policy.heartbeat())
        .setRetryOptions(RetryOptions.newBuilder()
            .setInitialInterval(policy.initialInterval())
            .setBackoffCoefficient(policy.backoffCoefficient())
            .setMaximumInterval(policy.maximumInterval())
            .setMaximumAttempts(policy.maximumAttempts())
            .setDoNotRetry(ActivityFailures.FAILED,
                ActivityFailures.UNCERTAIN)
            .build())
        .build();
  }

  /** Arquiva as entregas que a execução vai tirar da memória. */
  void archive(List<AppliedDelivery> deliveries) {
    activities.archiveDeliveries(new DeliveryArchiving(input.workspaceId(),
        input.runId(), deliveries, input.correlationId()));
  }

  /** A entrega arquivada, ou {@code null} quando ela é nova. */
  AppliedDelivery archived(AppliedDelivery.Kind kind, String id) {
    return activities.findDelivery(new DeliveryLookup(input.workspaceId(),
        input.runId(), kind, id, input.correlationId()));
  }

  /** Grava a execução filha da ativação, antes de qualquer projeção dela. */
  void recordChild(String activation, String childRunId,
      CalledProcess called) {
    activities.recordChild(new ChildRecord(input.workspaceId(),
        input.runId(), activation, childRunId, called.definitionId(),
        called.version(), childRunId + CHILD_RECORDED,
        input.correlationId()));
  }
}
