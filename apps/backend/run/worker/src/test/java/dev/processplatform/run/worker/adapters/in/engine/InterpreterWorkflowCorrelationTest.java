package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.PAID;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.catching;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageDeclaration;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.NodeField;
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
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageSent;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.RetainedLookup.RetainedWait;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;

/**
 * A correlação por chave no workflow: as chaves projetadas, a mensagem guardada
 * antes da espera, a que diverge, a que não traz a chave e os avisos.
 */
class InterpreterWorkflowCorrelationTest {

  private static final String RUN = "r-1";
  private static final String TOKEN = "token-1";
  /** NOTE: valores que nenhum id nem contagem dos testes repete. */
  private static final int NUMBER = 774411;
  private static final int OTHER = 885522;
  private static final String MISMATCH = "correlation_mismatch";
  private static final String KEY = "key-pedido";

  private static AddressedMessage order(String id, String activation,
      int number) {
    return new AddressedMessage(id, "evt-" + id, activation, ORDER,
        Map.of("numero", number));
  }

  private static AddressedMessage payment(String id, String activation,
      Map<String, Object> values) {
    return new AddressedMessage(id, "evt-" + id, activation, PAID, values);
  }

  private static <T extends EffectView> List<T> effectsOf(Class<T> type,
      Projection projection) {
    return projection.effects().stream().filter(type::isInstance)
        .map(type::cast).toList();
  }

  private static <T extends EffectView> T effectOf(Class<T> type,
      Projection projection) {
    return effectsOf(type, projection).stream().findFirst()
        .orElseThrow(() -> new AssertionError(
            "sem efeito " + type.getSimpleName() + ": " + projection));
  }

  private static AwaitedKey onlyKeyOf(Projection projection) {
    List<AwaitedKey> keys = effectOf(MessageListeners.class, projection)
        .listeners().getFirst().keys();
    assertEquals(1, keys.size());
    return keys.getFirst();
  }

  private static RunKeyValue filled(int number) {
    return new RunKeyValue(RunKeyOwner.RUN, KEY,
        Map.of("prop-numero", (double) number), List.of());
  }

  private static ApplicationFailure refusalOf(RunWorkflow workflow,
      AddressedMessage message) {
    WorkflowUpdateException refused = assertThrows(
        WorkflowUpdateException.class, () -> workflow.message(message));
    return assertInstanceOf(ApplicationFailure.class, refused.getCause());
  }

  private static void assertNoValueIn(CapturedLog log,
      CapturedMeasures measures) {
    List<String> lines = new ArrayList<>(log.messages());
    measures.linesOf(MetricLines.MESSAGE_DISCARDED)
        .forEach(line -> lines.add(line.toString()));
    assertTrue(lines.stream().noneMatch(line -> line.contains("" + NUMBER)
        || line.contains("" + OTHER)), lines::toString);
  }

  /** Recebe o pedido, envia o número dele e espera o pagamento. */
  private static Graph wholeFlow() {
    return sequence(receiving("r", "pedido", "origem"),
        sending("m", "pedido", "numero", "etapas.origem.numero"),
        receiving("p", "pago"), task("next"));
  }

  /** Envia o pedido com o número dado e espera o pagamento dele. */
  private static Graph orderingFlow(Declarations declarations,
      String... inputs) {
    return sequence(sending("m", "pedido", inputs), receiving("p", "pago"),
        task("next")).withDeclarations(declarations);
  }

  /** As mensagens do pedido, com o prazo em que a enviada fica guardada. */
  private static Declarations retainedFor(String retention) {
    Declarations declared = CorrelationGraphs.orderOnly();
    List<MessageDeclaration> messages = declared.messages().stream()
        .map(message -> message.id().equals("pedido")
            ? new MessageDeclaration("pedido", ORDER, message.itemRef(),
                retention, List.of(), Map.of())
            : message)
        .toList();
    return new Declarations(declared.itemDefinitions(), List.of(), List.of(),
        List.of(), List.of(), messages, declared.correlationProperties(),
        declared.correlationKeys());
  }

  private static Graph guardedTask() {
    return MessageGraphs
        .guarded(task("t"), catching("b", "t", "pedido")
            .with(NodeField.INTERRUPTING, false))
        .withDeclarations(CorrelationGraphs.orderOnly());
  }

  /**
   * NOTE: o histórico deste cenário é o {@code correlation} do
   * {@link RecordedHistoriesReplayTest}: a chave preenchida pelo recebimento,
   * projetada, e o pagamento guardado que chega quando a espera abre.
   */
  @Test
  void theRetainedMessageOfTheSameKeyReachesTheWaitThatOpens() {
    try (WorkflowRig rig = WorkflowRig.of(wholeFlow(), Semantics.CURRENT)) {
      rig.activities().whenLookingForRetained(lookup -> {
        RetainedWait wait = lookup.waits().getFirst();
        if (PAID.equals(wait.messageName())) {
          rig.client().newWorkflowStub(RunWorkflow.class, RUN)
              .message(payment("m-2", wait.activation(),
                  Map.of("codigo", NUMBER)));
        }
      });
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      RetainedLookup first = rig.activities().nextLookup();
      workflow.message(order("m-1", TOKEN, NUMBER));
      Projection received = rig.activities().nextProjection();
      RetainedLookup second = rig.activities().nextLookup();
      Projection paid = rig.activities().nextProjection();
      StepOpened next = effectOf(StepOpened.class, paid);
      workflow.decide(InterpreterWorkflowTest.complete("e-next",
          next.activation(), "next"));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(Binding.OPEN, onlyKeyOf(started).criterion().binding());
      assertNull(onlyKeyOf(started).owner());
      assertEquals(List.of(), effectsOf(CorrelationKeys.class, started));
      assertEquals(WorkflowRig.WORKSPACE, first.workspaceId());
      assertEquals(WorkflowRig.CORRELATION, first.correlationId());
      assertEquals(ORDER, first.waits().getFirst().messageName());
      assertEquals(new CorrelationKeys(List.of(filled(NUMBER))),
          received.effects().getFirst());
      assertEquals(Binding.FILLED, onlyKeyOf(received).criterion().binding());
      assertEquals(RunKeyOwner.RUN, onlyKeyOf(received).owner());
      assertEquals(Map.of("prop-numero", (double) NUMBER),
          second.waits().getFirst().keys().getFirst().values());
      assertEquals("evt-m-2", paid.cause());
      assertEquals(List.of(), effectsOf(CorrelationKeys.class, paid));
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "correlation");
    }
  }

  @Test
  void theMessageOfAnotherRunIsRefusedWithAWarningWithoutTheValue() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        CapturedMeasures measures = new CapturedMeasures();
        WorkflowRig rig = WorkflowRig.of(
            orderingFlow(CorrelationGraphs.orderOnly(), "numero",
                String.valueOf(NUMBER)),
            Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      String waiting = effectOf(MessageListeners.class,
          rig.activities().nextProjection()).listeners().getFirst()
          .activation();

      ApplicationFailure refused = refusalOf(workflow,
          payment("m-1", waiting, Map.of("codigo", OTHER)));

      assertEquals(MISMATCH, refused.getType());
      assertEquals(
          List.of("Mensagem recusada pela correlação; nada muda run=" + RUN
              + " ativação=" + waiting + " mensagem=" + PAID
              + " messageId=m-1 motivo=" + MISMATCH + " recusa=Esta mensagem"
              + " é de outra execução: o valor não é o mesmo em Pedido."
              + " operação=" + WorkflowRig.CORRELATION),
          log.messagesStartingWith("Mensagem recusada pela correlação"));
      assertEquals(List.of(MISMATCH),
          measures.reasonsOf(MetricLines.MESSAGE_DISCARDED));
      assertNoValueIn(log, measures);
    }
  }

  @Test
  void theMessageWithoutTheKeyIsRefusedWithTheNameOfTheProperty() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(wholeFlow(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();

      ApplicationFailure refused = refusalOf(workflow,
          new AddressedMessage("m-1", "evt-m-1", TOKEN, ORDER, Map.of()));

      assertEquals("key_not_extracted", refused.getType());
      assertTrue(log.messagesStartingWith("Mensagem recusada pela correlação")
          .getFirst().contains(CorrelationGraphs.NUMBER));
    }
  }

  @Test
  void theMessageInTheQueueAlreadyCountsForTheKeyOfTheNextOne() {
    try (WorkflowRig rig = WorkflowRig.of(guardedTask(), Semantics.CURRENT)) {
      rig.activities().holdProjections();
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().awaitProjectionHeld();
      workflow.message(order("m-1", TOKEN, NUMBER));

      ApplicationFailure other = refusalOf(workflow,
          order("m-2", TOKEN, OTHER));
      MessageVerdict.Accepted same = workflow
          .message(order("m-3", TOKEN, NUMBER));
      rig.activities().releaseProjections();

      assertEquals(MISMATCH, other.getType());
      assertEquals(new MessageVerdict.Accepted(List.of()), same);
      assertEquals(List.of("evt-start", "evt-m-1", "evt-m-3"),
          List.of(rig.activities().nextProjection().cause(),
              rig.activities().nextProjection().cause(),
              rig.activities().nextProjection().cause()));
    }
  }

  @Test
  void theBoundaryThatKeepsWaitingLooksAgainWhenItsKeyGetsAValue() {
    try (WorkflowRig rig = WorkflowRig.of(guardedTask(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      RetainedLookup free = rig.activities().nextLookup();
      workflow.message(order("m-1", TOKEN, NUMBER));
      RetainedLookup owned = rig.activities().nextLookup();

      assertTrue(free.waits().getFirst().keepsWaiting());
      assertEquals(Binding.OPEN,
          free.waits().getFirst().keys().getFirst().binding());
      assertEquals(Binding.FILLED,
          owned.waits().getFirst().keys().getFirst().binding());
    }
  }

  @Test
  void theSentMessageFillsTheKeyAndLeavesWithTheDeclaredRetention() {
    Graph drawn = orderingFlow(retainedFor("PT24H"), "numero",
        String.valueOf(NUMBER));
    try (WorkflowRig rig = WorkflowRig.of(drawn, Semantics.CURRENT)) {
      rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      RetainedWait wait = rig.activities().nextLookup().waits().getFirst();

      assertEquals(new CorrelationKeys(List.of(filled(NUMBER))),
          started.effects().getFirst());
      assertEquals("PT24H",
          effectOf(MessageSent.class, started).retention());
      assertEquals(PAID, wait.messageName());
      assertNull(wait.retention());
    }
  }

  @Test
  void theKeyWithoutAValueIsWarnedAndProjectedWithTheNameOfTheProperty() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(
            orderingFlow(CorrelationGraphs.orderOnly()), Semantics.CURRENT)) {
      rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();

      assertEquals(List.of(new RunKeyValue(RunKeyOwner.RUN, KEY, Map.of(),
          List.of(CorrelationGraphs.NUMBER))),
          effectOf(CorrelationKeys.class, started).keys());
      assertEquals(Binding.WITHOUT_VALUE,
          onlyKeyOf(started).criterion().binding());
      assertEquals(
          List.of(withoutValue("m", ORDER), withoutValue("p", PAID)),
          log.messagesStartingWith("Chave de correlação sem valor"));
    }
  }

  private static String withoutValue(String step, String message) {
    return "Chave de correlação sem valor; a execução só recebe a mensagem"
        + " endereçada a ela run=" + RUN + " etapa=" + step + " mensagem="
        + message + " propriedades=[" + CorrelationGraphs.NUMBER
        + "] operação=" + WorkflowRig.CORRELATION;
  }

  @Test
  void theMessageSentWithAnotherValueIsWarnedWithoutTheValue() {
    Graph drawn = sequence(
        sending("m", "pedido", "numero", String.valueOf(NUMBER)),
        sending("n", "pedido", "numero", String.valueOf(OTHER)),
        task("next"));
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        CapturedMeasures measures = new CapturedMeasures();
        WorkflowRig rig = WorkflowRig.of(drawn, Semantics.CURRENT)) {
      rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();

      assertEquals(new CorrelationKeys(List.of(filled(NUMBER))),
          started.effects().getFirst());
      assertEquals(
          List.of("Mensagem enviada com outro valor numa chave de correlação"
              + " que a execução já tem; o valor dela não muda run=" + RUN
              + " etapa=n mensagem=" + ORDER + " chaves=["
              + CorrelationGraphs.ORDER_KEY + "] operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith("Mensagem enviada com outro valor"));
      assertNoValueIn(log, measures);
    }
  }
}
