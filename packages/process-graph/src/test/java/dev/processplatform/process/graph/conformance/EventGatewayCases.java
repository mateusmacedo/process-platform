package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.cancelled;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.clock;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.order;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.racing;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.racingTwice;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.stop;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.CANCELLED;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunDriver.started;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunSignal;
import dev.processplatform.process.graph.domain.model.SignalGraphs;

/** A decisão por evento: o primeiro evento da configuração escolhe a saída. */
final class EventGatewayCases {

  private static final Map<String, Object> CARGO = Map.of("numero", 42.0);

  private EventGatewayCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("01:01-657",
            "Só uma alternativa é seguida, a do evento que ocorreu",
            EventGatewayCases::theEventThatOccursChoosesOneAlternative),
        new ConformanceCase("07:07-215",
            "A tarefa que perde a corrida é retirada sem concluir",
            EventGatewayCases::theTaskThatLosesTheRaceIsWithdrawn),
        new ConformanceCase("12:12-108",
            "A mensagem de quem decide fora do processo escolhe a saída",
            EventGatewayCases::theMessageOfTheOtherParticipantDecides),
        new ConformanceCase("12:12-109",
            "O nome da mensagem escolhe a saída, e não os dados dela",
            EventGatewayCases::theNameOfTheMessageDecides),
        new ConformanceCase("12:12-113",
            "O mesmo gateway decide conforme os blocos ligados a ele",
            EventGatewayCases::theTargetsDefineTheBehavior),
        new ConformanceCase("12:12-122",
            "O primeiro evento vence, e os outros caminhos deixam de valer",
            EventGatewayCases::theFirstEventInvalidatesTheOtherPaths),
        new ConformanceCase("12:12-136",
            "Cada ficha que chega passa direto e ativa uma só saída",
            EventGatewayCases::eachTokenPassesAndActivatesOneBranch),
        new ConformanceCase("12:12-137",
            "Nada é escolhido até o primeiro evento, que retira os demais",
            EventGatewayCases::theChoiceIsDeferredUntilTheFirstEvent),
        new ConformanceCase("12:12-141",
            "A espera em todas as saídas não gera nenhuma exceção",
            EventGatewayCases::theGatewayThrowsNoException),
        new ConformanceCase("12:12-142",
            "Escolha adiada (WCP-16) entre mensagem, sinal e prazo",
            EventGatewayCases::supportsTheDeferredChoice));
  }

  private static RunEvent received(String step, String message) {
    return new RunEvent.MessageReceived(step, null, message, CARGO);
  }

  private static RunEvent due(String step) {
    return new RunEvent.DeadlineReached(step, null, null);
  }

  private static RunSignal stopping() {
    return new RunSignal(SignalGraphs.STOP, Map.of("motivo", "prazo"));
  }

  private static List<String> withdrawnIn(RunDriver run) {
    return run.effect(RunEffect.EventRaceDecided.class).lost().stream()
        .map(RunEffect.LostWait::step).toList();
  }

  private static void theEventThatOccursChoosesOneAlternative() {
    RunDriver run = started(racing(order("o"), clock("clk")));

    run.apply(received("o", ORDER)).apply(complete("t-o"));

    run.assertFinishedWith("Concluído");
  }

  private static void theTaskThatLosesTheRaceIsWithdrawn() {
    RunDriver run = started(
        racing(receiving("r", "pedido"), receiving("c", "cancelado")));

    run.apply(received("c", CANCELLED));

    assertEquals(List.of("t-c"), run.refs());
    assertEquals(List.of("r"), withdrawnIn(run));
  }

  private static void theMessageOfTheOtherParticipantDecides() {
    RunDriver run = started(racing(order("o"), cancelled("c")));

    run.apply(received("o", ORDER));

    assertEquals(List.of("t-o"), run.refs());
  }

  private static void theNameOfTheMessageDecides() {
    RunDriver accepted = started(racing(order("yes"), cancelled("no")));
    RunDriver refused = started(racing(order("yes"), cancelled("no")));

    accepted.apply(received("yes", ORDER));
    refused.apply(received("no", CANCELLED));

    assertEquals(List.of("t-yes"), accepted.refs());
    assertEquals(List.of("t-no"), refused.refs());
  }

  private static void theTargetsDefineTheBehavior() {
    assertEquals(List.of("o", "clk"),
        started(racing(order("o"), clock("clk"))).refs());
    assertEquals(List.of("p", "r"),
        started(racing(stop("p"), receiving("r", "pedido"))).refs());
  }

  private static void theFirstEventInvalidatesTheOtherPaths() {
    RunDriver run = started(racing(clock("clk"), order("o"), stop("p")));

    run.apply(due("clk"));

    assertEquals(List.of("t-clk"), run.refs());
    assertEquals(RunRefusal.NOT_ACTIONABLE,
        run.refuse(received("o", ORDER)));
  }

  private static void eachTokenPassesAndActivatesOneBranch() {
    RunDriver run = started(racingTwice(clock("clk"), order("o")));

    run.apply(complete("a"));
    assertEquals(List.of("b", "clk", "o"),
        run.refs().stream().sorted().toList());

    run.apply(received("o", ORDER)).apply(complete("b")).apply(due("clk"));
    assertEquals(List.of("t-clk", "t-o"),
        run.refs().stream().sorted().toList());
  }

  private static void theChoiceIsDeferredUntilTheFirstEvent() {
    RunDriver run = started(racing(order("o"), stop("p")));
    assertEquals(List.of("o", "p"), run.refs());

    run.receive(stopping());

    assertEquals(List.of("t-p"), run.refs());
    assertEquals(List.of("o"), withdrawnIn(run));
  }

  private static void theGatewayThrowsNoException() {
    RunDriver run = started(racing(order("o"), clock("clk")));

    assertTrue(run.effects().stream().noneMatch(
        effect -> effect instanceof RunEffect.ExceptionRaised
            || effect instanceof RunEffect.ErrorThrown
            || effect instanceof RunEffect.NodeProblem));
  }

  private static void supportsTheDeferredChoice() {
    RunDriver byMessage = started(
        racing(order("o"), stop("p"), clock("clk")));
    RunDriver bySignal = started(racing(order("o"), stop("p"), clock("clk")));
    RunDriver byClock = started(racing(order("o"), stop("p"), clock("clk")));

    byMessage.apply(received("o", ORDER));
    bySignal.receive(stopping());
    byClock.apply(due("clk"));

    assertEquals(List.of("t-o"), byMessage.refs());
    assertEquals(List.of("t-p"), bySignal.refs());
    assertEquals(List.of("t-clk"), byClock.refs());
  }
}
