package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.every;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.STOP;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.awaiting;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectsOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BoundariesArmed;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BoundaryTriggered;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.CompensationStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentResolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageWaitStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MilestoneSettled;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import io.temporal.client.UpdateOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.client.WorkflowUpdateHandle;
import io.temporal.client.WorkflowUpdateStage;
import io.temporal.failure.ApplicationFailure;
import io.temporal.testing.WorkflowReplayer;

/**
 * O recomeço do histórico no ponto seguro: a execução segue de onde estava, com
 * os contadores, as esperas, os relógios e a resposta do que já recebeu.
 */
class InterpreterWorkflowRenewalTest {

  private static final String RUN = "r-1";
  private static final String MILESTONE = "Em análise";
  private static final String APPROVED = "Aprovado";
  private static final String OPEN_INCIDENT = "open-incident";
  private static final String RENEWED = "Histórico recomeçado";
  private static final String REPEATED = "Pedido repetido depois do recomeço";
  private static final Duration PAST_THE_DUE_IN = Duration.ofHours(3);
  private static final int BEYOND_THE_SUGGESTION = 5;
  private static final int LARGE_CARGO = 900_000;

  private static Node expiring(Node attended) {
    return attended.with(NodeField.DUE_IN, RunGraphs.hours(2))
        .with(NodeField.ON_EXPIRY, OPEN_INCIDENT);
  }

  private static Graph threeTasks() {
    return sequence(
        RunGraphs.withFields(task("a"), RunGraphs.field("valor", "number")),
        task("b"), task("c"));
  }

  private static ResolutionInput resolution(String deliveryId,
      String activation, String kind) {
    return new ResolutionInput(deliveryId, "incident-1", activation, kind, null,
        Map.of(), null, null, null);
  }

  private static String refusalOf(Runnable update) {
    WorkflowUpdateException refused = assertThrows(
        WorkflowUpdateException.class, update::run);
    return assertInstanceOf(ApplicationFailure.class, refused.getCause())
        .getType();
  }

  private static List<Projection> projectedIn(WorkflowRig rig) {
    return rig.activities().calls().stream()
        .filter(Projection.class::isInstance).map(Projection.class::cast)
        .toList();
  }

  /** O pedido aceito pelo workflow, que ainda não respondeu. */
  private static WorkflowUpdateHandle<Void> accepted(WorkflowRig rig,
      DecisionInput decision) {
    return rig.stub(RUN).startUpdate(UpdateOptions.newBuilder(Void.class)
        .setUpdateName(RunWorkflow.DECIDE_UPDATE)
        .setUpdateId(decision.eventId())
        .setWaitForStage(WorkflowUpdateStage.ACCEPTED).build(), decision);
  }

  /** As três tarefas até o fim, com ou sem o recomeço depois de cada uma. */
  private static List<Projection> walkThroughTheTasks(boolean renewing) {
    try (WorkflowRig rig = WorkflowRig.renewable(threeTasks())) {
      rig.start(RUN, List.of());
      StepOpened a = openedAt("a", rig.activities().nextProjection());
      renewIf(renewing, rig);
      rig.current(RUN)
          .decide(new DecisionInput("e-a", "r-1." + a.activation(),
              a.activation(), "a", DecisionInput.COMPLETE, List.of(),
              Map.of("valor", 12.5), "conferido", null, List.of("valor")));
      StepOpened b = openedAt("b", rig.activities().nextProjection());
      renewIf(renewing, rig);
      rig.current(RUN).decide(complete(b));
      StepOpened c = openedAt("c", rig.activities().nextProjection());
      renewIf(renewing, rig);
      rig.current(RUN).decide(complete(c));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(Map.of("campo_valor", 12.5), done.data().get("a"));
      return projectedIn(rig);
    }
  }

  private static void renewIf(boolean renewing, WorkflowRig rig) {
    if (renewing) {
      rig.renew(RUN);
    }
  }

  @Test
  void theRunThatRenewsProjectsTheSameAsTheOneThatNeverDoes() {
    assertEquals(walkThroughTheTasks(false), walkThroughTheTasks(true));
  }

  /**
   * O servidor sugere o recomeço quando o histórico passa de 4 MB; aqui, pela
   * carga de sinais que ninguém escuta.
   *
   * <p>
   * NOTE: o segundo histórico deste cenário é o {@code history-renewal} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void theSuggestionOfTheServerRenewsTheHistory() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(
            guarded(node("a", NodeKind.HUMAN_TASK),
                nonInterrupting(every("aviso", "a", "R2/PT1H"))),
            Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      String first = WorkflowStub.fromTyped(workflow).getExecution()
          .getRunId();
      StepOpened a = openedAt("a", rig.activities().nextProjection());
      for (int sent = 0; sent < BEYOND_THE_SUGGESTION; sent++) {
        workflow.signalBroadcast(new SignalBroadcast("d-" + sent,
            "sem.escuta", Map.of("texto", "x".repeat(LARGE_CARGO))));
      }
      rig.awaitHistories(RUN, 2);
      rig.environment().sleep(PAST_THE_DUE_IN);
      Projection warned = rig.activities().nextProjection();
      Projection again = rig.activities().nextProjection();
      rig.current(RUN).decide(complete(a));
      Projection left = rig.activities().nextProjection();
      rig.current(RUN).decide(complete(openedAt("r-aviso", warned)));
      rig.current(RUN).decide(complete(openedAt("r-aviso", again)));
      rig.current(RUN).decide(complete(openedAt("after", left)));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(List.of("r-1/boundary-expired-1", "r-1/boundary-expired-2"),
          List.of(warned.cause(), again.cause()));
      String line = log.messagesStartingWith(RENEWED).getFirst();
      assertTrue(line.matches("Histórico recomeçado; a execução segue de onde"
          + " estava run=r-1 continuação=1 eventos=\\d+ bytes=\\d+"
          + " levados=\\d+ operação=corr-1"), line);
      assertEquals(1, log.messagesStartingWith(RENEWED).size());
      assertDoesNotThrow(() -> WorkflowReplayer.replayWorkflowExecution(
          rig.client().fetchHistory(RUN, first), InterpreterWorkflow.class));
      rig.recordHistory(RUN, "history-renewal");
    }
  }

  @Test
  void theRepeatedBoundaryGoesOnFromItsOccurrenceAndItsInstant() {
    try (WorkflowRig rig = WorkflowRig.renewable(
        guarded(node("a", NodeKind.HUMAN_TASK),
            nonInterrupting(every("aviso", "a", "R3/PT1H"))))) {
      rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      rig.environment().sleep(Duration.ofMinutes(90));
      Projection first = rig.activities().nextProjection();
      rig.renew(RUN);
      rig.environment().sleep(PAST_THE_DUE_IN);
      Projection second = rig.activities().nextProjection();
      Projection third = rig.activities().nextProjection();

      List<BoundaryTriggered> fired = Stream.of(first, second, third)
          .map(one -> effectOf(BoundaryTriggered.class, one)).toList();
      String start = effectOf(BoundariesArmed.class, opened).boundaries()
          .getFirst().cycle().startedAt();
      assertEquals(List.of(1, 2, 3),
          fired.stream().map(BoundaryTriggered::occurrence).toList());
      assertEquals(
          Stream.of(1, 2, 3)
              .map(hours -> Instant.parse(start)
                  .plus(Duration.ofHours(hours)).toString())
              .toList(),
          fired.stream().map(BoundaryTriggered::dueAt).toList());
      assertEquals(
          List.of("r-1/boundary-expired-1", "r-1/boundary-expired-2",
              "r-1/boundary-expired-3"),
          Stream.of(first, second, third).map(Projection::cause).toList());
    }
  }

  /** O tempo, o prazo da tarefa e a mensagem, cada um no seu caminho. */
  private static List<String> causesOfTheWaits(boolean renewing) {
    Node timer = node("tm", NodeKind.TIMER).with(NodeField.DURATION,
        RunGraphs.hours(1));
    Graph drawn = parallel(List.of(timer, task("t")),
        List.of(expiring(node("h", NodeKind.HUMAN_TASK))),
        List.of(receiving("r", "pedido", "origem"), task("next")));
    try (WorkflowRig rig = WorkflowRig.renewable(drawn)) {
      rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();
      renewIf(renewing, rig);
      rig.environment().sleep(PAST_THE_DUE_IN);
      openedAt("t", rig.activities().nextProjection());
      effectOf(IncidentOpened.class, rig.activities().nextProjection());
      rig.current(RUN)
          .message(new AddressedMessage("m-1", "evt-m-1",
              effectOf(MessageWaitStarted.class, opened).activation(),
              MessageGraphs.ORDER, Map.of("numero", 7)));
      openedAt("next", rig.activities().nextProjection());
      return projectedIn(rig).stream().map(Projection::cause).toList();
    }
  }

  @Test
  void theWaitsOfTheEngineGoOnInTheNextHistory() {
    assertEquals(causesOfTheWaits(false), causesOfTheWaits(true));
  }

  @Test
  void thePausedRunRenewsAndStaysPausedUntilItIsResumed() {
    try (WorkflowRig rig = WorkflowRig.renewable(threeTasks())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened a = openedAt("a", rig.activities().nextProjection());
      workflow.pause();
      EngineResult paused = rig.activities().nextResult();
      rig.renew(RUN);
      String refused = refusalOf(() -> rig.current(RUN).decide(complete(a)));
      boolean stillPaused = rig.current(RUN).view().paused();
      rig.current(RUN).resume();
      EngineResult running = rig.activities().nextResult();
      rig.current(RUN).decide(complete(a, Map.of("valor", 1.0)));

      openedAt("b", rig.activities().nextProjection());
      assertEquals(Decisions.RUN_PAUSED, refused);
      assertTrue(stillPaused);
      assertEquals(List.of("r-1/paused-1", "r-1/running-2"),
          List.of(paused.key(), running.key()));
    }
  }

  @Test
  void theIncidentGoesAlongAndTheCountGoesOn() {
    try (WorkflowRig rig = WorkflowRig.renewable(
        sequence(expiring(node("h", NodeKind.HUMAN_TASK))))) {
      rig.start(RUN, List.of());
      StepOpened h = openedAt("h", rig.activities().nextProjection());
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened incident = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());
      rig.renew(RUN);
      rig.current(RUN).resolveIncident(
          resolution("d-retry", h.activation(), ResolutionInput.RETRY));
      Projection retried = rig.activities().nextProjection();
      rig.environment().sleep(PAST_THE_DUE_IN);
      IncidentOpened another = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());

      assertEquals("incident-1", incident.incident());
      assertEquals(
          new IncidentResolved(h.activation(), "incident-1",
              ResolutionInput.RETRY),
          effectOf(IncidentResolved.class, retried));
      assertEquals("incident-2", another.incident());
      assertEquals(openedAt("h", retried).activation(), another.activation());
    }
  }

  @Test
  void theRepeatedDecisionHasTheAnswerOfBeforeAndTheLateOneIsRefused() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.renewable(threeTasks())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened a = openedAt("a", rig.activities().nextProjection());
      workflow.decide(complete(a));
      StepOpened b = openedAt("b", rig.activities().nextProjection());
      rig.renew(RUN);
      rig.current(RUN).decide(complete(a));
      String late = refusalOf(() -> rig.current(RUN)
          .decide(new DecisionInput("e-late", "r-1." + a.activation(),
              a.activation(), "a", DecisionInput.COMPLETE, List.of(),
              Map.of(), null, null)));
      rig.current(RUN).decide(complete(b));
      Projection next = rig.activities().nextProjection();

      assertEquals(Decisions.STEP_ALREADY_RESOLVED, late);
      assertEquals("e-" + b.activation(), next.cause());
      assertEquals(
          List.of(REPEATED + " do histórico; nada muda run=r-1 pedido=e-"
              + a.activation() + " operação=" + WorkflowRig.CORRELATION),
          log.messagesStartingWith(REPEATED));
    }
  }

  @Test
  void theRepeatedMessageHasTheVerdictOfBefore() {
    try (WorkflowRig rig = WorkflowRig.renewable(
        sequence(receiving("r", "pedido", "origem"), task("next")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      AddressedMessage sent = new AddressedMessage("m-1", "evt-m-1",
          effectOf(MessageWaitStarted.class,
              rig.activities().nextProjection()).activation(),
          MessageGraphs.ORDER, Map.of("numero", "sete"));
      MessageVerdict.Accepted before = workflow.message(sent);
      StepOpened next = openedAt("next", rig.activities().nextProjection());
      rig.renew(RUN);
      MessageVerdict.Accepted after = rig.current(RUN).message(sent);
      rig.current(RUN).decide(complete(next));

      assertEquals(List.of("numero"), before.mismatchedFields());
      assertEquals(before, after);
      assertEquals("e-" + next.activation(),
          rig.activities().nextProjection().cause());
    }
  }

  @Test
  void theRepeatedSignalHasTheAnswerOfBefore() {
    Graph drawn = awaiting(node("w", NodeKind.WAIT_EVENT)
        .with(NodeField.EVENT_NAME, "pagamento"));
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.renewable(drawn)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      SignalInput paid = new SignalInput("k-1", "evt-s1",
          effectOf(EffectView.SignalWaitStarted.class,
              rig.activities().nextProjection()).activation(),
          "pagamento");
      workflow.signal(paid);
      StepOpened next = openedAt("next", rig.activities().nextProjection());
      rig.renew(RUN);
      rig.current(RUN).signal(paid);
      rig.current(RUN).decide(complete(next));

      assertEquals("e-" + next.activation(),
          rig.activities().nextProjection().cause());
      assertEquals(1, log.messagesStartingWith(REPEATED).size());
    }
  }

  /** A resposta do marco, a vaga vencida, a resolução e o sinal difundido. */
  @Test
  void whatWasAlreadyAppliedIsDiscardedInTheNextHistory() {
    Graph drawn = sequence(task("a").with(NodeField.MILESTONE, MILESTONE),
        task("b").with(NodeField.MILESTONE, APPROVED), task("c"));
    MilestoneAnswer answer = new MilestoneAnswer("e-applied", MILESTONE,
        "applied", "col-1", null);
    CapacityExpiryInput expiry = new CapacityExpiryInput("e-expired", APPROVED,
        "col-2");
    SignalBroadcast broadcast = new SignalBroadcast("d-1", STOP, Map.of());
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.renewable(drawn)) {
      RunWorkflow workflow = rig.start(RUN, List.of(MILESTONE, APPROVED));
      rig.activities().nextProjection();
      workflow.signalBroadcast(broadcast);
      workflow.milestoneAnswered(answer);
      Projection settled = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("a", settled)));
      rig.activities().nextProjection();
      workflow.capacityWaitExpired(expiry);
      IncidentOpened vacancy = effectOf(IncidentOpened.class,
          rig.activities().nextProjection());
      ResolutionInput skip = resolution("d-skip", vacancy.activation(),
          ResolutionInput.SKIP);
      workflow.resolveIncident(skip);
      StepOpened b = openedAt("b", rig.activities().nextProjection());
      rig.renew(RUN);
      RunWorkflow next = rig.current(RUN);
      next.signalBroadcast(broadcast);
      next.milestoneAnswered(answer);
      next.capacityWaitExpired(expiry);
      next.resolveIncident(skip);
      next.decide(complete(b));
      Projection decided = rig.activities().nextProjection();

      assertEquals("milestone-1",
          effectOf(MilestoneSettled.class, settled).activation());
      assertEquals("e-" + b.activation(), decided.cause());
      openedAt("c", decided);
      assertEquals(1, log.messagesStartingWith(REPEATED).size());
      for (String line : List.of("Sinal difundido descartado",
          "Resposta de marco descartada", "Vencimento de vaga descartado")) {
        assertTrue(
            log.messagesStartingWith(line).getLast()
                .contains("motivo=" + WorkflowMeasures.REPEATED),
            line);
      }
    }
  }

  /**
   * O pedido que chega antes de o plano ser carregado espera o estado: o válido
   * vale, e o que a etapa não aceita é recusado.
   */
  @Test
  void theRequestThatArrivesBeforeTheStateWaitsForIt() {
    try (WorkflowRig rig = WorkflowRig.renewable(threeTasks())) {
      rig.start(RUN, List.of());
      StepOpened a = openedAt("a", rig.activities().nextProjection());
      rig.activities().holdLoads();
      rig.renew(RUN);
      WorkflowUpdateHandle<Void> decided = accepted(rig, complete(a));
      WorkflowUpdateHandle<Void> unknown = accepted(rig,
          new DecisionInput("e-unknown", "r-1.token-99", "token-99", "a",
              DecisionInput.COMPLETE, List.of(), Map.of(), null, null));
      rig.activities().releaseLoads();
      decided.getResult();
      String refused = refusalOf(unknown::getResult);

      assertEquals(Decisions.STEP_ALREADY_RESOLVED, refused);
      openedAt("b", rig.activities().nextProjection());
    }
  }

  @Test
  void thePauseThatArrivesBeforeTheStateIsApplied() {
    try (WorkflowRig rig = WorkflowRig.renewable(threeTasks())) {
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      rig.activities().holdLoads();
      rig.renew(RUN);
      rig.current(RUN).pause();
      rig.activities().releaseLoads();

      assertEquals(EngineResult.PAUSED, rig.activities().nextResult().state());
      assertTrue(rig.current(RUN).view().paused());
    }
  }

  /**
   * O workflow que difunde o sinal esperado na mesma tarefa em que pede o
   * recomeço, na primeira vez.
   */
  private static final class SignalledWhileRenewing
      extends
        RenewableWorkflow {

    private final AtomicReference<Runnable> signal;

    SignalledWhileRenewing(AtomicReference<Runnable> signal) {
      this.signal = signal;
    }

    @Override
    boolean renewalSuggested() {
      boolean suggested = super.renewalSuggested();
      if (suggested) {
        Runnable pending = signal.getAndSet(() -> {
        });
        CompletableFuture.runAsync(pending).join();
      }
      return suggested;
    }
  }

  /**
   * NOTE: o servidor recusa a tarefa que recomeça quando chegou um sinal que
   * ela não viu, e a tarefa roda de novo com ele.
   */
  @Test
  void theSignalThatArrivesInTheTaskOfTheRenewalIsNotLost() {
    AtomicReference<Runnable> signal = new AtomicReference<>();
    try (WorkflowRig rig = WorkflowRig.running(
        awaiting(waiting("w", "parada")),
        () -> new SignalledWhileRenewing(signal), null)) {
      signal.set(() -> rig.current(RUN)
          .signalBroadcast(new SignalBroadcast("d-stop", STOP,
              Map.of("motivo", "chuva"))));
      rig.start(RUN, List.of());
      rig.activities().nextProjection();
      rig.renew(RUN);
      StepOpened next = openedAt("next", rig.activities().nextProjection());
      rig.current(RUN).decide(complete(next));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(RunView.COMPLETED, done.status());
      assertEquals(2, rig.activities().loadsOf(RUN));
      assertEquals(3, projectedIn(rig).size());
    }
  }

  private static Graph undoablePayment() {
    return sequence(
        node("pay", NodeKind.HUMAN_TASK).with(NodeField.COMPENSATION,
            "Estornar o pagamento"),
        task("ship"));
  }

  private static CompensationStarted undoneAfterTheCancellation(
      WorkflowRig rig) {
    CompensationStarted undo = effectOf(CompensationStarted.class,
        rig.activities().nextProjection());
    rig.current(RUN)
        .decide(new DecisionInput("e-undo", "r-1." + undo.activation(),
            undo.activation(), "pay", DecisionInput.COMPLETE, List.of(),
            null, null, null));
    assertEquals(EngineResult.CANCELLED,
        rig.activities().nextResult().closingCause());
    return undo;
  }

  private static void payAndShip(WorkflowRig rig) {
    RunWorkflow workflow = rig.start(RUN, List.of());
    workflow.decide(
        complete(openedAt("pay", rig.activities().nextProjection())));
    openedAt("ship", rig.activities().nextProjection());
  }

  @Test
  void theCancelledRunUndoesWhatAnEarlierHistoryConcluded() {
    try (WorkflowRig rig = WorkflowRig.renewable(undoablePayment())) {
      payAndShip(rig);
      rig.renewAndLoad(RUN);
      rig.stub(RUN).cancel();

      assertEquals("pay", undoneAfterTheCancellation(rig).compensationOf());
    }
  }

  /**
   * NOTE: a carga interrompida só é solta depois de o cancelamento pedir a
   * outra. O servidor de teste recusa a tarefa que cancela uma atividade que
   * acabou de concluir; o do Temporal a aceita.
   */
  @Test
  void theCancellationBeforeTheStateComesBackAlsoUndoes() {
    try (WorkflowRig rig = WorkflowRig.renewable(undoablePayment())) {
      payAndShip(rig);
      rig.activities().holdLoads();
      rig.renew(RUN);
      int interrupted = rig.activities().loadsOf(RUN);
      rig.stub(RUN).cancel();
      rig.awaitHistories(RUN, interrupted + 1);
      rig.activities().releaseLoads();

      assertEquals("pay", undoneAfterTheCancellation(rig).compensationOf());
    }
  }

  @Test
  void theNextHistoryProjectsNothingBeforeSomethingHappens() {
    try (WorkflowRig rig = WorkflowRig.renewable(threeTasks())) {
      rig.start(RUN, List.of());
      StepOpened a = openedAt("a", rig.activities().nextProjection());
      rig.renew(RUN);
      rig.renew(RUN);
      RunView view = rig.loadedView(RUN);
      List<Object> before = new ArrayList<>(rig.activities().calls());
      rig.current(RUN).decide(complete(a));
      Projection next = rig.activities().nextProjection();

      assertEquals(1, before.stream().filter(Projection.class::isInstance)
          .count());
      assertEquals(List.of("a"), view.openSteps());
      assertEquals(List.of(), effectsOf(BoundariesArmed.class, next));
      openedAt("b", next);
    }
  }
}
