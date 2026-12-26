package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;

import org.junit.jupiter.api.Test;

class TaskPresentationTest {

  private static HumanTask presentedAs(TaskPresentation presentation) {
    TaskForm form = approvalForm();
    return openTask(new TaskForm(form.kind(), form.resolution(),
        form.choices(), form.exceptions(), form.fields(),
        form.initialValues(), form.item(), form.description(), presentation));
  }

  @Test
  void theTaskShowsTheSubjectCalculatedAtTheOpening() {
    HumanTask task = presentedAs(new TaskPresentation(
        Optional.of("Compra de Notebook"), Optional.empty(),
        Optional.empty()));

    assertEquals("Compra de Notebook", task.subject());
  }

  @Test
  void theTaskWithoutSubjectShowsTheNameOfTheStep() {
    assertEquals("Aprovar compra", openTask(approvalForm()).subject());
  }

  @Test
  void theBlankTextIsTheSameAsNoText() {
    assertEquals(TaskPresentation.NONE, new TaskPresentation(
        Optional.of(" "), Optional.of(""), Optional.of("\n")));
  }
}
