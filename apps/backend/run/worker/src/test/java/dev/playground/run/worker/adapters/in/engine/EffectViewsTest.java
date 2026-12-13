package dev.playground.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.playground.process.graph.domain.model.Duration;
import dev.playground.process.graph.domain.model.NodeKind;
import dev.playground.process.graph.domain.model.RunEvent;
import dev.playground.process.graph.domain.model.RunOpenStep;
import dev.playground.process.graph.domain.model.RunRefusal;
import dev.playground.process.graph.domain.model.RunStep;
import dev.playground.process.graph.domain.model.RunToken;
import dev.playground.process.graph.domain.model.StepAssignee;
import dev.playground.process.graph.domain.model.StepField;
import dev.playground.run.core.domain.model.InterpreterEffect;
import dev.playground.run.core.domain.model.TaskAssignee;
import dev.playground.run.core.domain.model.TaskForm;
import dev.playground.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.playground.run.worker.adapters.in.engine.EffectView.FieldView;
import dev.playground.run.worker.adapters.in.engine.EffectView.ExceptionView;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * A forma projetada da etapa aberta e a tradução da decisão para o
 * interpretador e da recusa dele para o update.
 */
class EffectViewsTest {

  private static final Instant OPENED = Instant.parse("2026-12-10T12:00:00Z");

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

    assertEquals(List.of(new FieldView("a", "A", "text", false, List.of(),
        null), new FieldView("b", "B", "choice", true, List.of(), null),
        new FieldView("c", "C", "choice", true, List.of("x", "y"), null)),
        written);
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
        "number"), opened.form().fields().get(0));
    assertEquals(Optional.of(TaskForm.ItemType.NUMBER),
        effect.form().fields().get(0).itemType());
    assertEquals(Optional.empty(), effect.form().fields().get(1).itemType());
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
            List.of(), List.of(), List.of(), Map.of(), null),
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
}
