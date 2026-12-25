package dev.processplatform.process.graph.conformance;

import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.PAID;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.choose;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.key;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.order;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.ordering;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.payment;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.property;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.received;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.throwing;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.CorrelationResult;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Choice;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RetrievalExpression;
import dev.processplatform.process.graph.domain.model.RunDriver;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunSignal;
import dev.processplatform.process.graph.domain.model.ScriptedExpressions;
import dev.processplatform.process.graph.domain.model.SignalGraphs;

/** A correlação por chave (BPMN 2.0, 8.3.2 e 13.2.3). */
final class CorrelationCases {

  private static final String NUMBER_ID = "prop-numero";

  private CorrelationCases() {
  }

  static List<ConformanceCase> all() {
    return List.of(
        new ConformanceCase("02:02-073",
            "Entre execuções em paralelo, a mensagem acha a do pedido dela",
            CorrelationCases::findsTheRunAmongManyInParallel),
        new ConformanceCase("02:02-075",
            "O número do pedido identifica a execução, sem dado técnico",
            CorrelationCases::identifiesTheRunByABusinessValue),
        new ConformanceCase("02:02-076",
            "A mensagem chega à tarefa de recebimento da instância certa",
            CorrelationCases::routesToTheReceiveTaskOfTheInstance),
        new ConformanceCase("02:02-077",
            "Os eventos de mensagem correlacionam como as tarefas",
            CorrelationCases::correlatesTheEventsLikeTheTasks),
        new ConformanceCase("02:02-078",
            "O casamento muda com o andamento da execução",
            CorrelationCases::decidesWhileTheRunGoesOn),
        new ConformanceCase("02:02-080",
            "A tarefa se liga às chaves pela mensagem que ela refere",
            CorrelationCases::bindsTheTaskToTheKeysOfItsMessage),
        new ConformanceCase("02:02-082",
            "Mensagens diferentes casam por uma chave comum",
            CorrelationCases::correlatesDifferentMessagesByACommonKey),
        new ConformanceCase("02:02-085",
            "A primeira mensagem inicializa todas as chaves que leva",
            CorrelationCases::initializesEveryKeyOfTheFirstMessage),
        new ConformanceCase("02:02-088",
            "A mensagem seguinte associa a chave que faltava",
            CorrelationCases::associatesAKeyDerivedLater),
        new ConformanceCase("02:02-102",
            "A chave composta só casa com todos os campos iguais",
            CorrelationCases::comparesTheWholeCompositeKey),
        new ConformanceCase("02:02-103",
            "O valor que saiu numa mensagem reconhece a que volta",
            CorrelationCases::recognizesTheValueItSent),
        new ConformanceCase("02:02-104",
            "A mensagem com outro valor não é associada à conversa",
            CorrelationCases::refusesTheMessageOfAnotherConversation),
        new ConformanceCase("02:02-105",
            "A primeira tarefa de envio preenche a chave",
            CorrelationCases::fillsTheKeyWithTheFirstSend),
        new ConformanceCase("02:02-105",
            "A primeira tarefa de recebimento preenche a chave",
            CorrelationCases::fillsTheKeyWithTheFirstReceive),
        new ConformanceCase("02:02-106",
            "As mensagens seguintes são conferidas com a chave preenchida",
            CorrelationCases::checksTheNextMessagesAgainstTheKey),
        new ConformanceCase("02:02-107",
            "O valor derivado por mensagem não iniciadora fica na instância",
            CorrelationCases::keepsWhatALaterMessageDerives),
        new ConformanceCase("02:02-129",
            "Sem vínculo com dados, a chave é livre até a primeira mensagem",
            CorrelationCases::staysOpenUntilTheFirstMessage),
        new ConformanceCase("05:05-005",
            "O par nome-valor da chave roteia a mensagem para a instância",
            CorrelationCases::routesByTheNameValuePair),
        new ConformanceCase("05:05-077",
            "A mensagem de um processo chega à instância certa de outro",
            CorrelationCases::routesBetweenTwoProcesses),
        new ConformanceCase("05:05-081",
            "Só os campos de correlação contam no casamento",
            CorrelationCases::ignoresTheOtherFields),
        new ConformanceCase("07:07-236",
            "Com a mesma chave em duas esperas, ninguém recebe a mensagem",
            CorrelationCases::neverReachesMoreThanOneInstance),
        new ConformanceCase("08:08-196",
            "A chave preenchida que casa vence a que está livre",
            CorrelationCases::prefersTheFilledKey),
        new ConformanceCase("10:10-006",
            "A mensagem vai a uma captura, e o sinal, a todas",
            CorrelationCases::forwardsAMessageToOneAndASignalToAll),
        new ConformanceCase("10:10-321",
            "O evento de captura casa como a tarefa de recebimento",
            CorrelationCases::matchesTheCatchEventLikeTheReceiveTask));
  }

  private static Map<String, Object> paid(int code) {
    return Map.of("codigo", code);
  }

  private static List<RunKeyCriterion.Binding> bindings(RunDriver run) {
    return run.messageWaits().getFirst().keys().stream()
        .map(RunKeyCriterion::binding).toList();
  }

  private static Map<String, Object> onlyKeyOf(RunDriver run) {
    assertEquals(1, run.state().keys().size());
    return run.state().keys().getFirst().values();
  }

  private static void findsTheRunAmongManyInParallel() {
    RunDriver first = ordering(1);
    RunDriver second = ordering(2);
    RunDriver third = ordering(3);

    Choice<RunDriver> choice = choose(PAID, paid(2), first, second, third);

    assertEquals(CorrelationResult.MATCHED, choice.result());
    assertSame(second, choice.chosen().orElseThrow());
  }

  private static void identifiesTheRunByABusinessValue() {
    RunDriver run = ordering(7);

    assertEquals(Optional.of(run), choose(PAID, paid(7), run).chosen());
    assertEquals(Optional.empty(), choose(PAID, paid(8), run).chosen());
  }

  private static void routesToTheReceiveTaskOfTheInstance() {
    RunDriver mine = ordering(1);
    RunDriver other = ordering(2);

    RunDriver chosen = choose(PAID, paid(1), other, mine).chosen()
        .orElseThrow();
    chosen.apply(payment("r", 1));

    mine.assertFinishedWith("Concluído");
    assertEquals(List.of("r"), other.refs());
  }

  private static void correlatesTheEventsLikeTheTasks() {
    Node thrown = throwing("x", NodeKind.THROW_EVENT, "pedido").with(
        NodeField.EVENT_INPUTS, List.of(new EventInput("def-x",
            List.of(new DataMapping("i", "numero", "n")))));
    RunDriver run = RunDriver.started(
        sequence(thrown, waiting("w", "pago"), task("next")),
        new ScriptedExpressions().returning("n", 7));

    assertEquals(Map.of(NUMBER_ID, 7.0), onlyKeyOf(run));
    assertEquals(CorrelationResult.UNMATCHED,
        choose(PAID, paid(8), run).result());

    run.apply(payment("w", 7));

    assertEquals(List.of("next"), run.refs());
  }

  private static void decidesWhileTheRunGoesOn() {
    RunDriver run = RunDriver.started(
        sequence(receiving("a", "pedido"), receiving("r", "pago")));
    assertEquals(CorrelationResult.WILDCARD,
        choose(ORDER, Map.of("numero", 1), run).result());

    run.apply(order("a", 1));

    assertEquals(CorrelationResult.MATCHED,
        choose(PAID, paid(1), run).result());
    assertEquals(CorrelationResult.UNMATCHED,
        choose(PAID, paid(2), run).result());
  }

  private static void bindsTheTaskToTheKeysOfItsMessage() {
    RunDriver withKey = RunDriver.started(sequence(receiving("r", "pago")));
    RunDriver without = RunDriver
        .started(sequence(receiving("r", "cancelado")));

    assertEquals(List.of(CorrelationGraphs.ORDER_KEY),
        withKey.messageWaits().getFirst().keys().stream()
            .map(criterion -> criterion.key().name()).toList());
    assertEquals(List.of(), without.messageWaits().getFirst().keys());
  }

  private static void correlatesDifferentMessagesByACommonKey() {
    RunDriver run = RunDriver.started(
        sequence(receiving("a", "pedido"), receiving("r", "pago")));

    run.apply(order("a", 7));
    run.apply(payment("r", 7));

    run.assertFinishedWith("Concluído");
  }

  private static void initializesEveryKeyOfTheFirstMessage() {
    RunDriver run = RunDriver.started(
        sequence(receiving("r", "pago"), task("next"))
            .withDeclarations(CorrelationGraphs.declarations()));

    run.apply(received("r", PAID, Map.of("codigo", 7, "loja", "centro")));

    assertEquals(List.of("key-pedido", "key-loja"),
        run.state().keys().stream().map(RunKeyValue::key).toList());
    assertEquals(Map.of("prop-loja", "centro"),
        run.state().keys().getLast().values());
  }

  private static void associatesAKeyDerivedLater() {
    RunDriver run = RunDriver.started(
        sequence(receiving("a", "pedido"), receiving("r", "pago"),
            task("next"))
            .withDeclarations(CorrelationGraphs.declarations()));

    run.apply(order("a", 7));
    assertEquals(List.of("key-pedido"),
        run.state().keys().stream().map(RunKeyValue::key).toList());
    run.apply(received("r", PAID, Map.of("codigo", 7, "loja", "centro")));

    assertEquals(List.of("key-pedido", "key-loja"),
        run.state().keys().stream().map(RunKeyValue::key).toList());
  }

  private static void comparesTheWholeCompositeKey() {
    Declarations composite = CorrelationGraphs.declaring(
        List.of(
            property("p1", "Código", "number",
                RetrievalExpression.of("pago", "mensagem.codigo")),
            property("p2", "Loja", "text",
                RetrievalExpression.of("pago", "mensagem.loja"))),
        key("k", "Código e loja", "p1", "p2"));
    RunDriver run = RunDriver.started(
        sequence(receiving("a", "pago"), receiving("r", "pago"))
            .withDeclarations(composite));
    run.apply(received("a", PAID, Map.of("codigo", 7, "loja", "centro")));

    assertEquals(CorrelationResult.MATCHED, choose(PAID,
        Map.of("codigo", 7, "loja", "centro"), run).result());
    assertEquals(CorrelationResult.UNMATCHED, choose(PAID,
        Map.of("codigo", 7, "loja", "norte"), run).result());
  }

  private static void recognizesTheValueItSent() {
    RunDriver run = ordering(7);

    assertEquals(Map.of(NUMBER_ID, 7.0), onlyKeyOf(run));
    run.apply(payment("r", 7));

    run.assertFinishedWith("Concluído");
  }

  private static void refusesTheMessageOfAnotherConversation() {
    RunDriver run = ordering(7);

    assertEquals(RunRefusal.CORRELATION_MISMATCH,
        run.refuse(payment("r", 8)).code());
    assertEquals(List.of("r"), run.refs());
  }

  private static void fillsTheKeyWithTheFirstSend() {
    assertEquals(Map.of(NUMBER_ID, 7.0), onlyKeyOf(ordering(7)));
  }

  private static void fillsTheKeyWithTheFirstReceive() {
    RunDriver run = RunDriver
        .started(sequence(receiving("r", "pedido"), task("next")));
    assertEquals(List.of(), run.state().keys());

    run.apply(order("r", 7));

    assertEquals(Map.of(NUMBER_ID, 7.0), onlyKeyOf(run));
  }

  private static void checksTheNextMessagesAgainstTheKey() {
    RunDriver run = RunDriver.started(sequence(receiving("a", "pedido"),
        receiving("b", "pago"), receiving("c", "pago")));
    run.apply(order("a", 7));

    assertEquals(RunRefusal.CORRELATION_MISMATCH,
        run.refuse(payment("b", 8)).code());
    run.apply(payment("b", 7));
    assertEquals(RunRefusal.CORRELATION_MISMATCH,
        run.refuse(payment("c", 8)).code());
    run.apply(payment("c", 7));

    run.assertFinishedWith("Concluído");
  }

  private static void keepsWhatALaterMessageDerives() {
    RunDriver run = RunDriver.started(
        sequence(receiving("a", "cancelado"), receiving("b", "pedido"),
            receiving("c", "pago")));
    run.apply(received("a", "pedido.cancelado", Map.of()));
    assertEquals(List.of(), run.state().keys());

    run.apply(order("b", 7));

    assertEquals(Map.of(NUMBER_ID, 7.0), onlyKeyOf(run));
    assertEquals(CorrelationResult.UNMATCHED,
        choose(PAID, paid(8), run).result());
  }

  private static void staysOpenUntilTheFirstMessage() {
    RunDriver run = RunDriver.started(
        sequence(receiving("a", "pedido"), receiving("r", "pago")));
    assertEquals(List.of(RunKeyCriterion.Binding.OPEN), bindings(run));

    run.apply(order("a", 7));

    assertEquals(List.of(RunKeyCriterion.Binding.FILLED), bindings(run));
  }

  private static void routesByTheNameValuePair() {
    RunDriver first = ordering(1);
    RunDriver second = ordering(2);

    assertSame(first,
        choose(PAID, paid(1), first, second).chosen().orElseThrow());
    assertSame(second,
        choose(PAID, paid(2), first, second).chosen().orElseThrow());
  }

  private static void routesBetweenTwoProcesses() {
    RunDriver customer = ordering(7);
    RunDriver otherCustomer = ordering(8);
    RunDriver supplier = RunDriver
        .started(sequence(receiving("a", "pedido"), task("next")));
    RunEffect.MessageSent sent = customer
        .effect(RunEffect.MessageSent.class);

    RunDriver reached = choose(sent.messageName(), sent.values(), customer,
        otherCustomer, supplier).chosen().orElseThrow();
    reached.apply(received("a", sent.messageName(), sent.values()));

    assertSame(supplier, reached);
    assertEquals(Map.of(NUMBER_ID, 7.0), onlyKeyOf(supplier));
    assertSame(customer,
        choose(PAID, paid(7), otherCustomer, customer).chosen()
            .orElseThrow());
  }

  private static void ignoresTheOtherFields() {
    RunDriver run = ordering(7);

    assertEquals(CorrelationResult.MATCHED, choose(PAID,
        Map.of("codigo", 7, "loja", "qualquer", "sobra", true), run)
        .result());
  }

  private static void neverReachesMoreThanOneInstance() {
    Choice<RunDriver> choice = choose(PAID, paid(7), ordering(7),
        ordering(7));

    assertEquals(CorrelationResult.AMBIGUOUS, choice.result());
    assertEquals(2, choice.targets().size());
    assertEquals(List.of(CorrelationGraphs.ORDER_KEY), choice.keys());
    assertEquals(Optional.empty(), choice.chosen());
  }

  private static void prefersTheFilledKey() {
    RunDriver filled = ordering(7);
    RunDriver open = RunDriver.started(sequence(receiving("r", "pago")));

    assertSame(filled,
        choose(PAID, paid(7), open, filled).chosen().orElseThrow());
    assertSame(open,
        choose(PAID, paid(8), open, filled).chosen().orElseThrow());
  }

  private static void forwardsAMessageToOneAndASignalToAll() {
    RunDriver first = ordering(1);
    RunDriver second = ordering(2);
    RunDriver listening = RunDriver.started(SignalGraphs.parallel(
        List.of(SignalGraphs.waiting("w1", "parada"), task("n1")),
        List.of(SignalGraphs.waiting("w2", "parada"), task("n2"))));

    assertEquals(1,
        choose(PAID, paid(1), first, second).targets().size());
    listening.receive(new RunSignal(SignalGraphs.STOP, Map.of()));

    assertEquals(List.of("n1", "n2"), listening.refs());
  }

  private static void matchesTheCatchEventLikeTheReceiveTask() {
    for (Node awaiting : List.of(receiving("r", "pago"),
        waiting("r", "pago"))) {
      RunDriver run = RunDriver
          .started(sequence(receiving("a", "pedido"), awaiting,
              task("next")));
      run.apply(order("a", 7));

      assertEquals(RunRefusal.CORRELATION_MISMATCH,
          run.refuse(payment("r", 8)).code());
      run.apply(payment("r", 7));

      assertEquals(List.of("next"), run.refs());
    }
  }
}
