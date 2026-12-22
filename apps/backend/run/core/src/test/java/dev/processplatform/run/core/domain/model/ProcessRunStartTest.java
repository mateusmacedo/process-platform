package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.BINDING;
import static dev.processplatform.run.core.RunSamples.BOARD;
import static dev.processplatform.run.core.RunSamples.BRUNO;
import static dev.processplatform.run.core.RunSamples.CARD;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.PROCESS;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.START_EVENT;
import static dev.processplatform.run.core.RunSamples.VERSION;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.by;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static dev.processplatform.run.core.RunSamples.startRequest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.RunFact.RunClosed;
import dev.processplatform.run.core.domain.model.RunFact.RunStarted;

class ProcessRunStartTest {

  @Test
  void startsActiveWithTheReservationTheVersionAndTheLinkedMilestones() {
    Change<ProcessRun> started = ProcessRun.start(startRequest(),
        Optional.of(VERSION), by(Actor.of(BRUNO), START_EVENT));

    ProcessRun run = started.state();
    assertEquals(RUN, run.id());
    assertEquals(WORKSPACE, run.workspace());
    assertEquals(CARD, run.card());
    assertEquals(BOARD, run.board());
    assertEquals(PROCESS, run.process());
    assertEquals(Optional.of("Compras"), run.processName());
    assertEquals(BINDING, run.binding());
    assertEquals(List.of("approved", "delivered"), run.milestones());
    assertEquals(Trigger.COLUMN, run.trigger());
    assertEquals(Optional.empty(), run.cardAssignee());
    assertEquals(Actor.of(BRUNO), run.startedBy());
    assertEquals(NOW, run.startedAt());
    assertEquals(Lifecycle.ACTIVE, run.lifecycle());
    assertTrue(run.activations().isEmpty());
    assertEquals(Revision.unsaved(), run.revision());
    assertEquals(List.of(new RunStarted(occurrence("p-bruno", START_EVENT),
        "c-1", "b-1", "p-buy", 2, "k-buy", 3, "column")), started.facts());
  }

  @Test
  void keepsTheCardAssigneeOfTheRequest() {
    StartRequest base = startRequest();
    PersonId assignee = new PersonId("p-ana");
    StartRequest request = new StartRequest(base.workspace(), base.run(),
        base.card(), base.board(), base.binding(), base.process(),
        base.milestones(), base.trigger(), Optional.of(assignee));

    ProcessRun run = ProcessRun.start(request, Optional.of(VERSION),
        by(Actor.of(BRUNO), START_EVENT)).state();

    assertEquals(Optional.of(assignee), run.cardAssignee());
  }

  @Test
  void startsClosedWithFailureWhenTheVersionIsNotPublished() {
    Change<ProcessRun> started = ProcessRun.start(startRequest(),
        Optional.empty(), by(Actor.of(BRUNO), START_EVENT));

    ProcessRun run = started.state();
    String reason = "A versão publicada do processo não foi encontrada.";
    assertEquals(Lifecycle.CLOSED, run.lifecycle());
    assertEquals(Optional.empty(), run.processName());
    assertEquals(Optional.of(new Closing(Closing.Cause.FAILED,
        Optional.empty(), Optional.of(reason), NOW)), run.closing());
    assertEquals(new RunClosed(occurrence("system", START_EVENT), "c-1",
        "b-1", "failed", Optional.empty(), Optional.of(reason)),
        started.facts().get(1));
  }

  @Test
  void startsClosedWithFailureWhenTheVersionIsDeactivated() {
    PublishedVersion deactivated = new PublishedVersion(PROCESS, "Compras",
        false);

    Change<ProcessRun> started = ProcessRun.start(startRequest(),
        Optional.of(deactivated), by(Actor.of(BRUNO), START_EVENT));

    ProcessRun run = started.state();
    String reason = "A versão publicada do processo está desativada.";
    assertEquals(Lifecycle.CLOSED, run.lifecycle());
    assertEquals(Optional.of("Compras"), run.processName());
    assertEquals(Optional.of(new Closing(Closing.Cause.FAILED,
        Optional.empty(), Optional.of(reason), NOW)), run.closing());
    assertEquals(new RunClosed(occurrence("system", START_EVENT), "c-1",
        "b-1", "failed", Optional.empty(), Optional.of(reason)),
        started.facts().get(1));
  }

  @Test
  void onlyAClosedRunHasAClosing() {
    ProcessRun run = activeRun();
    Optional<Closing> closing = Optional.of(new Closing(Closing.Cause.FAILED,
        Optional.empty(), Optional.empty(), NOW));
    Optional<Intervention> pending = run.pending();

    assertThrows(IllegalArgumentException.class,
        () -> withState(run, Lifecycle.ACTIVE, pending, closing));
  }

  @Test
  void eachLifecycleAwaitsOnlyItsOwnRequest() {
    ProcessRun run = activeRun();
    Optional<Intervention> resume = Optional.of(new Intervention(
        Intervention.Kind.RESUME, Actor.system(), Optional.empty(),
        new IdempotencyKey("k-1"), NOW));
    Optional<Intervention> cancel = Optional.of(new Intervention(
        Intervention.Kind.CANCEL, Actor.system(), Optional.empty(),
        new IdempotencyKey("k-1"), NOW));
    Optional<Closing> closing = Optional.of(new Closing(Closing.Cause.FAILED,
        Optional.empty(), Optional.empty(), NOW));
    Optional<Closing> notClosed = Optional.empty();

    assertThrows(IllegalArgumentException.class,
        () -> withState(run, Lifecycle.ACTIVE, resume, notClosed));
    assertThrows(IllegalArgumentException.class,
        () -> withState(run, Lifecycle.CLOSED, cancel, closing));
  }

  /** A mesma execução com outro ciclo, outro pedido e outro encerramento. */
  private static ProcessRun withState(ProcessRun run, Lifecycle lifecycle,
      Optional<Intervention> pending, Optional<Closing> closing) {
    return new ProcessRun(run.id(), run.workspace(), run.card(), run.board(),
        run.process(), run.processName(), run.binding(), run.milestones(),
        run.trigger(), run.cardAssignee(), run.startedBy(), run.startedAt(),
        lifecycle,
        run.activations(), List.of(), run.steps(), pending, closing,
        run.revision(), Optional.empty(), run.chain());
  }
}
