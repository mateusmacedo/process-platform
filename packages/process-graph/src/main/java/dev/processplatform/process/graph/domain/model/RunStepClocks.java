package dev.processplatform.process.graph.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Os relógios das etapas que esperam um tempo no meio do fluxo, o temporizador
 * e a espera por evento com definição de tempo, ao longo de um passo da
 * execução. Cada um arma quando a ficha para na etapa e sai com ela.
 *
 * <p>
 * NOTE: o ciclo de uma etapa vence uma vez só, na primeira ocorrência depois da
 * chegada, porque a ficha segue adiante e não volta a esperar.
 */
final class RunStepClocks {

  private static final String NOT_CALCULATED = "Tempo da espera não calculado.";
  private static final String LEFT_TO_PERSON = "A etapa ficou com uma pessoa.";

  private final List<RunStepTimer> running;
  private Instant resumedDue;

  private RunStepClocks(RunState state) {
    this.running = new ArrayList<>(state.stepTimers());
  }

  static RunStepClocks of(RunState state) {
    return new RunStepClocks(state);
  }

  /**
   * A execução migrada traz o instante em que a espera da etapa vence, que vale
   * no lugar do tempo do desenho.
   */
  void resume(Instant dueAt) {
    resumedDue = dueAt;
  }

  /**
   * Arma o relógio da etapa em que a ficha parou, quando ela espera um tempo.
   *
   * <p>
   * WHY: o tempo que não pôde ser calculado prenderia a ficha para sempre; a
   * etapa abre para uma pessoa, com o motivo na trilha, como a decisão que a
   * regra não resolve (ADR 0019).
   *
   * @return quem resolve a etapa parada
   */
  RunStep.Waiting arm(RunFlow flow, RunPlace place, RunToken token) {
    BoundaryClock clock = place.step().flowEvent().clock();
    if (clock == null) {
      return place.step().waiting();
    }
    RunTimers.Reading reading = resumedDue == null
        ? RunTimers.read(flow, place, clock)
        : new RunTimers.Reading(RunTimer.at(resumedDue), null);
    if (reading.timer() == null) {
      RunRules.notice(flow, place, RunClocks.NOT_EVALUATED, NOT_CALCULATED,
          List.of(reading.problem(), LEFT_TO_PERSON));
      return RunStep.Waiting.PERSON;
    }
    running.add(new RunStepTimer(place.ref(), token.id(), reading.timer()));
    return RunStep.Waiting.TIME;
  }

  /** Os relógios das fichas que continuam paradas depois do passo. */
  List<RunStepTimer> remaining(List<RunToken> tokens) {
    return running.stream()
        .filter(timer -> tokens.stream().anyMatch(timer::isOf)).toList();
  }

  /** O relógio armado da ficha, vazio quando a etapa não espera um tempo. */
  static Optional<RunTimer> armed(RunState state, RunToken token) {
    return state.stepTimers().stream().filter(timer -> timer.isOf(token))
        .map(RunStepTimer::timer).findFirst();
  }

  /** A etapa espera um tempo que não pôde ser calculado. */
  static boolean leftToPerson(RunStep step, RunState state, RunToken token) {
    return step.flowEvent().timed() && armed(state, token).isEmpty();
  }
}
