package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.CANCELLED;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.catching;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;

final class MessageCases {

  private static final Map<String, Object> CARGO = Map.of("numero", 7,
      "cliente", "Ana", "sobra", "fora da estrutura");

  private MessageCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("03:03-062",
            "A mensagem enviada só leva os campos do ItemDefinition dela",
            MessageCases::sendsOnlyTheFieldsOfTheStructure),
        new ConformanceCase("03:03-062",
            "A mensagem recebida só entrega os campos do ItemDefinition dela",
            MessageCases::receivesOnlyTheFieldsOfTheStructure),
        new ConformanceCase("07:07-115",
            "Sem Data Output, a carga não sai da tarefa de recebimento",
            MessageCases::keepsThePayloadInTheTaskWithoutADataOutput),
        new ConformanceCase("10:10-008",
            "A mensagem que o processo envia não volta às esperas dele",
            MessageCases::doesNotReceiveWhatItSends),
        new ConformanceCase("10:10-008",
            "A mensagem de fora só alcança a ativação a que é endereçada",
            MessageCases::reachesOnlyTheAddressedActivation),
        new ConformanceCase("10:10-202",
            "A mensagem esperada faz o processo continuar",
            MessageCases::goesOnWithTheAwaitedMessage),
        new ConformanceCase("10:10-202",
            "Outra mensagem não faz o processo continuar",
            MessageCases::staysWithAnotherMessage),
        new ConformanceCase("10:10-202",
            "Presa à atividade, a mensagem muda o fluxo para a exceção",
            MessageCases::changesTheFlowToTheException));
  }

  private static RunEvent received(String step, String message) {
    return new RunEvent.MessageReceived(step, null, message, CARGO);
  }

  private static void sendsOnlyTheFieldsOfTheStructure() {
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("'7'", 7).returning("'x'", "x");

    RunDriver run = RunDriver.started(
        sequence(sending("m", "pedido", "numero", "'7'", "sobra", "'x'")),
        expressions);

    RunEffect.MessageSent sent = run.effect(RunEffect.MessageSent.class);
    assertEquals(ORDER, sent.messageName());
    assertEquals(Map.of("numero", 7.0), sent.values());
  }

  private static void receivesOnlyTheFieldsOfTheStructure() {
    RunDriver run = RunDriver.started(
        sequence(receiving("r", "pedido", "pedido"), task("next")));

    run.apply(received("r", ORDER));

    assertEquals(Map.of("pedido.numero", 7.0, "pedido.cliente", "Ana"),
        run.values("r"));
  }

  private static void keepsThePayloadInTheTaskWithoutADataOutput() {
    RunDriver run = RunDriver
        .started(sequence(receiving("r", "pedido"), task("next")));

    run.apply(received("r", ORDER));

    assertEquals(List.of("next"), run.refs());
    assertEquals(Map.of(), run.state().data());
  }

  private static void doesNotReceiveWhatItSends() {
    RunDriver run = RunDriver
        .started(parallel(List.of(sending("m", "cancelado"), task("n1")),
            List.of(receiving("r", "cancelado"), task("n2"))));

    assertEquals(CANCELLED,
        run.effect(RunEffect.MessageSent.class).messageName());
    assertEquals(Set.of("n1", "r"), Set.copyOf(run.refs()));
  }

  private static void reachesOnlyTheAddressedActivation() {
    RunDriver run = RunDriver
        .started(parallel(List.of(receiving("r1", "pedido"), task("n1")),
            List.of(waiting("r2", "pedido"), task("n2"))));

    run.apply(received("r2", ORDER));

    assertEquals(Set.of("r1", "n2"), Set.copyOf(run.refs()));
  }

  private static void goesOnWithTheAwaitedMessage() {
    RunDriver run = RunDriver
        .started(sequence(waiting("w", "pedido"), task("next")));
    assertEquals(List.of("w"), run.refs());

    run.apply(received("w", ORDER));

    assertEquals(List.of("next"), run.refs());
  }

  private static void staysWithAnotherMessage() {
    RunDriver run = RunDriver
        .started(sequence(waiting("w", "pedido"), task("next")));

    assertEquals(RunRefusal.MESSAGE_NOT_AWAITED,
        run.refuse(received("w", CANCELLED)));
    assertEquals(List.of("w"), run.refs());
  }

  private static void changesTheFlowToTheException() {
    RunDriver run = RunDriver
        .started(guarded(task("t"), catching("b", "t", "cancelado")));

    run.apply(received("t", CANCELLED));

    assertEquals(List.of("r-b"), run.refs());
    assertFalse(run.effects().stream()
        .anyMatch(RunEffect.ErrorThrown.class::isInstance));
  }
}
