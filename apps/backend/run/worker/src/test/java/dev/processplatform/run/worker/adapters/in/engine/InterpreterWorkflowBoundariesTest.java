package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.RunGraphs.exception;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectsOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.BoundaryGraphs;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EscalationGraphs;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.SignalGraphs;
import dev.processplatform.process.graph.domain.model.TestActivities;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ActivityCancelled;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ActivityStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ArmedBoundaryView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BoundariesArmed;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ErrorCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.EscalationCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageListenerView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageListeners;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;

/**
 * As bordas de erro, de escalação, de sinal e de mensagem em toda atividade: o
 * que a execução escuta, o que cada captura retira e a atividade automática em
 * curso que ela cancela. As de tempo estão em
 * {@link InterpreterWorkflowBoundaryTimersTest}.
 */
class InterpreterWorkflowBoundariesTest {

  private static final String RUN = "r-1";
  private static final String TOKEN = "token-1";
  private static final String HTTP = "Requisição HTTP";
  private static final String CANCELLED_LINE = "Atividade em curso cancelada"
      + " pela borda";
  private static final String SECRET = "Ana Confidencial";
  private static final Map<String, Object> CARGO = Map.of("numero", 7,
      "cliente", SECRET);
  private static final SignalBroadcast STOP = new SignalBroadcast("d-1",
      SignalGraphs.STOP, Map.of("motivo", SECRET));
  private static final ConnectionDocument ERP = new ConnectionDocument(
      "c-erp", "ERP", "http", "https://erp.example.com", 5,
      "Idempotency-Key", null, true, 120, List.of());

  /** Uma atividade "t" de cada tipo que espera sem precisar de dados. */
  static Stream<Node> activities() {
    return BoundaryGraphs.activities()
        .filter(activity -> activity.kind() != NodeKind.FOR_EACH);
  }

  private static WorkflowRig rigOf(Graph drawing) {
    return WorkflowRig.of(drawing, Semantics.CURRENT);
  }

  private static WorkflowRig rigOf(Graph drawing, FakeActivityWorker worker) {
    WorkflowRig rig = WorkflowRig.withActivityWorker(drawing,
        Semantics.CURRENT, worker);
    rig.activities().connection(ERP);
    return rig;
  }

  private static AddressedMessage message(String id, String activation,
      String name) {
    return new AddressedMessage(id, "evt-" + id, activation, name, CARGO);
  }

  private static List<ArmedBoundaryView> armedIn(Projection projection) {
    return effectOf(BoundariesArmed.class, projection).boundaries();
  }

  private static ArmedBoundaryView armed(String step, String activation,
      String boundary, String trigger, boolean interrupting) {
    return new ArmedBoundaryView(step, activation, boundary, boundary,
        trigger, interrupting, null);
  }

  private static StepWithdrawn interrupted(String activation, String step,
      String name) {
    return new StepWithdrawn(activation, step, name,
        InterpreterWorkflow.INTERRUPTED);
  }

  /**
   * O subprocesso "sp" com a tarefa "t1", que lança a escalação do limite e
   * segue para "t3" e para o erro de estoque, ao lado da requisição "auto".
   */
  private static Node throwingBesideARequest() {
    Graph inner = graph(
        List.of(node("is", NodeKind.START), RunGraphs.split("p", "a", "b"),
            task("t1"),
            EscalationGraphs.throwing("x", NodeKind.THROW_EVENT, "limite"),
            task("t3"), ErrorGraphs.throwing("z", "estoque"), request("auto"),
            end("y")),
        List.of(link("is", "p"), link("p", "a", "t1"), link("p", "b", "auto"),
            link("t1", "x"), link("x", "t3"), link("t3", "z"),
            link("auto", "y")));
    return RunGraphs.subprocess("sp", inner);
  }

  /**
   * NOTE: o histórico deste cenário é o {@code boundaries} do
   * {@link RecordedHistoriesReplayTest}: a borda interrompe a atividade
   * automática em curso, e a execução pede o cancelamento dela.
   */
  @Test
  void theSignalOfTheBoundaryCancelsTheActivityInCourse() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.hold();
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(SignalGraphs.guarded(request("a"),
            SignalGraphs.catching("b", "a", "parada")), worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      worker.nextCall();
      workflow.signalBroadcast(STOP);
      Projection caught = rig.activities().nextProjection();
      worker.release();
      workflow.decide(complete(openedAt("r-b", caught)));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(List.of(armed("a", TOKEN, "b", "signal", true)),
          armedIn(started));
      assertEquals(List.of(
          new ActivityCancelled(TOKEN, "a", "a", HTTP, null, "b", "b",
              "signal"),
          interrupted(TOKEN, "a", "a"),
          new SignalCaught("a", "a", "b", "b", SignalGraphs.STOP, true)),
          caught.effects().subList(0, 3));
      assertEquals(List.of(), armedIn(caught));
      assertEquals(
          List.of("Atividade em curso cancelada pela borda; o efeito pode ter"
              + " ocorrido run=r-1 etapa=a ativação=token-1 borda=b"
              + " gatilho=signal atividade=http.request.v1 operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith(CANCELLED_LINE));
      assertNoDataIn(log);
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "boundaries");
    }
  }

  /**
   * NOTE: o histórico deste cenário é o {@code boundary-errors} do
   * {@link RecordedHistoriesReplayTest}: a escalação que não interrompe deixa
   * a atividade em curso, e o erro a cancela.
   */
  @Test
  void theEscalationLeavesTheActivityInCourseAndTheErrorCancelsIt() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.hold();
    Graph drawing = EscalationGraphs.guarded(throwingBesideARequest(),
        nonInterrupting(EscalationGraphs.catching("late", "sp", "limite")),
        ErrorGraphs.catching("b", "sp", "estoque"));
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(drawing, worker)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      worker.nextCall();
      workflow.decide(complete(openedAt("sp/t1", started)));
      Projection escalated = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("sp/t3", escalated)));
      Projection failed = rig.activities().nextProjection();
      worker.release();
      workflow.decide(complete(openedAt("r-late", escalated)));
      rig.activities().nextProjection();
      workflow.decide(complete(openedAt("r-b", failed)));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      String activity = effectOf(ActivityStarted.class, started).activation();
      assertEquals(List.of(armed("sp", null, "late", "escalation", false),
          armed("sp", null, "b", "error", true)), armedIn(started));
      assertEquals(new EscalationCaught("sp", "sp", "late", "late",
          EscalationGraphs.LIMIT_CODE, false, false),
          effectOf(EscalationCaught.class, escalated));
      assertEquals(List.of(), effectsOf(ActivityCancelled.class, escalated));
      assertEquals(new ErrorCaught("sp", "sp", "b", "b",
          ErrorGraphs.STOCK_CODE, false), effectOf(ErrorCaught.class, failed));
      assertEquals(new ActivityCancelled(activity, "sp/auto", "auto", HTTP,
          null, "b", "b", "error"),
          effectOf(ActivityCancelled.class, failed));
      assertEquals(List.of(interrupted(activity, "sp/auto", "auto")),
          effectsOf(StepWithdrawn.class, failed));
      assertEquals(1, log.messagesStartingWith(CANCELLED_LINE).size());
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "boundary-errors");
    }
  }

  /**
   * NOTE: o histórico deste cenário é o {@code boundary-messages} do
   * {@link RecordedHistoriesReplayTest}: a mensagem que se repete sem
   * interromper e a que interrompe a tarefa de uma pessoa.
   */
  @Test
  void eachMessageOfTheOpenBoundaryStartsAPathAndTheLastOneEndsTheTask() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(MessageGraphs.guarded(
            node("a", NodeKind.HUMAN_TASK),
            nonInterrupting(MessageGraphs.catching("aviso", "a", "pedido")),
            MessageGraphs.catching("b", "a", "cancelado")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      workflow.message(message("m-1", TOKEN, MessageGraphs.ORDER));
      Projection first = rig.activities().nextProjection();
      workflow.message(message("m-2", TOKEN, MessageGraphs.ORDER));
      Projection second = rig.activities().nextProjection();
      workflow.message(message("m-3", TOKEN, MessageGraphs.CANCELLED));
      Projection last = rig.activities().nextProjection();
      for (StepOpened opened : List.of(openedAt("r-aviso", first),
          openedAt("r-aviso", second))) {
        workflow.decide(complete(opened));
        rig.activities().nextProjection();
      }
      workflow.decide(complete(openedAt("r-b", last)));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(List.of(armed("a", TOKEN, "aviso", "message", false),
          armed("a", TOKEN, "b", "message", true)), armedIn(started));
      MessageCaught noticed = new MessageCaught("a", "a", "aviso", "aviso",
          MessageGraphs.ORDER, false);
      assertEquals(List.of(noticed, openedAt("r-aviso", first)),
          first.effects());
      assertEquals(List.of(noticed, openedAt("r-aviso", second)),
          second.effects());
      assertEquals(List.of(interrupted(TOKEN, "a", "a"),
          new MessageCaught("a", "a", "b", "b", MessageGraphs.CANCELLED,
              true),
          openedAt("r-b", last), new MessageListeners(List.of()),
          new BoundariesArmed(List.of())), last.effects());
      assertNoDataIn(log);
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "boundary-messages");
    }
  }

  private static void assertNoDataIn(CapturedLog log) {
    assertTrue(
        log.messages().stream().noneMatch(line -> line.contains(SECRET)));
  }

  @Test
  void theDataOfTheErrorReachesTheBoundaryAndNoLine() {
    Node failing = ErrorGraphs.throwing("x", "estoque").with(
        NodeField.EVENT_INPUTS, List.of(new EventInput("def-x",
            TestActivities.mappings("motivo", "\"" + SECRET + "\""))));
    Graph inner = graph(
        List.of(node("is", NodeKind.START), task("t1"), failing),
        List.of(link("is", "t1"), link("t1", "x")));
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(ErrorGraphs.guarded(
            RunGraphs.subprocess("sp", inner), ErrorGraphs.capturing(
                ErrorGraphs.catching("b", "sp", "estoque"), "falha")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      workflow.decide(complete(
          openedAt("sp/t1", rig.activities().nextProjection())));
      Projection caught = rig.activities().nextProjection();

      assertEquals(new ErrorCaught("sp", "sp", "b", "b",
          ErrorGraphs.STOCK_CODE, false), effectOf(ErrorCaught.class, caught));
      assertEquals(Map.of("falha.motivo", SECRET),
          caught.steps().data().get("b").values());
      assertNoDataIn(log);
    }
  }

  @Test
  void theSignalOfTheBoundaryOfAFinishedActivityChangesNothing() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(SignalGraphs.guarded(task("a"),
            SignalGraphs.catching("b", "a", "parada")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      workflow.decide(
          complete(openedAt("a", rig.activities().nextProjection())));
      Projection finished = rig.activities().nextProjection();
      workflow.signalBroadcast(STOP);
      WorkflowRig.settleSignals(workflow);
      workflow.decide(complete(openedAt("after", finished)));
      Projection last = rig.activities().nextProjection();

      assertEquals(List.of(), armedIn(finished));
      assertEquals(List.of(), effectsOf(SignalCaught.class, last));
      assertEquals(
          List.of("Sinal difundido descartado; nada muda run=r-1 sinal="
              + SignalGraphs.STOP + " motivo=" + WorkflowMeasures.NOT_LISTENING
              + " operação=" + WorkflowRig.CORRELATION),
          log.messagesStartingWith("Sinal difundido descartado"));
    }
  }

  @ParameterizedTest
  @MethodSource("activities")
  void theMessageOfTheBoundaryInterruptsEveryActivity(Node activity) {
    try (WorkflowRig rig = rigOf(MessageGraphs.guarded(activity,
        MessageGraphs.catching("b", "t", "cancelado")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      MessageListenerView listener = effectOf(MessageListeners.class, started)
          .listeners().stream().filter(found -> found.exception() != null)
          .findFirst().orElseThrow();
      workflow.message(
          message("m-1", listener.activation(), MessageGraphs.CANCELLED));
      Projection caught = rig.activities().nextProjection();

      assertEquals("message", armedIn(started).getFirst().trigger());
      assertEquals(new MessageCaught("t", "t", "b", "b",
          MessageGraphs.CANCELLED, true),
          effectOf(MessageCaught.class, caught));
      assertInterruptedOnce(caught);
    }
  }

  @ParameterizedTest
  @MethodSource("activities")
  void theSignalOfTheBoundaryInterruptsEveryActivity(Node activity) {
    Graph drawing = SignalGraphs
        .guarded(activity, SignalGraphs.catching("b", "t", "parada"))
        .withDeclarations(signalsAndMessages());
    try (WorkflowRig rig = rigOf(drawing)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      workflow.signalBroadcast(STOP);
      Projection caught = rig.activities().nextProjection();

      assertEquals("signal", armedIn(started).getFirst().trigger());
      assertEquals(new SignalCaught("t", "t", "b", "b", SignalGraphs.STOP,
          true), effectOf(SignalCaught.class, caught));
      assertInterruptedOnce(caught);
    }
  }

  /** Os sinais e as mensagens, que a tarefa de recebimento também refere. */
  private static Declarations signalsAndMessages() {
    Declarations signals = SignalGraphs.declarations();
    Declarations messages = MessageGraphs.declarations();
    List<ItemDeclaration> items = new ArrayList<>(signals.itemDefinitions());
    items.addAll(messages.itemDefinitions());
    return new Declarations(items, List.of(), List.of(), List.of(),
        signals.signals(), messages.messages());
  }

  private static void assertInterruptedOnce(Projection caught) {
    List<StepWithdrawn> withdrawn = effectsOf(StepWithdrawn.class, caught);

    assertEquals(1, withdrawn.size());
    assertEquals(InterpreterWorkflow.INTERRUPTED,
        withdrawn.getFirst().reason());
    openedAt("r-b", caught);
    assertEquals(List.of(), armedIn(caught));
  }

  @Test
  void theTaskOnlyOffersTheBoundaryThatAPersonRaises() {
    try (WorkflowRig rig = rigOf(SignalGraphs.guarded(
        node("a", NodeKind.HUMAN_TASK), exception("hand", "a"),
        ErrorGraphs.catching("fail", "a", null),
        after("clock", "a", "PT1H"),
        SignalGraphs.catching("stop", "a", "parada")))) {
      rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();

      assertEquals(
          List.of(new ExceptionView("hand", "hand", true),
              new ExceptionView("fail", "fail", true)),
          openedAt("a", started).form().exceptions());
      assertEquals(List.of("error", "error", "timer", "signal"),
          armedIn(started)
              .stream().map(ArmedBoundaryView::trigger).toList());
    }
  }

  @Test
  void theVersionOfAnEarlierSemanticsLeavesTheActivityToFinish() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.hold();
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.withActivityWorker(
            SignalGraphs.guarded(request("a"),
                SignalGraphs.catching("b", "a", "parada")),
            BoundaryGraphs.WITHOUT_CLOCKS, worker)) {
      rig.activities().connection(ERP);
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      worker.nextCall();
      workflow.signalBroadcast(STOP);
      Projection caught = rig.activities().nextProjection();
      worker.release();

      effectOf(SignalCaught.class, caught);
      assertEquals(List.of(), effectsOf(BoundariesArmed.class, started));
      assertEquals(List.of(), effectsOf(ActivityCancelled.class, caught));
      assertEquals(List.of(), log.messagesStartingWith(CANCELLED_LINE));
    }
  }
}
