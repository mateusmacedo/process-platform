package dev.processplatform.task.core.domain.model;

import static dev.processplatform.task.core.TaskSamples.EXPRESSIONS;
import static dev.processplatform.task.core.TaskSamples.approvalForm;
import static dev.processplatform.task.core.TaskSamples.assertRefused;
import static dev.processplatform.task.core.TaskSamples.choose;
import static dev.processplatform.task.core.TaskSamples.complete;
import static dev.processplatform.task.core.TaskSamples.partnersField;
import static dev.processplatform.task.core.TaskSamples.partnersForm;
import static dev.processplatform.task.core.TaskSamples.raise;
import static dev.processplatform.task.core.TaskSamples.simpleForm;
import static dev.processplatform.task.core.TaskSamples.splitForm;
import static dev.processplatform.task.core.TaskSamples.supplierForm;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FieldCheck;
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
        () -> form.accept(decision, EXPRESSIONS));
    return error.getMessage();
  }

  @Test
  void acceptsWhatTheStepOffers() {
    assertAccepted(approvalForm(), choose("x-ok"));
    assertAccepted(approvalForm(), raise("e-late"));
    assertAccepted(splitForm(), choose("x-a", "x-b"));
    assertAccepted(simpleForm(), complete(Map.of("f-1", 3)));
  }

  private static void assertAccepted(TaskForm form, TaskDecision decision) {
    assertEquals(decision, form.accept(decision, EXPRESSIONS));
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
  void aHiddenFieldIsNotAskedAndItsValueLeavesTheDecision() {
    TaskDecision accepted = supplierForm().accept(
        complete(Map.of("f-type", "PF", "f-cnpj", "11.111.111/0001-11",
            "f-size", "ME", "f-name", "Ana", "f-other", 1)),
        EXPRESSIONS);

    assertEquals(complete(
        Map.of("f-type", "PF", "f-name", "Ana", "f-other", 1)), accepted);
  }

  @Test
  void aShownFieldIsAskedAndKeepsItsValue() {
    TaskDecision legal = complete(Map.of("f-type", "PJ", "f-cnpj",
        "11.111.111/0001-11", "f-size", "ME", "f-name", "Papelaria"));

    assertEquals("Preencha o campo CNPJ.", refusal(supplierForm(),
        complete(Map.of("f-type", "PJ", "f-name", "Papelaria"))));
    assertEquals(legal, supplierForm().accept(legal, EXPRESSIONS));
  }

  @Test
  void aFieldWithoutLabelIsNamedByItsPositionInTheWholeForm() {
    assertEquals("Preencha o campo Campo 4.",
        refusal(supplierForm(), complete(Map.of("f-type", "PF"))));
  }

  @Test
  void theChoiceAlsoLeavesTheHiddenFieldsOut() {
    TaskForm form = new TaskForm(StepKind.APPROVAL, Resolution.CHOOSE,
        List.of(new Option("x-ok", "Aprovar")), List.of(),
        supplierForm().fields(), Map.of());
    TaskDecision decision = new TaskDecision(TaskDecision.Action.CHOOSE,
        List.of("x-ok"), Map.of("f-type", "PF", "f-cnpj", "1", "f-name",
            "Ana"),
        Optional.of("Pode"), Optional.empty());

    TaskDecision accepted = form.accept(decision, EXPRESSIONS);

    assertEquals(Map.of("f-type", "PF", "f-name", "Ana"), accepted.values());
    assertEquals(List.of("x-ok"), accepted.exits());
    assertEquals(Optional.of("Pode"), accepted.note());
  }

  @Test
  void aRuleReadsNumbersListsAndUntouchedCheckboxes() {
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(
            new FormField("valor", "Valor", FieldType.NUMBER, false,
                List.of()),
            new FormField("itens", "Itens", FieldType.LIST, false, List.of(),
                Optional.of(ItemType.TEXT)),
            new FormField("urgente", "Urgente", FieldType.CHECKBOX, false,
                List.of()),
            ruled("alto", "formulario.valor > 1000"),
            ruled("muitos", "size(formulario.itens) > 1"),
            ruled("calmo", "!formulario.urgente")),
        Map.of());
    TaskDecision decision = complete(Map.of("valor",
        new BigDecimal("1000.5"), "itens", List.of("a", "b"), "alto", "1",
        "muitos", "2", "calmo", "3"));

    assertEquals(decision, form.accept(decision, EXPRESSIONS));
  }

  @Test
  void aRuleReadsTheNumberThatComesAsText() {
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(
            new FormField("valor", "Valor", FieldType.NUMBER, false,
                List.of()),
            ruled("alto", "formulario.valor > 1000")),
        Map.of());
    TaskDecision high = complete(Map.of("valor", "1500", "alto", "sim"));

    assertEquals(high, form.accept(high, EXPRESSIONS));
    assertEquals(complete(Map.of("valor", "500")), form.accept(
        complete(Map.of("valor", "500", "alto", "sim")), EXPRESSIONS));
  }

  private static FormField ruled(String id, String rule) {
    return new FormField(id, id, FieldType.TEXT, true, List.of(),
        Optional.empty(), Optional.empty(), Optional.of(rule));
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
    form.accept(complete(Map.of("f-items", List.of("a", 2))), EXPRESSIONS);
  }

  private static TaskDecision partners(Object... rows) {
    return complete(Map.of("f-partners", List.of(rows)));
  }

  @Test
  void aGroupKeepsItsRowsAsTheyCame() {
    TaskDecision decision = partners(
        Map.of("s-name", "Ana", "s-share", new BigDecimal("60.5"),
            "s-signs", true),
        Map.of("s-name", "Bruno"));

    assertEquals(decision, partnersForm().accept(decision, EXPRESSIONS));
  }

  @Test
  void aRequiredGroupNeedsAtLeastOneRow() {
    assertEquals("Preencha o campo Sócios.",
        refusal(partnersForm(), complete(Map.of())));
    assertEquals("Preencha o campo Sócios.",
        refusal(partnersForm(), partners()));
  }

  @Test
  void theRefusalOfARowSaysWhichRowAndWhichField() {
    Map<String, Object> ana = Map.of("s-name", "Ana");

    assertEquals("Preencha o campo Sócios, linha 2: Campo 1.",
        refusal(partnersForm(), partners(ana, Map.of("s-share", 40))));
    assertEquals("Corrija o valor do campo Sócios, linha 2: Cota.",
        refusal(partnersForm(), partners(ana,
            Map.of("s-name", "Bruno", "s-share", "metade"))));
    assertEquals("Corrija o valor do campo Sócios, linha 2.",
        refusal(partnersForm(), partners(ana, Map.of("s-signs", false))));
  }

  @Test
  void aGroupTakesOnlyRows() {
    assertEquals("Corrija o valor do campo Sócios.",
        refusal(partnersForm(), partners("Ana")));
    assertEquals("Corrija o valor do campo Sócios.",
        refusal(partnersForm(), complete(Map.of("f-partners", "Ana"))));
  }

  @Test
  void anOptionalGroupMayStayEmptyButItsRowsAreStillChecked() {
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(), List.of(partnersField(false,
            Optional.empty())),
        Map.of());

    form.accept(complete(Map.of()), EXPRESSIONS);
    assertEquals("Preencha o campo Sócios, linha 1: Campo 1.",
        refusal(form, partners(Map.of("s-share", 40))));
  }

  @Test
  void aHiddenGroupLeavesTheDecisionWithoutBeingChecked() {
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(
            new FormField("f-type", "Tipo", FieldType.TEXT, true, List.of(),
                Optional.empty(), Optional.of("tipo"), Optional.empty()),
            partnersField(true, Optional.of("formulario.tipo == \"PJ\""))),
        Map.of());
    TaskDecision decision = complete(Map.of("f-type", "PF", "f-partners",
        List.of(Map.of("s-share", 40))));

    assertEquals(complete(Map.of("f-type", "PF")),
        form.accept(decision, EXPRESSIONS));
  }

  @Test
  void aRuleReadsTheRowsOfAGroup() {
    TaskForm form = new TaskForm(StepKind.TASK, Resolution.COMPLETE,
        List.of(), List.of(),
        List.of(partnersField(true, Optional.empty()),
            ruled("ata", "size(formulario.socios) > 1")),
        Map.of());
    Map<String, Object> ana = Map.of("s-name", "Ana");

    assertEquals(partners(ana), form.accept(partners(ana), EXPRESSIONS));
    assertEquals("Preencha o campo ata.",
        refusal(form, partners(ana, Map.of("s-name", "Bruno"))));
  }

  @Test
  void onlyAGroupAndAlwaysHasSubfields() {
    List<FormField> subfields = partnersForm().fields().get(0).fields();

    assertEquals(3, subfields.size());
    assertThrows(IllegalArgumentException.class,
        () -> new FormField("f-1", "Sócios", FieldType.GROUP, false,
            List.of()));
    assertThrows(IllegalArgumentException.class,
        () -> new FormField("f-1", "Nome", FieldType.TEXT, false, List.of(),
            Optional.empty(), Optional.empty(), Optional.empty(),
            subfields));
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

    form.accept(complete(Map.of()), EXPRESSIONS);
    assertEquals(Optional.of("Estornar o pagamento"), form.description());
    assertEquals(Optional.empty(), blank.description());
    assertEquals(Optional.empty(), simpleForm().description());
    assertEquals("compensation", StepKind.COMPENSATION.value());
    assertEquals("ad-hoc", StepKind.AD_HOC.value());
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

  @Test
  void onlyATextFieldHasACheck() {
    Optional<FieldCheck> check = Optional
        .of(new FieldCheck("c-1", "/v1/{valor}", "não", FieldCheck.ALLOW));

    assertThrows(IllegalArgumentException.class,
        () -> new FormField("f-1", "Campo", FieldType.NUMBER, false, List.of(),
            Optional.empty(), Optional.empty(), Optional.empty(), List.of(),
            Optional.empty(), check));
  }
}
