package dev.processplatform.run.worker.adapters.in.engine;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * Workflow de verificação do worker: prova que o processo alcança o servidor,
 * ouve a fila de tarefas e executa um workflow até o fim. Não tem efeito de
 * domínio; o smoke do worker o inicia pela CLI do Temporal.
 */
@WorkflowInterface
public interface VerificationWorkflow {

  /** Devolve a marca recebida, assinada pelo worker. */
  @WorkflowMethod
  String verify(String token);
}
