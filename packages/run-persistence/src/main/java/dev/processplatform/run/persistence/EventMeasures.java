package dev.processplatform.run.persistence;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.TimerFiring;

/**
 * As medidas (EMF) dos fatos de erro, de escalação, de sinal, de mensagem, de
 * término e da corrida de um gateway de eventos (ADR 0057): uma linha por fato
 * gravado, de valor 1, com um nome por acontecimento, para a soma de cada nome
 * dizer quantos houve. O evento de tempo sai com o atraso do disparo.
 *
 * <p>
 * NOTE: a linha leva o código, o nome do sinal ou da mensagem e a origem; os
 * valores da carga ficam só no fato.
 */
final class EventMeasures {

  private static final long ONE = 1;
  private static final String ERROR_CODE = "errorCode";
  private static final String ESCALATION_CODE = "escalationCode";
  private static final String SIGNAL_NAME = "signalName";
  private static final String MESSAGE_NAME = "messageName";
  private static final String ORIGIN = "origin";
  private static final String INTERRUPTING = "interrupting";

  private record Measure(String name, Map<String, String> properties) {

    static Measure of(String name) {
      return new Measure(name, new LinkedHashMap<>());
    }

    Measure with(String property, String value) {
      properties.put(property, value);
      return this;
    }

    /** NOTE: o erro e a escalação sem código saem sem a propriedade dele. */
    Measure with(String property, Optional<String> value) {
      value.ifPresent(present -> properties.put(property, present));
      return this;
    }

    Measure with(String property, boolean value) {
      return with(property, String.valueOf(value));
    }
  }

  private final MetricLines metrics;
  private final BoundaryMeasures boundaries;

  EventMeasures(MetricLines metrics) {
    this.metrics = metrics;
    this.boundaries = new BoundaryMeasures(metrics);
  }

  /** NOTE: a captura sai com a medida do evento e com a da borda. */
  void count(List<RunFact> facts) {
    for (RunFact fact : facts) {
      measureOf(fact).ifPresent(measure -> metrics.count(measure.name(), ONE,
          measure.properties()));
      boundaries.count(fact);
      if (fact instanceof RunFact.StepDecided decided) {
        decided.firing().ifPresent(this::fired);
      }
    }
  }

  /** O atraso do evento de tempo que é uma etapa do fluxo. */
  private void fired(TimerFiring firing) {
    metrics.milliseconds(MetricLines.TIMER_FIRE_DELAY, firing.delay(),
        Map.of("timerKind", "intermediate"));
  }

  private static Optional<Measure> measureOf(RunFact fact) {
    return switch (fact) {
      case RunFact.ErrorThrown thrown -> Optional.of(
          Measure.of(MetricLines.ERROR_THROWN)
              .with(ERROR_CODE, thrown.errorCode())
              .with(ORIGIN, thrown.origin()));
      case RunFact.ErrorCaught caught -> Optional.of(
          Measure.of(MetricLines.ERROR_CAUGHT)
              .with(ERROR_CODE, caught.errorCode()));
      case RunFact.ErrorPropagated raised -> Optional.of(
          Measure.of(MetricLines.ERROR_PROPAGATED)
              .with(ERROR_CODE, raised.errorCode()));
      case RunFact.IncidentOpened opened when stoppedByAnError(opened) ->
        Optional.of(Measure.of(MetricLines.ERROR_UNHANDLED)
            .with(ERROR_CODE, opened.detail().flatMap(Incident.Detail::code)));
      case RunFact.EscalationThrown thrown -> Optional.of(
          Measure.of(MetricLines.ESCALATION_THROWN)
              .with(ESCALATION_CODE, thrown.escalationCode())
              .with(ORIGIN, thrown.origin()));
      case RunFact.EscalationCaught caught -> Optional.of(
          Measure.of(MetricLines.ESCALATION_CAUGHT)
              .with(ESCALATION_CODE, caught.escalationCode())
              .with(INTERRUPTING, caught.interrupting()));
      case RunFact.EscalationUnresolved lost -> Optional.of(
          Measure.of(MetricLines.ESCALATION_UNRESOLVED)
              .with(ESCALATION_CODE, lost.escalationCode())
              .with(ORIGIN, lost.origin()));
      case RunFact.EscalationPropagated raised -> Optional.of(
          Measure.of(MetricLines.ESCALATION_PROPAGATED)
              .with(ESCALATION_CODE, raised.escalationCode()));
      case RunFact.SignalThrown thrown -> Optional.of(
          Measure.of(MetricLines.SIGNAL_THROWN)
              .with(SIGNAL_NAME, thrown.signalName()));
      case RunFact.SignalCaught caught -> Optional.of(
          Measure.of(MetricLines.SIGNAL_CAUGHT)
              .with(SIGNAL_NAME, caught.signalName())
              .with(INTERRUPTING, caught.interrupting()));
      case RunFact.MessageSent sent -> Optional.of(
          Measure.of(MetricLines.MESSAGE_SENT)
              .with(MESSAGE_NAME, sent.messageName()));
      case RunFact.MessageCaught caught -> Optional.of(
          Measure.of(MetricLines.MESSAGE_CAUGHT)
              .with(MESSAGE_NAME, caught.messageName())
              .with(INTERRUPTING, caught.interrupting()));
      case RunFact.ScopeTerminated terminated -> Optional.of(
          Measure.of(MetricLines.SCOPE_TERMINATED)
              .with("level", terminated.scope().level()));
      case RunFact.EventRaceDecided decided -> Optional.of(
          Measure.of(MetricLines.EVENT_RACE_DECIDED)
              .with("winnerTrigger", decided.race().winnerTrigger()));
      default -> Optional.empty();
    };
  }

  private static boolean stoppedByAnError(RunFact.IncidentOpened opened) {
    return Incident.Cause.UNHANDLED_ERROR.value().equals(opened.cause());
  }
}
