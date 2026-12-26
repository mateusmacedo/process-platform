package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.at;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectsOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.BoundaryGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.ResumeEntry.BoundaryDue;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ActivityCancelled;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ArmedBoundaryView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BoundariesArmed;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BoundaryTriggered;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.Finished;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentWithdrawn;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;

/**
 * O relógio da borda dentro da execução: quando vence, o que interrompe, a
 * ordem no empate e o que ele atravessa (pausa, incidente, reatribuição, troca
 * de item e migração).
 */
class InterpreterWorkflowBoundaryTimersTest {

  private static final String RUN = "r-1";
  private static final String TOKEN = "token-1";
  private static final String TIMER = "timer";
  private static final String FIRST_EXPIRY = "r-1/boundary-expired-1";
  private static final String PAST = "2020-01-01T10:00:00Z";
  private static final String SECRET = "segredo do cliente";
  private static final Duration PAST_EVERY_CLOCK = Duration.ofHours(6);
  private static final ConnectionDocument ERP = new ConnectionDocument(
      "c-erp", "ERP", "http", "https://erp.example.com", 5,
      "Idempotency-Key", null, true, 120, List.of());

  private static Node human() {
    return node("a", NodeKind.HUMAN_TASK);
  }

  /** A tarefa humana com o prazo de duas horas e a política de vencimento. */
  private static Node expiring(String policy) {
    return human().with(NodeField.DUE_IN, RunGraphs.hours(2))
        .with(NodeField.ON_EXPIRY, policy)
        .with(NodeField.EXPIRY_ASSIGNEE, new Assignee("role", "r-backup"));
  }

  private static WorkflowRig rigOf(Graph drawing) {
    return WorkflowRig.of(drawing, Semantics.CURRENT);
  }

  private static List<ArmedBoundaryView> armedIn(Projection projection) {
    return effectOf(BoundariesArmed.class, projection).boundaries();
  }

  private static ArmedBoundaryView only(Projection projection) {
    List<ArmedBoundaryView> armed = armedIn(projection);
    assertEquals(1, armed.size());
    return armed.getFirst();
  }

  private static Duration between(String start, String end) {
    return Duration.between(Instant.parse(start), Instant.parse(end));
  }

  /**
   * O pedido com a lista, o "para cada" de dois itens por vez, com o aviso de
   * uma hora e o prazo de três, e as tarefas de cada caminho.
   */
  private static Graph collecting() {
    Node order = withFields(task("pedido"),
        RunGraphs.list("itens", "text").withKey("itens"));
    Node each = node("fe", NodeKind.FOR_EACH)
        .with(NodeField.SOURCE, "etapas.pedido.itens")
        .with(NodeField.MAX_CONCURRENCY, 2.0);
    return graph(
        List.of(node("s", NodeKind.START), order, each,
            nonInterrupting(after("aviso", "fe", "PT1H")),
            after("prazo", "fe", "PT3H"), task("after"), task("r-aviso"),
            task("r-prazo"), end("e")),
        List.of(link("s", "pedido"), link("pedido", "fe"), link("fe", "after"),
            link("after", "e"), link("aviso", "r-aviso"),
            link("r-aviso", "e"), link("prazo", "r-prazo"),
            link("r-prazo", "e")));
  }

  /** O pedido que diz o tempo da borda "b" da tarefa "a". */
  private static Graph timedByTheOrder() {
    Node order = withFields(task("pedido"),
        RunGraphs.field("prazo", "text").withKey("prazo"));
    return graph(
        List.of(node("s", NodeKind.START), order, human(),
            after("b", "a", "etapas.pedido.prazo"), task("after"),
            task("r-b"), end("e")),
        List.of(link("s", "pedido"), link("pedido", "a"), link("a", "after"),
            link("after", "e"), link("b", "r-b"), link("r-b", "e")));
  }

  private static void startResumed(WorkflowRig rig, ResumeEntry entry) {
    RunWorkflow workflow = rig.client().newWorkflowStub(RunWorkflow.class,
        WorkflowOptions.newBuilder().setWorkflowId(RUN)
            .setTaskQueue(WorkflowRig.QUEUE).build());
    WorkflowClient.start(workflow::run, new RunInput(WorkflowRig.WORKSPACE,
        RUN, "p-buy", 2, List.of(), WorkflowRig.CAUSE,
        WorkflowRig.CORRELATION, null, null, null, entry));
  }

  @Test
  void eachBoundaryFiresAtItsInstantAndOnlyTheInterruptingOneEndsTheStep() {
    try (WorkflowRig rig = rigOf(
        guarded(human(), nonInterrupting(after("aviso", "a", "PT1H")),
            after("prazo", "a", "PT2H")))) {
      rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      Projection warned = rig.activities().nextProjection();
      Projection expired = rig.activities().nextProjection();

      ArmedBoundaryView warning = armedIn(opened).getFirst();
      ArmedBoundaryView deadline = armedIn(opened).getLast();
      assertEquals(new ArmedBoundaryView("a", TOKEN, "aviso", "aviso", TIMER,
          false, warning.dueAt()), warning);
      assertEquals(new ArmedBoundaryView("a", TOKEN, "prazo", "prazo", TIMER,
          true, deadline.dueAt()), deadline);
      assertEquals(Duration.ofHours(1),
          between(warning.dueAt(), deadline.dueAt()));

      BoundaryTriggered first = effectOf(BoundaryTriggered.class, warned);
      assertEquals(FIRST_EXPIRY, warned.cause());
      assertEquals(new BoundaryTriggered("a", "a", "aviso", "aviso", TIMER,
          false, warning.dueAt(), first.armedAt(), first.firedAt(), 0), first);
      assertEquals(Duration.ofHours(1),
          between(first.armedAt(), first.dueAt()));
      assertFalse(between(first.dueAt(), first.firedAt()).isNegative());
      assertEquals(List.of(first, openedAt("r-aviso", warned),
          new BoundariesArmed(List.of(deadline))), warned.effects());

      BoundaryTriggered second = effectOf(BoundaryTriggered.class, expired);
      assertEquals("r-1/boundary-expired-2", expired.cause());
      assertEquals(deadline.dueAt(), second.dueAt());
      assertTrue(second.interrupting());
      assertEquals(List.of(
          new StepWithdrawn(TOKEN, "a", "a", InterpreterWorkflow.INTERRUPTED),
          second, openedAt("r-prazo", expired),
          new BoundariesArmed(List.of())), expired.effects());
    }
  }

  /**
   * NOTE: o histórico deste cenário é o {@code boundary-timers} do
   * {@link RecordedHistoriesReplayTest}: dois relógios, a troca do item que
   * eles acompanham, o disparo que não interrompe e o que interrompe.
   */
  @Test
  void theClocksOfTheForEachFollowTheOldestItemAndCancelTheOnesThatAreLeft() {
    try (WorkflowRig rig = rigOf(collecting())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened order = openedAt("pedido", rig.activities().nextProjection());
      workflow.decide(
          complete(order, Map.of("itens", List.of("a", "b", "c"))));
      Projection opened = rig.activities().nextProjection();
      List<StepOpened> items = effectsOf(StepOpened.class, opened);
      workflow.decide(complete(items.getFirst()));
      Projection carried = rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      Projection warned = rig.activities().nextProjection();
      Projection expired = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("r-aviso", warned)));
      rig.activities().nextProjection();
      workflow.decide(complete(openedAt("r-prazo", expired)));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(2, items.size());
      assertEquals(List.of(items.getFirst().activation(),
          items.getFirst().activation()), activationsOf(opened));
      assertEquals(List.of(items.getLast().activation(),
          items.getLast().activation()), activationsOf(carried));
      assertEquals(duesOf(opened), duesOf(carried));

      BoundaryTriggered warning = effectOf(BoundaryTriggered.class, warned);
      assertEquals(duesOf(opened).getFirst(), warning.dueAt());
      assertEquals(0, warning.cancelledItems());
      BoundaryTriggered deadline = effectOf(BoundaryTriggered.class, expired);
      assertEquals(duesOf(opened).getLast(), deadline.dueAt());
      assertEquals(2, deadline.cancelledItems());
      assertEquals(2, effectsOf(StepWithdrawn.class, expired).size());
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "boundary-timers");
    }
  }

  private static List<String> activationsOf(Projection projection) {
    return armedIn(projection).stream().map(ArmedBoundaryView::activation)
        .toList();
  }

  private static List<String> duesOf(Projection projection) {
    return armedIn(projection).stream().map(ArmedBoundaryView::dueAt)
        .toList();
  }

  @Test
  void theDateAlreadyPastFiresAtOnceWithTheInstantOfTheDrawing() {
    try (WorkflowRig rig = rigOf(guarded(human(), at("b", "a", PAST)))) {
      rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      Projection fired = rig.activities().nextProjection();

      BoundaryTriggered triggered = effectOf(BoundaryTriggered.class, fired);
      assertEquals(PAST, only(opened).dueAt());
      assertEquals(PAST, triggered.dueAt());
      assertFalse(between(PAST, triggered.armedAt()).isNegative());
      assertFalse(
          between(triggered.armedAt(), triggered.firedAt()).isNegative());
      openedAt("r-b", fired);
    }
  }

  @Test
  void theTimeThatIsNotCalculatedLeavesTheActivityAndALineWithoutTheValue() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(timedByTheOrder())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened order = openedAt("pedido", rig.activities().nextProjection());
      workflow.decide(complete(order, Map.of("prazo", SECRET)));
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      workflow.decide(complete(openedAt("a", opened)));
      Projection next = rig.activities().nextProjection();

      openedAt("after", next);
      assertEquals(List.of(), effectsOf(BoundariesArmed.class, opened));
      assertEquals(
          List.of("Tempo da borda não calculado; ela não arma e a atividade"
              + " segue run=r-1 etapa=a borda=b operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith("Tempo da borda"));
      assertTrue(
          log.messages().stream().noneMatch(line -> line.contains(SECRET)));
    }
  }

  @Test
  void theExpressionGivesTheTimeOfTheBoundary() {
    try (WorkflowRig rig = rigOf(timedByTheOrder())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened order = openedAt("pedido", rig.activities().nextProjection());
      workflow.decide(complete(order, Map.of("prazo", "PT45M")));
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);

      BoundaryTriggered triggered = effectOf(BoundaryTriggered.class,
          rig.activities().nextProjection());
      assertEquals(only(opened).dueAt(), triggered.dueAt());
      assertEquals(Duration.ofMinutes(45),
          between(triggered.armedAt(), triggered.dueAt()));
    }
  }

  @Test
  void onATieTheBoundariesFireInTheDrawingOrderAndBeforeTheDeadline() {
    try (WorkflowRig rig = rigOf(guarded(expiring("reassign"),
        nonInterrupting(after("b1", "a", "PT2H")),
        nonInterrupting(after("b2", "a", "PT2H"))))) {
      rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(Duration.ofHours(3));
      Projection first = rig.activities().nextProjection();
      Projection second = rig.activities().nextProjection();
      Projection deadline = rig.activities().nextProjection();

      String due = openedAt("a", opened).dueAt();
      assertEquals(List.of(due, due), duesOf(opened));
      assertEquals("b1", effectOf(BoundaryTriggered.class, first).exception());
      assertEquals("b2",
          effectOf(BoundaryTriggered.class, second).exception());
      assertEquals("r-1/expired-" + TOKEN, deadline.cause());
    }
  }

  @Test
  void theClockRunsInThePauseAndWhatItOpensWaitsAtTheGate() {
    try (WorkflowRig rig = rigOf(
        guarded(human(), after("b", "a", "PT1H")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      workflow.pause();
      rig.activities().nextResult();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      Projection paused = rig.activities().nextProjection();
      Instant resumed = Instant
          .ofEpochMilli(rig.environment().currentTimeMillis());
      workflow.resume();
      rig.activities().nextResult();
      Projection released = rig.activities().nextProjection();

      BoundaryTriggered triggered = effectOf(BoundaryTriggered.class,
          released);
      assertEquals(FIRST_EXPIRY, paused.cause());
      assertEquals(List.of(
          new StepWithdrawn(TOKEN, "a", "a", InterpreterWorkflow.INTERRUPTED),
          new BoundariesArmed(List.of())), paused.effects());
      assertEquals(List.of(triggered, openedAt("r-b", released)),
          released.effects());
      assertEquals(only(opened).dueAt(), triggered.dueAt());
      assertTrue(Instant.parse(triggered.firedAt()).isBefore(resumed));
    }
  }

  @Test
  void theClockGoesOnWithTheIncidentOpenAndEndsIt() {
    try (WorkflowRig rig = rigOf(guarded(expiring("open-incident"),
        after("b", "a", "PT3H")))) {
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      Projection stopped = rig.activities().nextProjection();
      Projection fired = rig.activities().nextProjection();

      String incident = effectOf(IncidentOpened.class, stopped).incident();
      assertEquals(
          new IncidentWithdrawn(TOKEN, incident,
              InterpreterWorkflow.INTERRUPTED),
          effectOf(IncidentWithdrawn.class, fired));
      assertTrue(effectOf(BoundaryTriggered.class, fired).interrupting());
      openedAt("r-b", fired);
    }
  }

  @Test
  void theReassignedTaskKeepsTheInstantOfItsBoundary() {
    try (WorkflowRig rig = rigOf(
        guarded(expiring("reassign"), after("b", "a", "PT3H")))) {
      rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      Projection reassigned = rig.activities().nextProjection();
      Projection fired = rig.activities().nextProjection();

      ArmedBoundaryView before = only(opened);
      ArmedBoundaryView carried = only(reassigned);
      assertEquals(openedAt("a", reassigned).activation(),
          carried.activation());
      assertNotEquals(before.activation(), carried.activation());
      assertEquals(before.dueAt(), carried.dueAt());
      BoundaryTriggered triggered = effectOf(BoundaryTriggered.class, fired);
      assertEquals(before.dueAt(), triggered.dueAt());
      assertEquals(Duration.ofHours(3),
          between(triggered.armedAt(), triggered.dueAt()));
    }
  }

  @Test
  void theBlockShowsItsBoundaryWithoutAnActivationAndEndsWhatIsInside() {
    Node block = RunGraphs.subprocess("sp", around(task("inner")));
    try (WorkflowRig rig = rigOf(
        guarded(block, after("b", "sp", "PT1H")))) {
      rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      Projection fired = rig.activities().nextProjection();

      ArmedBoundaryView armed = only(opened);
      StepOpened inner = openedAt("sp/inner", opened);
      assertEquals("sp", armed.step());
      assertNull(armed.activation());
      assertEquals(
          List.of(new StepWithdrawn(inner.activation(), "sp/inner", "inner",
              InterpreterWorkflow.INTERRUPTED)),
          effectsOf(StepWithdrawn.class, fired));
      assertEquals(List.of(), armedIn(fired));
    }
  }

  /**
   * NOTE: com a atividade em curso, o relógio do servidor de teste acompanha o
   * da máquina, e por isso a borda vence em segundos.
   */
  @Test
  void theClockCancelsTheActivityInCourseAndSaysTheEffectMayHaveHappened() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.hold();
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.withActivityWorker(
            guarded(request("a"), after("b", "a", "PT2S")),
            Semantics.CURRENT, worker)) {
      rig.activities().connection(ERP);
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      worker.nextCall();
      Projection fired = rig.activities().nextProjection();
      worker.release();

      assertEquals(List.of(
          new ActivityCancelled(TOKEN, "a", "a", "Requisição HTTP", null, "b",
              "b", TIMER),
          new StepWithdrawn(TOKEN, "a", "a", InterpreterWorkflow.INTERRUPTED),
          effectOf(BoundaryTriggered.class, fired), openedAt("r-b", fired),
          new BoundariesArmed(List.of())), fired.effects());
      assertEquals(
          List.of("Atividade em curso cancelada pela borda; o efeito pode ter"
              + " ocorrido run=r-1 etapa=a ativação=token-1 borda=b"
              + " gatilho=timer atividade=http.request.v1 operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith("Atividade em curso cancelada"));
    }
  }

  @Test
  void theStepInterruptedInTheLastPassIsNotDecided() {
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), human(), after("b", "a", "PT1H"),
            end("e"), end("x")),
        List.of(link("s", "a"), link("a", "e"), link("b", "x")));
    try (WorkflowRig rig = rigOf(drawing)) {
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      Projection last = rig.activities().nextProjection();

      assertEquals(
          new StepWithdrawn(TOKEN, "a", "a", InterpreterWorkflow.INTERRUPTED),
          last.effects().getFirst());
      effectOf(Finished.class, last);
    }
  }

  @Test
  void theMigratedRunFiresAtTheInstantItAlreadyHadAndNotTwice() {
    try (WorkflowRig rig = rigOf(
        guarded(human(), nonInterrupting(after("aviso", "a", "PT1H")),
            after("prazo", "a", "P9D")))) {
      Instant due = Instant
          .ofEpochMilli(rig.environment().currentTimeMillis())
          .plus(Duration.ofHours(2));
      startResumed(rig, new ResumeEntry("a", "token-7", 8, List.of(),
          Map.of(), Map.of(), null, null, null, Map.of(), List.of(), null,
          List.of(new BoundaryDue("aviso", null),
              new BoundaryDue("prazo", due))));
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);
      Projection fired = rig.activities().nextProjection();

      assertEquals(new ArmedBoundaryView("a", "token-7", "prazo", "prazo",
          TIMER, true, due.toString()), only(opened));
      assertEquals(due.toString(),
          effectOf(BoundaryTriggered.class, fired).dueAt());
      assertEquals(FIRST_EXPIRY, fired.cause());
    }
  }

  @Test
  void theVersionOfAnEarlierSemanticsHasNoClockInTheBoundary() {
    try (WorkflowRig rig = WorkflowRig.of(
        guarded(human(), after("b", "a", "PT1H")),
        BoundaryGraphs.WITHOUT_CLOCKS)) {
      rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(PAST_EVERY_CLOCK);

      assertEquals(List.of(openedAt("a", opened)), opened.effects());
      assertTrue(rig.activities().noProjectionWaiting());
    }
  }
}
