package dev.processplatform.run.core.domain.model;

import static dev.processplatform.process.graph.domain.model.StartGraphs.alternatives;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byCycle;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byMessage;
import static dev.processplatform.process.graph.domain.model.StartGraphs.bySignal;
import static dev.processplatform.process.graph.domain.model.StartGraphs.plain;
import static dev.processplatform.run.core.domain.model.StartSamples.ACTIVATED;
import static dev.processplatform.run.core.domain.model.StartSamples.BINDING;
import static dev.processplatform.run.core.domain.model.StartSamples.BOARD;
import static dev.processplatform.run.core.domain.model.StartSamples.PROCESS;
import static dev.processplatform.run.core.domain.model.StartSamples.PROCESS_NAME;
import static dev.processplatform.run.core.domain.model.StartSamples.WORKSPACE;
import static dev.processplatform.run.core.domain.model.StartSamples.binding;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.SignalGraphs;
import dev.processplatform.process.graph.domain.model.StartSchedule;

/** Os Inícios que um vínculo por evento inscreve e a contagem de cada um. */
class StartBindingTest {

  private static final StartSubscription HOURLY = StartSamples.byCycle("s-1",
      "R/PT1H");

  private static StartBinding activated(Graph graph,
      ScriptedExpressions expressions) {
    return StartBinding.activated(WORKSPACE, BOARD, BINDING, PROCESS,
        new StartableProcess(PROCESS_NAME, true, graph, Semantics.CURRENT),
        expressions, ACTIVATED);
  }

  private static LastStart last(String node, LastStart.Count count) {
    return new LastStart(BOARD, BINDING.key(), node, ACTIVATED,
        Optional.empty(), Optional.empty(), Optional.ofNullable(count));
  }

  @Test
  void subscribesEachStartWithATriggerAndLeavesThePlainOneOut() {
    StartBinding binding = activated(alternatives(plain("s-plain"),
        byCycle("s-time", "R/PT1H"), byMessage("s-message", "pedido"),
        bySignal("s-signal", "parada")), new ScriptedExpressions());

    assertEquals(PROCESS_NAME, binding.processName());
    assertEquals(
        List.of(
            new StartSubscription("s-time", "s-time",
                EventDefinition.Type.TIMER, "def-s-time", Optional.empty(),
                Optional.of(new StartClock(
                    new StartSchedule(null, "R/PT1H", null), ACTIVATED)),
                Optional.empty()),
            new StartSubscription("s-message", "s-message",
                EventDefinition.Type.MESSAGE, "def-s-message",
                Optional.of(MessageGraphs.ORDER), Optional.empty(),
                Optional.empty()),
            new StartSubscription("s-signal", "s-signal",
                EventDefinition.Type.SIGNAL, "def-s-signal",
                Optional.of(SignalGraphs.STOP), Optional.empty(),
                Optional.empty())),
        binding.starts());
    assertEquals(List.of("s-time"),
        binding.timers().stream().map(StartSubscription::node).toList());
  }

  @Test
  void theStartThatCannotBeCalculatedStaysSubscribedWithTheReason() {
    StartBinding binding = activated(alternatives(byCycle("s-1", "abertura")),
        new ScriptedExpressions().failing("abertura", "Não há abertura."));

    StartSubscription start = binding.starts().getFirst();
    assertEquals(Optional.of("Não há abertura."), start.problem());
    assertEquals(Optional.empty(), start.nextAfter(0));
    assertEquals(List.of(), binding.timers());
  }

  @Test
  void theStartWithoutTheNameOfTheEventStaysSubscribedWithTheReason() {
    StartBinding binding = activated(
        alternatives(byMessage("s-1", "inexistente")),
        new ScriptedExpressions());

    assertEquals(Optional.of(StartSubscription.WITHOUT_NAME),
        binding.starts().getFirst().problem());
    assertEquals(List.of(), binding.listeningTo(EventDefinition.Type.MESSAGE,
        MessageGraphs.ORDER));
  }

  @Test
  void onlyTheStartsOfThatTypeAndNameListen() {
    StartSubscription signal = StartSamples.bySignal("s-1", "pagamento");
    StartSubscription message = StartSamples.byMessage("s-2", "pagamento");
    StartBinding binding = binding(signal, message, HOURLY);

    assertEquals(List.of(signal),
        binding.listeningTo(EventDefinition.Type.SIGNAL, "pagamento"));
    assertEquals(List.of(message),
        binding.listeningTo(EventDefinition.Type.MESSAGE, "pagamento"));
    assertEquals(List.of(),
        binding.listeningTo(EventDefinition.Type.MESSAGE, "outra"));
  }

  @Test
  void theSameScheduleOfTheSameStartKeepsTheCountOfTheEarlierVersion() {
    StartSubscription counted = new StartSubscription("s-1", "Início s-1",
        EventDefinition.Type.TIMER, "def-s-1", Optional.empty(),
        Optional.of(new StartClock(new StartSchedule(null, "R/PT1H", null),
            ACTIVATED.minusSeconds(7200))),
        Optional.empty());
    StartSubscription other = StartSamples.byCycle("s-2", "R/PT1H");
    StartSubscription named = StartSamples.bySignal("s-3", "parada");

    StartBinding kept = binding(HOURLY, other, named)
        .keepingCountOf(binding(counted));

    assertEquals(List.of(counted, other, named), kept.starts());
  }

  @Test
  void theTimersThatLeftAreTheOnesWithoutAPlaceInTheNewVersion() {
    StartSubscription daily = StartSamples.byCycle("s-2", "R/P1D");

    assertEquals(List.of(daily),
        binding(HOURLY).timersGoneSince(binding(HOURLY, daily)));
  }

  @Test
  void theCountOfAnotherScheduleDoesNotCount() {
    StartBinding binding = binding(HOURLY);
    LastStart counted = last("s-1", new LastStart.Count(ACTIVATED, 4));
    LastStart earlier = last("s-1",
        new LastStart.Count(ACTIVATED.minusSeconds(1), 4));

    assertEquals(4, binding.occurrencesOf(HOURLY, List.of(counted)));
    assertEquals(0, binding.occurrencesOf(HOURLY, List.of(earlier)));
    assertEquals(0, binding.occurrencesOf(HOURLY,
        List.of(last("s-1", null), last("s-2", counted.count().get()))));
  }

  @Test
  void theLastOccurrenceIsTheOneOfTheSameBoardBindingAndStart() {
    LastStart mine = last("s-1", null);
    LastStart otherBoard = new LastStart(new BoardId("b-2"), BINDING.key(),
        "s-1", ACTIVATED, Optional.empty(), Optional.empty(),
        Optional.empty());
    LastStart otherBinding = new LastStart(BOARD, "k-other", "s-1", ACTIVATED,
        Optional.empty(), Optional.empty(), Optional.empty());

    assertEquals(Optional.of(mine), binding(HOURLY).lastOf(HOURLY,
        List.of(otherBoard, otherBinding, last("s-2", null), mine)));
  }

  @Test
  void theTimerIsFoundByTheNodeAndTheClock() {
    StartBinding binding = binding(HOURLY);
    StartClock clock = HOURLY.clock().orElseThrow();
    StartClock other = new StartClock(clock.schedule(),
        ACTIVATED.plusSeconds(1));

    assertEquals(Optional.of(HOURLY), binding.timer("s-1", clock));
    assertEquals(Optional.empty(), binding.timer("s-2", clock));
    assertEquals(Optional.empty(), binding.timer("s-1", other));
  }

  @Test
  void theTitleHasTheNamesAndFitsInTheCard() {
    StartSubscription unnamed = new StartSubscription("s-1", " ",
        EventDefinition.Type.SIGNAL, "def-s-1", Optional.of("parada"),
        Optional.empty(), Optional.empty());
    StartSubscription longNamed = new StartSubscription("s-1", "n".repeat(300),
        EventDefinition.Type.SIGNAL, "def-s-1", Optional.of("parada"),
        Optional.empty(), Optional.empty());

    assertEquals("Compras: Início s-1", binding(HOURLY).titleOf(HOURLY));
    assertEquals("Compras", binding(unnamed).titleOf(unnamed));
    assertEquals(StartBinding.LONGEST_TITLE,
        binding(longNamed).titleOf(longNamed).length());
  }
}
