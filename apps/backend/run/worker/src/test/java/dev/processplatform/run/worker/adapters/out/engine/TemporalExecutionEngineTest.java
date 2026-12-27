package dev.processplatform.run.worker.adapters.out.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.SignalGraphs;
import dev.processplatform.process.graph.domain.model.StartGraphs;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.AdHocVerdict;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CapacityExpiry;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.Decision;
import dev.processplatform.run.core.domain.model.DecisionVerdict;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.MilestoneResult;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.Resolution;
import dev.processplatform.run.core.domain.model.ResolutionKind;
import dev.processplatform.run.core.domain.model.ResolutionRequest;
import dev.processplatform.run.core.domain.model.ResolutionVerdict;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.Signal;
import dev.processplatform.run.core.domain.model.SignalVerdict;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.TaskAssignee;
import dev.processplatform.run.core.domain.model.TaskCandidate;
import dev.processplatform.run.core.domain.model.TaskCandidates;
import dev.processplatform.run.core.domain.model.TaskId;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EngineResult;
import dev.processplatform.run.worker.adapters.in.engine.Projection;
import dev.processplatform.run.worker.adapters.in.engine.RunWorkflow;
import dev.processplatform.run.worker.adapters.in.engine.VersionDocuments;
import dev.processplatform.run.worker.adapters.in.engine.WorkflowRig;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;

class TemporalExecutionEngineTest {

  private static final Duration WAIT = Duration.ofSeconds(10);
  private static final String MILESTONE = "Em análise";
  private static final CommandContext CAUSE = new CommandContext(
      Actor.system(), new IdempotencyKey(WorkflowRig.CAUSE), "hash",
      WorkflowRig.CORRELATION);

  private record Settings(String address, String namespace, String taskQueue,
      Duration drainTimeout) implements TemporalSettings {
  }

  private static TemporalExecutionEngine engineOn(WorkflowRig rig) {
    return new TemporalExecutionEngine(rig.client(), new Settings(
        "localhost:7233", "test", WorkflowRig.QUEUE, Duration.ofSeconds(5)));
  }

  private static CommandContext cause(String eventId) {
    return new CommandContext(Actor.system(), new IdempotencyKey(eventId),
        "hash", WorkflowRig.CORRELATION);
  }

  private static ProcessRun run(String id, List<String> milestones) {
    return run(id, milestones, Optional.empty());
  }

  private static ProcessRun run(String id, List<String> milestones,
      Optional<PersonId> cardAssignee) {
    WorkspaceId workspace = new WorkspaceId(WorkflowRig.WORKSPACE);
    ProcessRef process = new ProcessRef("p-buy", 2);
    StartRequest request = new StartRequest(workspace, new RunId(id),
        new CardId("c-1"), new BoardId("b-1"), new BindingRef("k-buy", 1),
        process, milestones, Trigger.COLUMN, cardAssignee);
    return ProcessRun.start(request,
        Optional.of(new PublishedVersion(process, "Compras", true)),
        new Authorship(workspace, Actor.system(),
            new IdempotencyKey(WorkflowRig.CAUSE), Instant.EPOCH))
        .state();
  }

  private static Decision complete(String activation, String step) {
    return new Decision(new TaskId("r-1." + activation),
        new ActivationId(activation), step, Decision.Action.COMPLETE,
        List.of(), Map.of(), Optional.empty(), Optional.empty(),
        Actor.system());
  }

  private static DecisionVerdict deliver(TemporalExecutionEngine engine,
      ProcessRun run, Decision decision, String eventId) {
    return engine.deliver(run, decision, new IdempotencyKey(eventId)).await()
        .atMost(WAIT);
  }

  private static SignalVerdict signal(TemporalExecutionEngine engine,
      ProcessRun run, Signal signal, String eventId) {
    return engine.signal(run, signal, new IdempotencyKey(eventId)).await()
        .atMost(WAIT);
  }

  /** O veredito do motor ou a falha que ele lançou. */
  private static Object outcomeOf(Supplier<Object> call) {
    try {
      return call.get();
    } catch (RuntimeException failure) {
      return failure;
    }
  }

  private static StepOpened startedStep(WorkflowRig rig) {
    return assertInstanceOf(StepOpened.class,
        rig.activities().nextProjection().effects().get(0));
  }

  @Test
  void startsTheWorkflowWithTheCardAssigneeOfTheRun() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.ASSIGNEE,
        new Assignee("card-assignee", null));
    try (WorkflowRig rig = WorkflowRig.of(around(human))) {
      TemporalExecutionEngine engine = engineOn(rig);

      engine.start(run("r-1", List.of(), Optional.of(new PersonId("p-bia"))),
          CAUSE).await().atMost(WAIT);

      assertEquals(new EffectView.AssigneeView("person", "p-bia"),
          startedStep(rig).assignee());
    }
  }

  @Test
  void startsTheWorkflowAtTheStartOfTheEventWithItsValues() {
    Graph drawing = StartGraphs.alternatives(StartGraphs.plain("s"),
        SignalGraphs.capturing(StartGraphs.byMessage("sm", "pedido"),
            "pedido"));
    try (WorkflowRig rig = WorkflowRig.of(drawing, Semantics.CURRENT)) {
      TemporalExecutionEngine engine = engineOn(rig);

      engine.startAt(run("r-1", List.of()), CAUSE,
          StartGraphs.by("sm", Map.of("numero", 7.0, "cliente", "Ana")))
          .await().atMost(WAIT);
      Projection started = rig.activities().nextProjection();

      assertEquals(
          new EffectView.StartTaken("sm", "sm", "message",
              MessageGraphs.ORDER),
          started.effects().get(0));
      assertEquals(Map.of("pedido.numero", 7.0, "pedido.cliente", "Ana"),
          started.steps().data().get("sm").values());
    }
  }

  @Test
  void startsOneWorkflowPerRunWithTheWorkspaceToSearchBy() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun run = run("r-1", List.of());

      engine.start(run, CAUSE).await().atMost(WAIT);
      engine.start(run, CAUSE).await().atMost(WAIT);
      Projection first = rig.activities().nextProjection();

      assertEquals(1, rig.activities().loads().size());
      assertEquals(WorkflowRig.CAUSE, first.cause());
      assertEquals(WorkflowRig.WORKSPACE, rig.stub("r-1").describe()
          .getTypedSearchAttributes().get(TemporalExecutionEngine.WORKSPACE));
      assertInstanceOf(EngineState.Running.class,
          engine.describe(run).await().atMost(WAIT));
    }
  }

  @Test
  void keepsTheKeysOfTheCauseInTheStartOfTheWorkflow() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")));
        CapturedLog log = CapturedLog.of(TemporalExecutionEngine.class)) {
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun run = run("r-1", List.of());

      engine.start(run, CAUSE).await().atMost(WAIT);
      engine.start(run, CAUSE).await().atMost(WAIT);

      log.assertCorrelated("Workflow iniciado", WorkflowRig.WORKSPACE,
          WorkflowRig.CORRELATION);
      log.assertCorrelated("Workflow já iniciado", WorkflowRig.WORKSPACE,
          WorkflowRig.CORRELATION);
      assertEquals("r-1", log.lineStartingWith("Workflow iniciado")
          .getMdc(LogContext.RUN_ID));
    }
  }

  @Test
  void keepsTheKeysOfTheCauseInTheRequestsThatChangeNothing() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")));
        CapturedLog log = CapturedLog.of(TemporalExecutionEngine.class)) {
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun run = run("r-1", List.of());
      engine.start(run, CAUSE).await().atMost(WAIT);
      rig.activities().nextProjection();

      engine.terminate(run, "migrated", CAUSE).await().atMost(WAIT);
      engine.terminate(run, "migrated", CAUSE).await().atMost(WAIT);
      engine.cancel(run, CAUSE).await().atMost(WAIT);
      engine.cancel(run("r-never", List.of()), CAUSE).await().atMost(WAIT);
      engine.pause(run, CAUSE).await().atMost(WAIT);

      assertToldOnceWithTheKeys(log, "r-1",
          "Workflow já encerrado ou desconhecido; o encerramento");
      assertToldOnceWithTheKeys(log, "r-1",
          "Workflow encerrado; o cancelamento");
      assertToldOnceWithTheKeys(log, "r-never", "Workflow nunca iniciado");
      assertToldOnceWithTheKeys(log, "r-1", "Workflow encerrado; o pedido");
    }
  }

  private static void assertToldOnceWithTheKeys(CapturedLog log, String run,
      String start) {
    assertEquals(1, log.messagesStartingWith(start).size());
    assertTrue(
        log.messagesStartingWith(start).getFirst().endsWith("run=" + run));
    log.assertCorrelated(start, WorkflowRig.WORKSPACE,
        WorkflowRig.CORRELATION);
    assertEquals(run,
        log.lineStartingWith(start).getMdc(LogContext.RUN_ID));
  }

  @Test
  void deliversTheDecisionAndTranslatesTheRefusalOfTheValidator() {
    Graph twoSteps = graph(
        List.of(node("s", NodeKind.START), task("t"), task("u"), end("e")),
        List.of(link("s", "t"), link("t", "u"), link("u", "e")));
    try (WorkflowRig rig = WorkflowRig.of(twoSteps)) {
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun run = run("r-1", List.of());
      engine.start(run, CAUSE).await().atMost(WAIT);
      StepOpened opened = startedStep(rig);

      DecisionVerdict gone = deliver(engine, run, complete("token-99", "t"),
          "e-0");
      engine.pause(run, CAUSE).await().atMost(WAIT);
      rig.activities().nextResult();
      DecisionVerdict paused = deliver(engine, run,
          complete(opened.activation(), "t"), "e-1");
      engine.resume(run, CAUSE).await().atMost(WAIT);
      rig.activities().nextResult();
      Decision invalid = new Decision(new TaskId("r-1.x"),
          new ActivationId(opened.activation()), "t", Decision.Action.CHOOSE,
          List.of("out"), Map.of(), Optional.empty(), Optional.empty(),
          Actor.system());
      Object invalidOutcome = outcomeOf(
          () -> deliver(engine, run, invalid, "e-3"));
      DecisionVerdict accepted = deliver(engine, run,
          complete(opened.activation(), "t"), "e-2");
      DecisionVerdict repeated = deliver(engine, run,
          complete(opened.activation(), "t"), "e-2");

      assertEquals(new DecisionVerdict.Rejected(
          DecisionVerdict.Rejected.Reason.STEP_ALREADY_RESOLVED), gone);
      assertEquals(new DecisionVerdict.Rejected(
          DecisionVerdict.Rejected.Reason.RUN_PAUSED), paused);
      assertEquals(new DecisionVerdict.Accepted(), accepted);
      assertEquals(new DecisionVerdict.Accepted(), repeated);
      assertEquals("e-2", rig.activities().nextProjection().cause());
      DecisionVerdict.Rejected invalidVerdict = assertInstanceOf(
          DecisionVerdict.Rejected.class, invalidOutcome,
          () -> "veio " + invalidOutcome);
      assertEquals(DecisionVerdict.Rejected.Reason.INVALID_DECISION,
          invalidVerdict.reason());
      assertTrue(invalidVerdict.message().isPresent());
    }
  }

  @Test
  void deliversTheSignalOnceAndTranslatesTheRefusalOfTheValidator() {
    Node wait = node("w", NodeKind.WAIT_EVENT).with(NodeField.EVENT_NAME,
        "pago");
    Graph waiting = graph(
        List.of(node("s", NodeKind.START), wait, task("t"), end("e")),
        List.of(link("s", "w"), link("w", Ports.RECEIVED, "t"),
            link("t", "e")));
    try (WorkflowRig rig = WorkflowRig.of(waiting, Semantics.CURRENT)) {
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun run = run("r-1", List.of());
      engine.start(run, CAUSE).await().atMost(WAIT);
      EffectView.SignalWaitStarted started = assertInstanceOf(
          EffectView.SignalWaitStarted.class,
          rig.activities().nextProjection().effects().get(0));
      ActivationId activation = new ActivationId(started.activation());
      Signal paid = new Signal(new IdempotencyKey("k-1"), activation, "pago");

      SignalVerdict wrong = signal(engine, run,
          new Signal(new IdempotencyKey("k-0"), activation, "outro"), "e-0");
      SignalVerdict accepted = signal(engine, run, paid, "e-1");
      Projection delivered = rig.activities().nextProjection();
      SignalVerdict repeated = signal(engine, run, paid, "e-1");
      StepOpened next = assertInstanceOf(StepOpened.class,
          delivered.effects().get(1));
      deliver(engine, run, complete(next.activation(), "t"), "e-2");
      rig.stub("r-1").getResult(Object.class);

      assertEquals(new SignalVerdict.Rejected(
          SignalVerdict.Rejected.Reason.ACTIVATION_NOT_WAITING), wrong);
      assertEquals(new SignalVerdict.Accepted(), accepted);
      assertEquals(new SignalVerdict.Accepted(), repeated);
      assertEquals("e-1", delivered.cause());
      assertTrue(rig.activities().noSignalRejectionWaiting());
    }
  }

  private static AdHocVerdict adHoc(TemporalExecutionEngine engine,
      ProcessRun run, AdHocCommand asked, String delivery) {
    return engine.adHoc(run, asked, new IdempotencyKey(delivery)).await()
        .atMost(WAIT);
  }

  private static AdHocCommand.Open asked(String request) {
    return new AdHocCommand.Open(new IdempotencyKey(request),
        "Ligar para o cliente", Optional.of("Confirme o endereço."),
        Optional.of(Instant.parse("2026-12-28T12:00:00Z")),
        new TaskCandidates(List.of(
            new TaskCandidate(TaskCandidate.Kind.GROUP, "g-vendas"))));
  }

  private static AdHocCommand.Cancel cancelled(String request,
      String activation) {
    return new AdHocCommand.Cancel(new IdempotencyKey(request),
        new ActivationId(activation));
  }

  @Test
  void opensAndCancelsTheAdHocActivityOnceAndTranslatesTheRefusals() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun run = run("r-1", List.of());
      engine.start(run, CAUSE).await().atMost(WAIT);
      StepOpened step = startedStep(rig);

      AdHocVerdict accepted = adHoc(engine, run, asked("k-1"), "e-1");
      Projection opened = rig.activities().nextProjection();
      AdHocVerdict repeated = adHoc(engine, run, asked("k-1"), "e-1");
      AdHocVerdict unknown = adHoc(engine, run,
          cancelled("k-2", "ad-hoc-9"), "e-2");
      AdHocVerdict gone = adHoc(engine, run, cancelled("k-3", "ad-hoc-1"),
          "e-3");
      Projection withdrawn = rig.activities().nextProjection();
      deliver(engine, run, complete(step.activation(), "t"), "e-4");
      rig.stub("r-1").getResult(Object.class);
      AdHocVerdict late = adHoc(engine, run, asked("k-4"), "e-5");

      assertEquals(new AdHocVerdict.Accepted(), accepted);
      assertEquals(new AdHocVerdict.Accepted(), repeated);
      assertEquals(new AdHocVerdict.Accepted(), gone);
      assertEquals(new AdHocVerdict.Rejected(
          AdHocVerdict.Rejected.Reason.ACTIVATION_NOT_WAITING), unknown);
      assertEquals(new AdHocVerdict.Rejected(
          AdHocVerdict.Rejected.Reason.RUN_CLOSED), late);
      StepOpened adHoc = assertInstanceOf(StepOpened.class,
          opened.effects().get(0));
      assertEquals("e-1", opened.cause());
      assertEquals("2026-12-28T12:00:00Z", adHoc.dueAt());
      assertEquals(
          List.of(new EffectView.AssigneeView("group", "g-vendas")),
          adHoc.candidates());
      assertEquals("e-3", withdrawn.cause());
    }
  }

  @Test
  void aRequestBeforeTheRunStartsIsAFailureSoThatTheMessageReturns() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun run = run("r-1", List.of());
      rig.activities().holdLoads();
      engine.start(run, CAUSE).await().atMost(WAIT);

      Object early = outcomeOf(
          () -> adHoc(engine, run, asked("k-1"), "e-1"));
      rig.activities().releaseLoads();
      startedStep(rig);

      assertInstanceOf(WorkflowUpdateException.class, early);
    }
  }

  @Test
  void aSignalAfterTheEndIsRefusedAsClosed() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun run = run("r-1", List.of());
      engine.start(run, CAUSE).await().atMost(WAIT);
      StepOpened opened = startedStep(rig);
      deliver(engine, run, complete(opened.activation(), "t"), "e-1");
      rig.activities().nextProjection();
      rig.stub("r-1").getResult(Object.class);

      SignalVerdict late = signal(engine, run,
          new Signal(new IdempotencyKey("k-1"),
              new ActivationId(opened.activation()), "pago"),
          "e-2");

      assertEquals(new SignalVerdict.Rejected(
          SignalVerdict.Rejected.Reason.RUN_CLOSED), late);
    }
  }

  @Test
  void aDecisionAfterTheEndIsRefusedAsClosed() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun run = run("r-1", List.of());
      engine.start(run, CAUSE).await().atMost(WAIT);
      StepOpened opened = startedStep(rig);
      deliver(engine, run, complete(opened.activation(), "t"), "e-1");
      rig.activities().nextProjection();
      rig.stub("r-1").getResult(Object.class);

      DecisionVerdict late = deliver(engine, run,
          complete(opened.activation(), "t"), "e-2");

      assertEquals(new DecisionVerdict.Rejected(
          DecisionVerdict.Rejected.Reason.RUN_CLOSED), late);
      assertEquals(Closing.Cause.COMPLETED,
          assertInstanceOf(EngineState.Closed.class,
              engine.describe(run).await().atMost(WAIT)).cause());
    }
  }

  @Test
  void confirmsTheMilestoneOnceAndIgnoresAClosedWorkflow() {
    try (WorkflowRig rig = WorkflowRig.of(
        around(task("t").with(NodeField.MILESTONE, MILESTONE)))) {
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun run = run("r-1", List.of(MILESTONE));
      engine.start(run, CAUSE).await().atMost(WAIT);
      rig.activities().nextProjection();
      MilestoneResult applied = new MilestoneResult(MILESTONE,
          MilestoneResult.Result.APPLIED, "col-1", Optional.empty());

      engine.confirmMilestone(run, applied, cause("e-applied"))
          .await().atMost(WAIT);
      Projection settled = rig.activities().nextProjection();
      engine.cancel(run, CAUSE).await().atMost(WAIT);
      rig.activities().nextResult();
      WorkflowStub cancelled = rig.stub("r-1");
      assertThrows(WorkflowFailedException.class,
          () -> cancelled.getResult(Object.class));
      engine.confirmMilestone(run, applied, cause("e-late"))
          .await().atMost(WAIT);
      boolean known = engine.cancel(run, CAUSE).await().atMost(WAIT);

      assertTrue(known);
      assertEquals("e-applied", settled.cause());
      assertInstanceOf(EffectView.MilestoneSettled.class,
          settled.effects().get(0));
      assertEquals(Closing.Cause.CANCELLED,
          assertInstanceOf(EngineState.Closed.class,
              engine.describe(run).await().atMost(WAIT)).cause());
    }
  }

  @Test
  void tellsThatItDoesNotKnowARunWhoseWorkflowNeverStarted() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      TemporalExecutionEngine engine = engineOn(rig);

      boolean known = engine.cancel(run("r-never", List.of()), CAUSE)
          .await().atMost(WAIT);

      assertFalse(known);
    }
  }

  @Test
  void describesThePauseAndTheFailureOfTheWorkflow() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")));
        WorkflowRig missing = new WorkflowRig(VersionDocuments.missing())) {
      TemporalExecutionEngine engine = engineOn(rig);
      TemporalExecutionEngine failing = engineOn(missing);
      ProcessRun run = run("r-1", List.of());
      engine.start(run, CAUSE).await().atMost(WAIT);
      rig.activities().nextProjection();
      failing.start(run, CAUSE).await().atMost(WAIT);
      EngineResult closed = missing.activities().nextResult();
      missing.stub("r-1").getResult(Object.class);

      engine.pause(run, CAUSE).await().atMost(WAIT);
      rig.activities().nextResult();
      engine.pause(run("r-never", List.of()), CAUSE).await()
          .atMost(WAIT);

      assertInstanceOf(EngineState.Paused.class,
          engine.describe(run).await().atMost(WAIT));
      rig.stub("r-1").terminate("teste");
      EngineState.Closed terminated = assertInstanceOf(
          EngineState.Closed.class, engine.describe(run).await().atMost(WAIT));
      assertEquals(Closing.Cause.FAILED, terminated.cause());
      assertEquals(Optional.of("A execução foi encerrada no motor."),
          terminated.reason());
      EngineState.Closed failed = assertInstanceOf(EngineState.Closed.class,
          failing.describe(run).await().atMost(WAIT));
      assertEquals(Closing.Cause.FAILED, failed.cause());
      assertEquals(Optional.of(closed.reason()), failed.reason());
    }
  }

  @Test
  void describesTheRunThatItsCallerEndedAsCancelledWithTheReason() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun run = run("r-1", List.of());
      engine.start(run, CAUSE).await().atMost(WAIT);
      rig.activities().nextProjection();

      rig.client().newWorkflowStub(RunWorkflow.class, "r-1")
          .terminate("r-0");
      EngineResult closed = rig.activities().nextResult();
      rig.stub("r-1").getResult(Object.class);
      EngineState.Closed ended = assertInstanceOf(EngineState.Closed.class,
          engine.describe(run).await().atMost(WAIT));

      assertEquals(Closing.Cause.CANCELLED, ended.cause());
      assertEquals(Optional.empty(), ended.outcome());
      assertEquals(Optional.of(closed.reason()), ended.reason());
    }
  }

  private static ResolutionVerdict resolve(TemporalExecutionEngine engine,
      ProcessRun run, Resolution resolution, String eventId) {
    return engine.resolve(run, resolution, new IdempotencyKey(eventId))
        .await().atMost(WAIT);
  }

  private static Resolution resolution(EffectView.IncidentOpened incident,
      ResolutionKind kind, Optional<TaskAssignee> assignee) {
    return new Resolution(new IncidentId(incident.incident()),
        new ActivationId(incident.activation()), new ResolutionRequest(kind,
            Optional.empty(), Map.of(), assignee, Optional.of("nota")));
  }

  @Test
  void expiresTheCapacityWaitAndDeliversTheResolutionOnce() {
    try (WorkflowRig rig = WorkflowRig.of(
        around(task("t").with(NodeField.MILESTONE, MILESTONE)))) {
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun run = run("r-1", List.of(MILESTONE));
      engine.start(run, CAUSE).await().atMost(WAIT);
      rig.activities().nextProjection();

      engine.expireCapacityWait(run, new CapacityExpiry(MILESTONE, "col-1"),
          cause("e-expired")).await().atMost(WAIT);
      EffectView.IncidentOpened incident = assertInstanceOf(
          EffectView.IncidentOpened.class,
          rig.activities().nextProjection().effects().get(0));
      Resolution skip = resolution(incident, ResolutionKind.SKIP,
          Optional.empty());
      ResolutionVerdict notAllowed = resolve(engine, run,
          resolution(incident, ResolutionKind.REASSIGN,
              Optional.of(new TaskAssignee(TaskAssignee.Kind.ROLE, "r-1"))),
          "e-0");
      ResolutionVerdict accepted = resolve(engine, run, skip, "e-1");
      Projection skipped = rig.activities().nextProjection();
      ResolutionVerdict repeated = resolve(engine, run, skip, "e-1");
      ResolutionVerdict again = resolve(engine, run, skip, "e-2");

      assertEquals(new ResolutionVerdict.Rejected(
          ResolutionVerdict.Rejected.Reason.INVALID_RESOLUTION,
          Optional.of("O incidente não aceita essa resolução.")), notAllowed);
      assertEquals(new ResolutionVerdict.Accepted(), accepted);
      assertEquals(new ResolutionVerdict.Accepted(), repeated);
      assertEquals(new ResolutionVerdict.Rejected(
          ResolutionVerdict.Rejected.Reason.INCIDENT_RESOLVED,
          Optional.empty()), again);
      assertEquals("e-1", skipped.cause());
    }
  }

  @Test
  void aResolutionAndAnExpiryAfterTheEndAreRefusedOrIgnored() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      TemporalExecutionEngine engine = engineOn(rig);
      ProcessRun run = run("r-1", List.of());
      engine.start(run, CAUSE).await().atMost(WAIT);
      StepOpened opened = startedStep(rig);
      deliver(engine, run, complete(opened.activation(), "t"), "e-1");
      rig.activities().nextProjection();
      rig.stub("r-1").getResult(Object.class);

      ResolutionVerdict late = resolve(engine, run,
          new Resolution(new IncidentId("incident-1"),
              new ActivationId(opened.activation()),
              new ResolutionRequest(ResolutionKind.RETRY, Optional.empty(),
                  Map.of(), Optional.empty(), Optional.empty())),
          "e-2");
      engine.expireCapacityWait(run, new CapacityExpiry(MILESTONE, "col-1"),
          cause("e-3")).await().atMost(WAIT);

      assertEquals(new ResolutionVerdict.Rejected(
          ResolutionVerdict.Rejected.Reason.RUN_CLOSED, Optional.empty()),
          late);
    }
  }
}
