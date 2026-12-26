package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.orderOnly;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.RunDriver.startedAt;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.STOP;
import static dev.processplatform.process.graph.domain.model.StartGraphs.alternatives;
import static dev.processplatform.process.graph.domain.model.StartGraphs.by;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byMessage;
import static dev.processplatform.process.graph.domain.model.StartGraphs.bySignal;
import static dev.processplatform.process.graph.domain.model.StartGraphs.plain;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageArrival;
import dev.processplatform.process.graph.domain.model.MessageArrival.Destination;
import dev.processplatform.process.graph.domain.model.MessageCorrelation;
import dev.processplatform.process.graph.domain.model.ProcessStart;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunMessageWait;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;

/** O evento que chega de fora: o que ele inicia e o que já está em curso. */
final class StartOccurrenceCases {

  private StartOccurrenceCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("10:10-083",
            "O mesmo sinal inicia cada processo que tem um Início para ele",
            StartOccurrenceCases::aSignalStartsEveryProcessThatAwaitsIt),
        new ConformanceCase("10:10-303",
            "A mensagem de outra conversa inicia outra execução",
            StartOccurrenceCases::theMessageOfAnotherConversationStarts),
        new ConformanceCase("10:10-304",
            "A mensagem com a correlação da execução aberta vai para ela",
            StartOccurrenceCases::theMessageOfTheConversationIsDelivered));
  }

  private static void aSignalStartsEveryProcessThatAwaitsIt() {
    List<Graph> processes = List.of(alternatives(bySignal("a", "parada")),
        alternatives(plain("s"), bySignal("b", "parada")),
        alternatives(bySignal("c", "fechado")));
    List<String> started = new ArrayList<>();

    for (Graph process : processes) {
      for (ProcessStart start : ProcessStart.of(process)) {
        if (STOP.equals(start.eventName())) {
          started.addAll(
              startedAt(process, by(start.node(), Map.of())).refs());
        }
      }
    }

    assertEquals(List.of("t-a", "t-b"), started);
  }

  private static void theMessageOfAnotherConversationStarts() {
    RunDriver open = ordered(7);

    MessageArrival<RunDriver> arrival = arriving(8, open);

    assertEquals(Destination.STARTED, arrival.destination());
    assertEquals(List.of("r"), ordered(8).refs());
    assertEquals(List.of("r"), open.refs());
  }

  private static void theMessageOfTheConversationIsDelivered() {
    RunDriver seven = ordered(7);
    RunDriver eight = ordered(8);

    MessageArrival<RunDriver> arrival = arriving(8, seven, eight);

    assertEquals(Destination.DELIVERED, arrival.destination());
    assertEquals(List.of(eight), arrival.receivers());
  }

  /** O pedido inicia, e a execução espera a mensagem seguinte do pedido. */
  private static Graph process() {
    return graph(
        List.of(byMessage("sm", "pedido"), receiving("r", "pedido"),
            end("e")),
        List.of(link("sm", "r"), link("r", "e")))
        .withDeclarations(orderOnly());
  }

  private static RunDriver ordered(int number) {
    return startedAt(process(), by("sm", Map.of("numero", number)));
  }

  private static MessageArrival<RunDriver> arriving(int number,
      RunDriver... open) {
    boolean starts = ProcessStart.of(process()).stream()
        .anyMatch(start -> ORDER.equals(start.eventName()));
    return MessageArrival.of(
        MessageCorrelation.recipients(Map.of("numero", number),
            waitingIn(open), new ScriptedExpressions()),
        starts);
  }

  private static List<MessageCorrelation.Candidate<RunDriver>> waitingIn(
      RunDriver... open) {
    List<MessageCorrelation.Candidate<RunDriver>> waiting = new ArrayList<>();
    for (RunDriver run : open) {
      for (RunMessageWait wait : run.messageWaits()) {
        waiting.add(new MessageCorrelation.Candidate<>(run, wait.keys()));
      }
    }
    return waiting;
  }
}
