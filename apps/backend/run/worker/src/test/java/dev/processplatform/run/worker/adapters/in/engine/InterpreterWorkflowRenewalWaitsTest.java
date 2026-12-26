package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.after;
import static dev.processplatform.process.graph.domain.model.BoundaryGraphs.every;
import static dev.processplatform.process.graph.domain.model.EscalationGraphs.nonInterrupting;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.guarded;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.parallel;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.RunGraphs.split;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.complete;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.effectOf;
import static dev.processplatform.run.worker.adapters.in.engine.Projected.openedAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.BoundaryTriggered;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.DetailView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.IncidentResolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;

/**
 * O que faz o recomeço do histórico esperar, a linha única de cada espera e a
 * repetição da borda que para num incidente perto do limite do histórico.
 */
class InterpreterWorkflowRenewalWaitsTest {

  private static final String RUN = "r-1";
  private static final String MILESTONE = "Em análise";
  private static final String WAITING = "Recomeço do histórico à espera";
  private static final String NEAR_THE_LIMIT = "Histórico perto do limite";
  private static final String INCIDENT = "incident-1";
  private static final String ON_THE_CLOCK = "boundary-incident-1";
  private static final Duration LINE_WITHIN = Duration.ofSeconds(10);
  private static final MilestoneAnswer ANSWER = new MilestoneAnswer(
      "e-applied", MILESTONE, "applied", "col-1", null);
  private static final ConnectionDocument ERP = new ConnectionDocument(
      "c-erp", "ERP", "http", "https://erp.example.com", 5, "Idempotency-Key",
      null, true, 120, List.of());

  private static void awaitLine(CapturedLog log, String start) {
    Instant deadline = Instant.now().plus(LINE_WITHIN);
    while (log.messagesStartingWith(start).isEmpty()) {
      if (Instant.now().isAfter(deadline)) {
        throw new AssertionError("a linha não saiu: " + start);
      }
      Thread.onSpinWait();
    }
  }

  private static void assertWaitedOnceFor(String obstacle, CapturedLog log) {
    List<String> lines = log.messagesStartingWith(WAITING);
    assertEquals(1, lines.size(), lines::toString);
    assertTrue(lines.getFirst()
        .matches("Recomeço do histórico à espera de um ponto seguro run=r-1"
            + " impedimento=" + obstacle + " eventos=\\d+ operação=corr-1"),
        lines.getFirst());
  }

  private static ResolutionInput retry(String deliveryId) {
    return new ResolutionInput(deliveryId, INCIDENT, ON_THE_CLOCK,
        ResolutionInput.RETRY, null, Map.of(), null, null, null);
  }

  /** A tarefa "a", com o aviso que se repete, ao lado do marco de "ma". */
  private static Graph warningBesideAMilestone() {
    return graph(
        List.of(node("s", NodeKind.START), split("p", "x", "y"),
            node("a", NodeKind.HUMAN_TASK),
            nonInterrupting(every("aviso", "a", "R3/PT1H")), task("r-aviso"),
            task("ma").with(NodeField.MILESTONE, MILESTONE), end("e1"),
            end("e2"), end("e3")),
        List.of(link("s", "p"), link("p", "x", "a"), link("p", "y", "ma"),
            link("a", "e1"), link("ma", "e2"), link("aviso", "r-aviso"),
            link("r-aviso", "e3")));
  }

  @Test
  void theActivityInCourseHoldsTheRenewalAndLeavesOneLine() {
    FakeActivityWorker worker = new FakeActivityWorker();
    worker.hold();
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.renewable(
            parallel(List.of(request("req"), task("n")),
                List.of(task("t1"), task("t2"), task("t3"))),
            worker)) {
      rig.activities().connection(ERP);
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened t1 = openedAt("t1", rig.activities().nextProjection());
      worker.nextCall();
      rig.tell(RUN, RenewableWorkflow.RENEW);
      workflow.decide(complete(t1));
      StepOpened t2 = openedAt("t2", rig.activities().nextProjection());
      workflow.decide(complete(t2));
      openedAt("t3", rig.activities().nextProjection());
      awaitLine(log, WAITING);
      int whileInCourse = rig.activities().loadsOf(RUN);
      worker.release();
      openedAt("n", rig.activities().nextProjection());
      rig.awaitHistories(RUN, 2);

      assertEquals(1, whileInCourse);
      assertWaitedOnceFor(HistoryRenewal.ACTIVITY_OPEN, log);
    }
  }

  @Test
  void theMilestoneHoldsTheRenewalUntilTheBoardAnswers() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.renewable(warningBesideAMilestone())) {
      RunWorkflow workflow = rig.start(RUN, List.of(MILESTONE));
      rig.activities().nextProjection();
      rig.tell(RUN, RenewableWorkflow.RENEW);
      awaitLine(log, WAITING);
      workflow.milestoneAnswered(ANSWER);
      openedAt("ma", rig.activities().nextProjection());
      rig.awaitHistories(RUN, 2);

      assertWaitedOnceFor(HistoryRenewal.MILESTONE_OPEN, log);
      assertEquals(List.of(), log.messagesStartingWith(NEAR_THE_LIMIT));
    }
  }

  @Test
  void whatThePauseRetainsHoldsTheRenewalUntilTheRunIsResumed() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.renewable(guarded(
            node("a", NodeKind.HUMAN_TASK), after("b", "a", "PT1H")))) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      workflow.pause();
      rig.activities().nextResult();
      rig.environment().sleep(Duration.ofHours(2));
      rig.activities().nextProjection();
      rig.tell(RUN, RenewableWorkflow.RENEW);
      awaitLine(log, WAITING);
      workflow.resume();
      openedAt("r-b", rig.activities().nextProjection());
      rig.awaitHistories(RUN, 2);

      assertWaitedOnceFor(HistoryRenewal.STEP_RETAINED, log);
    }
  }

  @Test
  void theStateThatDoesNotFitKeepsTheRunInTheSameHistory() {
    Graph drawn = sequence(
        RunGraphs.withFields(task("a"), RunGraphs.field("texto", "text")),
        task("b"), task("c"));
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.renewable(drawn)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      StepOpened a = openedAt("a", rig.activities().nextProjection());
      workflow.decide(complete(a,
          Map.of("texto", "x".repeat(HistoryRenewal.LARGEST_INPUT))));
      StepOpened b = openedAt("b", rig.activities().nextProjection());
      rig.tell(RUN, RenewableWorkflow.RENEW);
      awaitLine(log, WAITING);
      workflow.decide(complete(b));
      openedAt("c", rig.activities().nextProjection());

      assertEquals(1, rig.activities().loadsOf(RUN));
      assertWaitedOnceFor(HistoryRenewal.STATE_TOO_LARGE, log);
    }
  }

  @Test
  void nearTheLimitTheRepetitionStopsInAnIncidentAndComesBackWithTheRenewal() {
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.renewable(warningBesideAMilestone())) {
      RunWorkflow workflow = rig.start(RUN, List.of(MILESTONE));
      openedAt("a", rig.activities().nextProjection());
      rig.tell(RUN, RenewableWorkflow.NEARLY_FULL);
      Projection stopped = rig.activities().nextProjection();
      rig.environment().sleep(Duration.ofMinutes(150));
      boolean silent = rig.activities().noProjectionWaiting();
      workflow.resolveIncident(retry("d-early"));
      ResolutionRejection refused = rig.activities().nextResolutionRejection();
      workflow.milestoneAnswered(ANSWER);
      openedAt("ma", rig.activities().nextProjection());
      Projection closed = rig.activities().nextProjection();
      Projection first = rig.activities().nextProjection();
      Projection second = rig.activities().nextProjection();
      rig.environment().sleep(Duration.ofHours(1));
      Projection third = rig.activities().nextProjection();

      assertEquals("r-1/incident-1", stopped.cause());
      assertEquals(List.of(new IncidentOpened(ON_THE_CLOCK, INCIDENT, "a", "a",
          "history-limit", null, null,
          new DetailView("history-limit",
              "O histórico da execução no motor está perto do limite e não"
                  + " pode recomeçar agora: um marco espera a resposta do"
                  + " quadro. Até lá, as bordas que se repetem ficam paradas;"
                  + " os prazos e as bordas que interrompem seguem valendo. A"
                  + " repetição volta sozinha quando o histórico recomeçar, e"
                  + " tentar de novo confere isso na hora."))),
          stopped.effects());
      assertTrue(silent);
      assertEquals(ResolutionInput.INVALID_RESOLUTION, refused.reason());
      assertEquals(
          "O histórico ainda não pode recomeçar: um marco espera a resposta"
              + " do quadro.",
          refused.message());
      assertEquals("r-1/incident-1/renewed", closed.cause());
      assertEquals(List.of(new IncidentResolved(ON_THE_CLOCK, INCIDENT,
          ResolutionInput.RETRY)), closed.effects());
      assertEquals(List.of(1, 2, 3),
          Stream.of(first, second, third)
              .map(one -> effectOf(BoundaryTriggered.class, one).occurrence())
              .toList());
      assertEquals(2, rig.activities().loadsOf(RUN));
      List<String> warned = log.messagesStartingWith(NEAR_THE_LIMIT);
      assertEquals(1, warned.size(), warned::toString);
      assertTrue(warned.getFirst()
          .matches("Histórico perto do limite; as bordas que se repetem param"
              + " num incidente run=r-1 etapa=a ativação=" + ON_THE_CLOCK
              + " borda=aviso origem=history-limit impedimento="
              + HistoryRenewal.MILESTONE_OPEN
              + " eventos=\\d+ operação=corr-1"),
          warned.getFirst());
    }
  }

  @Test
  void theRetryThatFindsNothingInTheWayClosesTheIncidentAndRenews() {
    try (WorkflowRig rig = WorkflowRig.renewable(warningBesideAMilestone())) {
      RunWorkflow workflow = rig.start(RUN, List.of(MILESTONE));
      rig.activities().nextProjection();
      rig.tell(RUN, RenewableWorkflow.NEARLY_FULL);
      rig.activities().nextProjection();
      rig.activities().holdProjections();
      workflow.milestoneAnswered(ANSWER);
      rig.activities().awaitProjectionHeld();
      workflow.resolveIncident(retry("d-retry"));
      rig.activities().releaseProjections();
      openedAt("ma", rig.activities().nextProjection());
      Projection retried = rig.activities().nextProjection();
      rig.awaitHistories(RUN, 2);

      assertEquals("d-retry", retried.cause());
      assertEquals(List.of(new IncidentResolved(ON_THE_CLOCK, INCIDENT,
          ResolutionInput.RETRY)), retried.effects());
      assertTrue(rig.activities().noProjectionWaiting());
    }
  }

  @Test
  void nearTheLimitWithoutARepetitionNoIncidentOpens() {
    Graph drawn = parallel(List.of(node("a", NodeKind.HUMAN_TASK)),
        List.of(task("ma").with(NodeField.MILESTONE, MILESTONE)));
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.renewable(drawn)) {
      RunWorkflow workflow = rig.start(RUN, List.of(MILESTONE));
      rig.activities().nextProjection();
      rig.tell(RUN, RenewableWorkflow.NEARLY_FULL);
      awaitLine(log, WAITING);
      workflow.milestoneAnswered(ANSWER);
      openedAt("ma", rig.activities().nextProjection());
      rig.awaitHistories(RUN, 2);

      assertEquals(List.of(), log.messagesStartingWith(NEAR_THE_LIMIT));
      assertTrue(rig.activities().noProjectionWaiting());
    }
  }
}
