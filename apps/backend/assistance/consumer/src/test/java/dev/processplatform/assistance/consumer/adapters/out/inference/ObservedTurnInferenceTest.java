package dev.processplatform.assistance.consumer.adapters.out.inference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.port.out.TurnInference;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.context.Context;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.smallrye.mutiny.Multi;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ObservedTurnInferenceTest {

  private static final String MARK = "marca-do-conteudo";

  @Test
  void tracesTheBrokenTurnWithoutWhatItCarried() {
    RecordedSpans recorded = new RecordedSpans();
    List<String> measures = new ArrayList<>();
    GlobalOpenTelemetry.resetForTest();
    try (OpenTelemetrySdk telemetry = OpenTelemetrySdk.builder()
        .setTracerProvider(
            SdkTracerProvider.builder().addSpanProcessor(recorded).build())
        .buildAndRegisterGlobal()) {
      ObservedTurnInference observed = new ObservedTurnInference(broken(),
          new MetricLines("assistance-consumer", Clock.systemUTC(),
              measures::add),
          SuggestionId.of(Scenario.WORKSPACE, FakeGrants.ANA,
              new IdempotencyKey("key-1")),
          Context.root());

      var waiting = observed.turn(request()).collect().asList().await();
      Duration patience = Duration.ofSeconds(5);

      assertThrows(IllegalStateException.class,
          () -> waiting.atMost(patience));

      List<SpanData> spans = recorded.asProduced();
      assertEquals(List.of("assistance turn"),
          spans.stream().map(SpanData::getName).toList());
      assertTrue(spans.get(0).getAttributes().isEmpty());
      assertEquals(List.of(), spans.get(0).getEvents());
      assertFalse(spans.get(0).toString().contains(MARK));
      assertEquals(1, measures.size());
      assertFalse(measures.get(0).contains(MARK), measures.get(0));
    } finally {
      GlobalOpenTelemetry.resetForTest();
    }
  }

  @Test
  void countsTheReservationHeldWhenTheTurnEndsWithoutItsEnd() {
    assertEquals(1, heldBy(Multi.createFrom().<InferenceEvent>empty()));
  }

  @Test
  void countsNothingHeldWhenTheTurnSaysWhatItConsumed() {
    assertEquals(0, heldBy(Multi.createFrom()
        .<InferenceEvent>item(new InferenceEvent.TurnEnded(
            TurnStatus.COMPLETED, InferenceUsage.NONE, Duration.ZERO))));
  }

  private static int heldBy(Multi<InferenceEvent> answered) {
    List<String> measures = new ArrayList<>();
    TurnInference scripted = new TurnInference() {
      @Override
      public Multi<InferenceEvent> turn(TurnRequest request) {
        return answered;
      }

      @Override
      public long maxCostMicros(TurnRequest request) {
        return 0;
      }
    };
    new ObservedTurnInference(scripted,
        new MetricLines("assistance-consumer", Clock.systemUTC(),
            measures::add),
        SuggestionId.of(Scenario.WORKSPACE, FakeGrants.ANA,
            new IdempotencyKey("key-1")),
        Context.root()).turn(request()).collect().asList().await()
        .atMost(Duration.ofSeconds(5));
    return measures.size();
  }

  private static TurnRequest request() {
    return new TurnRequest(InferenceProvider.ANTHROPIC, "instruções",
        Map.of("text", MARK), List.of(), List.of(), 100,
        Duration.ofSeconds(1));
  }

  private static TurnInference broken() {
    return new TurnInference() {
      @Override
      public Multi<InferenceEvent> turn(TurnRequest request) {
        return Multi.createFrom()
            .failure(new IllegalStateException(MARK));
      }

      @Override
      public long maxCostMicros(TurnRequest request) {
        return 0;
      }
    };
  }
}
