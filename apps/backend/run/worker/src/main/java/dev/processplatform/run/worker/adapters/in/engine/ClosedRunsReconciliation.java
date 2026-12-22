package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;
import java.time.Instant;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;

/**
 * A rodada do reconciliador: confere os encerramentos desde o fim da rodada
 * anterior até agora menos uma folga para a visibilidade do motor, que é
 * eventual; sem rodada anterior concluída, volta {@link #FIRST_LOOKBACK}.
 *
 * <p>
 * NOTE: a marca só anda quando a rodada termina; a rodada que falha deixa a
 * seguinte conferir de novo a mesma janela, e a correção repetida não grava
 * nada (a projeção já está encerrada).
 *
 * <p>
 * INVARIANT: nada aqui lê relógio fora do {@code Workflow}, nem faz I/O fora
 * da atividade.
 */
public class ClosedRunsReconciliation implements ReconcilerWorkflow {

  static final Duration VISIBILITY_LAG = Duration.ofMinutes(1);
  static final Duration FIRST_LOOKBACK = Duration.ofHours(24);

  // WHY: a atividade lê a visibilidade e a projeção; tenta de novo por pouco
  // tempo, e a rodada que falha fica para a seguinte, que confere a mesma
  // janela.
  private static final ActivityOptions ACTIVITY = ActivityOptions.newBuilder()
      .setStartToCloseTimeout(Duration.ofMinutes(2))
      .setRetryOptions(RetryOptions.newBuilder()
          .setInitialInterval(Duration.ofSeconds(1)).setBackoffCoefficient(2)
          .setMaximumInterval(Duration.ofMinutes(1)).setMaximumAttempts(5)
          .build())
      .build();

  private final ReconcilerActivities activities = Workflow
      .newActivityStub(ReconcilerActivities.class, ACTIVITY);

  @Override
  public ReconcileRound reconcile() {
    ReconcileRound previous = Workflow
        .getLastCompletionResult(ReconcileRound.class);
    Instant until = Instant.ofEpochMilli(Workflow.currentTimeMillis())
        .minus(VISIBILITY_LAG);
    Instant since = previous == null
        ? until.minus(FIRST_LOOKBACK)
        : Instant.parse(previous.checkedUntil());
    ReconcileReport report = activities.reconcileClosed(new ReconcileWindow(
        since.toString(), until.toString(),
        Workflow.getInfo().getWorkflowId()));
    return new ReconcileRound(until.toString(), report.checked(),
        report.corrected());
  }
}
