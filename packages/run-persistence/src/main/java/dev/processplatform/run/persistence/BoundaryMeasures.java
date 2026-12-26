package dev.processplatform.run.persistence;

import java.util.Map;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.domain.model.RunFact;

/**
 * As medidas (EMF) dos eventos de borda, a parte do {@link EventMeasures} que
 * trata deles: uma linha {@code BoundaryTriggered} por disparo, com o gatilho e
 * se a borda interrompeu, e, na borda por tempo, o atraso do disparo.
 *
 * <p>
 * NOTE: a captura de erro, de escalação, de sinal e de mensagem só existe na
 * borda, então o próprio fato dela é o disparo; não há segundo fato a contar.
 */
final class BoundaryMeasures {

  private static final long ONE = 1;
  private static final String TRIGGER = "trigger";
  private static final String INTERRUPTING = "interrupting";
  private static final String TIMER_KIND = "timerKind";
  private static final String BOUNDARY = "boundary";

  private final MetricLines metrics;

  BoundaryMeasures(MetricLines metrics) {
    this.metrics = metrics;
  }

  /** NOTE: a borda de erro sempre interrompe, pela especificação BPMN. */
  void count(RunFact fact) {
    switch (fact) {
      case RunFact.BoundaryTriggered triggered -> fired(triggered);
      case RunFact.ErrorCaught ignored -> triggered("error", true);
      case RunFact.EscalationCaught caught -> triggered("escalation",
          caught.interrupting());
      case RunFact.SignalCaught caught -> triggered("signal",
          caught.interrupting());
      case RunFact.MessageCaught caught -> triggered("message",
          caught.interrupting());
      default -> {
      }
    }
  }

  private void fired(RunFact.BoundaryTriggered fact) {
    triggered(fact.boundary().trigger(), fact.interrupting());
    metrics.milliseconds(MetricLines.TIMER_FIRE_DELAY, fact.firing().delay(),
        Map.of(TIMER_KIND, BOUNDARY));
  }

  private void triggered(String trigger, boolean interrupting) {
    metrics.count(MetricLines.BOUNDARY_TRIGGERED, ONE, Map.of(TRIGGER, trigger,
        INTERRUPTING, String.valueOf(interrupting)));
  }
}
