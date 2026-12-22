package dev.processplatform.run.worker.adapters.in.engine;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * Uma rodada do reconciliador de migrações, disparada pela agenda
 * {@code run-migration-reconciler} em intervalo curto.
 */
@WorkflowInterface
public interface MigrationReconcileWorkflow {

  String SCHEDULE_ID = "run-migration-reconciler";

  @WorkflowMethod
  MigrationRound reconcile();
}
