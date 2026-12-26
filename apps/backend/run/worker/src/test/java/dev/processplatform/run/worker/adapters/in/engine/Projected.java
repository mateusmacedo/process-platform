package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.Map;

import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;

/**
 * O que os testes procuram numa projeção e a decisão da etapa que ela abriu,
 * na execução {@code r-1}.
 */
final class Projected {

  private Projected() {
  }

  static <T extends EffectView> List<T> effectsOf(Class<T> type,
      Projection projection) {
    return projection.effects().stream().filter(type::isInstance)
        .map(type::cast).toList();
  }

  static <T extends EffectView> T effectOf(Class<T> type,
      Projection projection) {
    return effectsOf(type, projection).stream().findFirst()
        .orElseThrow(() -> new AssertionError(
            "sem efeito " + type.getSimpleName() + ": " + projection));
  }

  static StepOpened openedAt(String step, Projection projection) {
    return effectsOf(StepOpened.class, projection).stream()
        .filter(found -> found.step().equals(step)).findFirst()
        .orElseThrow(() -> new AssertionError(
            "a etapa " + step + " não abriu: " + projection));
  }

  static DecisionInput complete(StepOpened step) {
    return complete(step, Map.of());
  }

  static DecisionInput complete(StepOpened step, Map<String, Object> values) {
    return new DecisionInput("e-" + step.activation(),
        "r-1." + step.activation(), step.activation(), step.step(),
        DecisionInput.COMPLETE, List.of(), values, null, null);
  }

  /** A exceção que uma pessoa registra na etapa. */
  static DecisionInput raise(StepOpened step, String exception) {
    return new DecisionInput("e-raise-" + step.activation(),
        "r-1." + step.activation(), step.activation(), step.step(),
        DecisionInput.RAISE, List.of(), Map.of(), null, exception);
  }
}
