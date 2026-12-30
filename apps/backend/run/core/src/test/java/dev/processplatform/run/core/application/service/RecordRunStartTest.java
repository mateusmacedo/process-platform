package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.assertFails;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static dev.processplatform.run.core.RunSamples.BRUNO;
import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.START_EVENT;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.VERSION;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.approvalForm;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.byAna;
import static dev.processplatform.run.core.RunSamples.context;
import static dev.processplatform.run.core.RunSamples.startRequest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.WorkspaceClosure;
import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.process.graph.domain.model.StartPoint;
import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepOpened;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.Trigger;
import io.smallrye.mutiny.Uni;

class RecordRunStartTest {

  private static final String OPENING = START_EVENT + "/opening";

  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryProcessVersions versions = new InMemoryProcessVersions();
  private final FakeExecutionEngine engine = new FakeExecutionEngine();
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private final RecordRunStart recordRunStart = new RecordRunStart(runs,
      versions, engine, CLOCK, new DeletedWorkspaces(closures, status));
  private final RecordRunStart.Command start = new RecordRunStart.Command(
      startRequest(), context(Actor.of(BRUNO), START_EVENT));

  @Test
  void recordsTheRunAndStartsTheWorkflow() {
    versions.publish(WORKSPACE, VERSION);

    ProcessRun run = await(recordRunStart.execute(start));

    assertEquals(Lifecycle.ACTIVE, run.lifecycle());
    assertEquals(new Revision(1), run.revision());
    assertEquals(List.of("run.started.v1"),
        runs.facts().stream().map(RunFact::type).toList());
    assertEquals(List.of("start r-1 " + OPENING), engine.calls());
    assertEquals(List.of(start.context().correlationId()),
        versions.operations());
  }

  /**
   * NOTE: a execução gravada não guarda o Início do pedido, e por isso a
   * reentrega o leva de novo ao motor.
   */
  @Test
  void theEngineReceivesTheStartOfTheEventInEachDelivery() {
    versions.publish(WORKSPACE, VERSION);
    RecordRunStart.Command byEvent = new RecordRunStart.Command(
        requestAt(new StartPoint.Triggered("pedido", "def-pedido",
            Map.of("numero", 7.0))),
        context(Actor.system(), START_EVENT));

    ProcessRun run = await(recordRunStart.execute(byEvent));
    await(recordRunStart.execute(byEvent));

    assertEquals(Trigger.EVENT, run.trigger());
    assertEquals(List.of("start r-1 " + OPENING + " at pedido",
        "start r-1 " + OPENING + " at pedido"), engine.calls());
  }

  /**
   * NOTE: o motor grava sempre em nome do sistema, que também é o autor do
   * início por evento.
   */
  @Test
  void theFirstWriteOfTheEngineIsNotTakenForTheStartAskedByTheSystem() {
    versions.publish(WORKSPACE, VERSION);
    await(recordRunStart.execute(new RecordRunStart.Command(startRequest(),
        context(Actor.system(), START_EVENT))));

    ProcessRun opened = await(new ProjectRunEffects(runs, CLOCK)
        .execute(new ProjectRunEffects.Command(WORKSPACE, RUN,
            List.of(new StepOpened(TOKEN_1, "n-approve", "Aprovar compra",
                approvalForm(), Optional.empty(), Optional.empty())),
            Optional.empty(),
            context(Actor.system(), engine.openingKey().value()))));

    assertEquals(List.of("n-approve"),
        opened.activations().stream().map(Activation::step).toList());
    assertEquals(2, runs.writes());
  }

  private static StartRequest requestAt(StartPoint start) {
    StartRequest request = startRequest();
    return new StartRequest(request.workspace(), request.run(), request.card(),
        request.board(), request.binding(), request.process(),
        request.milestones(), Trigger.EVENT, request.cardAssignee(),
        request.chain(), start);
  }

  @Test
  void withoutThePublishedVersionTheRunClosesAndTheEngineIsNotCalled() {
    ProcessRun run = await(recordRunStart.execute(start));

    assertTrue(run.isClosed());
    assertEquals(List.of("run.started.v1", "run.closed.v1"),
        runs.facts().stream().map(RunFact::type).toList());
    assertTrue(engine.calls().isEmpty());
  }

  @Test
  void theRedeliveryWritesNothingAndStartsTheWorkflowAgain() {
    versions.publish(WORKSPACE, VERSION);
    await(recordRunStart.execute(start));

    await(recordRunStart.execute(start));

    assertEquals(1, runs.writes());
    assertEquals(
        List.of("start r-1 " + OPENING, "start r-1 " + OPENING),
        engine.calls());
  }

  @Test
  void theRedeliveryOfAClosedRunDoesNotGoToTheEngine() {
    await(recordRunStart.execute(start));

    await(recordRunStart.execute(start));

    assertTrue(engine.calls().isEmpty());
  }

  @Test
  void aRunAwaitingCancellationIsCancelledInTheEngineInsteadOfStarted() {
    runs.put(WORKSPACE, cancellingRun());

    ProcessRun run = await(recordRunStart.execute(start));

    assertEquals(Lifecycle.CANCELLING, run.lifecycle());
    assertEquals(0, runs.writes());
    assertEquals(List.of("cancel r-1"), engine.calls());
  }

  @Test
  void aRunAwaitingCancellationThatNeverReachedTheEngineClosesCancelled() {
    runs.put(WORKSPACE, cancellingRun());
    engine.forgetTheRun();

    await(recordRunStart.execute(start));
    await(recordRunStart.execute(start));

    ProcessRun run = runs.get(WORKSPACE, RUN);
    assertTrue(run.isClosed());
    assertEquals(List.of("run.closed.v1"),
        runs.facts().stream().map(RunFact::type).toList());
    assertEquals(List.of("cancel r-1"), engine.calls());
  }

  private static ProcessRun cancellingRun() {
    return activeRun()
        .requestCancellation(Optional.empty(), byAna("k-cancel")).state();
  }

  @Test
  void twoDeliveriesAtOnceRecordOnceAndBothStartTheWorkflow() {
    versions.publish(WORKSPACE, VERSION);
    runs.interfere(() -> {
      runs.interfere(() -> {
      });
      runs.put(WORKSPACE, activeRun());
    });

    ProcessRun run = await(recordRunStart.execute(start));

    assertEquals(RUN, run.id());
    assertEquals(Revision.unsaved(), run.revision());
    assertTrue(runs.facts().isEmpty());
    assertEquals(List.of("start r-1 " + OPENING), engine.calls());
  }

  private void deleteWorkspace() {
    closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
        "evt-9", CLOCK.instant())).await().indefinitely();
  }

  private void assertNoRunNorTimer(Code expected) {
    versions.publish(WORKSPACE, VERSION);

    assertFails(expected, recordRunStart.execute(start));

    assertEquals(0, runs.writes());
    assertTrue(engine.calls().isEmpty());
  }

  @Test
  void createsNoRunForAMarkedWorkspace() {
    deleteWorkspace();

    assertNoRunNorTimer(Code.WORKSPACE_DELETED);
  }

  @Test
  void createsNoRunForAWorkspaceTheAccessSaysIsDeleted() {
    status.deleted();

    assertNoRunNorTimer(Code.WORKSPACE_DELETED);
  }

  @Test
  void createsNoRunWhileTheStatusIsNotAnswered() {
    status.unavailable();
    versions.publish(WORKSPACE, VERSION);
    Uni<ProcessRun> recording = recordRunStart.execute(start);

    assertThrows(IllegalStateException.class, () -> await(recording));
    assertEquals(0, runs.writes());
    assertTrue(engine.calls().isEmpty());
  }
}
