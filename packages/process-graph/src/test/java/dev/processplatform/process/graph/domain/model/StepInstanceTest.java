package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StepInstanceTest {

  @Test
  void acceptsFromTheFirstToTheLastInstance() {
    assertEquals(1, instance(1).loopCounter());
    assertEquals(3, instance(3).loopCounter());
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 4})
  void refusesAnInstanceOutOfTheTotal(int loopCounter) {
    IllegalArgumentException refused = assertThrows(
        IllegalArgumentException.class, () -> instance(loopCounter));

    assertEquals("a instância " + loopCounter
        + " não existe numa repetição de 3", refused.getMessage());
  }

  private static StepInstance instance(int loopCounter) {
    return new StepInstance(StepRepetition.Mode.PARALLEL, loopCounter, 3,
        null);
  }
}
