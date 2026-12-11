package dev.playground.task.core.domain.model;

import static dev.playground.task.core.TaskSamples.approvalForm;
import static dev.playground.task.core.TaskSamples.assertRefused;
import static dev.playground.task.core.TaskSamples.choose;
import static dev.playground.task.core.TaskSamples.complete;
import static dev.playground.task.core.TaskSamples.raise;
import static dev.playground.task.core.TaskSamples.simpleForm;
import static dev.playground.task.core.TaskSamples.splitForm;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.playground.task.core.TaskError;
import dev.playground.task.core.TaskError.Code;
import dev.playground.task.core.domain.model.TaskForm.FieldType;
import dev.playground.task.core.domain.model.TaskForm.FormField;
import dev.playground.task.core.domain.model.TaskForm.Option;
import dev.playground.task.core.domain.model.TaskForm.Resolution;
import dev.playground.task.core.domain.model.TaskForm.StepKind;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TaskFormTest {

  private static String refusal(TaskForm form, TaskDecision decision) {
    TaskError error = assertRefused(Code.INVALID_INPUT,
        () -> form.check(decision));
    return error.getMessage();
  }

  @Test
  void acceptsWhatTheStepOffers() {
    approvalForm().check(choose("x-ok"));
    approvalForm().check(raise("e-late"));
    splitForm().check(choose("x-a", "x-b"));
    simpleForm().check(complete(Map.of("f-1", 3)));
  }

  @Test
  void theActionHasToMatchHowTheStepResolves() {
    assertEquals("Esta etapa pede a escolha de um caminho.",
        refusal(approvalForm(), complete(Map.of("f-note", "ok"))));
    assertEquals("Esta etapa não tem caminhos para escolher.",
        refusal(simpleForm(), choose("x-ok")));
  }

  @Test
  void theChoiceTakesOnlyExitsOfTheStepAndOneUnlessInclusive() {
    assertEquals("Escolha um único caminho.",
        refusal(approvalForm(), choose("x-ok", "x-no")));
    assertEquals("Este caminho não existe nesta etapa.",
        refusal(approvalForm(), choose("x-maybe")));
  }

  @Test
  void theRaiseTakesOnlyAnExceptionOfTheStep() {
    assertEquals("Esta exceção não existe nesta etapa.",
        refusal(approvalForm(), raise("e-other")));
  }

  @Test
  void aRequiredFieldNeedsAValueAndAnEmptyLabelShowsThePosition() {
    Map<String, Object> refused = new HashMap<>();
    refused.put("f-1", null);

    assertEquals("Preencha o campo Campo 1.",
        refusal(simpleForm(), complete(refused)));
    assertEquals("Preencha o campo Nota.", refusal(approvalForm(),
        new TaskDecision(TaskDecision.Action.CHOOSE, List.of("x-ok"),
            Map.of(), Optional.empty(),
            Optional.empty())));
  }

  @Test
  void onlyAChoiceHasExitsAndOnlyAListFieldHasOptions() {
    List<Option> exits = List.of(new Option("x-1", "Sim"));
    List<String> options = List.of("a");

    assertThrows(IllegalArgumentException.class,
        () -> new TaskForm(StepKind.DECISION, Resolution.CHOOSE, List.of(),
            List.of(), List.of(), Map.of()));
    assertThrows(IllegalArgumentException.class,
        () -> new TaskForm(StepKind.TASK, Resolution.COMPLETE, exits,
            List.of(), List.of(), Map.of()));
    assertThrows(IllegalArgumentException.class,
        () -> new FormField("f-1", "Campo", FieldType.DATE, false, options));
    assertEquals(options, new FormField("f-1", "Campo", FieldType.CHOICE,
        false, options).options());
  }

  @Test
  void theInitialValuesAreTextOrAMarkOfTheFormFields() {
    List<FormField> fields = List.of(
        new FormField("f-total", "Total", FieldType.NUMBER, false, List.of()),
        new FormField("f-ok", "Confere", FieldType.CHECKBOX, false,
            List.of()));
    Map<String, Object> otherField = Map.of("f-other", "1");
    Map<String, Object> numberNotText = Map.of("f-total", 1000);

    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(), fields, Map.of("f-total", "1000", "f-ok", true));

    assertEquals(Map.of("f-total", "1000", "f-ok", true),
        form.initialValues());
    assertThrows(IllegalArgumentException.class,
        () -> new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
            List.of(), fields, otherField));
    assertThrows(IllegalArgumentException.class,
        () -> new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
            List.of(), fields, numberNotText));
  }
}
