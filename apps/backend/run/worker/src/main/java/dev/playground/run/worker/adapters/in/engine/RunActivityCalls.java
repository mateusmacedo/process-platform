package dev.playground.run.worker.adapters.in.engine;

import dev.playground.process.graph.domain.model.CalledProcess;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.List;

/**
 * As chamadas do {@link InterpreterWorkflow} às atividades, com a identidade
 * da execução (workspace, execução e correlação) e os ids de entrega, que
 * saem do id da execução, da causa e de contadores, nunca do relógio.
 *
 * <p>
 * INVARIANT: roda na thread do workflow; cada método faz uma chamada de
 * atividade (a projeção vazia, nenhuma), na ordem em que o workflow chama.
 */
final class RunActivityCalls {

  private static final String CHILD_RECORDED = "/recorded";

  // WHY: a atividade tenta de novo sem limite (o motor é a verdade, e a
  // projeção só falta enquanto o DynamoDB ou o process estiverem fora), com a
  // espera crescendo até 1 min entre as tentativas.
  private static final ActivityOptions ACTIVITY_OPTIONS = ActivityOptions
      .newBuilder().setStartToCloseTimeout(Duration.ofSeconds(30))
      .setRetryOptions(RetryOptions.newBuilder()
          .setInitialInterval(Duration.ofSeconds(1)).setBackoffCoefficient(2)
          .setMaximumInterval(Duration.ofMinutes(1)).build())
      .build();

  private final RunActivities activities = Workflow
      .newActivityStub(RunActivities.class, ACTIVITY_OPTIONS);
  private final RunInput input;
  private int interventions;

  RunActivityCalls(RunInput input) {
    this.input = input;
  }

  /** O documento da versão e o das versões que os subprocessos chamam. */
  VersionDocuments loadVersions() {
    return activities.loadVersions(new VersionRequest(input.workspaceId(),
        input.processId(), input.processVersion()));
  }

  /** Grava o passo na projeção; sem efeitos, não há o que gravar. */
  void project(List<EffectView> effects, String cause, StepStatesView steps) {
    if (effects.isEmpty()) {
      return;
    }
    activities.project(new Projection(input.workspaceId(), input.runId(),
        effects, cause, input.correlationId(), steps));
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

  void rejectResolution(ResolutionInput resolution, String reason,
      String message) {
    activities.rejectResolution(new ResolutionRejection(input.workspaceId(),
        input.runId(), resolution.incidentId(), reason, message,
        resolution.deliveryId(), input.correlationId()));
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
