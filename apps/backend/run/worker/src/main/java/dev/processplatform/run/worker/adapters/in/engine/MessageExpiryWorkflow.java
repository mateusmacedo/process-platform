package dev.processplatform.run.worker.adapters.in.engine;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * Uma rodada do vencimento das mensagens guardadas (ADR 0057), disparada pela
 * agenda de sistema {@code run-message-expiry}: registra e apaga as que
 * venceram sem ninguém a esperar.
 */
@WorkflowInterface
public interface MessageExpiryWorkflow {

  String SCHEDULE_ID = "run-message-expiry";

  @WorkflowMethod
  MessageExpiryRound expire();
}
