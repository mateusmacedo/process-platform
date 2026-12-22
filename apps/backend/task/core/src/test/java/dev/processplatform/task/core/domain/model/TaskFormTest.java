package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.assertRefused;
import static dev.processplatform.task.core.TaskSamples.choose;
import static dev.processplatform.task.core.TaskSamples.complete;
import static dev.processplatform.task.core.TaskSamples.raise;
import static dev.processplatform.task.core.TaskSamples.simpleForm;
import static dev.processplatform.task.core.TaskSamples.splitForm;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.ItemType;
import dev.processplatform.task.core.domain.model.TaskForm.Option;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;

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
  void aRequiredListNeedsAtLeastOneItem() {
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(), List.of(new FormField("f-items", "Itens",
            FieldType.LIST, true, List.of(), Optional.of(ItemType.TEXT))),
        Map.of());

    assertEquals("Preencha o campo Itens.",
        refusal(form, complete(Map.of("f-items", List.of()))));
    form.check(complete(Map.of("f-items", List.of("a", 2))));
  }

  @Test
  void onlyAListFieldHasTheTypeOfItsItems() {
    Optional<ItemType> dates = Optional.of(ItemType.DATE);

    assertEquals(dates, new FormField("f-1", "Datas", FieldType.LIST, false,
        List.of(), dates).itemType());
    assertThrows(IllegalArgumentException.class,
        () -> new FormField("f-1", "Datas", FieldType.LIST, false, List.of()));
    assertThrows(IllegalArgumentException.class,
        () -> new FormField("f-1", "Data", FieldType.DATE, false, List.of(),
            dates));
  }

  @Test
  void theItemOfAForEachHasAPositionAndATextOrNumberValue() {
    TaskForm.Item item = new TaskForm.Item(2, 1500.5);
    TaskForm form = new TaskForm(StepKind.FOR_EACH, Resolution.COMPLETE,
        List.of(), List.of(), List.of(), Map.of(), Optional.of(item));

    assertEquals(Optional.of(item), form.item());
    assertEquals(Optional.empty(), simpleForm().item());
    assertThrows(IllegalArgumentException.class,
        () -> new TaskForm.Item(-1, "a"));
    List<String> listValue = List.of("a");
    assertThrows(IllegalArgumentException.class,
        () -> new TaskForm.Item(0, listValue));
    assertEquals("for-each", StepKind.FOR_EACH.value());
  }

  @Test
  void theCompensationTaskOnlyCompletesAndCarriesWhatToUndo() {
    TaskForm form = new TaskForm(StepKind.COMPENSATION, Resolution.COMPLETE,
        List.of(), List.of(), List.of(), Map.of(), Optional.empty(),
        Optional.of("Estornar o pagamento"));
    TaskForm blank = new TaskForm(StepKind.COMPENSATION, Resolution.COMPLETE,
        List.of(), List.of(), List.of(), Map.of(), Optional.empty(),
        Optional.of("  "));

    form.check(complete(Map.of()));
    assertEquals(Optional.of("Estornar o pagamento"), form.description());
    assertEquals(Optional.empty(), blank.description());
    assertEquals(Optional.empty(), simpleForm().description());
    assertEquals("compensation", StepKind.COMPENSATION.value());
  }

  @Test
  void theInitialValueOfAListIsAListOfTexts() {
    List<FormField> fields = List.of(new FormField("f-items", "Itens",
        FieldType.LIST, false, List.of(), Optional.of(ItemType.NUMBER)));
    List<String> tooMany = Collections
        .nCopies(TaskForm.MAX_LIST_ITEMS + 1, "1");

    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(), fields,
        Map.of("f-items", List.of("1500", "2.5")));

    assertEquals(Map.of("f-items", List.of("1500", "2.5")),
        form.initialValues());
    for (Object refused : List.of(List.of(), List.of(1500), tooMany)) {
      Map<String, Object> initials = Map.of("f-items", refused);
      assertThrows(IllegalArgumentException.class,
          () -> new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
              List.of(), fields, initials));
    }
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
