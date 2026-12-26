package dev.processplatform.run.persistence;

import java.util.Map;
import java.util.Optional;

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
  /**
   * O gatilho do fato de borda; vazio nos demais, que não entram na medida.
   *
   * <p>
   * NOTE: a borda de erro sempre interrompe, pela especificação BPMN.
   */
  private static Optional<Trigger> triggerOf(RunFact fact) {
    return switch (fact) {
      case RunFact.BoundaryTriggered triggered ->
        Optional.of(new Trigger(triggered.boundary().trigger(),
            triggered.interrupting()));
      case RunFact.ErrorCaught ignored ->
        Optional.of(new Trigger("error", true));
      case RunFact.EscalationCaught caught ->
        Optional.of(new Trigger("escalation", caught.interrupting()));
      case RunFact.SignalCaught caught ->
        Optional.of(new Trigger("signal", caught.interrupting()));
      case RunFact.MessageCaught caught ->
        Optional.of(new Trigger("message", caught.interrupting()));
      default -> Optional.empty();
    };
  }

  void count(RunFact fact) {
    triggerOf(fact).ifPresent(this::triggered);
    if (fact instanceof RunFact.BoundaryTriggered triggered) {
      metrics.milliseconds(MetricLines.TIMER_FIRE_DELAY,
          triggered.firing().delay(), Map.of(TIMER_KIND, BOUNDARY));
    }
  }

  private void triggered(Trigger trigger) {
    metrics.count(MetricLines.BOUNDARY_TRIGGERED, ONE, Map.of(TRIGGER,
        trigger.kind(), INTERRUPTING, String.valueOf(trigger.interrupting())));
  }

  /** O gatilho que disparou e se ele interrompeu a atividade. */
  private record Trigger(String kind, boolean interrupting) {
  }
}
