package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.StepAssignee;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.TaskAssignee;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FieldView;

/**
 * A forma projetada da etapa aberta e a tradução da decisão para o
 * interpretador e da recusa dele para o update.
 */
class EffectViewsTest {

  private static final Instant OPENED = Instant.parse("2026-12-10T12:00:00Z");
  private static final ObjectMapper JSON = new ObjectMapper();

  private static RunOpenStep open(String name, List<StepField> fields) {
    return new RunOpenStep("token-2", "sp/t", NodeKind.TASK, name, List.of(),
        RunToken.State.PENDING, RunStep.Waiting.PERSON,
        RunStep.Resolution.COMPLETE, List.of(), false,
        List.of(new RunStep.Boundary("x", " ", "error", true, null, "tx")),
        fields, Map.of(), null, RunOpenStep.Times.NONE);
  }

  private static RunOpenStep attended(StepAssignee assignee) {
    return new RunOpenStep("token-3", "check", NodeKind.HUMAN_TASK,
        "Conferir", List.of(), RunToken.State.PENDING,
        RunStep.Waiting.PERSON, RunStep.Resolution.COMPLETE, List.of(),
        false, List.of(), List.of(), Map.of(), "Compras", assignee,
        new RunOpenStep.Times(new Duration(8, "hours"), null, null, null));
  }

  @Test
  void namesTheStepAndTheOptionByTheAddressWhenTheNameIsBlank() {
    EffectView.StepOpened blank = EffectViews.opened(open(" ", List.of()),
        null, null);
    EffectView.StepOpened missing = EffectViews.opened(open(null, List.of()),
        null, null);

    assertEquals("sp/t", blank.stepName());
    assertEquals("sp/t", missing.stepName());
    assertEquals(List.of(new ExceptionView("x", "x", true)),
        blank.form().exceptions());
  }

  @Test
  void keepsTheOptionsOnlyOfTheChoiceField() {
    List<StepField> fields = List.of(
        new StepField("a", "A", "text", false, List.of("1"), null, null),
        new StepField("b", "B", StepField.CHOICE, true, null, null, null),
        new StepField("c", "C", StepField.CHOICE, true, List.of("x", "y"),
            null, null));

    List<FieldView> written = EffectViews.opened(open("T", fields), null, null)
        .form().fields();

    assertEquals(List.of(
        new FieldView("a", "A", "text", false, List.of(), null, null, null,
            null, null),
        new FieldView("b", "B", "choice", true, List.of(), null, null, null,
            null, null),
        new FieldView("c", "C", "choice", true, List.of("x", "y"), null, null,
            null, null, null)),
        written);
  }

  @Test
  void aFormWithoutARuleKeepsTheProjectionAndTheTaskItAlwaysHad()
      throws JsonProcessingException {
    StepField compiled = new StepField("n", "Nome", "text", true, null,
        "nome", null);
    EffectView.StepOpened opened = EffectViews
        .opened(open("T", List.of(compiled)), null, null);

    InterpreterEffect.StepOpened effect = (InterpreterEffect.StepOpened) EffectTranslation
        .effectsOf(List.of(opened)).get(0);

    assertEquals("{\"id\":\"n\",\"label\":\"Nome\",\"type\":\"text\","
        + "\"required\":true,\"options\":[]}",
        JSON.writeValueAsString(opened.form().fields().get(0)));
    assertEquals(List.of(new TaskForm.FormField("n", "Nome",
        TaskForm.FieldType.TEXT, true, List.of())), effect.form().fields());
  }

  @Test
  void aFormWithARuleTakesTheKeyOfEveryFieldAndTheRuleToTheTask() {
    String rule = "formulario.tipo == \"PJ\"";
    List<StepField> fields = List.of(
        new StepField("f-1", "Tipo", StepField.CHOICE, true,
            List.of("PF", "PJ"), "tipo", null),
        new StepField("f-2", "CNPJ", "text", true, null, "cnpj", null)
            .withVisibleWhen(rule));
    EffectView.StepOpened opened = EffectViews.opened(open("T", fields), null,
        null);

    InterpreterEffect.StepOpened effect = (InterpreterEffect.StepOpened) EffectTranslation
        .effectsOf(List.of(opened)).get(0);

    assertEquals(List.of(
        new FieldView("f-1", "Tipo", "choice", true, List.of("PF", "PJ"),
            null, "tipo", null, null, null),
        new FieldView("f-2", "CNPJ", "text", true, List.of(), null, "cnpj",
            rule, null, null)),
        opened.form().fields());
    assertEquals(List.of(
        new TaskForm.FormField("f-1", "Tipo", TaskForm.FieldType.CHOICE,
            true, List.of("PF", "PJ"), Optional.empty(), Optional.of("tipo"),
            Optional.empty()),
        new TaskForm.FormField("f-2", "CNPJ", TaskForm.FieldType.TEXT, true,
            List.of(), Optional.empty(), Optional.of("cnpj"),
            Optional.of(rule))),
        effect.form().fields());
  }

  @Test
  void carriesTheItemTypeOfTheListFieldToTheTask() {
    List<StepField> fields = List.of(new StepField("l", "Itens",
        StepField.LIST, true, null, null, null, "number"),
        StepField.of("t", "Nome", "text"));
    EffectView.StepOpened opened = EffectViews.opened(open("T", fields), null,
        null);

    InterpreterEffect.StepOpened effect = (InterpreterEffect.StepOpened) EffectTranslation
        .effectsOf(List.of(opened)).get(0);

    assertEquals(new FieldView("l", "Itens", "list", true, List.of(),
        "number", null, null, null, null), opened.form().fields().get(0));
    assertEquals(Optional.of(TaskForm.ItemType.NUMBER),
        effect.form().fields().get(0).itemType());
    assertEquals(Optional.empty(), effect.form().fields().get(1).itemType());
  }

  /** O grupo dos sócios, com a chave de cada subcampo resolvida. */
  private static StepField partners() {
    return new StepField("g", "Sócios", StepField.GROUP, true, null, "socios",
        null).withFields(
            List.of(new StepField("n", "Nome", "text", true, null, "nome",
                null),
                new StepField("p", "Papel", StepField.CHOICE, false,
                    List.of("Administrador", "Cotista"), "papel", null)));
  }

  private static TaskForm.FormField taskFieldOf(EffectView.StepOpened opened) {
    InterpreterEffect.StepOpened effect = (InterpreterEffect.StepOpened) EffectTranslation
        .effectsOf(List.of(opened)).get(0);
    return effect.form().fields().get(0);
  }

  @Test
  void carriesTheSubfieldsOfAGroupToTheTaskWithoutKeysWhenNoFieldHasARule()
      throws JsonProcessingException {
    EffectView.StepOpened opened = EffectViews.opened(
        open("T", List.of(partners())), null, null);
    String written = JSON.writeValueAsString(opened.form().fields().get(0));

    assertEquals("{\"id\":\"g\",\"label\":\"Sócios\",\"type\":\"group\","
        + "\"required\":true,\"options\":[],\"fields\":["
        + "{\"id\":\"n\",\"label\":\"Nome\",\"type\":\"text\","
        + "\"required\":true,\"options\":[]},"
        + "{\"id\":\"p\",\"label\":\"Papel\",\"type\":\"choice\","
        + "\"required\":false,"
        + "\"options\":[\"Administrador\",\"Cotista\"]}]}", written);
    assertEquals(opened.form().fields().get(0),
        JSON.readValue(written, FieldView.class));
    assertEquals(new TaskForm.FormField("g", "Sócios",
        TaskForm.FieldType.GROUP, true, List.of(), Optional.empty(),
        Optional.empty(), Optional.empty(),
        List.of(
            new TaskForm.FormField("n", "Nome", TaskForm.FieldType.TEXT, true,
                List.of()),
            new TaskForm.FormField("p", "Papel", TaskForm.FieldType.CHOICE,
                false, List.of("Administrador", "Cotista")))),
        taskFieldOf(opened));
  }

  @Test
  void carriesTheKeyOfEachSubfieldInTheFormWithARule() {
    StepField minutes = new StepField("m", "Ata", "text", true, null, "ata",
        null).withVisibleWhen("size(formulario.socios) > 1");
    EffectView.StepOpened opened = EffectViews.opened(
        open("T", List.of(partners(), minutes)), null, null);

    TaskForm.FormField group = taskFieldOf(opened);

    assertEquals(Optional.of("socios"), group.key());
    assertEquals(List.of(Optional.of("nome"), Optional.of("papel")),
        group.fields().stream().map(TaskForm.FormField::key).toList());
  }

  @Test
  void aRuleOnlyInASubfieldAlsoSendsTheKeys() {
    StepField group = new StepField("g", "Sócios", StepField.GROUP, true, null,
        "socios", null).withFields(
            List.of(
                new StepField("p", "Papel", "text", true, null, "papel", null),
                new StepField("c", "CNPJ", "text", true, null, "cnpj", null)
                    .withVisibleWhen("linha.papel == \"PJ\"")));

    TaskForm.FormField sent = taskFieldOf(EffectViews
        .opened(open("T", List.of(group)), null, null));

    assertEquals(Optional.of("socios"), sent.key());
    assertEquals(Optional.of("linha.papel == \"PJ\""),
        sent.fields().get(1).visibleWhen());
    assertEquals(List.of(Optional.of("papel"), Optional.of("cnpj")),
        sent.fields().stream().map(TaskForm.FormField::key).toList());
  }

  @Test
  void carriesTheItemOfAForEachToTheTask() {
    RunOpenStep item = new RunOpenStep("token-4", "fe", NodeKind.FOR_EACH,
        "Cotar", List.of(), RunToken.State.PENDING, RunStep.Waiting.ACTIVITY,
        RunStep.Resolution.COMPLETE, List.of(), false, List.of(), List.of(),
        Map.of(), null, null, RunOpenStep.Times.NONE,
        new RunOpenStep.Item(1, "Gráfica Sul"));
    EffectView.StepOpened opened = EffectViews.opened(item, null, null);

    InterpreterEffect.StepOpened effect = (InterpreterEffect.StepOpened) EffectTranslation
        .effectsOf(List.of(opened)).get(0);

    assertEquals(new EffectView.ItemView(1, "Gráfica Sul"),
        opened.form().item());
    assertEquals(Optional.of(new TaskForm.Item(1, "Gráfica Sul")),
        effect.form().item());
    assertEquals(TaskForm.StepKind.FOR_EACH, effect.form().kind());
  }

  @Test
  void translatesTheDecisionAndTheRefusalOfTheInterpreter() {
    DecisionInput unknown = new DecisionInput("e-1", "r.t", "t", "t", "skip",
        List.of(), null, null, null);
    DecisionInput complete = new DecisionInput("e-1", "r.t", "t", "t",
        DecisionInput.COMPLETE, List.of(), null, null, null);

    assertThrows(IllegalArgumentException.class,
        () -> Decisions.eventOf(unknown));
    assertEquals(new RunEvent.Complete("t", "t", Map.of(), null),
        Decisions.eventOf(complete));
    assertEquals(Decisions.RUN_CLOSED,
        Decisions.reasonOf(RunRefusal.NOT_RUNNING));
    assertEquals(Decisions.STEP_ALREADY_RESOLVED,
        Decisions.reasonOf(RunRefusal.UNKNOWN_STEP));
    assertEquals(Decisions.INVALID_DECISION,
        Decisions.reasonOf(RunRefusal.NOTE_REQUIRED));
  }

  @Test
  void refusesAValueThatTheRunDoesNotKnow() {
    List<EffectView> views = List.of(new EffectView.StepOpened("token-2",
        "t", "T", new EffectView.FormView("unknown-kind", "complete",
            List.of(), List.of(), List.of(), Map.of(), null, null),
        null, null));

    assertThrows(IllegalArgumentException.class,
        () -> EffectTranslation.effectsOf(views));
  }

  @Test
  void resolvesTheAssigneeOfTheStepWithTheCardAssignee() {
    StepAssignee role = new StepAssignee(StepAssignee.Kind.ROLE, "role-1");
    StepAssignee person = new StepAssignee(StepAssignee.Kind.PERSON, "p-1");

    assertEquals(new AssigneeView("role", "role-1"),
        EffectViews.assigneeOf(role, "p-card"));
    assertEquals(new AssigneeView("person", "p-1"),
        EffectViews.assigneeOf(person, "p-card"));
    assertEquals(new AssigneeView("person", "p-card"),
        EffectViews.assigneeOf(StepAssignee.CARD_ASSIGNEE, "p-card"));
    assertNull(EffectViews.assigneeOf(StepAssignee.CARD_ASSIGNEE, null));
    assertNull(EffectViews.assigneeOf(null, "p-card"));
  }

  @Test
  void countsTheDueDateFromTheOpeningInEachUnit() {
    assertEquals(Instant.parse("2026-12-10T12:30:00Z"),
        EffectViews.dueAt(OPENED, new Duration(30, "minutes")));
    assertEquals(Instant.parse("2026-12-10T20:00:00Z"),
        EffectViews.dueAt(OPENED, new Duration(8, "hours")));
    assertEquals(Instant.parse("2026-12-12T12:00:00Z"),
        EffectViews.dueAt(OPENED, new Duration(2, "days")));
    assertEquals(Instant.parse("2026-12-24T12:00:00Z"),
        EffectViews.dueAt(OPENED, new Duration(2, "weeks")));
    assertNull(EffectViews.dueAt(OPENED, null));
  }

  @Test
  void theTimerElapsesAfterItsDurationOrAtItsDate() {
    assertEquals(Instant.parse("2026-12-10T15:00:00Z"),
        EffectViews.timerDueAt(OPENED, new RunOpenStep.Times(null, null,
            new Duration(3, "hours"), null)));
    assertEquals(Instant.parse("2026-12-31T21:00:00Z"),
        EffectViews.timerDueAt(OPENED, new RunOpenStep.Times(null, null,
            null, "2026-12-31T18:00-03:00")));
    assertEquals(Instant.parse("2026-12-31T18:00:00Z"),
        EffectViews.timerDueAt(OPENED, new RunOpenStep.Times(null, null,
            null, "2026-12-31T18:00")));
    assertNull(EffectViews.timerDueAt(OPENED, RunOpenStep.Times.NONE));
  }

  @Test
  void theTimerCarriesTheInstantItElapsesToTheRun() {
    RunOpenStep timer = new RunOpenStep("token-4", "wait", NodeKind.TIMER,
        " ", List.of(), RunToken.State.PENDING, RunStep.Waiting.TIME,
        RunStep.Resolution.COMPLETE, List.of(), false, List.of(), List.of(),
        Map.of(), null, null, RunOpenStep.Times.NONE);
    Instant due = Instant.parse("2026-12-10T15:00:00Z");

    EffectView.TimerStarted started = EffectViews.timerStarted(timer, due);
    InterpreterEffect.TimerStarted effect = (InterpreterEffect.TimerStarted) EffectTranslation
        .effectsOf(List.of(started)).get(0);

    assertEquals(new EffectView.TimerStarted("token-4", "wait", "wait",
        "2026-12-10T15:00:00Z"), started);
    assertEquals(new InterpreterEffect.TimerStarted(
        new ActivationId("token-4"),
        "wait", "wait", due), effect);
  }

  @Test
  void theWaitForASignalCarriesTheEventAndTheDueDateToTheRun() {
    RunOpenStep wait = new RunOpenStep("token-5", "w", NodeKind.WAIT_EVENT,
        "Esperar", List.of(), RunToken.State.PENDING,
        RunStep.Waiting.MESSAGE, RunStep.Resolution.CHOOSE, List.of(), false,
        List.of(), List.of(), Map.of(), null, null, RunOpenStep.Times.NONE,
        null, "pago");
    Instant due = Instant.parse("2026-12-10T16:00:00Z");

    EffectView.SignalWaitStarted started = EffectViews.signalWaitStarted(wait,
        due);
    EffectView.SignalWaitStarted undated = EffectViews.signalWaitStarted(wait,
        null);
    InterpreterEffect.SignalWaitStarted effect = (InterpreterEffect.SignalWaitStarted) EffectTranslation
        .effectsOf(List.of(started)).get(0);

    assertEquals(new EffectView.SignalWaitStarted("token-5", "w", "Esperar",
        "pago", "2026-12-10T16:00:00Z"), started);
    assertNull(undated.dueAt());
    assertEquals(new InterpreterEffect.SignalWaitStarted(
        new ActivationId("token-5"), "w", "Esperar", Optional.of("pago"),
        Optional.of(due)), effect);
  }

  @Test
  void theOpenedStepCarriesTheAssigneeAndTheDueDateToTheRun() {
    Instant due = EffectViews.dueAt(OPENED, new Duration(8, "hours"));
    EffectView.StepOpened opened = EffectViews.opened(
        attended(StepAssignee.CARD_ASSIGNEE), "p-card", due);

    InterpreterEffect.StepOpened effect = (InterpreterEffect.StepOpened) EffectTranslation
        .effectsOf(List.of(opened)).get(0);

    assertEquals("2026-12-10T20:00:00Z", opened.dueAt());
    assertEquals(Optional.of(new TaskAssignee(TaskAssignee.Kind.PERSON,
        "p-card")), effect.assignee());
    assertEquals(Optional.of(due), effect.dueAt());
  }

  @Test
  void aStepWithoutAssigneeNorDueDateCarriesNeither() {
    EffectView.StepOpened opened = EffectViews.opened(attended(null), null,
        null);

    InterpreterEffect.StepOpened effect = (InterpreterEffect.StepOpened) EffectTranslation
        .effectsOf(List.of(opened)).get(0);

    assertNull(opened.assignee());
    assertNull(opened.dueAt());
    assertEquals(Optional.empty(), effect.assignee());
    assertEquals(Optional.empty(), effect.dueAt());
  }

  @Test
  void theIncidentOfTheExpiredTaskCarriesTheFormOfTheStep() {
    RunOpenStep check = attended(null);

    EffectView.IncidentOpened incident = EffectViews.taskIncident(check,
        "incident-1");

    assertEquals(new EffectView.IncidentOpened("token-3", "incident-1",
        "check", "Conferir", EffectViews.TASK_EXPIRED, null,
        EffectViews.opened(check, null, null).form(), null), incident);
  }

  @Test
  void theReopenedStepTakesTheChosenAssigneeAndTheDueDate() {
    RunOpenStep check = attended(StepAssignee.CARD_ASSIGNEE);
    EffectView.AssigneeView role = new EffectView.AssigneeView("role", "r-1");

    EffectView.StepOpened reopened = EffectViews.reopened(check, role,
        OPENED);
    EffectView.StepOpened anyone = EffectViews.reopened(check, null, null);

    assertEquals(role, reopened.assignee());
    assertEquals(OPENED.toString(), reopened.dueAt());
    assertEquals(null, anyone.assignee());
    assertEquals(null, anyone.dueAt());
  }

  @Test
  void theCompensationTaskOnlyCompletesWithWhatToUndoAndWhoUndoesIt() {
    EffectView.CompensationStarted byCard = EffectViews.compensationStarted(
        "compensation-1", "pay", "Pagar", "Estornar", null, "p-card");
    EffectView.CompensationStarted byRole = EffectViews.compensationStarted(
        "compensation-2", "pay", "Pagar", "Estornar",
        new StepAssignee(StepAssignee.Kind.ROLE, "financeiro"), "p-card");
    EffectView.CompensationStarted anyone = EffectViews.compensationStarted(
        "compensation-3", "pay", "Pagar", "Estornar", null, null);

    assertEquals(new EffectView.FormView("compensation", "complete",
        List.of(), List.of(), List.of(), Map.of(), null, "Estornar"),
        byCard.form());
    assertEquals(new AssigneeView("person", "p-card"), byCard.assignee());
    assertEquals(new AssigneeView("role", "financeiro"), byRole.assignee());
    assertNull(anyone.assignee());
  }

  @Test
  void theCompensationCarriesTheTaskAndTheStepItUndoesToTheRun() {
    List<InterpreterEffect> effects = EffectTranslation.effectsOf(List.of(
        EffectViews.compensationStarted("compensation-1", "pay", "Pagar",
            "Estornar", null, "p-card"),
        new EffectView.CompensationCompleted("compensation-1", "pay")));

    InterpreterEffect.CompensationStarted started = (InterpreterEffect.CompensationStarted) effects
        .get(0);
    assertEquals(new ActivationId("compensation-1"), started.activation());
    assertEquals("pay", started.compensationOf());
    assertEquals("Pagar", started.stepName());
    assertEquals(TaskForm.StepKind.COMPENSATION, started.form().kind());
    assertEquals(Optional.of("Estornar"), started.form().description());
    assertEquals(Optional.of(new TaskAssignee(TaskAssignee.Kind.PERSON,
        "p-card")), started.assignee());
    assertEquals(new InterpreterEffect.CompensationCompleted(
        new ActivationId("compensation-1"), "pay"), effects.get(1));
  }

  @Test
  void carriesWhatAFileFieldAcceptsToTheTask() throws JsonProcessingException {
    FileRules pdf = new FileRules(List.of("pdf"), 2000);
    StepField contract = new StepField("f", "Contrato", StepField.FILE_TYPE,
        true,
        null, "contrato", null).withFile(pdf);
    EffectView.StepOpened opened = EffectViews.opened(
        open("T", List.of(contract)), null, null);
    String written = JSON.writeValueAsString(opened.form().fields().get(0));

    assertEquals("{\"id\":\"f\",\"label\":\"Contrato\",\"type\":\"file\","
        + "\"required\":true,\"options\":[],"
        + "\"file\":{\"types\":[\"pdf\"],\"maxBytes\":2000}}", written);
    assertEquals(opened.form().fields().get(0),
        JSON.readValue(written, FieldView.class));
    assertEquals(Optional.of(pdf), taskFieldOf(opened).file());
  }

  @Test
  void carriesTheCheckOfAFieldToTheTask() throws JsonProcessingException {
    FieldCheck check = new FieldCheck("c-1", "/v1/{valor}", "não", "block");
    StepField cnpj = new StepField("f", "CNPJ", "text", true, null, "cnpj",
        null).withCheck(check);
    EffectView.StepOpened opened = EffectViews.opened(
        open("T", List.of(cnpj)), null, null);
    FieldView view = opened.form().fields().get(0);

    assertEquals(view,
        JSON.readValue(JSON.writeValueAsString(view), FieldView.class));
    assertEquals(Optional.of(check), taskFieldOf(opened).check());
  }

}
