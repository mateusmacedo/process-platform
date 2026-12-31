package dev.processplatform.assistance.consumer.adapters.in.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.consumer.adapters.in.queue.ConsumerWorld;
import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.FillSamples;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.inference.domain.port.out.InferenceTool;
import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.outbox.MetricLines;
import io.opentelemetry.context.Context;

/** As ferramentas do preenchimento: só as entregas, sem leitura nem ação. */
class FillSuggestionToolsTest {

  private static final AnswerLimits LIMITS = new AnswerLimits(2,
      Duration.ofSeconds(45), Duration.ofMillis(1), 4_000,
      new LoopLimits(70, 8, 60, 3, Duration.ofSeconds(2)), 8_000, 60_000,
      Duration.ofMillis(5));

  private final Scenario scenario = new Scenario();
  private final List<String> measures = new ArrayList<>();

  @Test
  void offersNoReadingAndNoOperationToFillAField() {
    Suggestion filling = FillSamples.pending(Scenario.WORKSPACE,
        FakeGrants.ANA, "", Scenario.NOW);

    List<String> names = new ObservedSuggestionTools(LIMITS, scenario.clock,
        new MetricLines("assistance-consumer", scenario.clock, measures::add),
        Context.root()).of(filling, new ConsumerWorld()).stream()
        .map((InferenceTool tool) -> tool.definition().name()).toList();

    assertEquals(List.of("declare_understanding", "ask_question", "explain",
        "revise_understanding", "revise_question", "revise_explanation"),
        names);
    assertFalse(names.stream().anyMatch(name -> name.startsWith("read_")));
  }
}
