package dev.processplatform.run.worker.adapters.in.engine;

import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * O agendamento de um Início por tempo de um vínculo por evento: um workflow
 * por Início, que espera cada ocorrência e a faz disparar, enquanto o vínculo
 * vale.
 *
 * <p>
 * NOTE: armar é um sinal com início ({@link #REARM_SIGNAL}): abre o workflow que
 * falta e entrega ao aberto a versão nova do vínculo.
 */
@WorkflowInterface
public interface TimerStartWorkflow {

  /** O nome da rodada de cada disparo nos traces. */
  String ROUND = "run-start-timer";

  String REARM_SIGNAL = "rearm";
  String CLOSE_SIGNAL = "close";

  @WorkflowMethod
  void schedule(TimerStartInput input);

  /** A versão do vínculo que arma o Início; a que já vale não muda nada. */
  @SignalMethod(name = REARM_SIGNAL)
  void rearm(TimerStartInput input);

  /** Encerra o agendamento, se nenhuma versão mais nova do vínculo o armou. */
  @SignalMethod(name = CLOSE_SIGNAL)
  void close(TimerStartClosing closing);
}
