package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.STOP;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.catching;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.guarded;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageWaitStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import io.temporal.client.UpdateOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.client.WorkflowUpdateHandle;
import io.temporal.client.WorkflowUpdateStage;
import io.temporal.failure.ApplicationFailure;
import io.temporal.testing.WorkflowReplayer;

/**
 * O arquivo das entregas aplicadas (ADR 0029): o que sai da memória antes do
 * recomeço e o que a execução procura lá depois.
 */
class InterpreterWorkflowDeliveryArchiveTest {

  private static final String RUN = "r-1";
  private static final int MORE_THAN_THE_CARRIED_ONES = 1_001;
  private static final String ARCHIVED = "Entregas aplicadas arquivadas";
  private static final String RECOGNIZED = "Entrega reconhecida pelo arquivo";
  private static final String DISCARDED_SIGNAL = "Sinal difundido descartado";

  private static final Duration LOGGED_WITHIN = Duration.ofSeconds(10);

  /** WHY: a linha sai depois de o workflow consultar o arquivo fora dele. */
  private static void awaitLine(CapturedLog log, String start,
      String content) {
    Instant deadline = Instant.now().plus(LOGGED_WITHIN);
    while (log.messagesStartingWith(start).stream()
        .noneMatch(line -> line.contains(content))) {
      assertTrue(Instant.now().isBefore(deadline), start);
      Thread.onSpinWait();
    }
  }

  private static SignalBroadcast unheard(int number) {
    return new SignalBroadcast("d-" + number, "sem.escuta", Map.of());
  }

  private static Graph listeningTask() {
    return guarded(task("a"),
        nonInterrupting(catching("aviso", "a", "parada")));
  }

  /** Recomeça o histórico com mais sinais do que o recomeço leva. */
  private static void renewPastTheCarriedOnes(WorkflowRig rig) {
    for (int sent = 0; sent < MORE_THAN_THE_CARRIED_ONES; sent++) {
      rig.current(RUN).signalBroadcast(unheard(sent));
    }
    rig.renew(RUN);
    rig.loadedView(RUN);
  }

  private static void archived(WorkflowRig rig, AppliedDelivery.Kind kind,
      String id, MessageVerdict.Accepted verdict) {
    rig.activities().archiveDeliveries(new DeliveryArchiving("w-1", RUN,
        List.of(new AppliedDelivery(kind, id, verdict)), "corr-1"));
  }

  private static String refusalOf(Runnable update) {
    WorkflowUpdateException refused = assertThrows(
        WorkflowUpdateException.class, update::run);
    return assertInstanceOf(ApplicationFailure.class, refused.getCause())
        .getType();
  }

  @Test
  void theRunThatNeverArchivedAsksTheArchiveNothing() {
    try (WorkflowRig rig = WorkflowRig.renewable(listeningTask())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened a = openedAt("a", rig.activities().nextProjection());
      workflow.signalBroadcast(unheard(0));
      rig.renew(RUN);
      rig.current(RUN).signalBroadcast(unheard(0));
      rig.current(RUN).decide(complete(a));
      rig.activities().nextProjection();

      assertEquals(List.of(), rig.activities().archivings());
      assertEquals(List.of(), rig.activities().deliveryLookups());
    }
  }

  @Test
  void archivesOnlyTheOldestAndRecognizesThemWithTheSameLineAndMeasure() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        CapturedMeasures measures = new CapturedMeasures();
        WorkflowRig rig = WorkflowRig.renewable(listeningTask())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      String first = WorkflowStub.fromTyped(workflow).getExecution().getRunId();
      openedAt("a", rig.activities().nextProjection());
      renewPastTheCarriedOnes(rig);
      rig.current(RUN).signalBroadcast(unheard(0));
      awaitLine(log, DISCARDED_SIGNAL,
          "motivo=" + WorkflowMeasures.REPEATED);

      List<AppliedDelivery> sent = rig.activities().archivings().getFirst()
          .deliveries();
      assertEquals(List.of("d-0", "d-1"),
          sent.stream().map(AppliedDelivery::id).toList());
      assertEquals("d-0",
          rig.activities().deliveryLookups().getFirst().id());
      assertEquals(1, log.messagesStartingWith(RECOGNIZED).size());
      assertTrue(log.messagesStartingWith(ARCHIVED).getFirst()
          .contains("tipo=signal_broadcast quantidade=2"));
      assertEquals("signal_broadcast",
          measures.linesOf(WorkflowMeasures.DELIVERIES_ARCHIVED).getFirst()
              .path("kind").asText());
      assertEquals(1,
          measures.linesOf(WorkflowMeasures.REPEATED_IN_ARCHIVE).size());
      assertDoesNotThrow(() -> WorkflowReplayer.replayWorkflowExecution(
          rig.client().fetchHistory(RUN, first), RenewableWorkflow.class));
      assertDoesNotThrow(() -> WorkflowReplayer.replayWorkflowExecution(
          rig.client().fetchHistory(RUN), InterpreterWorkflow.class));
    }
  }

  @Test
  void theArchivedRequestAndAnswerChangeNothing() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.renewable(listeningTask())) {
      rig.start(RUN, List.of());
      StepOpened a = openedAt("a", rig.activities().nextProjection());
      renewPastTheCarriedOnes(rig);
      archived(rig, AppliedDelivery.Kind.REQUEST, "e-old", null);
      archived(rig, AppliedDelivery.Kind.MILESTONE_ANSWER, "m-old", null);
      archived(rig, AppliedDelivery.Kind.CAPACITY_EXPIRY, "v-old", null);

      rig.current(RUN).decide(new DecisionInput("e-old",
          "r-1." + a.activation(), a.activation(), "a", DecisionInput.COMPLETE,
          List.of(), Map.of(), null, null));
      rig.current(RUN).milestoneAnswered(
          new MilestoneAnswer("m-old", "Aprovado", "applied", "col-1", null));
      rig.current(RUN).capacityWaitExpired(
          new CapacityExpiryInput("v-old", "Aprovado", "col-1"));
      rig.current(RUN).decide(complete(a));

      assertEquals("e-" + a.activation(),
          rig.activities().nextProjection().cause());
      awaitLine(log, "Resposta de marco descartada",
          "motivo=" + WorkflowMeasures.REPEATED);
      awaitLine(log, "Vencimento de vaga descartado",
          "motivo=" + WorkflowMeasures.REPEATED);
    }
  }

  @Test
  void whatArrivesDuringTheArchivingIsArchivedBeforeTheRenewal() {
    try (WorkflowRig rig = WorkflowRig.renewable(listeningTask())) {
      rig.start(RUN, List.of());
      openedAt("a", rig.activities().nextProjection());
      for (int sent = 0; sent < MORE_THAN_THE_CARRIED_ONES; sent++) {
        rig.current(RUN).signalBroadcast(unheard(sent));
      }
      int histories = rig.activities().loadsOf(RUN);
      rig.activities().holdArchiving();
      rig.tell(RUN, RenewableWorkflow.RENEW);
      awaitArchiving(rig);

      rig.current(RUN).signalBroadcast(unheard(MORE_THAN_THE_CARRIED_ONES));
      rig.activities().releaseArchiving();
      rig.awaitHistories(RUN, histories + 1);

      assertEquals(List.of("d-2"), rig.activities().archivings().get(1)
          .deliveries().stream().map(AppliedDelivery::id).toList());
    }
  }

  private static void awaitArchiving(WorkflowRig rig) {
    Instant deadline = Instant.now().plus(LOGGED_WITHIN);
    while (rig.activities().archivings().isEmpty()) {
      assertTrue(Instant.now().isBefore(deadline), "nada foi arquivado");
      Thread.onSpinWait();
    }
  }

  @Test
  void theRefusedRequestIsCheckedAgainAndNotTakenAsRepeated() {
    try (WorkflowRig rig = WorkflowRig.renewable(listeningTask())) {
      rig.start(RUN, List.of());
      openedAt("a", rig.activities().nextProjection());
      renewPastTheCarriedOnes(rig);
      DecisionInput unknown = new DecisionInput("e-unknown", "r-1.token-99",
          "token-99", "a", DecisionInput.COMPLETE, List.of(), Map.of(), null,
          null);

      assertEquals(Decisions.STEP_ALREADY_RESOLVED,
          refusalOf(() -> rig.current(RUN).decide(unknown)));
      assertEquals(Decisions.STEP_ALREADY_RESOLVED,
          refusalOf(() -> rig.current(RUN).decide(unknown)));
    }
  }

  @Test
  void theSameArchivedMessageTwiceAtOnceHasTheKeptVerdictAndOneLookup() {
    try (WorkflowRig rig = WorkflowRig.renewable(
        sequence(receiving("r", "pedido", "origem"), task("next")))) {
      rig.start(RUN, List.of());
      String activation = effectOf(MessageWaitStarted.class,
          rig.activities().nextProjection()).activation();
      renewPastTheCarriedOnes(rig);
      AddressedMessage sent = new AddressedMessage("m-1", "evt-m-1",
          activation, MessageGraphs.ORDER, Map.of("numero", "sete"));
      MessageVerdict.Accepted kept = new MessageVerdict.Accepted(
          List.of("numero"));
      archived(rig, AppliedDelivery.Kind.MESSAGE, sent.deliveryKey(), kept);
      rig.activities().holdLookups();

      WorkflowUpdateHandle<MessageVerdict.Accepted> one = delivered(rig,
          "u-1", sent);
      WorkflowUpdateHandle<MessageVerdict.Accepted> other = delivered(rig,
          "u-2", sent);
      rig.activities().releaseLookups();

      assertEquals(kept, one.getResultAsync().join());
      assertEquals(kept, other.getResultAsync().join());
      assertEquals(1, rig.activities().deliveryLookups().size());
    }
  }

  private static WorkflowUpdateHandle<MessageVerdict.Accepted> delivered(
      WorkflowRig rig, String update, AddressedMessage message) {
    return rig.stub(RUN).startUpdate(
        UpdateOptions.newBuilder(MessageVerdict.Accepted.class)
            .setUpdateName(RunWorkflow.MESSAGE_UPDATE).setUpdateId(update)
            .setWaitForStage(WorkflowUpdateStage.ACCEPTED).build(),
        message);
  }

  @Test
  void theDeliveryWaitsForTheArchiveThatFailsAndIsThenApplied() {
    try (WorkflowRig rig = WorkflowRig.renewable(listeningTask())) {
      rig.start(RUN, List.of());
      openedAt("a", rig.activities().nextProjection());
      renewPastTheCarriedOnes(rig);
      rig.activities().failLookups(2);

      rig.current(RUN)
          .signalBroadcast(new SignalBroadcast("d-stop", STOP, Map.of()));

      openedAt("r-aviso", rig.activities().nextProjection());
      assertEquals(3, rig.activities().deliveryLookups().size());
    }
  }
}
