package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.chain;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.everyEvent;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.milestone;
import static dev.processplatform.process.graph.domain.model.RunGraphs.branch;
import static dev.processplatform.process.graph.domain.model.RunGraphs.gateway;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.capturing;
import static dev.processplatform.process.graph.domain.model.TestActivities.mappings;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectsOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.ErrorGraphs;
import dev.processplatform.process.graph.domain.model.EscalationGraphs;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.EventInput;
import dev.processplatform.process.graph.domain.model.FlowEventGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.SignalGraphs;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DecisionTaken;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ErrorCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.EscalationCaught;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.EscalationThrown;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.EscalationUnresolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageSent;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageWaitStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MilestoneReached;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MilestoneSettled;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ScopeTerminated;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalThrown;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.SignalWaitStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.TimerStarted;

/**
 * Os eventos do próprio fluxo no workflow: o marco e a passagem sem gatilho, a
 * escalação e, dentro de um laço, a captura e o lançamento da mensagem e do
 * sinal.
 */
class InterpreterWorkflowFlowEventsTest {

  private static final String RUN = "r-1";
  private static final String NEXT = "next";
  private static final String MILESTONE = "Separação";
  private static final String TELL = "Avisar o cliente";
  private static final String AGAIN = "again";
  private static final String FINISH = "finish";
  private static final String CUSTOMER = "Ana Confidencial";
  private static final String REASON = "chuva confidencial";

  private static WorkflowRig rigOf(Graph drawing) {
    return WorkflowRig.of(drawing, Semantics.CURRENT);
  }

  /**
   * O laço sem limite: a espera, o lançamento e a decisão "d", de uma pessoa,
   * que volta à espera ou vai ao Fim.
   */
  private static Graph repeating(Node wait, Node thrower) {
    Node decision = gateway("d", NodeKind.DECISION, branch(AGAIN, null),
        branch(FINISH, null));
    return graph(
        List.of(node("s", NodeKind.START), node("m", NodeKind.MERGE), wait,
            thrower, decision, end("e")),
        List.of(link("s", "m"), link("m", wait.id()),
            link(wait.id(), Ports.RECEIVED, thrower.id()),
            link(thrower.id(), "d"), link("d", AGAIN, "m"),
            link("d", FINISH, "e")));
  }

  /** O evento de lançamento "x", com um nome diferente do id. */
  private static Node telling() {
    return Node.of("x", NodeKind.THROW_EVENT, TELL);
  }

  private static Node carrying(Node thrower, String... inputs) {
    return thrower.with(NodeField.EVENT_INPUTS, List
        .of(new EventInput("def-" + thrower.id(), mappings(inputs))));
  }

  private static DecisionInput choose(Projection projection, String exit) {
    StepOpened decision = openedAt("d", projection);
    return new DecisionInput("e-" + decision.activation(),
        RUN + "." + decision.activation(), decision.activation(), "d",
        DecisionInput.CHOOSE, List.of(exit), Map.of(), null, null);
  }

  private static AddressedMessage order(String id, MessageWaitStarted wait,
      int number) {
    return new AddressedMessage(id, "evt-" + id, wait.activation(),
        MessageGraphs.ORDER, Map.of("numero", number, "cliente", CUSTOMER));
  }

  private static MessageSent sent(double number) {
    return new MessageSent("x", TELL, MessageGraphs.ORDER,
        Map.of("numero", number, "cliente", CUSTOMER));
  }

  @Test
  void theEventWithoutATriggerRecordsItsMilestoneAsAStepDoes() {
    try (WorkflowRig rig = rigOf(
        chain(milestone("m", MILESTONE), task(NEXT)))) {
      RunWorkflow workflow = rig.start(RUN, List.of(MILESTONE));
      Projection reached = rig.activities().nextProjection();
      workflow.milestoneAnswered(new MilestoneAnswer("e-applied", MILESTONE,
          "applied", "col-1", null));
      Projection settled = rig.activities().nextProjection();

      assertEquals(
          List.of(new MilestoneReached("milestone-1", "m", "m", MILESTONE)),
          reached.effects());
      assertEquals(new MilestoneSettled("milestone-1", MILESTONE, "applied",
          "col-1", null), settled.effects().getFirst());
      assertEquals(NEXT, openedAt(NEXT, settled).step());
    }
  }

  /** O evento sem marco e o do marco que o vínculo não liga ao quadro. */
  private static Stream<Node> passings() {
    return Stream.of(telling(), telling().with(NodeField.MILESTONE, MILESTONE));
  }

  /**
   * NOTE: a passagem que não vira fato aparece no estado de cada etapa e nas
   * saídas percorridas, de onde o diagrama da execução a tira.
   */
  @ParameterizedTest
  @MethodSource("passings")
  void thePassageWithoutAFactShowsInTheStateOfTheSteps(Node passing) {
    try (WorkflowRig rig = rigOf(chain(task("a"), passing, task(NEXT)))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection before = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("a", before)));
      Projection passed = rig.activities().nextProjection();

      assertEquals(List.of("a"), effectsOf(DecisionTaken.class, passed)
          .stream().map(DecisionTaken::step).toList());
      assertEquals(List.of(), effectsOf(MilestoneReached.class, passed));
      assertEquals(NEXT, openedAt(NEXT, passed).step());
      assertEquals(List.of("s:out"), before.steps().takenExits());
      assertEquals(List.of("s:out", "a:out", "x:out"),
          passed.steps().takenExits());
      assertEquals("done", passed.steps().states().get("x"));
    }
  }

  @Test
  void theEscalationThrownInTheFlowCarriesTheNameOfTheEvent() {
    Node thrower = telling().with(NodeField.EVENT_DEFINITIONS, List.of(
        EventDefinition.EscalationDefinition.of("def-x", "limite")));
    try (WorkflowRig rig = rigOf(chain(thrower, task(NEXT))
        .withDeclarations(EscalationGraphs.declarations()))) {
      rig.start(RUN, List.of());
      Projection thrown = rig.activities().nextProjection();

      assertEquals(
          List.of(new EscalationThrown("x", TELL, EscalationGraphs.LIMIT_CODE,
              "AcimaDoLimite", "event")),
          effectsOf(EscalationThrown.class, thrown));
      assertEquals(
          List.of(new EscalationUnresolved("x", TELL,
              EscalationGraphs.LIMIT_CODE, "AcimaDoLimite", "event")),
          effectsOf(EscalationUnresolved.class, thrown));
      assertEquals(NEXT, openedAt(NEXT, thrown).step());
    }
  }

  /**
   * NOTE: o histórico deste cenário é o {@code intermediate-messages} do
   * {@link RecordedHistoriesReplayTest}: a captura e o lançamento, uma vez em
   * cada volta do laço.
   */
  @Test
  void eachPassOfTheLoopReceivesAndSendsItsMessageOnce() {
    Graph drawing = repeating(
        capturing(MessageGraphs.waiting("w", "pedido"), "origem"),
        carrying(MessageGraphs.defining(telling(), "pedido"), "numero",
            "etapas.origem.numero", "cliente", "etapas.origem.cliente"))
        .withDeclarations(MessageGraphs.declarations());
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(drawing)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      MessageWaitStarted first = effectOf(MessageWaitStarted.class,
          rig.activities().nextProjection());
      workflow.message(order("m-1", first, 7));
      Projection firstPass = rig.activities().nextProjection();
      workflow.decide(choose(firstPass, AGAIN));
      MessageWaitStarted second = effectOf(MessageWaitStarted.class,
          rig.activities().nextProjection());
      workflow.message(order("m-2", second, 8));
      Projection secondPass = rig.activities().nextProjection();
      workflow.decide(choose(secondPass, FINISH));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(new MessageWaitStarted(first.activation(), "w", "w",
          List.of(MessageGraphs.ORDER), null), first);
      assertNotEquals(first.activation(), second.activation());
      assertEquals(List.of("evt-m-1", "evt-m-2"),
          List.of(firstPass.cause(), secondPass.cause()));
      assertEquals(List.of(sent(7)), effectsOf(MessageSent.class, firstPass));
      assertEquals(List.of(sent(8)), effectsOf(MessageSent.class, secondPass));
      assertEquals(RunView.COMPLETED, done.status());
      assertTrue(log.messages().stream()
          .noneMatch(line -> line.contains(CUSTOMER)));
      rig.recordHistory(RUN, "intermediate-messages");
    }
  }

  @Test
  void eachPassOfTheLoopCatchesAndThrowsItsSignalOnce() {
    Graph drawing = repeating(
        capturing(SignalGraphs.waiting("w", "parada"), "aviso"),
        carrying(SignalGraphs.defining(telling(), "parada"), "motivo",
            "etapas.aviso.motivo"))
        .withDeclarations(SignalGraphs.declarations());
    SignalThrown thrown = new SignalThrown("x", TELL, SignalGraphs.STOP,
        Map.of("motivo", REASON));
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(drawing)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      SignalWaitStarted first = effectOf(SignalWaitStarted.class,
          rig.activities().nextProjection());
      workflow.signalBroadcast(stopped("d-1"));
      Projection firstPass = rig.activities().nextProjection();
      workflow.decide(choose(firstPass, AGAIN));
      SignalWaitStarted second = effectOf(SignalWaitStarted.class,
          rig.activities().nextProjection());
      workflow.signalBroadcast(stopped("d-2"));
      Projection secondPass = rig.activities().nextProjection();
      workflow.decide(choose(secondPass, FINISH));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertNotEquals(first.activation(), second.activation());
      assertEquals(List.of(thrown), effectsOf(SignalThrown.class, firstPass));
      assertEquals(List.of(thrown), effectsOf(SignalThrown.class, secondPass));
      assertEquals(RunView.COMPLETED, done.status());
      assertTrue(log.messages().stream()
          .noneMatch(line -> line.contains(REASON)));
    }
  }

  private static SignalBroadcast stopped(String deliveryId) {
    return new SignalBroadcast(deliveryId, SignalGraphs.STOP,
        Map.of("motivo", REASON));
  }

  @Test
  void aProcessWithEachEventOfTheFlowRunsToItsTerminateEnd() {
    try (WorkflowRig rig = rigOf(everyEvent())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection started = rig.activities().nextProjection();
      MessageWaitStarted wait = effectOf(MessageWaitStarted.class, started);
      workflow.message(new AddressedMessage("m-1", "evt-m-1",
          wait.activation(), MessageGraphs.CANCELLED, Map.of()));
      Projection received = rig.activities().nextProjection();
      rig.environment().sleep(Duration.ofHours(2));
      Projection elapsed = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("aprovar", elapsed)));
      Projection ended = rig.activities().nextProjection();
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals("sm", effectOf(MessageSent.class, started).step());
      assertEquals("wt", effectOf(TimerStarted.class, received).step());
      assertEquals("sp/ix", effectOf(EscalationThrown.class, elapsed).step());
      assertEquals("bl",
          effectOf(EscalationCaught.class, elapsed).exception());
      assertEquals(ErrorGraphs.CREDIT_CODE,
          effectOf(ErrorCaught.class, elapsed).errorCode());
      assertEquals("ts", effectOf(SignalThrown.class, elapsed).step());
      assertEquals("conferir", openedAt("conferir", elapsed).step());
      assertEquals("x", effectOf(ScopeTerminated.class, ended).step());
      assertEquals(FlowEventGraphs.CANCELLED, done.outcomeLabel());
    }
  }
}
