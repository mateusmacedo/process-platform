package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.NUMBER;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.ORDER_KEY;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.PAID;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.payment;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.received;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.ASKING;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.KEY_ID;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.NUMBER_PATH;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.PROPERTY_ID;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.answering;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.asking;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.binding;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.recipients;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.subscribing;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.subscription;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.waitingFor;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.RunKeyCriterion.Binding;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;

class InterpreterContextCorrelationTest {

  private static final RunKeyValue SEVEN = RunKeyValue
      .filled(RunKeyOwner.RUN, KEY_ID, Map.of(PROPERTY_ID, 7.0));
  private static final RunKeyValue WITHOUT_VALUE = RunKeyValue
      .withoutValue(RunKeyOwner.RUN, KEY_ID, List.of(NUMBER));
  private static final RunEffect.CorrelationUpdated UPDATED = updated(null,
      null, RunKeyOwner.RUN);
  private static final CalledProcess CALLED = new CalledProcess("p2",
      "Cobrar", 1);

  private static RunEffect.CorrelationUpdated updated(String step,
      String name, RunKeyOwner owner) {
    return new RunEffect.CorrelationUpdated(step, name, null, owner, KEY_ID,
        ORDER_KEY, RunEffect.KeyOrigin.CONTEXT);
  }

  private static List<RunEffect> ofTheKeys(RunDriver run) {
    List<RunEffect> found = new ArrayList<>();
    for (RunEffect effect : run.effects()) {
      if (effect instanceof RunEffect.CorrelationEffect) {
        found.add(effect);
      }
    }
    return found;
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

  /** As definições com a chave do pedido ligada à expressão dada. */
  private static Declarations boundTo(String dataPath) {
    return subscribing(CorrelationGraphs.orderOnly(),
        subscription("sub", KEY_ID, binding(PROPERTY_ID, dataPath)));
  }

  @Test
  void theKeyIsComputedWhenTheRunIsCreated() {
    RunDriver run = RunDriver.started(
        MessageGraphs.sequence(receiving("r", "pago"))
            .withDeclarations(boundTo("fixo")),
        new ScriptedExpressions().returning("fixo", 7));

    assertEquals(List.of(SEVEN), run.state().keys());
    assertEquals(List.of(UPDATED), ofTheKeys(run));
    assertEquals(Binding.CONTEXT, bindingAt(run));
    assertEquals(List.of(), problemsOf(run));
  }

  @Test
  void theDataThatDoesNotExistYetLeavesTheKeyWithoutValueInSilence() {
    RunDriver run = RunDriver
        .started(sequence(asking(), receiving("r", "pago")));

    assertEquals(List.of(WITHOUT_VALUE), run.state().keys());
    assertEquals(List.of(), ofTheKeys(run));
    assertEquals(List.of(), problemsOf(run));
  }

  @Test
  void theKeyFollowsTheDataThatAStepLeaves() {
    RunDriver run = waitingFor(7);

    assertEquals(List.of(SEVEN), run.state().keys());
    assertEquals(List.of(UPDATED), ofTheKeys(run));
    assertEquals(Map.of(PROPERTY_ID, 7.0),
        run.messageWaits().getFirst().keys().getFirst().values());
  }

  @Test
  void aStepThatDoesNotChangeTheValueSaysNothing() {
    RunDriver run = RunDriver.started(
        sequence(asking(), task("meio"), receiving("r", "pago")));
    run.apply(answering(ASKING, 7));

    run.apply(RunDriver.complete("meio"));

    assertEquals(List.of(SEVEN), run.state().keys());
    assertEquals(List.of(), ofTheKeys(run));
  }

  @Test
  void aWaitThatOpensWithoutTheValueSaysWhichPropertyIsMissing() {
    RunDriver run = RunDriver
        .started(sequence(receiving("r", "pago"), task("next")));

    assertEquals(Binding.WITHOUT_VALUE, bindingAt(run));
    assertEquals(
        List.of(new RunEffect.CorrelationNotEvaluated("r", "r", PAID,
            List.of(NUMBER))),
        ofTheKeys(run));
    assertEquals(List.of("r:correlation-not-evaluated"), problemsOf(run));
    assertEquals(CorrelationResult.KEY_WITHOUT_VALUE,
        recipients(PAID, Map.of("codigo", 7), run).result());
  }

  @Test
  void theAddressedMessageReachesTheWaitWithoutValueAndFillsNothing() {
    RunDriver run = RunDriver
        .started(sequence(receiving("r", "pago"), task("next")));

    run.apply(payment("r", 7));

    assertEquals(List.of("next"), run.refs());
    assertEquals(List.of(WITHOUT_VALUE), run.state().keys());
    assertEquals(List.of(), ofTheKeys(run));
  }

  @Test
  void aValueOfAnotherTypeIsNoValue() {
    RunDriver run = RunDriver.started(
        MessageGraphs.sequence(receiving("r", "pago"))
            .withDeclarations(boundTo("texto")),
        new ScriptedExpressions().returning("texto", "sete"));

    assertEquals(List.of(WITHOUT_VALUE), run.state().keys());
  }

  @Test
  void anOpenWaitThatLosesTheValueSaysSoOnce() {
    ScriptedExpressions untilTheOther = new ScriptedExpressions().computing(
        "numero",
        scope -> scope.steps().containsKey("u")
            ? ScriptedExpressions.read("etapas.u.nada", scope)
            : ScriptedExpressions.read(NUMBER_PATH, scope));
    RunDriver run = RunDriver.started(
        SignalGraphs
            .parallel(List.of(asking(), asking("u"), task("v"), task("w")),
                List.of(receiving("r", "pago"), task("next")))
            .withDeclarations(boundTo("numero")),
        untilTheOther);
    run.apply(answering(ASKING, 7));
    assertEquals(Binding.CONTEXT, bindingAt(run));

    run.apply(answering("u", 9));

    assertEquals(Binding.WITHOUT_VALUE, bindingAt(run));
    assertEquals(
        List.of(new RunEffect.CorrelationNotEvaluated("r", "r", PAID,
            List.of(NUMBER))),
        ofTheKeys(run));
    run.apply(RunDriver.complete("v"));
    assertEquals(List.of(), ofTheKeys(run));
  }

  @Test
  void theChangeDoesNotReopenTheWait() {
    RunDriver run = RunDriver.started(SignalGraphs
        .parallel(List.of(asking(), task("n1")),
            List.of(receiving("r", "pago"), task("n2")))
        .withDeclarations(SubscriptionGraphs.declarations()));
    RunMessageWait before = run.messageWaits().getFirst();

    run.apply(answering(ASKING, 7));

    RunMessageWait after = run.messageWaits().getFirst();
    assertEquals(before.token(), after.token());
    assertNotEquals(before, after);
    assertFalse(run.effects().stream()
        .anyMatch(RunEffect.MessageEffect.class::isInstance));
    assertEquals(List.of(), problemsOf(run));
  }

  @Test
  void aSentMessageIsCheckedAgainstTheDataOfTheSameStep() {
    Node send = sending("m", "pedido", "numero", NUMBER_PATH);
    RunDriver run = RunDriver
        .started(sequence(asking(), send, receiving("r", "pago")));

    run.apply(answering(ASKING, 7));

    assertEquals(List.of(UPDATED), ofTheKeys(run));
    assertEquals(List.of(SEVEN), run.state().keys());
  }

  @Test
  void aSentMessageWithAnotherValueIsPointedOutAndChangesNothing() {
    RunDriver run = RunDriver.started(
        sequence(asking(), sending("m", "pedido", "numero", "outro"),
            receiving("r", "pago")),
        new ScriptedExpressions().returning("outro", 987654));

    run.apply(answering(ASKING, 7));

    assertEquals(List.of(UPDATED,
        new RunEffect.CorrelationMismatched("m", "m", ORDER,
            List.of(ORDER_KEY))),
        ofTheKeys(run));
    assertEquals(List.of(SEVEN), run.state().keys());
    assertEquals(List.of("m:correlation-mismatch"), problemsOf(run));
  }

  @Test
  void aSentMessageDoesNotFillTheKeyThatTheDataShouldGive() {
    RunDriver run = RunDriver.started(
        sequence(sending("m", "pedido", "numero", "n"),
            sending("x", "pedido", "cliente", "c"), receiving("r", "pago")),
        new ScriptedExpressions().returning("n", 7).returning("c", "Ana"));

    assertEquals(List.of(WITHOUT_VALUE), run.state().keys());
    assertEquals(List.of("x:correlation-not-evaluated",
        "r:correlation-not-evaluated"), problemsOf(run));
  }

  @Test
  void theReceivedMessageThatChangesTheDataChangesTheKey() {
    Node first = receiving("a", "pedido", "chegou");
    RunDriver run = RunDriver.started(
        MessageGraphs.sequence(first, receiving("r", "pago"))
            .withDeclarations(boundTo("proximo")),
        new ScriptedExpressions().computing("proximo",
            scope -> new Evaluated(
                scope.steps().containsKey("chegou") ? 8 : 7)));

    run.apply(received("a", ORDER, Map.of("numero", 7)));

    assertEquals(List.of(UPDATED), ofTheKeys(run));
    assertEquals(List.of(), problemsOf(run));
    assertEquals(RunRefusal.CORRELATION_MISMATCH,
        run.refuse(payment("r", 7)).code());
  }

  @Test
  void theOtherKeysStillLearnFromTheMessages() {
    RunDriver run = RunDriver.started(
        MessageGraphs.sequence(receiving("r", "pago"), task("next"))
            .withDeclarations(subscribing(CorrelationGraphs.declarations(),
                subscription("sub", KEY_ID, binding(PROPERTY_ID, "fixo")))),
        new ScriptedExpressions().returning("fixo", 7));

    run.apply(received("r", PAID, Map.of("codigo", 7, "loja", "centro")));

    assertEquals(
        List.of(SEVEN,
            RunKeyValue.filled(RunKeyOwner.RUN, "key-loja",
                Map.of("prop-loja", "centro"))),
        run.state().keys());
  }

  @Test
  void theSimulatedChildRunReadsItsOwnData() {
    Graph child = sequence(asking(), receiving("p", "pago"));
    Node call = node("sp", NodeKind.SUBPROCESS).with(NodeField.CALLED,
        CALLED);
    RunLevel plan = RunLevel.of(sequence(asking(), call),
        PublishedGraphs.of(Map.of(CALLED.ref(), child)), Semantics.CURRENT);
    RunKeyOwner ofTheChild = RunKeyOwner.calledAt("sp");
    RunDriver run = RunDriver.started(plan);
    run.apply(answering(ASKING, 7));
    assertEquals(
        List.of(SEVEN,
            RunKeyValue.withoutValue(ofTheChild, KEY_ID, List.of(NUMBER))),
        run.state().keys());

    run.apply(answering("sp/" + ASKING, 8));

    assertEquals(List.of(updated("sp", "sp", ofTheChild)), ofTheKeys(run));
    assertEquals(RunRefusal.CORRELATION_MISMATCH,
        run.refuse(payment("sp/p", 7)).code());
    run.apply(payment("sp/p", 8));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void aResumedRunRecomputesTheKeyFromTheDataItBrings() {
    RunLevel plan = RunGraphs
        .plan(sequence(asking(), receiving("r", "pago"), task("next")));
    RunStepData asked = RunStepData.of(Map.of("numero", 7.0), null, null);
    RunKeyValue old = RunKeyValue.filled(RunKeyOwner.RUN, KEY_ID,
        Map.of("prop-antiga", 1.0));
    ResumeEntry entry = new ResumeEntry("r", "token-1", 2, List.of(),
        Map.of(ASKING, asked), Map.of(), null, null, null, Map.of(),
        List.of(old));

    RunDriver run = RunDriver.resumed(plan, entry);

    assertEquals(List.of(SEVEN), run.state().keys());
    assertEquals(Binding.CONTEXT, bindingAt(run));
  }

  @Test
  void theValueNeverShowsInAnEffectOfTheKeysOrInAProblem() {
    RunDriver run = RunDriver.started(
        sequence(asking(), sending("m", "pedido", "numero", "outro"),
            receiving("r", "pago")),
        new ScriptedExpressions().returning("outro", 987654));

    run.apply(answering(ASKING, 123456));

    for (RunEffect effect : run.effects()) {
      if (effect instanceof RunEffect.CorrelationEffect
          || effect instanceof RunEffect.NodeProblem) {
        assertFalse(effect.toString().contains("123456"));
        assertFalse(effect.toString().contains("987654"));
      }
    }
  }

  @Test
  void aProcessWithoutSubscriptionsHasNoComputedKey() {
    RunDriver run = RunDriver.started(CorrelationGraphs
        .sequence(asking(), receiving("r", "pago")));

    run.apply(answering(ASKING, 7));

    assertEquals(List.of(), run.plan().keySubscriptions());
    assertEquals(List.of(), run.state().keys());
    assertEquals(List.of(), ofTheKeys(run));
    assertEquals(Binding.OPEN, bindingAt(run));
  }

  @Test
  void anEarlierSemanticsComputesNoKey() {
    RunLevel plan = RunLevel.of(sequence(asking()), PublishedGraphs.none(),
        new Semantics(3));

    assertEquals(List.of(), plan.keySubscriptions());
  }

  @Test
  void aCalledLevelKeepsItsComputedKeys() {
    RunLevel plan = RunGraphs.plan(sequence(asking()));

    assertEquals(
        List.of(new RunKeySubscription(KEY_ID, ORDER_KEY,
            List.of(new RunKeySubscription.Source(PROPERTY_ID, NUMBER,
                new RunKeyType(ActivityField.Type.NUMBER, List.of()),
                NUMBER_PATH)))),
        plan.asCalled().keySubscriptions());
  }

  @Test
  void whatTheValidationPointsOutStaysOutOfThePlan() {
    CorrelationPropertyBinding xpath = new CorrelationPropertyBinding("x",
        PROPERTY_ID, "/a", "http://www.w3.org/1999/XPath", List.of(),
        Map.of());
    Declarations known = CorrelationGraphs.declaring(
        CorrelationGraphs.declarations().correlationProperties(),
        CorrelationGraphs.key("vazia", "Vazia"),
        CorrelationGraphs.key("parcial", "Parcial", PROPERTY_ID,
            "prop-loja"),
        CorrelationGraphs.key("outra", "Outra linguagem", PROPERTY_ID),
        CorrelationGraphs.key("branca", "Em branco", PROPERTY_ID),
        CorrelationGraphs.key("sem", "Desconhecida", "nada"),
        CorrelationGraphs.key("boa", " ", PROPERTY_ID, PROPERTY_ID));

    List<RunKeySubscription> read = RunCorrelationCompiler.subscriptionsOf(
        subscribing(known, subscription("a", "nada"),
            subscription("b", "vazia"),
            subscription("c", "parcial", binding(PROPERTY_ID, "um")),
            subscription("d", "outra", xpath),
            subscription("e", "branca", binding(PROPERTY_ID, " ")),
            subscription("f", "sem", binding("nada", "um")),
            subscription("g", "boa", binding(PROPERTY_ID, "um")),
            subscription("h", "boa", binding(PROPERTY_ID, "dois"))),
        Semantics.CURRENT);

    assertEquals(List.of("boa"),
        read.stream().map(RunKeySubscription::key).toList());
    assertEquals("boa", read.getFirst().name());
    assertEquals(List.of("um"), read.getFirst().sources().stream()
        .map(RunKeySubscription.Source::dataPath).toList());
  }
}
