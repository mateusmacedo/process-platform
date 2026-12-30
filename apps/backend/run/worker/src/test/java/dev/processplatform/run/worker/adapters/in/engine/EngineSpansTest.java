package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.application.service.FireTimerStart;
import dev.processplatform.run.core.application.service.ReconcileMigrations;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Outcome;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.model.StartSubscription;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Scope;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.smallrye.mutiny.Uni;

/** Os spans que as atividades emitem fora do código do workflow (ADR 0056). */
class EngineSpansTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Instant STARTED = Instant
      .parse("2026-12-10T12:00:00Z");
  private static final Instant CLOSED = STARTED.plus(Duration.ofHours(3));

  private final RecordedSpans recorded = new RecordedSpans();
  private OpenTelemetrySdk telemetry;

  @BeforeEach
  void startRecording() {
    GlobalOpenTelemetry.resetForTest();
    telemetry = OpenTelemetrySdk.builder().setTracerProvider(
        SdkTracerProvider.builder().addSpanProcessor(recorded).build())
        .buildAndRegisterGlobal();
  }

  @AfterEach
  void stopRecording() {
    telemetry.close();
    GlobalOpenTelemetry.resetForTest();
  }

  private static Authorship at(Instant instant, String key) {
    return new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey(key),
        instant);
  }

  private static ProcessRun open() {
    ProcessRef process = new ProcessRef("p-buy", 2);
    return ProcessRun.start(
        new StartRequest(WORKSPACE, new RunId("r-1"), new CardId("c-1"),
            new BoardId("b-1"), new BindingRef("k-buy", 3), process,
            List.of(), Trigger.COLUMN, Optional.empty()),
        Optional.of(new PublishedVersion(process, "Compras", true)),
        at(STARTED, "evt-start")).state();
  }

  private static ProcessRun closed(Closing.Cause cause,
      Optional<Outcome> outcome) {
    return open().reconcile(
        new EngineState.Closed(cause, outcome, Optional.empty()),
        at(CLOSED, "evt-end")).state();
  }

  /** A atividade em curso, dentro do trace do início da execução. */
  private Span activity() {
    return telemetry.getTracer("test").spanBuilder("RunActivity:Project")
        .startSpan();
  }

  @Test
  void theFinishedRunLeavesASpanWithItsWholeDurationInItsTrace() {
    ProcessRun run = closed(Closing.Cause.COMPLETED,
        Optional.of(new Outcome(Outcome.Kind.OTHER, "Fim")));
    Span activity = activity();

    try (Scope ignored = activity.makeCurrent()) {
      RunSpan.ofFinished(List.of(new EffectView.Finished("other", "Fim")),
          run);
    }

    SpanData span = recorded.all().getFirst();
    assertEquals("run completed", span.getName());
    assertEquals(activity.getSpanContext().getTraceId(), span.getTraceId());
    assertEquals(activity.getSpanContext().getSpanId(),
        span.getParentSpanId());
    assertEquals(nanosOf(STARTED), span.getStartEpochNanos());
    assertEquals(nanosOf(CLOSED), span.getEndEpochNanos());
    assertEquals(StatusCode.UNSET, span.getStatus().getStatusCode());
    assertTrue(recorded.asProduced(span).getAttributes().isEmpty(),
        span.toString());
  }

  private static long nanosOf(Instant instant) {
    return TimeUnit.SECONDS.toNanos(instant.getEpochSecond());
  }

  @Test
  void theFailedRunIsMarkedAsAnErrorAndTheCancelledOneIsNot() {
    RunSpan.ofClosed(closed(Closing.Cause.FAILED, Optional.empty()));
    RunSpan.ofClosed(closed(Closing.Cause.CANCELLED, Optional.empty()));

    assertEquals(Map.of("run failed", StatusCode.ERROR, "run cancelled",
        StatusCode.UNSET),
        Map.of(recorded.all().get(0).getName(),
            recorded.all().get(0).getStatus().getStatusCode(),
            recorded.all().get(1).getName(),
            recorded.all().get(1).getStatus().getStatusCode()));
  }

  @Test
  void theRunThatGoesOnLeavesNoSpan() {
    RunSpan.ofClosed(open());
    RunSpan.ofFinished(List.of(), closed(Closing.Cause.FAILED,
        Optional.empty()));

    assertEquals(List.of(), recorded.all());
  }

  @Test
  void eachRoundOfAScheduleStartsItsOwnTrace() {
    ReconcileMigrations reconcile = mock(ReconcileMigrations.class);
    when(reconcile.execute()).thenReturn(Uni.createFrom().item(() -> {
      telemetry.getTracer("test").spanBuilder("GET").startSpan().end();
      return new ReconcileMigrations.Report(1, 1, 0);
    }));
    Span activity = activity();

    try (Scope ignored = activity.makeCurrent()) {
      new MigrationReconcileCheck(reconcile).reconcileOpen();
    }

    SpanData call = recorded.all().get(0);
    SpanData round = recorded.all().get(1);
    assertEquals("process run-migration-reconciler", round.getName());
    assertEquals(SpanKind.CONSUMER, round.getKind());
    assertFalse(round.getParentSpanContext().isValid());
    assertEquals(List.of(), round.getLinks());
    assertEquals(round.getTraceId(), call.getTraceId());
    assertEquals(round.getSpanId(), call.getParentSpanId());
  }

  @Test
  void theFiringOfAStartIsARoundOfItsOwn() {
    StartSubscription timer = StartSamples.byCycle("t", "R/PT1H");
    FireTimerStart fire = mock(FireTimerStart.class);
    when(fire.execute(any())).thenReturn(Uni.createFrom().item(() -> {
      telemetry.getTracer("test").spanBuilder("GetItem").startSpan().end();
      return Optional.empty();
    }));
    Span activity = activity();

    try (Scope ignored = activity.makeCurrent()) {
      new TimerStartFirings(fire).fireStart(TimerStartInput
          .of(StartSamples.binding(timer), timer, 0, "evt-activated"));
    }

    SpanData call = recorded.all().get(0);
    SpanData round = recorded.all().get(1);
    assertEquals("process run-start-timer", round.getName());
    assertEquals(SpanKind.CONSUMER, round.getKind());
    assertFalse(round.getParentSpanContext().isValid());
    assertEquals(round.getSpanId(), call.getParentSpanId());
  }

  @Test
  void theRoundThatStoppedIsMarkedWithTheTypeOfTheFailure() {
    assertThrows(IllegalStateException.class,
        () -> ScheduledRound.traced(ReconcilerWorkflow.SCHEDULE_ID, () -> {
          throw new IllegalStateException("temporal down");
        }));

    SpanData round = recorded.all().getFirst();
    assertEquals("process run-reconciler", round.getName());
    assertEquals(StatusCode.ERROR, round.getStatus().getStatusCode());
    assertEquals(IllegalStateException.class.getName(), round.getAttributes()
        .get(AttributeKey.stringKey("error.type")));
  }
}
