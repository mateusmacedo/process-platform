package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.worker.CapturedLog;
import io.temporal.client.WorkflowOptions;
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
          new ExchangedEvents(Workflow.getLogger(ExchangedEvents.class)));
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
