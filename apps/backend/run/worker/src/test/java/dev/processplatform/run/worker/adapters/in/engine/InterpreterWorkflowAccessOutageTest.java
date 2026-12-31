package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ConnectException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.CandidateGapView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.CandidatesUnresolved;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.out.rest.AccessApi;
import dev.processplatform.run.worker.adapters.out.rest.AccessClient;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions.Resolution;
import dev.processplatform.tracing.fixtures.MeasureLines;
import io.smallrye.mutiny.Uni;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;

/**
 * A etapa com o {@code access} sem responder: o workflow espera por ele, em vez
 * de abrir a tarefa sem candidatos.
 *
 * <p>
 * NOTE: a consulta passa pela atividade de verdade, com o cliente REST
 * simulado, para o teste não depender de onde a falha é distinguida.
 */
class InterpreterWorkflowAccessOutageTest {

  private static final String RUN = "r-1";
  private static final String LOGGERS = "dev.processplatform.run.worker";
  private static final String WAITING = "Access unavailable";
  private static final Duration CEILING = Duration.ofSeconds(61);
  private static final Duration REPEAT = Duration.ofMinutes(4);
  private static final AssigneeView LEGAL = new AssigneeView("group",
      "g-legal");
  private static final AssigneeView BOSS = new AssigneeView("person",
      "p-boss");

  private final List<Long> askedAt = new CopyOnWriteArrayList<>();

  private static WorkflowRig rig() {
    return WorkflowRig.of(around(node("h", NodeKind.HUMAN_TASK).with(
        NodeField.CANDIDATES,
        List.of(new Candidate("group", "g-legal"),
            new Candidate("person", null, "\"ana@casa.com\"", null)))),
        Semantics.CURRENT);
  }

  private void accessFails(WorkflowRig rig, int times,
      Supplier<Throwable> failure) {
    accessFails(rig, times, failure,
        Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));
  }

  private void accessFails(WorkflowRig rig, int times,
      Supplier<Throwable> failure, Clock workerClock) {
    AccessClient access = (workspace, references, requestId) -> {
      askedAt.add(rig.environment().currentTimeMillis());
      return askedAt.size() <= times
          ? Uni.createFrom().failure(failure.get())
          : Uni.createFrom().item(new DirectoryResolutions(
              List.of(new Resolution("person", List.of("p-boss"), null))));
    };
    EngineActivities real = new EngineActivities(null, null, null, null, null,
        null, new CandidateLookups(new AccessApi(access, null),
            new AccessWaits(workerClock)),
        null, null);
    rig.activities().directoryAnsweredBy(real::resolveCandidates);
  }

  private static void start(WorkflowRig rig) {
    RunWorkflow workflow = rig.client().newWorkflowStub(RunWorkflow.class,
        WorkflowOptions.newBuilder().setWorkflowId(RUN)
            .setTaskQueue(WorkflowRig.QUEUE).build());
    WorkflowClient.start(workflow::run,
        new RunInput(WorkflowRig.WORKSPACE, RUN, "p-buy", 2, List.of(),
            WorkflowRig.CAUSE, WorkflowRig.CORRELATION, "p-caio", null, "p-ana",
            null));
  }

  private static List<AssigneeView> candidatesOf(List<EffectView> effects) {
    return effects.stream().filter(StepOpened.class::isInstance)
        .map(StepOpened.class::cast).findFirst().orElseThrow().candidates();
  }

  private static List<CandidateGapView> gapsOf(List<EffectView> effects) {
    return effects.stream().filter(CandidatesUnresolved.class::isInstance)
        .map(CandidatesUnresolved.class::cast)
        .flatMap(unresolved -> unresolved.gaps().stream()).toList();
  }

  private static boolean nothingOpened(WorkflowRig rig) {
    return rig.activities().calls().stream()
        .noneMatch(Projection.class::isInstance);
  }

  private List<Duration> intervals() {
    List<Duration> intervals = new ArrayList<>();
    for (int next = 1; next < askedAt.size(); next++) {
      intervals
          .add(Duration.ofMillis(askedAt.get(next) - askedAt.get(next - 1)));
    }
    return intervals;
  }

  private static Stream<Named<Supplier<Throwable>>> unavailabilities() {
    return Stream.of(unavailable("500", () -> new WebApplicationException(500)),
        unavailable("502", () -> new WebApplicationException(502)),
        unavailable("503", () -> new WebApplicationException(503)),
        unavailable("504", () -> new WebApplicationException(504)),
        unavailable("rede",
            () -> new ProcessingException(new ConnectException("recusada"))),
        unavailable("prazo", () -> new TimeoutException("prazo")),
        unavailable("prazo da espera",
            io.smallrye.mutiny.TimeoutException::new));
  }

  private static Named<Supplier<Throwable>> unavailable(String name,
      Supplier<Throwable> failure) {
    return Named.of(name, failure);
  }

  @ParameterizedTest
  @MethodSource("unavailabilities")
  void theTaskOpensWithItsCandidatesWhenTheAccessComesBack(
      Supplier<Throwable> failure) {
    try (WorkflowRig rig = rig()) {
      accessFails(rig, 12, failure);
      start(rig);
      rig.environment().sleep(Duration.ofMinutes(30));

      List<EffectView> effects = rig.activities().nextProjection().effects();

      assertEquals(List.of(LEGAL, BOSS), candidatesOf(effects));
      assertEquals(List.of(), gapsOf(effects));
      assertEquals(13, askedAt.size());
    }
  }

  @Test
  void theStepStaysClosedAndTheAttemptsSpaceOutUpToTheCeiling() {
    try (WorkflowRig rig = rig()) {
      accessFails(rig, Integer.MAX_VALUE,
          () -> new WebApplicationException(503));
      start(rig);
      rig.environment().sleep(Duration.ofHours(1));

      assertTrue(nothingOpened(rig), "a etapa abriu sem o access");
      List<Duration> intervals = intervals();
      assertTrue(intervals.size() > 30 && intervals.size() < 100,
          "tentativas em 1 h: " + askedAt.size());
      assertTrue(intervals.getLast().compareTo(intervals.getFirst()) > 0,
          "o intervalo não cresceu: " + intervals);
      assertTrue(
          intervals.stream().allMatch(gap -> gap.compareTo(CEILING) <= 0),
          "intervalo acima do teto: " + intervals);
    }
  }

  @Test
  void theWaitLeavesOneLineAndOneMeasureAndNotOnePerAttempt() {
    try (CapturedLog log = CapturedLog.of(LOGGERS);
        MeasureLines measures = MeasureLines.capture();
        WorkflowRig rig = rig()) {
      accessFails(rig, 20, () -> new WebApplicationException(503));
      start(rig);
      rig.environment().sleep(Duration.ofMinutes(30));
      rig.activities().nextProjection();

      assertEquals(1, log.messagesStartingWith(WAITING).size(),
          () -> log.messages().toString());
      assertTrue(log.messagesStartingWith(WAITING).getFirst()
          .contains("reason="));
      log.assertCorrelated(WAITING, WorkflowRig.WORKSPACE,
          WorkflowRig.CORRELATION);
      assertEquals(1, measures.of(MetricLines.ACCESS_UNAVAILABLE).size());
    }
  }

  @Test
  void theWaitingLineComesBackEveryFewMinutesAndStopsWhenTheAccessAnswers() {
    try (CapturedLog log = CapturedLog.of(LOGGERS); WorkflowRig rig = rig()) {
      accessFails(rig, 20, () -> new WebApplicationException(503),
          clockOf(rig));
      start(rig);
      rig.environment().sleep(Duration.ofMinutes(30));
      rig.activities().nextProjection();

      List<String> repeated = log.messagesStartingWith(WAITING).stream()
          .filter(line -> line.contains("waitingRuns=1")).toList();
      long ceiling = Duration.ofMillis(askedAt.getLast() - askedAt.getFirst())
          .dividedBy(REPEAT);
      assertTrue(repeated.size() >= 2 && repeated.size() <= ceiling,
          () -> log.messages().toString());

      int written = log.messagesStartingWith(WAITING).size();
      rig.environment().sleep(Duration.ofMinutes(30));
      assertEquals(written, log.messagesStartingWith(WAITING).size());
    }
  }

  private static Clock clockOf(WorkflowRig rig) {
    return new Clock() {
      @Override
      public ZoneId getZone() {
        return ZoneOffset.UTC;
      }

      @Override
      public Clock withZone(ZoneId zone) {
        return this;
      }

      @Override
      public Instant instant() {
        return Instant.ofEpochMilli(rig.environment().currentTimeMillis());
      }
    };
  }

  @Test
  void theCancellationEndsTheRunThatWaitsForTheAccess() {
    try (WorkflowRig rig = rig()) {
      accessFails(rig, Integer.MAX_VALUE,
          () -> new WebApplicationException(503));
      start(rig);
      rig.environment().sleep(Duration.ofMinutes(10));

      rig.stub(RUN).cancel();

      assertEquals(EngineResult.CANCELLED,
          rig.activities().nextResult().closingCause());
      assertTrue(nothingOpened(rig), "a etapa abriu sem o access");
    }
  }

  @Test
  void aRefusalThatArrivesDuringTheWaitEndsItAndOpensTheTask() {
    try (WorkflowRig rig = rig()) {
      accessFails(rig, Integer.MAX_VALUE,
          () -> new WebApplicationException(askedAt.size() <= 8 ? 503 : 403));
      start(rig);
      rig.environment().sleep(Duration.ofMinutes(30));

      assertFalse(nothingOpened(rig), () -> "perguntas: " + askedAt.size());
      List<EffectView> effects = rig.activities().nextProjection().effects();
      assertEquals(List.of(LEGAL), candidatesOf(effects));
      assertEquals(List.of(new CandidateGapView(2, "person", "query_failed")),
          gapsOf(effects));
    }
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 403, 404})
  void aRefusalStillOpensTheTaskAfterFiveAttemptsAndDoesNotCountAsOutage(
      int status) {
    try (CapturedLog log = CapturedLog.of(LOGGERS);
        MeasureLines measures = MeasureLines.capture();
        WorkflowRig rig = rig()) {
      accessFails(rig, Integer.MAX_VALUE,
          () -> new WebApplicationException(status));
      start(rig);
      rig.environment().sleep(Duration.ofMinutes(1));

      List<EffectView> effects = rig.activities().nextProjection().effects();

      assertEquals(List.of(LEGAL), candidatesOf(effects));
      assertEquals(List.of(new CandidateGapView(2, "person", "query_failed")),
          gapsOf(effects));
      assertEquals(5, askedAt.size());
      assertEquals(List.of(), log.messagesStartingWith(WAITING));
      assertEquals(List.of(), measures.of(MetricLines.ACCESS_UNAVAILABLE));
    }
  }
}
