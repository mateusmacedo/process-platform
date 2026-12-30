package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.application.service.NoWorkspaceDeleted;
import static dev.processplatform.run.worker.FlociRuns.MILESTONE;
import static dev.processplatform.run.worker.FlociRuns.WAIT;
import static dev.processplatform.run.worker.FlociRuns.command;
import static dev.processplatform.run.worker.FlociRuns.completion;
import static dev.processplatform.run.worker.FlociRuns.milestoneApplied;
import static dev.processplatform.run.worker.FlociRuns.polled;
import static dev.processplatform.run.worker.FlociRuns.timelineOf;
import static dev.processplatform.run.worker.FlociRuns.waitFor;
import static dev.processplatform.run.worker.FlociRuns.workspace;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.application.service.FakeExecutionEngine;
import dev.processplatform.run.core.application.service.InterventionRequest;
import dev.processplatform.run.core.application.service.RecordRunStart;
import dev.processplatform.run.core.application.service.RequestCancellation;
import dev.processplatform.run.core.application.service.RunTarget;
import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceGrants;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.ProcessVersions;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;
import dev.processplatform.run.worker.FlociProfile;
import dev.processplatform.run.worker.FlociRuns;
import dev.processplatform.run.worker.adapters.in.engine.InterpreterWorkflow;
import dev.processplatform.run.worker.adapters.in.engine.RunActivities;
import dev.processplatform.run.worker.adapters.out.engine.TemporalExecutionEngine;
import dev.processplatform.run.worker.adapters.out.engine.TemporalSettings;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.smallrye.mutiny.Uni;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import io.temporal.client.WorkflowStub;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import jakarta.inject.Inject;

/**
 * Recuperação contra o Floci e o Temporal local: cada mensagem da fila de
 * entrada do {@code run} entregue de novo (o início, a resposta do marco e a
 * decisão) e o worker reiniciado no meio da execução produzem um efeito só; e
 * o cancelamento de uma execução cujo workflow nunca começou a fecha, em
 * qualquer ordem de chegada do início e do cancelamento.
 *
 * <p>
 * NOTE: as mensagens vão direto à rota do tipo, como o driver da fila as
 * entregaria, sem passar pelo barramento compartilhado. O reinício usa uma
 * fila de tarefas própria, servida por um worker que o teste liga e desliga,
 * para não parar o worker da aplicação, que as outras classes usam.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
class FlociRecoveryTest {

  private static final String RESTART_QUEUE = "run-worker-floci-restart";
  private static final WorkflowExecutionStatus RUNNING = WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING;
  private static final Duration SETTLE = Duration.ofSeconds(2);
  private static final Grants MANAGER = workspace -> Uni.createFrom()
      .item(new WorkspaceGrants(workspace, new PersonId(FlociRuns.PERSON),
          Set.of(RunPermission.MANAGE)));

  @Inject
  StartRequestedRoute start;

  @Inject
  TaskDecidedRoute decisions;

  @Inject
  MilestoneAppliedRoute milestones;

  @Inject
  InboxRoutes routes;

  @Inject
  Runs runs;

  @Inject
  RunTimeline timeline;

  @Inject
  ProcessVersions versions;

  @Inject
  RunActivities activities;

  @Inject
  WorkflowClient client;

  @Inject
  TemporalSettings settings;

  private final List<RunId> started = new ArrayList<>();
  private final List<WorkerFactory> workers = new ArrayList<>();

  private record RestartSettings(String address, String namespace,
      String taskQueue, Duration drainTimeout) implements TemporalSettings {
  }

  @AfterEach
  void stopWhatTheTestStarted() {
    for (WorkerFactory worker : workers) {
      worker.shutdownNow();
    }
    for (RunId run : started) {
      if (running(run)) {
        client.newUntypedWorkflowStub(run.value())
            .terminate("fim do flociTest de recuperação");
      }
    }
  }

  private boolean running(RunId run) {
    try {
      return statusOf(run) == RUNNING;
    } catch (WorkflowNotFoundException neverStarted) {
      return false;
    }
  }

  private RunId newRun() {
    RunId run = new RunId(UUID.randomUUID().toString());
    started.add(run);
    return run;
  }

  private static void deliver(InboxRoute route, InboxMessage message) {
    route.deliver(message).await().atMost(WAIT);
  }

  private ProcessRun startedWith(RunId run, List<String> linked) {
    deliver(start, FlociRuns.start(run.value(), linked));
    return waitFor(runs, run, found -> !found.activations().isEmpty());
  }

  private ProcessRun current(RunId run) {
    return runs.find(workspace(), run).await().atMost(WAIT);
  }

  /** A execução espera a pessoa na etapa (e não o marco dela). */
  private static Predicate<ProcessRun> waitingOn(String step) {
    return run -> run.activations().stream()
        .anyMatch(activation -> step.equals(activation.step())
            && activation.waiting() == Activation.Waiting.PERSON);
  }

  private long count(RunId run, String type) {
    return timelineOf(timeline, run).stream().filter(type::equals).count();
  }

  /**
   * WHY: o Floci mostra a transação de uma projeção item a item, e a linha do
   * tempo vem por último; a reentrega real chega depois do tempo de
   * visibilidade da fila, com a transação inteira gravada. Por isso o teste
   * espera o último fato da primeira entrega antes de entregar de novo.
   */
  private void awaitFacts(RunId run, String type, long expected) {
    polled(() -> count(run, type), found -> found >= expected, WAIT);
  }

  /**
   * A janela em que a reentrega teria efeito: termina antes se a projeção
   * mudar, e o teste confere que ela não mudou.
   */
  private void settle(RunId run) {
    Revision before = current(run).revision();
    polled(() -> current(run).revision(), latest -> !latest.equals(before),
        SETTLE);
  }

  private WorkflowExecutionStatus statusOf(RunId run) {
    return client.newUntypedWorkflowStub(run.value()).describe().getStatus();
  }

  /**
   * O estado do workflow depois que ele termina: a última atividade fecha a
   * projeção um pouco antes de o workflow concluir.
   */
  private WorkflowExecutionStatus finalStatusOf(RunId run) {
    return polled(() -> statusOf(run), status -> status != RUNNING, WAIT);
  }

  private WorkerFactory restartWorker() {
    WorkerFactory factory = WorkerFactory.newInstance(client);
    Worker worker = factory.newWorker(RESTART_QUEUE);
    worker.registerWorkflowImplementationTypes(InterpreterWorkflow.class);
    worker.registerActivitiesImplementations(activities);
    factory.start();
    workers.add(factory);
    return factory;
  }

  private StartRequestedRoute startOnTheRestartQueue() {
    TemporalSettings restart = new RestartSettings(settings.address(),
        settings.namespace(), RESTART_QUEUE, settings.drainTimeout());
    return new StartRequestedRoute(new RecordRunStart(runs, versions,
        new TemporalExecutionEngine(client, restart), Clock.systemUTC(),
        NoWorkspaceDeleted.check()));
  }

  private StartRequestedRoute startThatNeverReachesTheEngine() {
    return new StartRequestedRoute(new RecordRunStart(runs, versions,
        new FakeExecutionEngine(), Clock.systemUTC(),
        NoWorkspaceDeleted.check()));
  }

  private ProcessRun requestCancellation(RunId run) {
    InterventionRequest request = new InterventionRequest(
        new RunTarget(workspace(), run), Optional.of("Início preso na fila"),
        new CommandRequest(new IdempotencyKey("prove-" + UUID.randomUUID()),
            "prove-hash", "prove-" + run.value()));
    return new RequestCancellation(MANAGER, runs, Clock.systemUTC())
        .execute(request).await().atMost(WAIT);
  }

  private void deliverCancellation(RunId run) {
    deliver(routes.find("run.cancel-requested.v1").orElseThrow(),
        command("run.cancel-requested.v1", run.value()));
  }

  private static void drain(WorkerFactory worker) {
    worker.shutdown();
    worker.awaitTermination(10, TimeUnit.SECONDS);
  }

  @Test
  void theStartDeliveredAgainAddsNothing() {
    RunId run = newRun();
    InboxMessage message = FlociRuns.start(run.value());
    deliver(start, message);
    ProcessRun first = waitFor(runs, run,
        found -> !found.activations().isEmpty());
    awaitFacts(run, "task.dispatched.v1", 1);

    deliver(start, message);
    deliver(start, message);
    settle(run);

    assertEquals(first.revision(), current(run).revision());
    assertEquals(1, count(run, "task.dispatched.v1"));
    assertEquals(RUNNING, statusOf(run));
  }

  @Test
  void theDecisionDeliveredAgainIsAppliedOnce() {
    RunId run = newRun();
    Activation first = startedWith(run, List.of()).activations().get(0);
    InboxMessage decided = completion(run.value(), first);

    deliver(decisions, decided);
    ProcessRun next = waitFor(runs, run, waitingOn("task-2"));
    awaitFacts(run, "task.dispatched.v1", 2);
    deliver(decisions, decided);
    settle(run);

    assertEquals(next.revision(), current(run).revision());
    assertEquals(1, count(run, "run.step-decided.v1"));
    assertEquals(0, count(run, "run.decision-rejected.v1"));
    assertEquals(2, count(run, "task.dispatched.v1"));
  }

  @Test
  void theDecisionDeliveredAgainAfterItClosedTheRunRecordsNothing() {
    RunId run = newRun();
    Activation first = startedWith(run, List.of()).activations().get(0);
    deliver(decisions, completion(run.value(), first));
    Activation second = waitFor(runs, run, waitingOn("task-2"))
        .activations().get(0);
    InboxMessage last = completion(run.value(), second);
    deliver(decisions, last);
    ProcessRun closed = waitFor(runs, run, ProcessRun::isClosed);
    awaitFacts(run, "run.closed.v1", 1);

    deliver(decisions, last);
    settle(run);

    assertEquals(closed.revision(), current(run).revision());
    assertEquals(0, count(run, "run.decision-rejected.v1"));
    assertEquals(2, count(run, "run.step-decided.v1"));
    assertEquals(1, count(run, "run.closed.v1"));
  }

  @Test
  void theMilestoneAnswerDeliveredAgainSettlesTheMilestoneOnce() {
    RunId run = newRun();
    Activation first = startedWith(run, List.of(MILESTONE)).activations()
        .get(0);
    deliver(decisions, completion(run.value(), first));
    waitFor(runs, run, found -> found.awaitsMilestone(MILESTONE));
    InboxMessage applied = milestoneApplied(run.value(), MILESTONE);

    deliver(milestones, applied);
    ProcessRun next = waitFor(runs, run, waitingOn("task-2"));
    awaitFacts(run, "task.dispatched.v1", 2);
    deliver(milestones, applied);
    deliver(milestones, milestoneApplied(run.value(), MILESTONE));
    settle(run);

    assertEquals(next.revision(), current(run).revision());
    assertEquals(1, count(run, "card.milestone-requested.v1"));
    assertEquals(1, count(run, "run.milestone-settled.v1"));
    assertEquals(2, count(run, "task.dispatched.v1"));
  }

  @Test
  void aWorkerRestartedInTheMiddleOfTheRunPicksItUpWithOneEffectEach()
      throws InterruptedException {
    RunId run = newRun();
    WorkerFactory before = restartWorker();
    deliver(startOnTheRestartQueue(), FlociRuns.start(run.value()));
    Activation first = waitFor(runs, run,
        found -> !found.activations().isEmpty()).activations().get(0);

    drain(before);
    InboxMessage decided = completion(run.value(), first);
    CompletableFuture<String> waiting = decisions.deliver(decided)
        .subscribeAsCompletionStage();
    polled(waiting::isDone, Boolean::booleanValue, SETTLE);
    restartWorker();
    deliveredOrRedelivered(waiting, decided);
    Activation second = waitFor(runs, run, waitingOn("task-2"))
        .activations().get(0);
    deliver(decisions, completion(run.value(), second));
    ProcessRun closed = waitFor(runs, run, ProcessRun::isClosed);

    assertEquals(Closing.Cause.COMPLETED, closed.closing().orElseThrow()
        .cause());
    assertEquals(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED,
        finalStatusOf(run));
    assertEquals(2, count(run, "task.dispatched.v1"));
    assertEquals(2, count(run, "run.step-decided.v1"));
    assertEquals(1, count(run, "run.closed.v1"));
  }

  /**
   * A decisão entregue com o worker fora do ar espera o worker novo; se a
   * espera passar do prazo da entrega, a mensagem volta pela fila, e a
   * reentrega é feita aqui, como a fila faria.
   */
  private void deliveredOrRedelivered(CompletableFuture<String> waiting,
      InboxMessage decided) throws InterruptedException {
    try {
      waiting.get(WAIT.toSeconds(), TimeUnit.SECONDS);
    } catch (TimeoutException | ExecutionException expired) {
      deliver(decisions, decided);
    }
  }

  @Test
  void aCancellationOfARunWhoseWorkflowNeverStartedClosesIt() {
    RunId run = newRun();
    InboxMessage message = FlociRuns.start(run.value());
    deliver(startThatNeverReachesTheEngine(), message);
    requestCancellation(run);

    deliverCancellation(run);
    deliver(start, message);
    deliverCancellation(run);

    assertClosedAsCancelledWithoutWorkflow(run);
  }

  @Test
  void aStartArrivingAfterTheCancellationRequestClosesTheRunInstead() {
    RunId run = newRun();
    InboxMessage message = FlociRuns.start(run.value());
    deliver(startThatNeverReachesTheEngine(), message);
    requestCancellation(run);

    deliver(start, message);
    deliverCancellation(run);

    assertClosedAsCancelledWithoutWorkflow(run);
  }

  private void assertClosedAsCancelledWithoutWorkflow(RunId run) {
    ProcessRun closed = current(run);
    Closing closing = closed.closing().orElseThrow();
    assertEquals(Closing.Cause.CANCELLED, closing.cause());
    assertEquals(Optional.of("Início preso na fila"), closing.reason());
    assertEquals(1, count(run, "run.closed.v1"));
    assertEquals("run.closed.v1", timelineOf(timeline, run).get(0));
    WorkflowStub workflow = client.newUntypedWorkflowStub(run.value());
    assertThrows(WorkflowNotFoundException.class, workflow::describe);
  }
}
