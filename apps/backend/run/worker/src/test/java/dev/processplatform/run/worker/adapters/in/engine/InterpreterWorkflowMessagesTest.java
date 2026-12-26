package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.CANCELLED;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.catching;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ActivityCancelled;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DecisionTaken;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageListenerView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageListeners;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageSent;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageWaitStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;

/**
 * As mensagens do processo no workflow: a espera, o envio, a entrega a uma
 * ativação, a repetida, a recusada e a borda que cancela a atividade.
 */
class InterpreterWorkflowMessagesTest {

  private static final String RUN = "r-1";
  private static final String TOKEN = "token-1";
  private static final String SECRET = "Ana Confidencial";
  private static final String NOT_WAITING = "activation_not_waiting";
  private static final String CLOSED = "run_closed";
  private static final String DISCARDED = "Mensagem descartada";
  private static final Map<String, Object> CARGO = Map.of("numero", 7,
      "cliente", SECRET);
  private static final MessageVerdict.Accepted WHOLE = new MessageVerdict.Accepted(
      List.of());
  private static final ConnectionDocument ERP = new ConnectionDocument(
      "c-erp", "ERP", "http", "https://erp.example.com", 5,
      "Idempotency-Key", null, true, 120, List.of());

  private static AddressedMessage message(String id, String activation,
      String name) {
    return new AddressedMessage(id, "evt-" + id, activation, name, CARGO);
  }

  private static AddressedMessage order(String id, String activation) {
    return message(id, activation, ORDER);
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

  private static StepOpened openedAt(String step, Projection projection) {
    return effectsOf(StepOpened.class, projection).stream()
        .filter(found -> found.step().equals(step)).findFirst()
        .orElseThrow(() -> new AssertionError(
            "a etapa " + step + " não abriu: " + projection));
  }

  private static DecisionInput complete(StepOpened step) {
    return InterpreterWorkflowTest.complete("e-" + step.step(),
        step.activation(), step.step());
  }

  private static String refusalOf(RunWorkflow workflow,
      AddressedMessage message) {
    WorkflowUpdateException refused = assertThrows(
        WorkflowUpdateException.class, () -> workflow.message(message));
    return assertInstanceOf(ApplicationFailure.class, refused.getCause())
        .getType();
  }

  /** Recebe o pedido, guarda a carga em "origem" e segue para "next". */
  private static Graph receiveFlow() {
    return sequence(receiving("r", "pedido", "origem"), task("next"));
  }

  /**
   * Recebe o pedido, envia o número dele e faz a requisição, que a mensagem de
   * cancelamento interrompe.
   */
  private static Graph wholeFlow() {
    return graph(
        List.of(node("s", NodeKind.START),
            receiving("r", "pedido", "origem"),
            sending("m", "pedido", "numero", "etapas.origem.numero"),
            request("a"), catching("b", "a", "cancelado"), task("after"),
            task("r-b"), end("e")),
        List.of(link("s", "r"), link("r", "m"), link("m", "a"),
            link("a", "after"), link("after", "e"), link("b", "r-b"),
            link("r-b", "e")))
        .withDeclarations(MessageGraphs.declarations());
  }

  private static WorkflowRig rigOf(Graph graph, FakeActivityWorker worker) {
    WorkflowRig rig = WorkflowRig.withActivityWorker(graph,
        Semantics.CURRENT, worker);
    rig.activities().connection(ERP);
    return rig;
  }

  /**
   * NOTE: o histórico deste cenário é o {@code messages} do
   * {@link RecordedHistoriesReplayTest}: a espera, a entrega, o envio e a
   * atividade em curso que a borda cancela.
   */
  @Test
  void theRunReceivesSendsAndCancelsTheActivityByMessage() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.hold();
    try (WorkflowRig rig = rigOf(wholeFlow(), worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      MessageVerdict.Accepted answer = workflow.message(order("m-1", TOKEN));
      Projection received = rig.activities().nextProjection();
      worker.nextCall();
      String activity = effectOf(MessageListeners.class, received).listeners()
          .getFirst().activation();
      workflow.message(message("m-2", activity, CANCELLED));
      Projection caught = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("r-b", caught)));
      RunView done = rig.stub(RUN).getResult(RunView.class);
      worker.release();

      assertEquals(List.of(
          new MessageWaitStarted(TOKEN, "r", "r", List.of(ORDER), null),
          new MessageListeners(List.of(
              new MessageListenerView("r", "r", TOKEN, ORDER, null)))),
          started.effects());
      assertEquals(WHOLE, answer);
      assertEquals("evt-m-1", received.cause());
      assertEquals(new DecisionTaken(TOKEN, "r", "r", List.of()),
          received.effects().getFirst());
      assertEquals(new MessageSent("m", "m", ORDER, Map.of("numero", 7.0)),
          effectOf(MessageSent.class, received));
      assertEquals(List.of(new MessageListenerView("a", "a", activity,
          CANCELLED, new ExceptionView("b", "b", true))),
          effectOf(MessageListeners.class, received).listeners());
      assertEquals(List.of(
          new ActivityCancelled(activity, "a", "a", "Requisição HTTP",
              CANCELLED, "b", "b", "message"),
          new StepWithdrawn(activity, "a", "a",
              InterpreterWorkflow.INTERRUPTED),
          new MessageCaught("a", "a", "b", "b", CANCELLED, true)),
          caught.effects().subList(0, 3));
      assertEquals(List.of(),
          effectOf(MessageListeners.class, caught).listeners());
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "messages");
    }
  }

  @Test
  void theCancelledActivityLeavesAWarningWithoutTheValues() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.hold();
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(
            guarded(request("a"), catching("b", "a", "cancelado")),
            worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      worker.nextCall();
      workflow.message(message("m-1", TOKEN, CANCELLED));
      rig.activities().nextProjection();
      worker.release();

      assertEquals(
          List.of("Atividade em curso cancelada pela mensagem da borda; o"
              + " efeito pode ter ocorrido run=" + RUN + " etapa=a ativação="
              + TOKEN + " borda=b atividade=http.request.v1 mensagem="
              + CANCELLED + " messageId=m-1 operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith("Atividade em curso cancelada"));
      assertTrue(
          log.messages().stream().noneMatch(line -> line.contains(SECRET)));
    }
  }

  @Test
  void theFieldsOutOfTheStructureAreAnsweredAndWarnedAndTheRunGoesOn() {
    AddressedMessage wrong = new AddressedMessage("m-1", "evt-m-1", TOKEN,
        ORDER, Map.of("numero", "sete", "cliente", SECRET));
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(receiveFlow(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      MessageVerdict.Accepted answer = workflow.message(wrong);
      Projection received = rig.activities().nextProjection();

      assertEquals(new MessageVerdict.Accepted(List.of("numero")), answer);
      openedAt("next", received);
      assertEquals(
          List.of("Carga da mensagem fora da estrutura declarada; os campos"
              + " ficam de fora run=" + RUN + " ativação=" + TOKEN
              + " mensagem=" + ORDER + " messageId=m-1 campos=[numero]"
              + " operação=" + WorkflowRig.CORRELATION),
          log.messagesStartingWith("Carga da mensagem"));
      assertTrue(log.messages().stream().noneMatch(
          line -> line.contains(SECRET) || line.contains("sete")));
    }
  }

  /** O pedido chega a uma tarefa que guarda, ou não, o que ele traz. */
  private static List<String> payloadLinesOf(Graph graph,
      Map<String, Object> values) {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(graph, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.message(
          new AddressedMessage("m-1", "evt-m-1", TOKEN, ORDER, values));
      openedAt("next", rig.activities().nextProjection());

      assertTrue(
          log.messages().stream().noneMatch(line -> line.contains(SECRET)));
      return log.messagesStartingWith("Carga da mensagem");
    }
  }

  @Test
  void theLoadThatTheTaskDoesNotKeepLeavesALineWithoutTheValues() {
    Graph loose = sequence(receiving("r", "pedido"), task("next"));

    assertEquals(
        List.of("Carga da mensagem fora do processo: a tarefa não tem Data"
            + " Output run=" + RUN + " ativação=" + TOKEN + " mensagem="
            + ORDER + " messageId=m-1 operação=" + WorkflowRig.CORRELATION),
        payloadLinesOf(loose, CARGO));
  }

  @Test
  void theLoadTheTaskKeepsAndTheEmptyOneLeaveNoLine() {
    Graph loose = sequence(receiving("r", "pedido"), task("next"));

    assertEquals(List.of(), payloadLinesOf(receiveFlow(), CARGO));
    assertEquals(List.of(), payloadLinesOf(loose, Map.of()));
  }

  @Test
  void theRepeatedMessageIsAnsweredTheSameAndAppliedOnce() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        CapturedMeasures measures = new CapturedMeasures();
        WorkflowRig rig = WorkflowRig.of(receiveFlow(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      MessageVerdict.Accepted first = workflow.message(order("m-1", TOKEN));
      Projection received = rig.activities().nextProjection();
      MessageVerdict.Accepted again = workflow.message(order("m-1", TOKEN));
      workflow.decide(complete(openedAt("next", received)));
      Projection last = rig.activities().nextProjection();

      assertEquals(first, again);
      assertEquals("e-next", last.cause());
      assertEquals(List.of(discarded("m-1", TOKEN, ORDER, "repeated")),
          log.messagesStartingWith(DISCARDED));
      assertEquals(List.of("repeated"),
          measures.reasonsOf(MetricLines.MESSAGE_DISCARDED));
      assertTrue(measures.linesOf(MetricLines.MESSAGE_DISCARDED).stream()
          .noneMatch(line -> line.toString().contains(SECRET)));
    }
  }

  private static String discarded(String messageId, String activation,
      String name, String reason) {
    return DISCARDED + "; nada muda run=" + RUN + " ativação=" + activation
        + " mensagem=" + name + " messageId=" + messageId + " motivo="
        + reason + " operação=" + WorkflowRig.CORRELATION;
  }

  @Test
  void refusesTheMessageThatTheActivationDoesNotAwait() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        CapturedMeasures measures = new CapturedMeasures();
        WorkflowRig rig = WorkflowRig.of(receiveFlow(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();

      assertEquals(NOT_WAITING,
          refusalOf(workflow, message("m-1", TOKEN, CANCELLED)));
      assertEquals(NOT_WAITING, refusalOf(workflow, order("m-2", "token-9")));
      workflow.message(order("m-3", TOKEN));
      rig.activities().nextProjection();
      assertEquals(NOT_WAITING, refusalOf(workflow, order("m-4", TOKEN)));

      assertEquals(
          List.of(discarded("m-1", TOKEN, CANCELLED, NOT_WAITING),
              discarded("m-2", "token-9", ORDER, NOT_WAITING),
              discarded("m-4", TOKEN, ORDER, NOT_WAITING)),
          log.messagesStartingWith(DISCARDED));
      assertEquals(List.of(NOT_WAITING, NOT_WAITING, NOT_WAITING),
          measures.reasonsOf(MetricLines.MESSAGE_DISCARDED));
    }
  }

  @Test
  void refusesTheMessageBeforeTheVersionLoads() {
    try (WorkflowRig rig = WorkflowRig.of(receiveFlow(), Semantics.CURRENT)) {
      rig.activities().holdLoads();
      RunWorkflow workflow = rig.start(RUN, List.of());

      String refused = refusalOf(workflow, order("m-1", TOKEN));
      rig.activities().releaseLoads();

      assertEquals(NOT_WAITING, refused);
    }
  }

  @Test
  void theNonInterruptingBoundaryKeepsWaitingForTheNextMessage() {
    Graph drawn = guarded(task("t"), catching("b", "t", "cancelado")
        .with(NodeField.INTERRUPTING, false));
    try (WorkflowRig rig = WorkflowRig.of(drawn, Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      String waiting = openedAt("t", rig.activities().nextProjection())
          .activation();
      workflow.message(message("m-1", waiting, CANCELLED));
      Projection first = rig.activities().nextProjection();
      workflow.message(message("m-2", waiting, CANCELLED));
      Projection second = rig.activities().nextProjection();

      assertEquals(new MessageCaught("t", "t", "b", "b", CANCELLED, false),
          effectOf(MessageCaught.class, first));
      openedAt("r-b", first);
      openedAt("r-b", second);
      assertEquals(List.of(), effectsOf(MessageListeners.class, first));
      assertEquals(List.of(), effectsOf(StepWithdrawn.class, second));
    }
  }

  @Test
  void theDeclaredWaitTakesTheReceivedExitAndHasADueDate() {
    try (WorkflowRig rig = WorkflowRig.of(expiringFlow(),
        Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      MessageWaitStarted wait = effectOf(MessageWaitStarted.class,
          rig.activities().nextProjection());
      workflow.message(order("m-1", wait.activation()));
      Projection received = rig.activities().nextProjection();

      assertTrue(wait.dueAt().endsWith("Z"), wait.dueAt());
      assertEquals(new DecisionTaken(wait.activation(), "w", "w",
          List.of(Ports.RECEIVED)), received.effects().getFirst());
      openedAt("next", received);
    }
  }

  @Test
  void theDeclaredWaitExpiresAndThenRefusesTheMessage() {
    try (WorkflowRig rig = WorkflowRig.of(expiringFlow(),
        Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      rig.environment().sleep(Duration.ofHours(3));
      Projection expired = rig.activities().nextProjection();

      assertEquals(new DecisionTaken(TOKEN, "w", "w",
          List.of(Ports.EXPIRED)), expired.effects().getFirst());
      openedAt("late", expired);
      assertEquals(List.of(),
          effectOf(MessageListeners.class, expired).listeners());
      assertEquals(NOT_WAITING, refusalOf(workflow, order("m-1", TOKEN)));
    }
  }

  private static Graph expiringFlow() {
    return graph(
        List.of(node("s", NodeKind.START),
            waiting("w", "pedido").with(NodeField.DEADLINE, hours(2)),
            task("next"), task("late"), end("e")),
        List.of(link("s", "w"), link("w", Ports.RECEIVED, "next"),
            link("w", Ports.EXPIRED, "late"), link("next", "e"),
            link("late", "e")))
        .withDeclarations(MessageGraphs.declarations());
  }

  @Test
  void theMessageInThePauseIsAppliedAndWhatItOpensWaitsAtTheGate() {
    try (WorkflowRig rig = WorkflowRig.of(receiveFlow(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.pause();
      rig.activities().nextResult();
      workflow.message(order("m-1", TOKEN));
      Projection received = rig.activities().nextProjection();
      workflow.resume();
      rig.activities().nextResult();
      Projection released = rig.activities().nextProjection();

      assertEquals(new DecisionTaken(TOKEN, "r", "r", List.of()),
          received.effects().getFirst());
      assertEquals(List.of(), effectsOf(StepOpened.class, received));
      openedAt("next", released);
    }
  }

  @Test
  void theRunThatSendsDoesNotReceiveItsOwnMessage() {
    Graph drawn = parallel(List.of(sending("m", "cancelado"), task("n1")),
        List.of(receiving("r", "cancelado"), task("n2")));
    try (WorkflowRig rig = WorkflowRig.of(drawn, Semantics.CURRENT)) {
      rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();

      assertEquals(new MessageSent("m", "m", CANCELLED, Map.of()),
          effectOf(MessageSent.class, started));
      assertEquals(List.of("n1"), effectsOf(StepOpened.class, started)
          .stream().map(StepOpened::step).toList());
      assertEquals(List.of("r"),
          effectOf(MessageListeners.class, started).listeners().stream()
              .map(MessageListenerView::step).toList());
    }
  }

  @Test
  void theSecondMessageForTheSameWaitIsRefusedWhileTheFirstIsOnItsWay() {
    try (WorkflowRig rig = WorkflowRig.of(receiveFlow(), Semantics.CURRENT)) {
      rig.activities().holdProjections();
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().awaitProjectionHeld();
      workflow.message(order("m-1", TOKEN));
      String second = refusalOf(workflow, order("m-2", TOKEN));
      rig.activities().releaseProjections();
      rig.activities().nextProjection();
      Projection received = rig.activities().nextProjection();

      assertEquals(NOT_WAITING, second);
      assertEquals("evt-m-1", received.cause());
    }
  }

  @Test
  void theMessageForAWaitThatAnEarlierStepClosedIsRejectedByTheWorkflow() {
    Graph drawn = guarded(task("t"), catching("b", "t", "cancelado"));
    try (WorkflowRig rig = WorkflowRig.of(drawn, Semantics.CURRENT)) {
      rig.activities().holdProjections();
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().awaitProjectionHeld();
      workflow.decide(InterpreterWorkflowTest.complete("e-t", TOKEN, "t"));
      workflow.message(message("m-1", TOKEN, CANCELLED));
      rig.activities().releaseProjections();

      assertEquals(new MessageRejection(WorkflowRig.WORKSPACE, RUN, TOKEN,
          CANCELLED, "m-1", NOT_WAITING, "evt-m-1", WorkflowRig.CORRELATION),
          rig.activities().nextMessageRejection());
    }
  }

  @Test
  void theMessageOnItsWayWhenTheRunIsCancelledIsRejectedAsClosed() {
    try (CapturedMeasures measures = new CapturedMeasures();
        WorkflowRig rig = WorkflowRig.of(receiveFlow(), Semantics.CURRENT)) {
      rig.activities().holdProjections();
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().awaitProjectionHeld();
      workflow.message(order("m-1", TOKEN));
      rig.stub(RUN).cancel();
      rig.activities().nextResult();
      rig.activities().releaseProjections();
      MessageRejection rejected = rig.activities().nextMessageRejection();

      assertEquals(CLOSED, rejected.reason());
      assertEquals("m-1", rejected.messageId());
      assertEquals(List.of(CLOSED),
          measures.reasonsOf(MetricLines.MESSAGE_DISCARDED).stream()
              .distinct().toList());
    }
  }

  @Test
  void theMessageWhileTheLastStepEndsTheRunIsRefusedAsClosed() {
    try (WorkflowRig rig = WorkflowRig.of(receiveFlow(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.message(order("m-1", TOKEN));
      StepOpened next = openedAt("next", rig.activities().nextProjection());
      rig.activities().holdProjections();
      workflow.decide(complete(next));
      rig.activities().awaitProjectionHeld();

      String closed = refusalOf(workflow, order("m-2", TOKEN));
      rig.activities().releaseProjections();

      assertEquals(CLOSED, closed);
    }
  }

  @Test
  void anEarlierSemanticsWaitsForThePersonAndTakesNoMessage() {
    try (WorkflowRig rig = WorkflowRig.of(expiringFlow(), new Semantics(3))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();

      EffectView.SignalWaitStarted wait = effectOf(
          EffectView.SignalWaitStarted.class, started);
      assertNull(wait.eventName());
      assertEquals(1, started.effects().size());
      assertEquals(NOT_WAITING,
          refusalOf(workflow, order("m-1", wait.activation())));
    }
  }
}
