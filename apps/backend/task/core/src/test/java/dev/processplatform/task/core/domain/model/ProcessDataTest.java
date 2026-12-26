package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.orderData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.ProcessData.Field;
import dev.processplatform.task.core.domain.model.ProcessData.Step;

class ProcessDataTest {

  private static Field field(Object value) {
    return new Field("f-1", "Item", "text", Optional.empty(), List.of(),
        value);
  }

  @Test
  void theTaskWithNothingToShowIsEmpty() {
    assertTrue(ProcessData.NONE.isEmpty());
  }

  @Test
  void theDataOfAnEarlierStepIsNotEmpty() {
    assertFalse(orderData().isEmpty());
  }

  @Test
  void theInputsOfTheSubprocessAloneAreNotEmpty() {
    assertFalse(new ProcessData(List.of(field("A-1")), List.of(), 0)
        .isEmpty());
  }

  @Test
  void theDataCutEntirelyStillHasACountToShow() {
    assertFalse(new ProcessData(List.of(), List.of(), 2).isEmpty());
  }

  @Test
  void refusesANegativeCountOfOmittedFields() {
    List<Field> inputs = List.of();
    List<Step> steps = List.of();

    assertThrows(IllegalArgumentException.class,
        () -> new ProcessData(inputs, steps, -1));
  }

  @Test
  void keepsTheItemWithoutValueOfAForEach() {
    List<Object> values = Arrays.asList("sim", null);

    assertEquals(values, field(values).value());
  }

  @Test
  void doesNotFollowTheListItWasMadeFrom() {
    List<Field> fields = new ArrayList<>(List.of(field("A-1")));
    Step step = new Step("n-order", "Registrar pedido", fields);

    fields.clear();

    assertEquals(List.of(field("A-1")), step.fields());
  }
}
