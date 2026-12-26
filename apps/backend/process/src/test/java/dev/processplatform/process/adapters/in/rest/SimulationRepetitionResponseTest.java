package dev.processplatform.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RepetitionEnding;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition.Mode;
import dev.processplatform.process.graph.domain.model.StepRepetition.Origin;

/** A etapa que se repete, na resposta da simulação. */
class SimulationRepetitionResponseTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String STEP = "Cotar";

  private static JsonNode shown(StepInstance instance)
      throws JsonProcessingException {
    RunOpenStep open = new RunOpenStep("token-1", "h", NodeKind.HUMAN_TASK,
        STEP, List.of(), RunToken.State.PENDING, RunStep.Waiting.PERSON,
        RunStep.Resolution.COMPLETE, List.of(), false, List.of(), List.of(),
        Map.of(), null, null, RunOpenStep.Times.NONE, null, null, null,
        instance);
    return JSON
        .readTree(JSON.writeValueAsString(
            SimulationOpenStepResponse.of(open, null)))
        .get("repetition");
  }

  private static void assertWritten(String expected, RunEffect effect)
      throws JsonProcessingException {
    assertEquals(JSON.readTree(expected),
        JSON.readTree(JSON.writerFor(SimulationEffectResponse.class)
            .writeValueAsString(SimulationEffectResponse.of(effect))));
  }

  @Test
  void showsWhichInstanceTheStepIs() throws JsonProcessingException {
    assertEquals(
        JSON.readTree("""
            {"mode":"parallel","loopCounter":2,"instancesToGenerate":3,
             "item":{"nome":"Gráfica Sul","limite":1500}}"""),
        shown(new StepInstance(Mode.PARALLEL, 2, 3,
            Map.of("nome", "Gráfica Sul", "limite", 1500d))));
  }

  @Test
  void theStepThatHappensOnceIsNoInstance() throws JsonProcessingException {
    assertTrue(shown(null).isNull());
  }

  @Test
  void writesHowTheRepetitionStartedAndEnded()
      throws JsonProcessingException {
    assertWritten("""
        {"type":"repetition-started","step":"h","name":"Cotar",
         "mode":"sequential","instances":3}""",
        new RunEffect.RepetitionStarted("h", STEP, Mode.SEQUENTIAL, 3));
    assertWritten("""
        {"type":"repetition-ended","step":"h","name":"Cotar",
         "mode":"parallel","created":3,"completed":1,"terminated":2,
         "ending":"completion_condition"}""",
        new RunEffect.RepetitionEnded("h", STEP, Mode.PARALLEL, 3, 1, 2,
            RepetitionEnding.COMPLETION_CONDITION, List.of("token-2")));
  }

  @Test
  void writesWhatWentWrongInTheRepetition() throws JsonProcessingException {
    assertWritten("""
        {"type":"repetition-problem","step":"h","name":"Cotar",
         "expression":"x > 1","message":"O nome x não existe."}""",
        new RunEffect.RepetitionProblem("h", STEP, "x > 1",
            "O nome x não existe."));
    assertWritten("""
        {"type":"repetition-stopped","step":"h","name":"Cotar",
         "token":"token-1","message":"Sem lista."}""",
        new RunEffect.RepetitionStopped("h", STEP, "token-1", Origin.LIST,
            "Sem lista."));
  }
}
