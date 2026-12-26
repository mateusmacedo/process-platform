package dev.processplatform.process.graph.domain.model;

import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * O tempo de uma borda ou de uma etapa que espera, conhecido quando o relógio
 * dela arma.
 */
final class RunTimers {

  private static final String NO_TIME = "A borda não diz a data, a duração nem "
      + "a repetição.";
  private static final String NO_STEP_TIME = "A etapa não diz a data, a "
      + "duração nem a repetição.";
  private static final String NOT_A_MOMENT = "A expressão precisa resultar em "
      + "data com horário em ISO 8601.";
  private static final String NOT_A_DURATION = "A expressão precisa resultar "
      + "em duração em ISO 8601.";
  private static final String NOT_A_CYCLE = "A expressão precisa resultar em "
      + "repetição em ISO 8601.";
  private static final String NO_REPETITION = "A repetição precisa acontecer "
      + "ao menos uma vez.";
  private static final String TOO_SHORT = "O intervalo da repetição precisa "
      + "ser de pelo menos 1 minuto.";

  private static final Form DATE = new Form(
      text -> IsoTime.isMoment(text) ? null : NOT_A_MOMENT,
      text -> new RunTimer(text, null));
  private static final Form DURATION = new Form(
      text -> IsoTime.isDuration(text) ? null : NOT_A_DURATION,
      text -> new RunTimer(null, text));
  private static final Form CYCLE = new Form(RunTimers::cycleProblem,
      RunTimer::every);

  /** A duração em ISO 8601 de cada unidade do tempo limite antigo. */
  private static final Map<String, String> ISO_BY_UNIT = Map.of("minutes",
      "PT%dM", "hours", "PT%dH", "days", "P%dD", "weeks", "P%dW");

  private RunTimers() {
  }

  /** O tempo lido, ou o motivo de não haver um. */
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
    Reading reading = written(flow, place, clock);
    return reading == null ? new Reading(null, NO_TIME) : reading;
  }

  /** O tempo que a própria etapa espera, lido pela mesma regra. */
  static Reading read(RunFlow flow, RunPlace place, BoundaryClock clock) {
    Reading reading = written(flow, place, clock);
    return reading == null ? new Reading(null, NO_STEP_TIME) : reading;
  }

  /** O tempo escrito na definição, ou {@code null} quando ela não diz um. */
  private static Reading written(RunFlow flow, RunPlace place,
      BoundaryClock clock) {
    if (clock.timeDate() != null) {
      return calculated(flow, place, clock.timeDate(), DATE);
    }
    if (clock.timeDuration() != null) {
      return calculated(flow, place, clock.timeDuration(), DURATION);
    }
    if (clock.timeCycle() != null) {
      return calculated(flow, place, clock.timeCycle(), CYCLE);
    }
    return null;
  }

  /**
   * O que diferencia a data, a duração e o ciclo: o problema do texto, que
   * falta ({@code null}) quando ele serve, e o tempo que ele dá.
   */
  private record Form(UnaryOperator<String> problemOf,
      Function<String, RunTimer> timerOf) {

    Reading read(String text) {
      String problem = problemOf.apply(text);
      return problem == null
          ? new Reading(timerOf.apply(text), null)
          : new Reading(null, problem);
    }
  }

  private static String cycleProblem(String text) {
    TimerCycle.Problem problem = TimerCycle.problemOf(text);
    if (problem == null) {
      return null;
    }
    return switch (problem) {
      case OUT_OF_FORM -> NOT_A_CYCLE;
      case NO_REPETITION -> NO_REPETITION;
      case TOO_SHORT -> TOO_SHORT;
    };
  }

  private static Reading calculated(RunFlow flow, RunPlace place,
      String written, Form form) {
    Reading literal = form.read(written);
    if (literal.timer() != null) {
      return literal;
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
    return form.read(text);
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
