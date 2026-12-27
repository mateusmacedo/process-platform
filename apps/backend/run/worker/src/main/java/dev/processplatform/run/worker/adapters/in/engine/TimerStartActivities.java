package dev.processplatform.run.worker.adapters.in.engine;

import io.temporal.activity.ActivityInterface;

/** O que o agendamento de um Início por tempo faz fora do workflow. */
@ActivityInterface
public interface TimerStartActivities {

  /** Faz ocorrer o Início no instante da ocorrência seguinte da entrada. */
  TimerStartOutcome fireStart(TimerStartInput input);
}
