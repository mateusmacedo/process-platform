package dev.playground.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.playground.process.graph.domain.model.NodeKind;
import dev.playground.process.graph.domain.model.RunEvent;
import dev.playground.process.graph.domain.model.RunOpenStep;
import dev.playground.process.graph.domain.model.RunRefusal;
import dev.playground.process.graph.domain.model.RunStep;
import dev.playground.process.graph.domain.model.RunToken;
import dev.playground.process.graph.domain.model.StepField;
import dev.playground.run.worker.adapters.in.engine.EffectView.FieldView;
import dev.playground.run.worker.adapters.in.engine.EffectView.ExceptionView;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * A forma projetada da etapa aberta e a tradução da decisão para o
 * interpretador e da recusa dele para o update.
 */
class EffectViewsTest {

  private static RunOpenStep open(String name, List<StepField> fields) {
    return new RunOpenStep("token-2", "sp/t", NodeKind.TASK, name, List.of(),
        RunToken.State.PENDING, RunStep.Waiting.PERSON,
        RunStep.Resolution.COMPLETE, List.of(), false,
        List.of(new RunStep.Boundary("x", " ", "error", true, null, "tx")),
        fields, Map.of(), null, RunOpenStep.Times.NONE);
  }

  @Test
  void namesTheStepAndTheOptionByTheAddressWhenTheNameIsBlank() {
    EffectView.StepOpened blank = EffectViews.opened(open(" ", List.of()));
    EffectView.StepOpened missing = EffectViews.opened(open(null, List.of()));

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

    List<FieldView> written = EffectViews.opened(open("T", fields)).form()
        .fields();

    assertEquals(List.of(new FieldView("a", "A", "text", false, List.of()),
        new FieldView("b", "B", "choice", true, List.of()),
        new FieldView("c", "C", "choice", true, List.of("x", "y"))), written);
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
            List.of(), List.of(), List.of(), Map.of())));

    assertThrows(IllegalArgumentException.class,
        () -> EffectTranslation.effectsOf(views));
  }
}
