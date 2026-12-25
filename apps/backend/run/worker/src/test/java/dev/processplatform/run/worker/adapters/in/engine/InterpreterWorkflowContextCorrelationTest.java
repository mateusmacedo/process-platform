package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.PAID;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.KEY_ID;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.sequence;
import static dev.processplatform.run.worker.adapters.in.engine.SubscribedRuns.LATEST_NUMBER;
import static dev.processplatform.run.worker.adapters.in.engine.SubscribedRuns.LOST_NUMBER;
import static dev.processplatform.run.worker.adapters.in.engine.SubscribedRuns.correctable;
import static dev.processplatform.run.worker.adapters.in.engine.SubscribedRuns.correction;
import static dev.processplatform.run.worker.adapters.in.engine.SubscribedRuns.informing;
import static dev.processplatform.run.worker.adapters.in.engine.SubscribedRuns.payment;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion.Binding;
import dev.processplatform.process.graph.domain.model.RunKeyOwner;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.AwaitedKey;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.CorrelationKeys;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageListeners;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.RetainedLookup.RetainedWait;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;

/**
 * A correlação por contexto no workflow: a chave que a execução calcula pelos
 * dados do processo, projetada desde o início, a que muda com os dados e a que
 * perde o valor.
 */
class InterpreterWorkflowContextCorrelationTest {

  private static final String RUN = "r-1";
  private static final String TOKEN = "token-1";
  /** NOTE: valores que nenhum id nem contagem dos testes repete. */
  private static final int NUMBER = 774411;
  private static final int OTHER = 885522;
  private static final String WITHOUT_VALUE = "Chave de correlação sem valor";

  private static <T extends EffectView> List<T> effectsOf(Class<T> type,
      Projection projection) {
    return projection.effects().stream().filter(type::isInstance)
        .map(type::cast).toList();
  }

  private static List<RunKeyValue> keysOf(Projection projection) {
    return effectsOf(CorrelationKeys.class, projection).stream()
        .flatMap(effect -> effect.keys().stream()).toList();
  }

  private static RunKeyValue filled(int number) {
    return new RunKeyValue(RunKeyOwner.RUN, KEY_ID, valuesOf(number),
        List.of());
  }

  private static RunKeyValue withoutValue() {
    return new RunKeyValue(RunKeyOwner.RUN, KEY_ID, Map.of(),
        List.of(CorrelationGraphs.NUMBER));
  }

  private static Map<String, Object> valuesOf(int number) {
    return Map.of("prop-numero", (double) number);
  }

  private static AwaitedKey paymentKeyOf(Projection projection) {
    return effectsOf(MessageListeners.class, projection).getFirst()
        .listeners().stream()
        .filter(listener -> PAID.equals(listener.message())).findFirst()
        .orElseThrow().keys().getFirst();
  }

  private static RunKeyCriterion paymentKeyOf(RetainedLookup lookup) {
    return paymentIn(lookup).keys().getFirst();
  }

  private static RetainedWait paymentIn(RetainedLookup lookup) {
    return lookup.waits().stream()
        .filter(wait -> PAID.equals(wait.messageName())).findFirst()
        .orElseThrow();
  }

  private static ApplicationFailure refusalOf(RunWorkflow workflow,
      AddressedMessage message) {
    WorkflowUpdateException refused = assertThrows(
        WorkflowUpdateException.class, () -> workflow.message(message));
    return assertInstanceOf(ApplicationFailure.class, refused.getCause());
  }

  /** Informa o número e devolve a projeção em que a espera abriu. */
  private static Projection awaitThePayment(WorkflowRig rig,
      RunWorkflow workflow) {
    rig.activities().nextProjection();
    workflow.decide(informing(TOKEN, NUMBER));
    return rig.activities().nextProjection();
  }

  private static String activationIn(Projection projection) {
    return effectsOf(MessageListeners.class, projection).getFirst()
        .listeners().getFirst().activation();
  }

  private static void assertNoValueIn(CapturedLog log,
      CapturedMeasures measures) {
    List<String> lines = new ArrayList<>(log.messages());
    lines.addAll(measures.lines());
    assertTrue(lines.stream().noneMatch(line -> line.contains("" + NUMBER)
        || line.contains("" + OTHER)), lines::toString);
  }

  /**
   * NOTE: o histórico deste cenário é o {@code correlation-context} do
   * {@link RecordedHistoriesReplayTest}: a chave sem valor no início, a que a
   * decisão calcula, a que a mensagem da borda muda e o pagamento guardado que
   * chega quando a espera passa a ter o valor dele.
   */
  @Test
  void theKeyFollowsTheDataAndTheRetainedMessageReachesTheWaitOfItsValue() {
    try (WorkflowRig rig = WorkflowRig.of(correctable(LATEST_NUMBER),
        Semantics.CURRENT)) {
      rig.activities().whenLookingForRetained(lookup -> {
        if (valuesOf(OTHER).equals(paymentKeyOf(lookup).values())) {
          rig.client().newWorkflowStub(RunWorkflow.class, RUN).message(
              payment("m-2", paymentIn(lookup).activation(), OTHER));
        }
      });
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      workflow.decide(informing(TOKEN, NUMBER));
      Projection informed = rig.activities().nextProjection();
      RetainedLookup opened = rig.activities().nextLookup();
      workflow.message(correction("m-1", activationIn(informed), OTHER));
      Projection corrected = rig.activities().nextProjection();
      RetainedLookup changed = rig.activities().nextLookup();
      Projection paid = rig.activities().nextProjection();
      for (Projection step : List.of(corrected, paid)) {
        StepOpened next = effectsOf(StepOpened.class, step).getFirst();
        workflow.decide(InterpreterWorkflowTest.complete("e-" + next.step(),
            next.activation(), next.step()));
      }
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(List.of(withoutValue()), keysOf(started));
      assertEquals(List.of(), effectsOf(MessageListeners.class, started));
      assertEquals(List.of(filled(NUMBER)), keysOf(informed));
      assertEquals(Binding.CONTEXT,
          paymentKeyOf(informed).criterion().binding());
      assertEquals(RunKeyOwner.RUN, paymentKeyOf(informed).owner());
      assertEquals(valuesOf(NUMBER), paymentKeyOf(opened).values());
      assertEquals(List.of(filled(OTHER)), keysOf(corrected));
      assertEquals(valuesOf(OTHER),
          paymentKeyOf(corrected).criterion().values());
      assertEquals(List.of(PAID),
          changed.waits().stream().map(RetainedWait::messageName).toList());
      assertEquals("evt-m-2", paid.cause());
      assertEquals(List.of(), keysOf(paid));
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "correlation-context");
    }
  }

  @Test
  void theQueuedMessageThatChangesTheDataCountsForTheNextOne() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        CapturedMeasures measures = new CapturedMeasures();
        WorkflowRig rig = WorkflowRig.of(correctable(LATEST_NUMBER),
            Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      rig.activities().holdProjections();
      workflow.decide(informing(TOKEN, NUMBER));
      rig.activities().awaitProjectionHeld();
      String waiting = "token-2";
      workflow.message(correction("m-1", waiting, OTHER));

      ApplicationFailure old = refusalOf(workflow,
          payment("m-2", waiting, NUMBER));
      MessageVerdict.Accepted latest = workflow
          .message(payment("m-3", waiting, OTHER));
      ApplicationFailure late = refusalOf(workflow,
          correction("m-4", waiting, NUMBER));
      rig.activities().releaseProjections();

      assertEquals("correlation_mismatch", old.getType());
      assertEquals(new MessageVerdict.Accepted(List.of()), latest);
      assertEquals("activation_not_waiting", late.getType());
      assertEquals(List.of("e-t", "evt-m-1", "evt-m-3"),
          List.of(rig.activities().nextProjection().cause(),
              rig.activities().nextProjection().cause(),
              rig.activities().nextProjection().cause()));
      assertEquals(List.of("correlation_mismatch", "activation_not_waiting"),
          measures.reasonsOf(MetricLines.MESSAGE_DISCARDED));
      assertNoValueIn(log, measures);
    }
  }

  @Test
  void theWaitThatLosesTheValueOfItsKeyIsWarnedWithTheNameOfTheProperty() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        CapturedMeasures measures = new CapturedMeasures();
        WorkflowRig rig = WorkflowRig.of(correctable(LOST_NUMBER),
            Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection informed = awaitThePayment(rig, workflow);
      List<String> before = log.messagesStartingWith(WITHOUT_VALUE);

      workflow.message(correction("m-1", activationIn(informed), OTHER));
      Projection corrected = rig.activities().nextProjection();

      assertEquals(List.of(), before);
      assertEquals(List.of(filled(NUMBER)), keysOf(informed));
      assertEquals(List.of(withoutValue()), keysOf(corrected));
      assertEquals(Binding.WITHOUT_VALUE,
          paymentKeyOf(corrected).criterion().binding());
      assertEquals(List.of(warningAt("r")),
          log.messagesStartingWith(WITHOUT_VALUE));
      assertNoValueIn(log, measures);
    }
  }

  @Test
  void theWaitThatOpensWithoutTheDataIsWarnedAndStillTakesTheAddressedOne() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(
            sequence(receiving("r", "pago"), task("next")),
            Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      workflow.message(payment("m-1", activationIn(started), NUMBER));
      Projection paid = rig.activities().nextProjection();

      assertEquals(List.of(withoutValue()), keysOf(started));
      assertEquals(Binding.WITHOUT_VALUE,
          paymentKeyOf(started).criterion().binding());
      assertEquals(List.of(warningAt("r")),
          log.messagesStartingWith(WITHOUT_VALUE));
      assertEquals("next",
          effectsOf(StepOpened.class, paid).getFirst().step());
      assertEquals(List.of(), keysOf(paid));
    }
  }

  private static String warningAt(String step) {
    return WITHOUT_VALUE + "; a execução só recebe a mensagem endereçada a ela"
        + " run=" + RUN + " etapa=" + step + " mensagem=" + PAID
        + " propriedades=[" + CorrelationGraphs.NUMBER + "] operação="
        + WorkflowRig.CORRELATION;
  }
}
