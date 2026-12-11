package dev.playground.run.worker.adapters.in.engine;

import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.UpdateMethod;
import io.temporal.workflow.UpdateValidatorMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * O workflow interpretador do grafo (ADR 0029): uma execução por
 * {@code runId}, presa à versão do grafo com que começou.
 *
 * <p>
 * NOTE: a decisão é o update {@code decide}, com o {@code eventId} da
 * mensagem como id, que o Temporal deduplica (ADR 0032); o validador recusa a
 * execução pausada ({@code run_paused}), a encerrada ({@code run_closed}), a
 * etapa que já saiu ({@code step_already_resolved}) e a decisão que o
 * interpretador recusa pelo conteúdo ({@code invalid_decision}). A resposta do
 * {@code board} ao marco é um sinal; pausar e retomar também.
 */
@WorkflowInterface
public interface RunWorkflow {

  String DECIDE_UPDATE = "decide";

  @WorkflowMethod
  RunView run(RunInput input);

  @UpdateMethod(name = DECIDE_UPDATE)
  void decide(DecisionInput decision);

  @UpdateValidatorMethod(updateName = DECIDE_UPDATE)
  void validateDecide(DecisionInput decision);

  @SignalMethod
  void milestoneAnswered(MilestoneAnswer answer);

  @SignalMethod
  void pause();

  @SignalMethod
  void resume();

  @QueryMethod
  RunView view();
}
