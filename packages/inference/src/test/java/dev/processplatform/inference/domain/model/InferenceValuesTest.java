package dev.processplatform.inference.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class InferenceValuesTest {

  private static final InferenceUsage USAGE = new InferenceUsage("modelo-1",
      10, 20, 30);

  @Test
  void sumsTwoCallsWithTheVersionOfTheLastThatAnswered() {
    InferenceUsage next = new InferenceUsage("modelo-2", 1, 2, 3);

    assertEquals(new InferenceUsage("modelo-2", 11, 22, 33),
        USAGE.plus(next));
    assertEquals(USAGE, USAGE.plus(InferenceUsage.NONE));
  }

  @Test
  void theProviderIsReadByItsCode() {
    assertEquals(Optional.of(InferenceProvider.ANTHROPIC),
        InferenceProvider.of("anthropic"));
    assertEquals(Optional.of(InferenceProvider.OPENAI),
        InferenceProvider.of(InferenceProvider.OPENAI.value()));
    assertEquals(Optional.empty(), InferenceProvider.of("outro"));
  }

  @ParameterizedTest
  @CsvSource({"-1,0,0", "0,-1,0", "0,0,-1"})
  void aNegativeUsageIsRefused(long input, long output, long cost) {
    assertThrows(IllegalArgumentException.class,
        () -> new InferenceUsage("modelo-1", input, output, cost));
  }
}
