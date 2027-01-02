package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.worker.CapturedLog;
import io.temporal.api.enums.v1.SignalExternalWorkflowExecutionFailedCause;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.failure.ApplicationFailure;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.workflow.Workflow;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * O registro dos eventos trocados que ficam sem quem os receba. A entrega à
 * mãe e o descarte dentro da execução estão nos testes do workflow.
 */
class ExchangedEventsTest {

  private static final String QUEUE = "exchanged-events";
  private static final String RUN = "r-1";
  private static final String CHILD = "r-1.token-1";
  private static final RunView.EscalationView LATE = new RunView.EscalationView(
      "LATE", "Atraso", Map.of());
  private static final String NOT_FOUND = "SIGNAL_EXTERNAL_WORKFLOW_EXECUTION_FAILED_CAUSE_EXTERNAL_WORKFLOW_EXECUTION_NOT_FOUND";
  private static final String SIGNAL_LIMIT = "SIGNAL_EXTERNAL_WORKFLOW_EXECUTION_FAILED_CAUSE_SIGNAL_COUNT_LIMIT_EXCEEDED";

  @WorkflowInterface
  public interface Exchange {

    @WorkflowMethod
    void run();
  }

  /** Roda a ação num workflow, onde valem o logger e o relógio dele. */
  private record Exchanging(Consumer<ExchangedEvents> action)
      implements
        Exchange {

    @Override
    public void run() {
      action.accept(
          new ExchangedEvents(Workflow.getLogger(ExchangedEvents.class),
              new HashSet<>(), new HashSet<>(), new HashSet<>(),
              new HashSet<>()));
    }
  }

  private static void inWorkflow(Consumer<ExchangedEvents> action) {
    try (TestWorkflowEnvironment environment = TestWorkflowEnvironment
        .newInstance()) {
      environment.newWorker(QUEUE).registerWorkflowImplementationFactory(
          Exchange.class, () -> new Exchanging(action));
      environment.start();
      environment.getWorkflowClient().newWorkflowStub(Exchange.class,
          WorkflowOptions.newBuilder().setWorkflowId(RUN).setTaskQueue(QUEUE)
              .build())
          .run();
    }
  }

  /** O envio do sinal que falha como o SDK entrega a falha. */
  private static Runnable failingWith(ApplicationFailure failure) {
    return () -> {
      throw failure;
    };
  }

  private static void assertThrownAgain(ApplicationFailure failure) {
    Runnable signal = failingWith(failure);

    assertSame(failure, assertThrows(ApplicationFailure.class,
        () -> ExchangedEvents.delivered(signal)));
  }

  @Test
  void theSignalIsSentOnceAndIsDelivered() {
    List<String> sent = new CopyOnWriteArrayList<>();

    assertTrue(ExchangedEvents.delivered(() -> sent.add(RUN)));
    assertEquals(List.of(RUN), sent);
  }

  @Test
  void theRunThatHasClosedDoesNotReceiveTheSignal() {
    assertFalse(ExchangedEvents.delivered(
        failingWith(ApplicationFailure.newFailure("recusado", NOT_FOUND))));
  }

  @ParameterizedTest
  @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = NOT_FOUND)
  void anotherCauseOfTheRefusedSignalIsThrownAgain(
      SignalExternalWorkflowExecutionFailedCause cause) {
    assertThrownAgain(
        ApplicationFailure.newFailure("recusado", cause.name()));
  }

  @Test
  void anotherApplicationFailureIsThrownAgain() {
    assertThrownAgain(ApplicationFailure.newFailure("falhou", "outra-falha"));
  }

  @Test
  void theSignalRefusedByTheSignalLimitClosesTheRunAsAFailure() {
    Runnable signal = failingWith(
        ApplicationFailure.newFailure("recusado", SIGNAL_LIMIT));

    WorkflowFailedException closed = assertThrows(
        WorkflowFailedException.class,
        () -> inWorkflow(events -> ExchangedEvents.delivered(signal)));

    assertEquals(SIGNAL_LIMIT,
        assertInstanceOf(ApplicationFailure.class, closed.getCause())
            .getType());
  }

  @Test
  void theRefusedEscalationLeavesTheLineAndTheMeasure() {
    try (CapturedLog log = CapturedLog.of(ExchangedEvents.class);
        CapturedMeasures measures = new CapturedMeasures()) {
      inWorkflow(events -> {
        events.identify(WorkflowRig.input(RUN, List.of()));
        events.refuse(new ChildEscalation(CHILD, 1, LATE));
      });

      assertEquals(
          List.of("Escalação da filha recusada pelo interpretador; nada muda"
              + " run=" + RUN + " filha=" + CHILD + " código=LATE operação="
              + WorkflowRig.CORRELATION),
          log.messages());
      assertEquals(List.of(WorkflowMeasures.REFUSED),
          measures.reasonsOf(MetricLines.ESCALATION_DISCARDED));
      assertEquals(CHILD, log.lineStartingWith("Escalação da filha")
          .getMdc(LogContext.CHILD_RUN_ID));
    }
  }

  @Test
  void whatTheBoardRepeatsBeforeTheInputIsDiscardedWithoutTheOperation() {
    try (CapturedLog log = CapturedLog.of(ExchangedEvents.class);
        CapturedMeasures measures = new CapturedMeasures()) {
      inWorkflow(events -> {
        events.discard(new MilestoneAnswer("e-1", "ativo", "applied", null,
            null), WorkflowMeasures.REPEATED);
        events.discard(new CapacityExpiryInput("e-2", "ativo", "col-1"),
            WorkflowMeasures.REPEATED);
      });

      assertEquals(
          List.of("Resposta de marco descartada; nada muda run=" + RUN
              + " marco=ativo evento=e-1 motivo=repeated operação=null",
              "Vencimento de vaga descartado; nada muda run=" + RUN
                  + " marco=ativo evento=e-2 motivo=repeated operação=null"),
          log.messages());
      assertEquals(List.of(WorkflowMeasures.REPEATED),
          measures.reasonsOf(MetricLines.MILESTONE_ANSWER_DISCARDED));
      assertEquals(List.of(WorkflowMeasures.REPEATED),
          measures.reasonsOf(MetricLines.CAPACITY_EXPIRY_DISCARDED));
    }
  }

  @Test
  void theSignalThatArrivesBeforeTheInputIsDiscardedWithoutTheOperation() {
    try (CapturedLog log = CapturedLog.of(ExchangedEvents.class);
        CapturedMeasures measures = new CapturedMeasures()) {
      inWorkflow(events -> events.discard(
          new SignalBroadcast("d-1", "Parar", Map.of()),
          WorkflowMeasures.REPEATED));

      assertEquals(
          List.of("Sinal difundido descartado; nada muda run=" + RUN
              + " sinal=Parar motivo=" + WorkflowMeasures.REPEATED
              + " operação=null"),
          log.messages());
      assertEquals(List.of(WorkflowMeasures.REPEATED),
          measures.reasonsOf(MetricLines.SIGNAL_DISCARDED));
    }
  }

  @Test
  void theRunWithoutMotherKeepsItsEscalationsForTheView() {
    List<RunView.EscalationView> thrown = new CopyOnWriteArrayList<>();
    try (CapturedLog log = CapturedLog.of(ExchangedEvents.class)) {
      inWorkflow(events -> {
        events.identify(WorkflowRig.input(RUN, List.of()));
        events.raise(LATE);
        events.tellMother();
        thrown.addAll(events.thrown());
      });

      assertEquals(List.of(LATE), thrown);
      assertEquals(List.of(), log.messages());
    }
  }
}
