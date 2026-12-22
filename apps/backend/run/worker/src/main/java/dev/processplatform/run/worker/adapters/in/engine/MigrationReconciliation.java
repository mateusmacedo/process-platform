package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Duration;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;

/**
 * Uma rodada do reconciliador de migrações: um passo de atividade. A rodada
 * seguinte começa na próxima tique da agenda, então ela não guarda estado.
 *
 * <p>
 * INVARIANT: nada aqui lê relógio nem faz I/O fora da atividade.
 */
public class MigrationReconciliation implements MigrationReconcileWorkflow {

  private static final ActivityOptions ACTIVITY = ActivityOptions.newBuilder()
      .setStartToCloseTimeout(Duration.ofSeconds(30))
      .setRetryOptions(RetryOptions.newBuilder()
          .setMaximumAttempts(2).build())
      .build();

  private final MigrationReconcileActivities activities = Workflow
      .newActivityStub(MigrationReconcileActivities.class, ACTIVITY);

  @Override
  public MigrationRound reconcile() {
    return activities.reconcileOpen();
  }
}
