package dev.processplatform.run.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.TaskData;

class TaskBriefingTest {

  private static TaskBriefing withData(TaskData data, int omittedFields) {
    return new TaskBriefing(Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), data, omittedFields);
  }

  private static TaskData orderData() {
    TaskData.Field item = new TaskData.Field("f-item", "Item", "text", null,
        List.of(), "Notebook");
    return new TaskData(
        List.of(new TaskData.Step("order", "Pedir", List.of(item))),
        List.of());
  }

  @Test
  void aBlankTextCountsAsMissing() {
    TaskBriefing briefing = new TaskBriefing(Optional.of(" "),
        Optional.of(1), Optional.of(""), Optional.of("\n"), TaskData.NONE, 0);

    assertEquals(Optional.empty(), briefing.subject());
    assertEquals(Optional.empty(), briefing.instructions());
    assertEquals(Optional.empty(), briefing.expectedResult());
  }

  @Test
  void hasDataWhenAStepLeftSomething() {
    assertTrue(withData(orderData(), 0).hasData());
  }

  @Test
  void hasDataWhenEverythingWasCut() {
    assertTrue(withData(TaskData.NONE, 2).hasData());
  }

  @Test
  void hasNoDataWhenNothingWasLeftNorCut() {
    assertFalse(TaskBriefing.NONE.hasData());
  }

  @Test
  void refusesANegativeCountOfCutFields() {
    assertThrows(IllegalArgumentException.class,
        () -> withData(TaskData.NONE, -1));
  }

  @Test
  void aFormWithoutTheBriefingHasNothingElseToRead() {
    TaskForm form = new TaskForm(TaskForm.StepKind.TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(),
        Map.of());

    assertEquals(TaskBriefing.NONE, form.briefing());
  }
}
