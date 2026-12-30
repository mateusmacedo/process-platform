package dev.processplatform.assistance.consumer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.processplatform.inference.TurnInferenceByProvider;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Multi;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class InferenceDeadlineTest {

  @Test
  void producesTheInferenceBehindTheDeadline() {
    assertInstanceOf(TurnInferenceByProvider.class,
        new UseCases().inference());
  }

  @ParameterizedTest
  @EnumSource(InferenceProvider.class)
  void cutsAndCancelsTheTurnThatPassesItsTime(InferenceProvider provider) {
    AtomicBoolean cancelled = new AtomicBoolean();
    TurnInference silent = new TurnInference() {
      @Override
      public Multi<InferenceEvent> turn(TurnRequest request) {
        return Multi.createFrom().<InferenceEvent>nothing().onCancellation()
            .invoke(() -> cancelled.set(true));
      }

      @Override
      public long maxCostMicros(TurnRequest request) {
        return 0;
      }
    };

    List<InferenceEvent> events = UseCases.withDeadline(silent)
        .turn(new TurnRequest(provider, "instruções", Map.of(), List.of(),
            List.of(), 100, Duration.ofMillis(50)))
        .collect().asList().await().atMost(Duration.ofSeconds(5));

    assertEquals(List.of(), events);
    assertTrue(cancelled.get());
  }
}
