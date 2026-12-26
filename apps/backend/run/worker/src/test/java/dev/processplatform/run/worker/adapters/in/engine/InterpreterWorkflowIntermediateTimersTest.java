package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.chain;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.cycling;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.dated;
import static dev.processplatform.process.graph.domain.model.FlowEventGraphs.lasting;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.SignalGraphs.parallel;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.processplatform.process.graph.domain.model.FlowEventGraphs;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DecisionTaken;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FiringView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.TimerStarted;

/**
 * O tempo da definição de evento numa etapa do fluxo: quando vence, os
 * instantes que a decisão leva e o que fica registrado do tempo que já passou
 * ou que não se calcula.
 */
class InterpreterWorkflowIntermediateTimersTest {

  private static final String RUN = "r-1";
  private static final String PAST = "2020-01-01T10:00:00Z";
  private static final String NOT_A_TIME = "segredo do cliente";
  private static final Duration PAST_EVERY_CLOCK = Duration.ofHours(6);
  private static final String LATE_LINE = "Tempo da etapa já passado";
  private static final String OVER_LINE = "Ciclo da etapa sem ocorrência";
  private static final String FAILED_LINE = "Tempo da etapa não calculado";

  private static WorkflowRig rigOf(Graph drawing) {
    return WorkflowRig.of(drawing, Semantics.CURRENT);
  }

  private static FiringView firingOf(Projection projection) {
    return effectOf(DecisionTaken.class, projection).firing();
  }

  private static Duration waitedBy(FiringView firing) {
    return Duration.between(Instant.parse(firing.armedAt()),
        Instant.parse(firing.dueAt()));
  }

  private static boolean isOnTimeOrLater(FiringView firing) {
    return !Instant.parse(firing.firedAt())
        .isBefore(Instant.parse(firing.dueAt()));
  }

  /** O pedido, que diz o prazo, a espera por ele e a tarefa "after". */
  private static Graph timedByTheOrder() {
    Node order = withFields(task("pedido"),
        RunGraphs.field("prazo", "text").withKey("prazo"));
    return chain(order, lasting("wt", NodeKind.TIMER, "etapas.pedido.prazo"),
        task("after"));
  }

  /**
   * NOTE: o histórico deste cenário é o {@code intermediate-timers} do
   * {@link RecordedHistoriesReplayTest}: a duração, a repetição, que vence uma
   * vez, e a data que já tinha passado.
   */
  @Test
  void eachTimeIsDueOnceAndTheDecisionCarriesItsInstants() {
    Graph drawing = chain(lasting("wt", NodeKind.TIMER, "PT1H"),
        cycling("wc", NodeKind.WAIT_EVENT, "R3/PT30M"),
        dated("wd", NodeKind.TIMER, PAST), task("after"));
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(drawing)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      TimerStarted lasting = effectOf(TimerStarted.class,
          rig.activities().nextProjection());
      rig.environment().sleep(PAST_EVERY_CLOCK);
      Projection first = rig.activities().nextProjection();
      Projection second = rig.activities().nextProjection();
      Projection third = rig.activities().nextProjection();
      workflow.decide(complete(openedAt("after", third)));
      RunView done = rig.stub(RUN).getResult(RunView.class);

      TimerStarted cycling = effectOf(TimerStarted.class, first);
      TimerStarted dated = effectOf(TimerStarted.class, second);
      assertEquals(
          List.of("r-1/expired-" + lasting.activation(),
              "r-1/expired-" + cycling.activation(),
              "r-1/expired-" + dated.activation()),
          List.of(first.cause(), second.cause(), third.cause()));
      assertEquals(new DecisionTaken(lasting.activation(), "wt", "wt",
          List.of(), firingOf(first)), first.effects().getFirst());
      assertEquals(List.of(lasting.dueAt(), cycling.dueAt(), PAST),
          List.of(firingOf(first).dueAt(), firingOf(second).dueAt(),
              firingOf(third).dueAt()));
      assertEquals(Duration.ofHours(1), waitedBy(firingOf(first)));
      assertEquals(Duration.ofMinutes(30), waitedBy(firingOf(second)));
      assertTrue(waitedBy(firingOf(third)).isNegative());
      assertTrue(isOnTimeOrLater(firingOf(first)));
      assertTrue(isOnTimeOrLater(firingOf(second)));
      assertEquals(
          List.of("Tempo da etapa já passado ao armar; ela segue agora run=r-1"
              + " etapa=wd ativação=" + dated.activation()
              + " previsto=2020-01-01T10:00:00Z operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith(LATE_LINE));
      assertEquals(List.of(), log.messagesStartingWith(OVER_LINE));
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "intermediate-timers");
    }
  }

  @Test
  void theCycleWithAStartIsDueAtTheNextOccurrence() {
    try (WorkflowRig rig = rigOf(chain(
        cycling("wc", NodeKind.TIMER, "R/2026-01-01T10:00:00Z/P1D"),
        task("after")))) {
      Instant before = Instant
          .ofEpochMilli(rig.environment().currentTimeMillis());
      rig.start(RUN, List.of());
      Instant due = Instant.parse(effectOf(TimerStarted.class,
          rig.activities().nextProjection()).dueAt());

      assertTrue(due.isAfter(before));
      assertFalse(due.isAfter(before.plus(Duration.ofHours(25))));
      assertEquals(LocalTime.of(10, 0),
          due.atOffset(ZoneOffset.UTC).toLocalTime());
    }
  }

  @ParameterizedTest
  @EnumSource(names = {"TIMER", "WAIT_EVENT"})
  void theCycleThatIsOverGoesOnNowWithALine(NodeKind kind) {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(chain(
            cycling("wc", kind, "R2/2020-01-01T10:00:00Z/P1D"),
            task("after")))) {
      rig.start(RUN, List.of());
      TimerStarted armed = effectOf(TimerStarted.class,
          rig.activities().nextProjection());
      Projection next = rig.activities().nextProjection();

      openedAt("after", next);
      assertEquals(Duration.ZERO, waitedBy(firingOf(next)));
      assertEquals(
          List.of("Ciclo da etapa sem ocorrência futura; ela segue agora"
              + " run=r-1 etapa=wc ativação=" + armed.activation()
              + " motivo=a última ocorrência já passou operação="
              + WorkflowRig.CORRELATION),
          log.messagesStartingWith(OVER_LINE));
      assertEquals(List.of(), log.messagesStartingWith(LATE_LINE));
    }
  }

  @Test
  void theTimeOfAnExpressionIsCalculatedOnArrival() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(timedByTheOrder())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened order = openedAt("pedido", rig.activities().nextProjection());
      workflow.decide(complete(order, Map.of("prazo", "PT2H")));
      effectOf(TimerStarted.class, rig.activities().nextProjection());
      rig.environment().sleep(PAST_EVERY_CLOCK);
      Projection fired = rig.activities().nextProjection();

      openedAt("after", fired);
      assertEquals(Duration.ofHours(2), waitedBy(firingOf(fired)));
      assertEquals(List.of(), log.messagesStartingWith(FAILED_LINE));
    }
  }

  @Test
  void theTimeThatIsNotCalculatedLeavesTheStepToAPersonWithoutTheValue() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = rigOf(timedByTheOrder())) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened order = openedAt("pedido", rig.activities().nextProjection());
      workflow.decide(complete(order, Map.of("prazo", NOT_A_TIME)));
      StepOpened left = openedAt("wt", rig.activities().nextProjection());
      workflow.decide(complete(left));
      Projection next = rig.activities().nextProjection();

      openedAt("after", next);
      assertEquals(new DecisionTaken(left.activation(), "wt", "wt", List.of()),
          next.effects().getFirst());
      assertEquals(
          List.of("Tempo da etapa não calculado; ela abre para uma pessoa"
              + " run=r-1 etapa=wt operação=" + WorkflowRig.CORRELATION),
          log.messagesStartingWith(FAILED_LINE));
      assertTrue(log.messages().stream()
          .noneMatch(line -> line.contains(NOT_A_TIME)));
    }
  }

  @Test
  void theRenewedHistoryKeepsTheInstantInWhichTheClockWasArmed() {
    try (WorkflowRig rig = WorkflowRig.renewable(parallel(
        List.of(lasting("wt", NodeKind.WAIT_EVENT, "PT4H"), task("after")),
        List.of(task("t"))))) {
      rig.start(RUN, List.of());
      TimerStarted armed = effectOf(TimerStarted.class,
          rig.activities().nextProjection());
      rig.environment().sleep(Duration.ofHours(1));
      rig.renew(RUN);
      rig.environment().sleep(PAST_EVERY_CLOCK);
      FiringView firing = firingOf(rig.activities().nextProjection());

      assertEquals(armed.dueAt(), firing.dueAt());
      assertEquals(Duration.ofHours(4), waitedBy(firing));
    }
  }

  @Test
  void theVersionOfAnEarlierSemanticsLeavesTheStepToAPerson() {
    try (WorkflowRig rig = WorkflowRig.of(
        chain(lasting("wt", NodeKind.TIMER, "PT1H")),
        FlowEventGraphs.WITHOUT_FLOW_EVENTS)) {
      rig.start(RUN, List.of());
      Projection opened = rig.activities().nextProjection();

      assertEquals(List.of(openedAt("wt", opened)), opened.effects());
    }
  }
}
