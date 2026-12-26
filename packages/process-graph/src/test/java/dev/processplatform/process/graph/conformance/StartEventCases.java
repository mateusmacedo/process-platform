package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.startedAt;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.StartGraphs.alternatives;
import static dev.processplatform.process.graph.domain.model.StartGraphs.at;
import static dev.processplatform.process.graph.domain.model.StartGraphs.by;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byCycle;
import static dev.processplatform.process.graph.domain.model.StartGraphs.byMessage;
import static dev.processplatform.process.graph.domain.model.StartGraphs.bySignal;
import static dev.processplatform.process.graph.domain.model.StartGraphs.converging;
import static dev.processplatform.process.graph.domain.model.StartGraphs.fanning;
import static dev.processplatform.process.graph.domain.model.StartGraphs.plain;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;

/** O começo do processo: os Inícios alternativos e o que cada um dispara. */
final class StartEventCases {

  private static final Map<String, Object> ORDER = Map.of("numero", 42.0);

  private StartEventCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("10:10-067",
            "O gatilho gera uma ficha por fluxo que sai do Início",
            StartEventCases::theTriggerGivesATokenToEachFlow),
        new ConformanceCase("10:10-310",
            "A execução de um Início termina sem esperar o outro",
            StartEventCases::oneStartDoesNotWaitForTheOther),
        new ConformanceCase("10:10-312",
            "O Início que ocorre põe a ficha só nas saídas dele",
            StartEventCases::theStartOnlyFeedsItsOwnFlows),
        new ConformanceCase("10:10-316",
            "Cada disparo do Início único inicia outra execução",
            StartEventCases::eachOccurrenceStartsAnotherRun),
        new ConformanceCase("11:11-086",
            "O Início por tempo, único, segue os fluxos dele a cada disparo",
            StartEventCases::aSingleTimerStartFollowsItsFlows),
        new ConformanceCase("11:11-087",
            "Um processo começa sem gatilho, por mensagem, por sinal ou por "
                + "tempo",
            StartEventCases::aProcessStartsInSeveralWays),
        new ConformanceCase("11:11-088",
            "Cada execução passa por um só dos Inícios alternativos",
            StartEventCases::eachRunTakesExactlyOneStart),
        new ConformanceCase("11:11-089",
            "Dois Inícios que levam à mesma atividade a ativam uma vez por "
                + "execução",
            StartEventCases::twoStartsActivateTheSameActivity));
  }

  private static EventDefinition.Type triggerOf(RunDriver run) {
    return run.effect(RunEffect.ProcessStarted.class).trigger();
  }

  private static void theTriggerGivesATokenToEachFlow() {
    RunDriver run = startedAt(fanning(byMessage("sm", "pedido"), "a", "b"),
        by("sm", ORDER));

    assertEquals(List.of("a", "b"), run.refs());
  }

  private static void oneStartDoesNotWaitForTheOther() {
    RunDriver run = startedAt(
        alternatives(plain("s"), byMessage("sm", "pedido")), at("s"));

    run.apply(complete("t-s"));

    run.assertFinishedWith("Concluído");
  }

  private static void theStartOnlyFeedsItsOwnFlows() {
    Graph process = alternatives(plain("a"), plain("b"));

    assertEquals(List.of("t-a"), startedAt(process, at("a")).refs());
    assertEquals(List.of("t-b"), startedAt(process, at("b")).refs());
  }

  private static void eachOccurrenceStartsAnotherRun() {
    Graph process = alternatives(
        capturing(byMessage("sm", "pedido"), "pedido"));

    RunDriver first = startedAt(process, by("sm", Map.of("numero", 1.0)));
    RunDriver second = startedAt(process, by("sm", Map.of("numero", 2.0)));
    first.apply(complete("t-sm"));

    first.assertFinishedWith("Concluído");
    assertEquals(List.of("t-sm"), second.refs());
    assertEquals(Map.of("pedido.numero", 2.0), second.values("sm"));
  }

  private static void aSingleTimerStartFollowsItsFlows() {
    Graph process = graph(
        List.of(byCycle("st", "R/PT1H"), task("t"), end("e")),
        List.of(link("st", "t"), link("t", "e")));

    for (int occurrence = 1; occurrence <= 2; occurrence++) {
      RunDriver run = startedAt(process, by("st", Map.of()));

      assertEquals(EventDefinition.Type.TIMER, triggerOf(run));
      assertEquals(List.of("t"), run.refs());
    }
  }

  private static void aProcessStartsInSeveralWays() {
    Graph process = alternatives(plain("s"), byMessage("sm", "pedido"),
        bySignal("ss", "parada"), byCycle("st", "R/PT1H"));

    assertEquals(List.of("t-s"), RunDriver.started(process).refs());
    assertEquals(EventDefinition.Type.MESSAGE,
        triggerOf(startedAt(process, by("sm", ORDER))));
    assertEquals(EventDefinition.Type.SIGNAL, triggerOf(
        startedAt(process, by("ss", Map.of("motivo", "prazo")))));
    assertEquals(EventDefinition.Type.TIMER,
        triggerOf(startedAt(process, by("st", Map.of()))));
  }

  private static void eachRunTakesExactlyOneStart() {
    Graph process = alternatives(byMessage("sm", "pedido"),
        bySignal("ss", "parada"));

    RunDriver ordered = startedAt(process, by("sm", ORDER));
    RunDriver stopped = startedAt(process,
        by("ss", Map.of("motivo", "prazo")));

    assertEquals(List.of("t-sm"), ordered.refs());
    assertEquals(List.of("t-ss"), stopped.refs());
  }

  private static void twoStartsActivateTheSameActivity() {
    Graph process = converging(byMessage("sm", "pedido"),
        bySignal("ss", "parada"));

    assertEquals(List.of("t"), startedAt(process, by("sm", ORDER)).refs());
    assertEquals(List.of("t"), startedAt(process,
        by("ss", Map.of("motivo", "prazo"))).refs());
  }
}
