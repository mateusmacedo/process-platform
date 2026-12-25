package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.NUMBER;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.ORDER_KEY;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.PAID;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.key;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.order;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.ordering;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.payment;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.property;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.received;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.catching;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.RunKeyCriterion.Binding;

class InterpreterCorrelationTest {

  private static final String KEY_ID = "key-pedido";
  private static final RunKeyValue SEVEN = RunKeyValue
      .filled(RunKeyOwner.RUN, KEY_ID, Map.of("prop-numero", 7.0));
  private static final CalledProcess CALLED = new CalledProcess("p2",
      "Cobrar", 1);

  private static boolean has(RunDriver run, Class<? extends RunEffect> type) {
    return run.effects().stream().anyMatch(type::isInstance);
  }

  private static List<String> problemsOf(RunDriver run) {
    List<String> codes = new ArrayList<>();
    for (RunEffect effect : run.effects()) {
      if (effect instanceof RunEffect.NodeProblem problem) {
        codes.add(problem.step() + ":" + problem.code());
      }
    }
    return codes;
  }

  private static Binding bindingAt(RunDriver run) {
    return run.messageWaits().getFirst().keys().getFirst().binding();
  }

  /** Envia o pedido sem o número e depois espera o pagamento. */
  private static RunDriver sendingWithoutTheNumber() {
    return RunDriver.started(
        sequence(sending("m", "pedido", "cliente", "c"),
            receiving("r", "pago"), task("next")),
        new ScriptedExpressions().returning("c", "Ana"));
  }

  @Test
  void theFirstSentMessageFillsTheKeyOfTheRun() {
    RunDriver run = ordering(7);

    assertEquals(List.of(SEVEN), run.state().keys());
    assertEquals(new RunEffect.CorrelationUpdated("m", "m", ORDER,
        RunKeyOwner.RUN, KEY_ID, ORDER_KEY, RunEffect.KeyOrigin.SENT),
        run.effect(RunEffect.CorrelationUpdated.class));
    assertEquals(Map.of("prop-numero", 7.0),
        run.messageWaits().getFirst().keys().getFirst().values());
  }

  @Test
  void theFirstReceivedMessageFillsTheKeyBeforeTheNextSteps() {
    RunDriver run = RunDriver.started(
        sequence(receiving("r", "pedido"),
            sending("m", "pedido", "numero", "n"), receiving("p", "pago")),
        new ScriptedExpressions().returning("n", 7));

    run.apply(order("r", 7));

    assertEquals(List.of(SEVEN), run.state().keys());
    assertEquals(new RunEffect.CorrelationUpdated("r", "r", ORDER,
        RunKeyOwner.RUN, KEY_ID, ORDER_KEY, RunEffect.KeyOrigin.RECEIVED),
        run.effect(RunEffect.CorrelationUpdated.class));
    assertFalse(has(run, RunEffect.CorrelationMismatched.class));
  }

  @Test
  void aProcessWithoutKeysBehavesAsBefore() {
    RunDriver run = RunDriver.started(
        MessageGraphs.sequence(receiving("r", "pedido"), task("next")));

    assertEquals(
        List.of(new RunMessageWait("r", "token-1", null, ORDER)),
        run.messageWaits());
    run.apply(received("r", ORDER, Map.of()));

    assertEquals(List.of("next"), run.refs());
    assertEquals(List.of(), run.state().keys());
    assertFalse(has(run, RunEffect.CorrelationEffect.class));
  }

  @Test
  void anEarlierSemanticsHasNoKeys() {
    RunLevel plan = RunLevel.of(sequence(receiving("r", "pedido")),
        PublishedGraphs.none(), new Semantics(3));

    assertEquals(List.of(), plan.messageTerms());
    assertEquals(Optional.empty(), plan.retentionOf(ORDER));
  }

  @Test
  void refusesTheMessageOfAnotherRunNamingOnlyTheKey() {
    RunDriver run = ordering(7);

    RunRefusal refusal = run.refuse(payment("r", 987654));

    assertEquals(RunRefusal.CORRELATION_MISMATCH, refusal.code());
    assertEquals("Esta mensagem é de outra execução: o valor não é o mesmo "
        + "em Pedido.", refusal.message());
  }

  @Test
  void refusesTheMessageWithoutADeclaredKey() {
    RunDriver run = ordering(7);

    RunRefusal refusal = run.refuse(
        received("r", PAID, Map.of("codigo", "987654")));

    assertEquals(RunRefusal.CORRELATION_NOT_EXTRACTED, refusal.code());
    assertEquals("A mensagem não traz um valor que sirva em Número do "
        + "pedido.", refusal.message());
  }

  @Test
  void aSentMessageWithoutTheValueLeavesTheKeyWithoutOne() {
    RunDriver run = sendingWithoutTheNumber();

    assertTrue(has(run, RunEffect.MessageSent.class));
    assertEquals(List.of(RunKeyValue.withoutValue(RunKeyOwner.RUN, KEY_ID,
        List.of(NUMBER))), run.state().keys());
    assertEquals(new RunEffect.CorrelationNotEvaluated("m", "m", ORDER,
        List.of(NUMBER)),
        run.effect(RunEffect.CorrelationNotEvaluated.class));
    assertEquals(Binding.WITHOUT_VALUE, bindingAt(run));
    assertEquals(List.of("m:correlation-not-evaluated",
        "r:correlation-not-evaluated"), problemsOf(run));
  }

  @Test
  void aWaitWithoutTheValueOnlyReceivesTheAddressedMessage() {
    RunDriver run = sendingWithoutTheNumber();

    assertEquals(CorrelationResult.KEY_WITHOUT_VALUE, CorrelationGraphs
        .choose(PAID, Map.of("codigo", 7), run).result());
    run.apply(payment("r", 7));

    assertEquals(List.of("next"), run.refs());
    assertEquals(List.of(SEVEN), run.state().keys());
  }

  @Test
  void aLaterSentMessageFillsTheKeyThatHadNoValue() {
    RunDriver run = RunDriver.started(
        sequence(sending("m", "pedido", "cliente", "c"),
            sending("n", "pedido", "numero", "n"), receiving("r", "pago")),
        new ScriptedExpressions().returning("c", "Ana").returning("n", 7));

    assertEquals(List.of(SEVEN), run.state().keys());
    assertEquals(List.of("m:correlation-not-evaluated"), problemsOf(run));
  }

  @Test
  void aFilledKeySurvivesASentMessageThatLacksOrChangesIt() {
    RunDriver run = RunDriver.started(
        sequence(sending("a", "pedido", "numero", "n"),
            sending("b", "pedido", "cliente", "c"),
            sending("d", "pedido", "numero", "outro"),
            receiving("r", "pago")),
        new ScriptedExpressions().returning("n", 7).returning("c", "Ana")
            .returning("outro", 987654));

    assertEquals(List.of(SEVEN), run.state().keys());
    assertEquals(Binding.FILLED, bindingAt(run));
    assertEquals(List.of("b:correlation-not-evaluated",
        "d:correlation-mismatch"), problemsOf(run));
    assertEquals(new RunEffect.CorrelationMismatched("d", "d", ORDER,
        List.of(ORDER_KEY)),
        run.effect(RunEffect.CorrelationMismatched.class));
  }

  @Test
  void theValueOfAKeyNeverShowsInAProblemOrInAnEffectOfTheKeys() {
    RunDriver run = RunDriver.started(
        sequence(sending("a", "pedido", "numero", "n"),
            sending("d", "pedido", "numero", "outro"),
            receiving("r", "pago")),
        new ScriptedExpressions().returning("n", 123456)
            .returning("outro", 987654));

    for (RunEffect effect : run.effects()) {
      if (effect instanceof RunEffect.CorrelationEffect
          || effect instanceof RunEffect.NodeProblem) {
        assertFalse(effect.toString().contains("123456"));
        assertFalse(effect.toString().contains("987654"));
      }
    }
  }

  @Test
  void aBoundaryChecksAndFillsTheKeysLikeAWait() {
    RunDriver run = RunDriver.started(
        guarded(task("t"), catching("b", "t", "pedido"))
            .withDeclarations(CorrelationGraphs.orderOnly()));
    assertEquals(Binding.OPEN, bindingAt(run));

    run.apply(order("t", 7));

    assertEquals(List.of("r-b"), run.refs());
    assertEquals(List.of(SEVEN), run.state().keys());
  }

  @Test
  void aKeyFilledWhileAWaitIsOpenDoesNotReopenIt() {
    RunDriver run = RunDriver.started(
        SignalGraphs.parallel(List.of(receiving("a", "pedido"), task("n1")),
            List.of(receiving("r", "pago"), task("n2")))
            .withDeclarations(CorrelationGraphs.orderOnly()));

    run.apply(order("a", 7));

    assertFalse(has(run, RunEffect.MessageWaitOpened.class));
    assertEquals("a",
        run.effect(RunEffect.MessageWaitClosed.class).step());
    assertEquals(Binding.FILLED, bindingAt(run));
  }

  @Test
  void aDrawnSubprocessSharesTheKeysOfTheProcess() {
    Graph inner = MessageGraphs.sequence(receiving("p", "pago"));
    RunDriver run = RunDriver.started(
        sequence(sending("m", "pedido", "numero", "n"),
            subprocess("sp", inner)),
        new ScriptedExpressions().returning("n", 7));

    assertEquals(RunRefusal.CORRELATION_MISMATCH,
        run.refuse(payment("sp/p", 8)).code());
    run.apply(payment("sp/p", 7));

    run.assertFinishedWith("Concluído");
  }

  @Test
  void theSimulatedChildRunHasItsOwnKeys() {
    Graph child = sequence(receiving("p", "pago"), task("t"));
    Node call = node("sp", NodeKind.SUBPROCESS).with(NodeField.CALLED,
        CALLED);
    RunLevel plan = RunLevel.of(
        sequence(sending("m", "pedido", "numero", "n"), call),
        PublishedGraphs.of(Map.of(CALLED.ref(), child)), Semantics.CURRENT);
    RunDriver run = RunDriver.started(plan,
        new ScriptedExpressions().returning("n", 7));

    assertEquals(Binding.OPEN, bindingAt(run));
    run.apply(payment("sp/p", 8));

    assertEquals(
        List.of(SEVEN,
            RunKeyValue.filled(RunKeyOwner.calledAt("sp"), KEY_ID,
                Map.of("prop-numero", 8.0))),
        run.state().keys());
  }

  @Test
  void aNewPassForgetsTheKeysOfTheSimulatedChildRun() {
    RunKeyValue ofTheChild = RunKeyValue.filled(RunKeyOwner.calledAt("sp"),
        KEY_ID, Map.of("prop-numero", 8.0));
    RunLevel plan = RunGraphs.plan(sequence(task("t")));
    RunFlow flow = RunFlow.open(plan, RunState.initial(),
        new ScriptedExpressions());
    flow.keepKey(SEVEN);
    flow.keepKey(ofTheChild);
    flow.keepKey(ofTheChild);

    flow.forgetWithin("outro");
    assertEquals(List.of(SEVEN, ofTheChild), flow.keys());
    flow.forgetWithin("sp");

    assertEquals(List.of(SEVEN), flow.keys());
    assertTrue(RunKeyOwner.calledAt("sp/dentro").within("sp"));
  }

  @Test
  void theSentMessageCarriesTheRetentionOfItsDeclaration() {
    Declarations declared = CorrelationGraphs.orderOnly();
    List<MessageDeclaration> messages = List.of(
        new MessageDeclaration("pedido", ORDER, null, "PT24H", List.of(),
            Map.of()));
    Graph drawn = MessageGraphs.sequence(sending("m", "pedido"))
        .withDeclarations(new Declarations(declared.itemDefinitions(),
            List.of(), List.of(), List.of(), List.of(), messages));

    RunDriver run = RunDriver.started(drawn);

    assertEquals("PT24H",
        run.effect(RunEffect.MessageSent.class).retention());
    assertEquals(Optional.of("PT24H"), run.plan().retentionOf(ORDER));
    assertEquals(Optional.empty(), run.plan().retentionOf("outra"));
  }

  @Test
  void aCalledLevelKeepsTheTermsOfItsMessages() {
    RunLevel plan = RunGraphs.plan(sequence(receiving("r", "pago")));

    assertEquals(plan.messageTerms(), plan.asCalled().messageTerms());
    assertEquals(Optional.empty(),
        RunLevel.empty(Semantics.CURRENT).retentionOf(PAID));
  }

  @Test
  void aResumedRunKeepsTheKeysOfTheEarlierOne() {
    RunLevel plan = RunGraphs
        .plan(sequence(receiving("r", "pago"), task("next")));
    ResumeEntry entry = new ResumeEntry("r", "token-1", 2, List.of(),
        Map.of(), Map.of(), null, null, null, Map.of(), List.of(SEVEN));

    RunDriver run = RunDriver.resumed(plan, entry);

    assertEquals(Binding.FILLED, bindingAt(run));
    assertEquals(RunRefusal.CORRELATION_MISMATCH,
        run.refuse(payment("r", 8)).code());
  }

  @Test
  void anEntryWrittenBeforeTheKeysHasNone() {
    ResumeEntry earlier = new ResumeEntry("r", "token-1", 2, List.of(),
        Map.of(), Map.of(), null, null, null, null, null);

    assertEquals(List.of(), earlier.keys());
  }

  @Test
  void whatTheValidationPointsOutStaysOutOfTheTerms() {
    RetrievalExpression readable = RetrievalExpression.of("pago",
        "mensagem.codigo");
    RetrievalExpression xpath = new RetrievalExpression("x", "pago", "/a",
        "http://www.w3.org/1999/XPath", List.of(), Map.of());
    Declarations declared = CorrelationGraphs.declaring(
        List.of(property("p1", null, null, readable),
            property("p2", null, null, RetrievalExpression.of("pago", " ")),
            property("p3", null, null, xpath)),
        key("vazia", "Vazia"), key("parcial", "Parcial", "p1", "p2"),
        key("outra", "Outra linguagem", "p3"),
        key("sem", "Desconhecida", "nada"),
        key("boa", " ", "p1", "p1"));

    List<RunCorrelationKey> keys = RunCorrelationCompiler
        .termsOf(declared, Semantics.CURRENT).stream()
        .filter(terms -> terms.message().equals(PAID)).findFirst()
        .orElseThrow().keys();

    assertEquals(
        List.of(new RunCorrelationKey("boa", "boa",
            List.of(new RunCorrelationKey.Part("p1", "p1", RunKeyType.ANY,
                "mensagem.codigo")))),
        keys);
  }

  @Test
  void aMessageWithoutANameHasNoTerms() {
    Declarations declared = MessageGraphs.declaring(List.of(),
        MessageGraphs.message("a", " ", null));

    assertEquals(List.of(),
        RunCorrelationCompiler.termsOf(declared, Semantics.CURRENT));
  }
}
