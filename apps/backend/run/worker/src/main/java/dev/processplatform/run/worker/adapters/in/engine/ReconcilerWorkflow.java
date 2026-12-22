package dev.processplatform.run.worker.adapters.in.engine;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * Uma rodada do reconciliador (ADR 0029 e ADR 0040), disparada pela agenda de
 * sistema {@code run-reconciler}: confere as execuções que o motor encerrou
 * desde a rodada anterior e corrige a projeção que ficou aberta.
 */
@WorkflowInterface
public interface ReconcilerWorkflow {

  String SCHEDULE_ID = "run-reconciler";

  @WorkflowMethod
  ReconcileRound reconcile();
}
