package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.RepetitionEnding;
import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition.Mode;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FormView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.InstanceView;

/** A repetição na língua do {@code run-core} e no histórico do Temporal. */
class RepetitionTranslationTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String QUOTE = "Cotar";

  private static InterpreterEffect effectOf(EffectView view) {
    return EffectTranslation.effectsOf(List.of(view)).getFirst();
  }

  private static EffectView recorded(EffectView view)
      throws JsonProcessingException {
    return JSON.readValue(JSON.writeValueAsString(view), EffectView.class);
  }

  private static FormView formOf(InstanceView instance) {
    return new FormView("human-task", "complete", List.of(), List.of(),
        List.of(), Map.of(), null, null, null, instance);
  }

  @Test
  void translatesHowTheRepetitionStartedAndEnded()
      throws JsonProcessingException {
    assertEquals(
        new InterpreterEffect.RepetitionStarted("quote", QUOTE,
            Mode.SEQUENTIAL, 3),
        effectOf(recorded(new EffectView.RepetitionStarted("quote", QUOTE,
            "sequential", 3))));
    assertEquals(
        new InterpreterEffect.RepetitionEnded("quote", QUOTE, Mode.PARALLEL,
            3, 2, 1, RepetitionEnding.COMPLETION_CONDITION),
        effectOf(recorded(new EffectView.RepetitionEnded("quote", QUOTE,
            "parallel", 3, 2, 1, "completion_condition"))));
  }

  @Test
  void translatesTheConditionThatWasNotRead()
      throws JsonProcessingException {
    assertEquals(
        new InterpreterEffect.RepetitionProblem("quote", QUOTE, "x > 1",
            "O nome x não existe."),
        effectOf(recorded(new EffectView.RepetitionProblem("quote", QUOTE,
            "x > 1", "O nome x não existe."))));
  }

  @Test
  void refusesAModeItDoesNotKnow() {
    EffectView unknown = new EffectView.RepetitionStarted("quote", QUOTE,
        "random", 3);

    assertThrows(IllegalArgumentException.class, () -> effectOf(unknown));
  }

  @Test
  void theTaskCarriesTheInstanceWithTheRowOfItsItem()
      throws JsonProcessingException {
    Map<String, Object> row = Map.of("nome", "Gráfica Sul", "limite", 1500.5);
    EffectView.StepOpened opened = new EffectView.StepOpened("token-1",
        "quote", QUOTE, formOf(new InstanceView("parallel", 2, 3, row)), null,
        null);

    InterpreterEffect.StepOpened translated = assertInstanceOf(
        InterpreterEffect.StepOpened.class, effectOf(recorded(opened)));

    assertEquals(Optional.of(new StepInstance(Mode.PARALLEL, 2, 3, row)),
        translated.form().repetition());
  }

  @Test
  void theFormOfAStepThatHappensOnceKeepsTheJsonOfTheRecordedHistories()
      throws JsonProcessingException {
    assertFalse(
        JSON.writeValueAsString(formOf(null)).contains("repetition"));
    assertFalse(JSON
        .writeValueAsString(formOf(new InstanceView("parallel", 1, 2, null)))
        .contains("item"));
  }
}
