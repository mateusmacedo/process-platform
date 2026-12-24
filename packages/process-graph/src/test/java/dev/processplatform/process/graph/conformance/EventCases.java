package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.conformance.ConformanceFixtures.branched;
import static dev.processplatform.process.graph.conformance.ConformanceFixtures.chain;
import static dev.processplatform.process.graph.conformance.ConformanceFixtures.waitingForAMessage;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.raise;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.RunGraphs.split;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunStep;

final class EventCases {

  private EventCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("01:01-672",
            "O temporizador segura a ficha até o atraso vencer",
            EventCases::holdsTheTokenUntilTheDelayExpires),
        new ConformanceCase("10:10-143",
            "O Fim consome a ficha de cada caminho assim que ela chega",
            EventCases::consumesEachTokenAsItArrives),
        new ConformanceCase("10:10-144",
            "O processo só conclui depois de consumidas todas as fichas",
            EventCases::concludesOnlyAfterEveryTokenIsConsumed),
        new ConformanceCase("10:10-176",
            "Cada caminho tem o próprio Fim e o processo espera por todos",
            EventCases::waitsForTheTokenOfEveryEnd),
        new ConformanceCase("10:10-195",
            "A ficha fica no evento de captura até o gatilho e então segue",
            EventCases::holdsTheTokenAtTheEventUntilTheTrigger),
        new ConformanceCase("10:10-320",
            "A espera começa na chegada e o gatilho é consumido uma vez",
            EventCases::consumesTheTriggerOnceAfterArrival),
        new ConformanceCase("10:10-324",
            "A exceção acionada segue o fluxo que sai do evento de borda",
            EventCases::followsTheFlowOfTheBoundaryEvent));
  }

  private static void holdsTheTokenUntilTheDelayExpires() {
    Node timer = node("w", NodeKind.TIMER).with(NodeField.DURATION, hours(2));
    RunDriver run = RunDriver.started(chain(timer, task("after")));
    assertEquals(List.of("w"), run.refs());
    assertEquals(RunStep.Waiting.TIME,
        run.effect(RunEffect.StepOpened.class).waiting());

    run.apply(new RunEvent.DeadlineReached("w", null, null));

    assertEquals(List.of("after"), run.refs());
  }

  private static void consumesEachTokenAsItArrives() {
    RunDriver run = RunDriver.started(sharedEnd());

    run.apply(complete("ta"));

    assertEquals("e", run.effect(RunEffect.PathEnded.class).step());
    assertEquals(List.of("tb"), run.refs());
  }

  private static void concludesOnlyAfterEveryTokenIsConsumed() {
    RunDriver run = RunDriver.started(sharedEnd());

    run.apply(complete("ta"));
    assertEquals(RunState.Status.RUNNING, run.state().status());
    assertFalse(run.effects().stream()
        .anyMatch(RunEffect.ProcessFinished.class::isInstance));

    run.apply(complete("tb"));
    assertEquals(RunState.Status.COMPLETED, run.state().status());
    assertEquals(RunStep.Outcome.COMPLETED,
        run.effect(RunEffect.ProcessFinished.class).outcome());
  }

  private static void waitsForTheTokenOfEveryEnd() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), split("p", "a", "b"), task("ta"),
            task("tb"), end("ea"), end("eb")),
        List.of(link("s", "p"), link("p", "a", "ta"), link("p", "b", "tb"),
            link("ta", "ea"), link("tb", "eb")));
    RunDriver run = RunDriver.started(drawing);

    run.apply(complete("tb"));
    assertEquals(RunState.Status.RUNNING, run.state().status());

    run.apply(complete("ta"));
    run.assertFinishedWith("Concluído");
  }

  private static void holdsTheTokenAtTheEventUntilTheTrigger() {
    RunDriver run = RunDriver.started(waitingForAMessage())
        .apply(complete("a"));
    assertEquals(List.of("w"), run.refs());

    run.apply(new RunEvent.MessageReceived("w", null));

    assertEquals(List.of("after"), run.refs());
  }

  private static void consumesTheTriggerOnceAfterArrival() {
    RunDriver run = RunDriver.started(waitingForAMessage());
    RunEvent trigger = new RunEvent.MessageReceived("w", null);
    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(trigger));

    run.apply(complete("a")).apply(trigger);

    assertEquals(RunRefusal.NOT_ACTIONABLE, run.refuse(trigger));
  }

  private static void followsTheFlowOfTheBoundaryEvent() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), task("t"), exception("x", "t"),
            task("late"), end("e")),
        List.of(link("s", "t"), link("t", "e"), link("x", "late"),
            link("late", "e")));
    RunDriver run = RunDriver.started(drawing);

    run.apply(raise("t", "x"));

    assertEquals(List.of("late"), run.refs());
    assertEquals(List.of("s:out", "t:x"), run.state().takenExits());
  }

  private static Graph sharedEnd() {
    return branched(split("p", "a", "b"), "a", "b");
  }
}
