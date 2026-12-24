package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.chain;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.List;

import dev.processplatform.process.graph.domain.model.Interpreter;
import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;

final class FlowCases {

  private FlowCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("01:01-633",
            "A ficha sai da origem pelo fluxo e para no destino",
            FlowCases::movesTheTokenAlongTheFlow),
        new ConformanceCase("03:03-115",
            "Sem valor de isImmediate, o destino abre no mesmo avanço",
            FlowCases::opensTheTargetInTheSameAdvance),
        new ConformanceCase("04:04-190",
            "Também o primeiro fluxo é imediato: iniciar abre a atividade",
            FlowCases::opensTheFirstActivityRightAtTheStart),
        new ConformanceCase("07:07-205",
            "A travessia não depende do relógio: o mesmo acontecimento leva "
                + "sempre ao mesmo destino",
            FlowCases::reachesTheSameTargetWheneverItHappens),
        new ConformanceCase("07:07-207",
            "Entre a origem e o destino, nada de fora do modelo executa",
            FlowCases::runsNothingBesidesTheModelBetweenTheSteps),
        new ConformanceCase("10:10-053",
            "A atividade segura a ficha que a abertura anuncia",
            FlowCases::announcesTheTokenThatTheStepHolds));
  }

  private static void movesTheTokenAlongTheFlow() {
    RunDriver run = RunDriver.started(chain(task("a"), task("b")));

    run.apply(complete("a"));

    assertEquals(List.of("s:out", "a:out"), run.state().takenExits());
    assertEquals(List.of("b"), run.refs());
  }

  private static void opensTheTargetInTheSameAdvance() {
    RunDriver run = RunDriver.started(chain(task("a"), task("b")));

    run.apply(complete("a"));

    assertEquals(2, run.effects().size());
    assertInstanceOf(RunEffect.StepResolved.class, run.effects().get(0));
    assertEquals("b", run.effect(RunEffect.StepOpened.class).step());
  }

  private static void opensTheFirstActivityRightAtTheStart() {
    RunDriver run = RunDriver.started(chain(task("a")));

    assertEquals(2, run.effects().size());
    assertInstanceOf(RunEffect.ProcessStarted.class, run.effects().get(0));
    assertEquals("a", run.effect(RunEffect.StepOpened.class).step());
  }

  private static void reachesTheSameTargetWheneverItHappens() {
    RunDriver run = RunDriver.started(chain(task("a"), task("b")));
    Interpreter interpreter = new Interpreter(new ScriptedExpressions());

    InterpreterResult first = interpreter.apply(run.plan(), run.state(),
        complete("a"));
    InterpreterResult later = interpreter.apply(run.plan(), run.state(),
        complete("a"));

    assertEquals(first, later);
    InterpreterResult.Accepted accepted = assertInstanceOf(
        InterpreterResult.Accepted.class, later);
    assertEquals("b", accepted.state().tokens().get(0).ref());
  }

  private static void runsNothingBesidesTheModelBetweenTheSteps() {
    RunDriver run = RunDriver.started(
        chain(task("a"), node("m", NodeKind.MERGE), task("b")));

    run.apply(complete("a"));

    assertEquals(List.of("s:out", "a:out", "m:out"), run.state().takenExits());
    assertEquals(2, run.effects().size());
    assertEquals("b", run.effect(RunEffect.StepOpened.class).step());
  }

  private static void announcesTheTokenThatTheStepHolds() {
    RunDriver run = RunDriver.started(chain(task("a")));

    RunToken held = run.state().tokens().get(0);

    assertEquals("a", held.ref());
    assertEquals(held.id(), run.effect(RunEffect.StepOpened.class).token());
  }
}
