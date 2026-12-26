package dev.processplatform.task.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition;
import dev.processplatform.task.core.domain.model.TaskForm;

/** A instância da etapa que se repete, no JSON do formulário da tarefa. */
class RepetitionEntryTest {

  private static TaskForm formOf(StepInstance instance) {
    TaskForm form = TaskSamples.approvalForm();
    return new TaskForm(form.kind(), form.resolution(), form.choices(),
        form.exceptions(), form.fields(), form.initialValues(), form.item(),
        form.description(), form.presentation(), Optional.of(instance));
  }

  @Test
  void readsBackTheInstanceWithTheRowItResolves() {
    TaskForm form = formOf(new StepInstance(StepRepetition.Mode.PARALLEL, 2,
        3, Map.of("nome", "Gráfica Sul", "nacional", true)));

    assertEquals(form, TaskParts.form(TaskParts.form(form)));
  }

  @Test
  void leavesTheItemOutOfTheInstanceThatHasNone() {
    TaskForm form = formOf(
        new StepInstance(StepRepetition.Mode.SEQUENTIAL, 1, 3, null));
    String stored = TaskParts.form(form);

    assertEquals(form, TaskParts.form(stored));
    assertFalse(stored.contains("\"loopCounter\":1,"
        + "\"instancesToGenerate\":3,\"item\""));
  }

  @Test
  void leavesTheRepetitionOutOfTheFormThatHasNone() {
    String stored = TaskParts.form(TaskSamples.approvalForm());

    assertFalse(stored.contains("repetition"));
    assertEquals(Optional.empty(), TaskParts.form(stored).repetition());
  }
}
