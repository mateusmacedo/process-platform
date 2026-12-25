package dev.processplatform.process.graph.domain.model;

import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/** O tempo de uma borda, conhecido quando o relógio dela arma. */
final class RunTimers {

  private static final String NO_TIME = "A borda não diz a data nem a duração.";
  private static final String NOT_A_MOMENT = "A expressão precisa resultar em "
      + "data com horário em ISO 8601.";
  private static final String NOT_A_DURATION = "A expressão precisa resultar "
      + "em duração em ISO 8601.";

  /** A duração em ISO 8601 de cada unidade do tempo limite antigo. */
  private static final Map<String, String> ISO_BY_UNIT = Map.of("minutes",
      "PT%dM", "hours", "PT%dH", "days", "P%dD", "weeks", "P%dW");

  private RunTimers() {
  }

  /** O tempo lido, ou o motivo de a borda não ter um. */
  record Reading(RunTimer timer, String problem) {
  }

  /**
   * O tempo da borda da etapa: o texto em ISO 8601 vale como está; o que não é
   * ISO 8601 é a expressão, calculada com os dados do nível da etapa.
   */
  static Reading read(RunFlow flow, RunPlace place,
      RunStep.Boundary boundary) {
    BoundaryClock clock = boundary.clock();
    if (clock == null) {
      return ofTimeout(boundary.timeout());
    }
    if (clock.timeDate() != null) {
      return calculated(flow, place, clock.timeDate(), new Form(
          IsoTime::isMoment, text -> new RunTimer(text, null), NOT_A_MOMENT));
    }
    if (clock.timeDuration() != null) {
      return calculated(flow, place, clock.timeDuration(),
          new Form(IsoTime::isDuration, text -> new RunTimer(null, text),
              NOT_A_DURATION));
    }
    return new Reading(null, NO_TIME);
  }

  /** O que diferencia a data da duração: a forma, o tempo e o problema. */
  private record Form(Predicate<String> accepts,
      Function<String, RunTimer> timerOf, String problem) {
  }

  private static Reading calculated(RunFlow flow, RunPlace place,
      String written, Form form) {
    if (form.accepts().test(written)) {
      return new Reading(form.timerOf().apply(written), null);
    }
    RunExpressions.Computed computed = RunExpressions.value(flow.expressions(),
        written,
        RunExpressions.scopeOf(place.level(), place.scope(), flow.data()));
    if (!computed.ok()) {
      return new Reading(null, computed.problem());
    }
    String text = computed.value() instanceof String read
        ? Names.trim(read)
        : null;
    return form.accepts().test(text)
        ? new Reading(form.timerOf().apply(text), null)
        : new Reading(null, form.problem());
  }

  /** O tempo limite do formato antigo, com quantidade e unidade. */
  private static Reading ofTimeout(Duration timeout) {
    if (timeout == null) {
      return new Reading(null, NO_TIME);
    }
    String iso = ISO_BY_UNIT.get(timeout.unit())
        .formatted((long) timeout.amount());
    return new Reading(new RunTimer(null, iso), null);
  }
}
