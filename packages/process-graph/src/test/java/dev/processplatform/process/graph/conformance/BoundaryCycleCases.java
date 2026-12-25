package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.due;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.every;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunTimer;

/** A borda de tempo com o ciclo do ISO 8601 ({@code timeCycle}). */
final class BoundaryCycleCases {

  private static final Instant START = Instant.parse("2026-01-31T12:00:00Z");

  private BoundaryCycleCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("11:11-106",
            "Cada ocorrência do ciclo abre outra ficha e a atividade continua",
            BoundaryCycleCases::opensAPathAtEveryOccurrence),
        new ConformanceCase("11:11-106",
            "O ciclo com número de repetições acaba e a atividade continua",
            BoundaryCycleCases::endsAfterTheRepetitions),
        new ConformanceCase("11:11-106",
            "O ciclo acaba quando a atividade termina",
            BoundaryCycleCases::endsWithTheActivity),
        new ConformanceCase("11:11-106",
            "O atraso de uma ocorrência do ciclo não desloca a seguinte",
            BoundaryCycleCases::keepsThePlannedInstants),
        new ConformanceCase("11:11-103",
            "O ciclo na borda que interrompe só tem a primeira ocorrência",
            BoundaryCycleCases::interruptsOnlyOnce));
  }

  private static RunDriver guardedBy(Node boundary) {
    return RunDriver.started(ErrorGraphs.guarded(task("t"), boundary));
  }

  private static void opensAPathAtEveryOccurrence() {
    RunDriver run = guardedBy(nonInterrupting(every("b", "t", "R/PT1H")));

    run.apply(due("t", "b")).apply(due("t", "b")).apply(due("t", "b"));

    assertEquals(List.of("t", "r-b", "r-b", "r-b"), run.refs());
    assertEquals(1, run.state().boundaryTimers().size());
  }

  private static void endsAfterTheRepetitions() {
    RunDriver run = guardedBy(nonInterrupting(every("b", "t", "R2/PT1H")));

    run.apply(due("t", "b")).apply(due("t", "b"));

    assertEquals(RunRefusal.TIMER_NOT_ARMED, run.refuse(due("t", "b")));
    assertEquals(List.of("t", "r-b", "r-b"), run.refs());
  }

  private static void endsWithTheActivity() {
    RunDriver run = guardedBy(nonInterrupting(every("b", "t", "R/PT1H")));
    run.apply(due("t", "b"));

    run.apply(complete("t"));

    assertEquals(Set.of("r-b", "after"), Set.copyOf(run.refs()));
    assertEquals(List.of(), run.state().boundaryTimers());
  }

  private static void keepsThePlannedInstants() {
    RunDriver run = guardedBy(nonInterrupting(every("b", "t", "R/PT1H")))
        .clocksStartedAt(START);
    Instant late = START.plusSeconds(3600 + 900);

    run.apply(due("t", "b")).clocksStartedAt(late);

    RunTimer second = run.state().boundaryTimers().get(0).timer();
    assertEquals(START.plusSeconds(7200), second.dueAt(late));
  }

  private static void interruptsOnlyOnce() {
    RunDriver run = guardedBy(every("b", "t", "R/PT1H"));

    run.apply(due("t", "b"));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(List.of(), run.state().boundaryTimers());
  }
}
