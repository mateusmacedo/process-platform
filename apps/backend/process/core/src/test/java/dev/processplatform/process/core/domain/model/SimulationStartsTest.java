package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.GATEWAY;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.clock;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.order;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.racing;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.StartGraphs.alternatives;
import static dev.processplatform.process.graph.domain.model.StartGraphs.at;
import static dev.processplatform.process.graph.domain.model.StartGraphs.by;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byCycle;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byMessage;
import static dev.processplatform.process.graph.domain.model.StartGraphs.plain;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StartPoint;

/**
 * A simulação de quem escolhe o Início, manda o evento que inicia e decide qual
 * evento da decisão chega primeiro.
 */
class SimulationStartsTest {

  private static final Map<String, Object> ORDER_DATA = Map.of("numero", 42.0,
      "cliente", "Ana");

  private static SimulationResult run(Graph drawing, StartPoint start,
      RunEvent... answers) {
    return new Simulation(new ScriptedExpressions().returning("150.0", 150.0))
        .run(drawing, start, Map.of(), List.of(answers),
            PublishedGraphs.none(), Semantics.CURRENT, null);
  }

  private static List<String> openSteps(SimulationResult result) {
    return result.open().stream().map(RunOpenStep::step).toList();
  }

  private static <T extends RunEffect> T effect(SimulationResult result,
      Class<T> type) {
    return result.trail().stream().filter(type::isInstance).map(type::cast)
        .findFirst().orElseThrow();
  }

  @Test
  void simulatesFromTheChosenStart() {
    SimulationResult result = run(alternatives(plain("s1"), plain("s2")),
        at("s2"), complete("t-s2"));

    assertTrue(result.finished());
    assertEquals(new RunEffect.ProcessStarted("s2", "s2", null, null),
        result.trail().getFirst());
  }

  @Test
  void simulatesTheEventThatStartsTheProcessWithItsData() {
    SimulationResult result = run(alternatives(byMessage("sm", "pedido")),
        by("sm", ORDER_DATA));

    assertEquals(List.of("t-sm"), openSteps(result));
    assertEquals(
        new RunEffect.ProcessStarted("sm", "sm", EventDefinition.Type.MESSAGE,
            MessageGraphs.ORDER),
        effect(result, RunEffect.ProcessStarted.class));
  }

  @Test
  void simulatesTheTimeThatStartsTheProcess() {
    SimulationResult result = run(alternatives(byCycle("st", "R/P1D")),
        by("st", Map.of()));

    assertEquals(List.of("t-st"), openSteps(result));
  }

  static Stream<Arguments> startsThatDoNotServe() {
    Graph drawing = alternatives(plain("s1"), plain("s2"),
        byMessage("sm", "pedido"));
    return Stream.of(
        Arguments.of(drawing, StartPoint.unchosen(), "start-not-chosen"),
        Arguments.of(drawing, at("nada"), "unknown-start"),
        Arguments.of(drawing, at("sm"), "start-by-event"),
        Arguments.of(drawing, new StartPoint.Triggered("sm", "nada", null),
            "unknown-start-event"),
        Arguments.of(alternatives(byMessage("sm", "pedido")),
            StartPoint.unchosen(), "start-by-event"));
  }

  @ParameterizedTest
  @MethodSource("startsThatDoNotServe")
  void saysWhyTheSimulationDidNotStart(Graph drawing, StartPoint start,
      String code) {
    SimulationResult result = run(drawing, start);

    assertEquals(SimulationResult.Status.NOT_STARTED, result.status());
    assertEquals(List.of(code),
        result.issues().stream().map(SimulationResult.Issue::code).toList());
  }

  @Test
  void theGatewayWaitsForEachOfItsEvents() {
    SimulationResult result = run(racing(clock("clk"), order("o")), at("s"));

    assertEquals(List.of("clk", "o"), openSteps(result));
  }

  @Test
  void theAnsweredEventDecidesTheRace() {
    SimulationResult result = run(racing(clock("clk"), order("o")), at("s"),
        new RunEvent.MessageReceived("o", null, MessageGraphs.ORDER,
            ORDER_DATA));

    RunEffect.EventRaceDecided decided = effect(result,
        RunEffect.EventRaceDecided.class);
    assertEquals(GATEWAY, decided.step());
    assertEquals("o", decided.winner());
    assertEquals(List.of("clk"),
        decided.lost().stream().map(RunEffect.LostWait::step).toList());
    assertEquals(List.of("t-o"), openSteps(result));
  }

  @Test
  void theDeadlineMayAlsoComeFirst() {
    SimulationResult result = run(racing(clock("clk"), order("o")), at("s"),
        new RunEvent.DeadlineReached("clk", null, null));

    assertEquals("clk",
        effect(result, RunEffect.EventRaceDecided.class).winner());
    assertEquals(List.of("t-clk"), openSteps(result));
  }

  @Test
  void theEventThatArrivesAfterTheDecisionIsRefused() {
    SimulationResult result = run(racing(clock("clk"), order("o")), at("s"),
        new RunEvent.DeadlineReached("clk", null, null),
        new RunEvent.MessageReceived("o", null, MessageGraphs.ORDER,
            ORDER_DATA));

    assertEquals(1, result.applied());
    assertEquals(List.of("not-actionable"),
        result.issues().stream().map(SimulationResult.Issue::code).toList());
  }

  @Test
  void theCalledSubprocessShowsTheInputsThatWereCalculated() {
    Node call = subprocess("pay", around(task("t")))
        .with(NodeField.CALLED, new CalledProcess("p-pay", "Pagamento", 3))
        .with(NodeField.DATA_INPUTS,
            List.of(new DataMapping("i1", "valor", "150.0")));

    SimulationResult result = run(around(call), StartPoint.unchosen());

    assertEquals(Map.of("valor", 150.0),
        effect(result, RunEffect.SubprocessEntered.class).inputs());
  }
}
