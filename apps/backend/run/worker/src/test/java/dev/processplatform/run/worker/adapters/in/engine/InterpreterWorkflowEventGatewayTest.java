package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.GATEWAY;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.clock;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.order;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.racing;
import static dev.processplatform.process.graph.domain.model.EventGatewayGraphs.stop;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectsOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.SignalGraphs;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BranchView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.EventRaceDecided;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageWaitStarted;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepWithdrawn;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;

/**
 * O gateway baseado em eventos na execução: as esperas abrem juntas, o primeiro
 * evento decide o caminho e fecha as outras, com o fato da corrida.
 */
class InterpreterWorkflowEventGatewayTest {

  private static final String RUN = "r-1";
  private static final Duration DEADLINE = Duration.ofHours(1);

  /** O pedido, a parada geral ou o prazo de uma hora. */
  private static Graph waiting() {
    return racing(order("m"), stop("p"), clock("t"));
  }

  private static WorkflowRig rig() {
    return WorkflowRig.of(waiting(), Semantics.CURRENT);
  }

  private static AddressedMessage orderFor(String activation) {
    return new AddressedMessage("m-1", "evt-m-1", activation,
        MessageGraphs.ORDER, Map.of("numero", 7, "cliente", "Ana"));
  }

  private static EventRaceDecided wonBy(String winner, String trigger,
      String... lost) {
    return new EventRaceDecided(GATEWAY, GATEWAY,
        new BranchView(winner, winner), trigger, List.of(lost).stream()
            .map(step -> new BranchView(step, step)).toList());
  }

  private static List<String> withdrawnIn(Projection projection) {
    return effectsOf(StepWithdrawn.class, projection).stream()
        .map(step -> step.step() + " " + step.reason()).toList();
  }

  /**
   * NOTE: o histórico deste cenário é o {@code event-gateway} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void theMessageThatComesFirstClosesTheOtherWaits() {
    try (WorkflowRig rig = rig()) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      MessageWaitStarted wait = effectOf(MessageWaitStarted.class,
          rig.activities().nextProjection());
      workflow.message(orderFor(wait.activation()));
      Projection decided = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("t-m", decided)));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(wonBy("m", "message", "p", "t"),
          effectOf(EventRaceDecided.class, decided));
      assertEquals(List.of("p event_race_lost", "t event_race_lost"),
          withdrawnIn(decided));
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "event-gateway");
    }
  }

  @Test
  void theSignalThatComesFirstDecidesTheRace() {
    try (WorkflowRig rig = rig()) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.signalBroadcast(new SignalBroadcast("d-1", SignalGraphs.STOP,
          Map.of("motivo", "chuva")));
      Projection decided = rig.activities().nextProjection();

      openedAt("t-p", decided);
      assertEquals(wonBy("p", "signal", "m", "t"),
          effectOf(EventRaceDecided.class, decided));
      assertEquals(List.of("m event_race_lost", "t event_race_lost"),
          withdrawnIn(decided));
    }
  }

  @Test
  void theDeadlineDecidesTheRaceAndTheMessageThatComesLateIsRefused() {
    try (WorkflowRig rig = rig()) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      MessageWaitStarted wait = effectOf(MessageWaitStarted.class,
          rig.activities().nextProjection());
      AddressedMessage late = orderFor(wait.activation());
      rig.environment().sleep(DEADLINE);
      Projection decided = rig.activities().nextProjection();
      WorkflowUpdateException refused = assertThrows(
          WorkflowUpdateException.class, () -> workflow.message(late));

      openedAt("t-t", decided);
      assertEquals(wonBy("t", "timer", "m", "p"),
          effectOf(EventRaceDecided.class, decided));
      assertEquals("activation_not_waiting",
          assertInstanceOf(ApplicationFailure.class, refused.getCause())
              .getType());
    }
  }

  /** NOTE: o prazo que perdeu não vence depois, e só a tarefa fica aberta. */
  @Test
  void theDeadlineThatLostDoesNotFireLater() {
    try (WorkflowRig rig = rig()) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      MessageWaitStarted wait = effectOf(MessageWaitStarted.class,
          rig.activities().nextProjection());
      workflow.message(orderFor(wait.activation()));
      Projection decided = rig.activities().nextProjection();
      rig.environment().sleep(DEADLINE.multipliedBy(2));
      workflow.decide(complete(openedAt("t-m", decided)));
      Projection last = rig.activities().nextProjection();

      assertEquals("e-" + openedAt("t-m", decided).activation(),
          last.cause());
      assertEquals(List.of(), effectsOf(EventRaceDecided.class, last));
    }
  }
}
