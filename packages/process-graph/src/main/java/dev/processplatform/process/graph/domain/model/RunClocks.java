package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Os relógios das bordas ao longo de um passo da execução: os que já estavam
 * armados e, no fechamento, os que o passo armou, passou para outra ficha ou
 * tirou.
 *
 * <p>
 * WHY: o relógio é da ativação da atividade, e não da ficha: a reabertura da
 * etapa e o item seguinte do "para cada" trocam a ficha sem recomeçar a
 * contagem. O relógio que já venceu sai da lista, e a ativação que continua não
 * arma outro no lugar, a não ser o da ocorrência seguinte de um ciclo.
 */
final class RunClocks {

  static final String NOT_EVALUATED = "timer-not-evaluated";

  private final List<RunBoundaryTimer> running;
  private final Set<RunBoundaryTimer> rearmed = new HashSet<>();
  private final Set<String> held = new HashSet<>();
  private final Set<String> ongoing;
  private final Map<String, String> reopened = new HashMap<>();
  private final Map<String, ResumeEntry.BoundaryDue> resumed = new HashMap<>();

  private RunClocks(RunState state) {
    this.running = new ArrayList<>(state.boundaryTimers());
    this.ongoing = new HashSet<>(state.collections().keySet());
    for (RunToken token : state.tokens()) {
      held.add(token.id());
    }
  }

  static RunClocks of(RunState state) {
    return new RunClocks(state);
  }

  /** O relógio da borda que corre na ativação da ficha, quando há um. */
  Optional<RunBoundaryTimer> armed(RunToken token, String boundaryId) {
    return running.stream().filter(timer -> timer.isOf(token, boundaryId))
        .findFirst();
  }

  /**
   * O relógio venceu. A borda que não interrompe espera a ocorrência seguinte
   * do ciclo; nos outros casos, ela não arma de novo nesta ativação.
   */
  void expire(RunBoundaryTimer expired, RunStep.Boundary boundary) {
    running.remove(expired);
    if (!boundary.interrupting()) {
      expired.timer().following().map(expired::with).ifPresent(next -> {
        running.add(next);
        rearmed.add(next);
      });
    }
  }

  /** A ficha nova é a mesma ativação da anterior, que a etapa reabriu. */
  void reopen(String before, RunToken after) {
    reopened.put(after.id(), before);
  }

  /** A execução migrada traz o instante de cada relógio que já corria. */
  void resume(List<ResumeEntry.BoundaryDue> dues) {
    for (ResumeEntry.BoundaryDue due : dues) {
      resumed.put(due.exception(), due);
    }
  }

  /** Os "para cada" dos endereços terminaram ou foram interrompidos. */
  void endCollections(Predicate<String> ended) {
    ongoing.removeIf(ended);
  }

  /** Os relógios armados depois do passo, com os efeitos do que mudou. */
  List<RunBoundaryTimer> settle(RunFlow flow, List<RunListening> listening) {
    List<RunBoundaryTimer> current = new ArrayList<>();
    if (!flow.plan().semantics().boundaryTimersFire()) {
      return current;
    }
    for (RunListening active : listening) {
      for (RunStep.Boundary boundary : active.boundaries()) {
        RunBoundaryTimer timer = boundary.hasClock()
            ? timerOf(flow, active.token(), boundary)
            : null;
        if (timer != null) {
          current.add(timer);
        }
      }
    }
    return current;
  }

  /** O relógio da borda na ativação, ou {@code null} quando não há um. */
  private RunBoundaryTimer timerOf(RunFlow flow, RunToken token,
      RunStep.Boundary boundary) {
    boolean collected = ongoing.contains(token.ref());
    String before = reopened.getOrDefault(token.id(), token.id());
    if (!collected && !held.contains(before)) {
      return arm(flow, token, boundary);
    }
    for (RunBoundaryTimer timer : running) {
      boolean same = timer.step().equals(token.ref())
          && timer.exception().equals(boundary.id())
          && (collected || timer.token().equals(before));
      if (same) {
        return rearmed.contains(timer)
            ? start(flow, token, boundary, timer.timer())
            : carry(flow, token, timer);
      }
    }
    return null;
  }

  private static RunBoundaryTimer carry(RunFlow flow, RunToken token,
      RunBoundaryTimer timer) {
    if (timer.token().equals(token.id())) {
      return timer;
    }
    flow.addEffect(new RunEffect.BoundaryTimerCarried(timer.step(),
        token.id(), timer.exception(), timer.token()));
    return timer.carriedTo(token.id());
  }

  /**
   * WHY: a borda com o tempo que não pôde ser calculado não arma, e a atividade
   * segue com o motivo na trilha, como as entradas que faltam (ADR 0019).
   */
  private RunBoundaryTimer arm(RunFlow flow, RunToken token,
      RunStep.Boundary boundary) {
    ResumeEntry.BoundaryDue due = resumed.get(boundary.id());
    if (due != null) {
      return armResumed(flow, token, boundary, due);
    }
    RunPlace place = RunPlace.locate(flow.plan(), token.ref());
    RunTimers.Reading reading = RunTimers.read(flow, place, boundary);
    if (reading.timer() == null) {
      RunRules.notice(flow, place, NOT_EVALUATED,
          "Tempo da borda \"" + boundary.name() + "\" não calculado.",
          List.of(reading.problem()));
      return null;
    }
    return start(flow, token, boundary, reading.timer());
  }

  /** Sem o instante, o relógio já tinha vencido na execução anterior. */
  private static RunBoundaryTimer armResumed(RunFlow flow, RunToken token,
      RunStep.Boundary boundary, ResumeEntry.BoundaryDue due) {
    if (due.dueAt() == null) {
      return null;
    }
    return start(flow, token, boundary,
        due.cycle() == null ? RunTimer.at(due.dueAt()) : due.cycle());
  }

  private static RunBoundaryTimer start(RunFlow flow, RunToken token,
      RunStep.Boundary boundary, RunTimer timer) {
    flow.addEffect(new RunEffect.BoundaryTimerArmed(token.ref(), token.id(),
        boundary.id(), boundary.name(), timer));
    return new RunBoundaryTimer(token.ref(), token.id(), boundary.id(), timer);
  }
}
