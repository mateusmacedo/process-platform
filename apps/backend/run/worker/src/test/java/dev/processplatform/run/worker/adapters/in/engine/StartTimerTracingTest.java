package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.model.StartGraphs;
import dev.processplatform.run.core.application.service.StartRig;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.model.StartSubscription;
import dev.processplatform.run.worker.adapters.out.engine.WorkflowTracing;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.context.Scope;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;

/**
 * Em que trace cai cada ocorrência de um Início por tempo: o agendamento fica
 * no da ativação do vínculo, mesmo depois de recomeçar o histórico, e cada
 * disparo abre o dele (ADR 0056).
 */
class StartTimerTracingTest {

  private static final String CYCLE = "R2/PT1H";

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

  private List<SpanData> spansStartingWith(String name) {
    return recorded.all().stream()
        .filter(span -> span.getName().startsWith(name)).toList();
  }

  private static List<String> tracesOf(List<SpanData> spans) {
    return spans.stream().map(SpanData::getTraceId).toList();
  }

  @Test
  void eachFiringHasItsOwnTraceAlsoAfterTheHistoryIsRenewed() {
    StartSubscription timer = StartSamples.byCycle("t", CYCLE);
    StartRig starts = new StartRig(new CelExpressionEngine());
    starts.processes().publish(StartSamples.PROCESS, StartSamples.PROCESS_NAME,
        StartGraphs.alternatives(StartGraphs.byCycle("t", CYCLE)));
    starts.subscriptions().put(StartSamples.binding(timer));
    Span activation = telemetry.getTracer("test")
        .spanBuilder("process binding.activated.v1").startSpan();

    try (TimerStartRig rig = TimerStartRig.traced(
        new WorkflowTracing(telemetry, false),
        new TimerStartFirings(starts.timerStarts()))) {
      try (Scope ignored = activation.makeCurrent()) {
        rig.schedule(TimerStartInput.of(StartSamples.binding(timer), timer, 0,
            "evt-activated"));
      }
      rig.awaitEnd();
    } finally {
      activation.end();
    }

    String trace = activation.getSpanContext().getTraceId();
    List<SpanData> firings = spansStartingWith("process run-start-timer");
    assertEquals(2, starts.requested().size());
    assertEquals(2, tracesOf(firings).stream().distinct().count());
    assertFalse(tracesOf(firings).contains(trace));
    assertTrue(firings.stream()
        .noneMatch(span -> span.getParentSpanContext().isValid()));
    assertEquals(List.of(trace), tracesOf(
        spansStartingWith("StartContinueAsNewWorkflow:TimerStartWorkflow")));
    assertEquals(List.of(trace, trace),
        tracesOf(spansStartingWith("RunActivity:")));
  }
}
