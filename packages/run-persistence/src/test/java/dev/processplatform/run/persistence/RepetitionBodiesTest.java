package dev.processplatform.run.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition.Mode;
import dev.processplatform.run.core.domain.model.Occurrence;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunFact.TaskDispatched;
import dev.processplatform.run.core.domain.model.TaskBriefing;
import dev.processplatform.run.core.domain.model.TaskForm;

/**
 * O corpo dos fatos da etapa que se repete e a instância na tarefa enviada ao
 * {@code task}.
 */
class RepetitionBodiesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Occurrence BY_SYSTEM = RunSamples
      .occurrence("system", "evt-1");

  private static JsonNode bodyOf(RunFact fact)
      throws JsonProcessingException {
    return JSON.readTree(EventBodies.of(fact));
  }

  private static JsonNode json(String single) throws JsonProcessingException {
    return JSON.readTree(single.replace('\'', '"'));
  }

  private static TaskDispatched dispatched(Optional<StepInstance> instance) {
    TaskForm form = new TaskForm(TaskForm.StepKind.HUMAN_TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(),
        Map.of(), Optional.empty(), Optional.empty(), TaskBriefing.NONE,
        instance);
    return new TaskDispatched(BY_SYSTEM, "r-1.token-1", "token-1", "c-1",
        "b-1", "p-buy", 2, "quote", "Cotar", form, Optional.empty(),
        Optional.empty());
  }

  private static JsonNode instanceOf(Object item)
      throws JsonProcessingException {
    return bodyOf(dispatched(
        Optional.of(new StepInstance(Mode.PARALLEL, 2, 3, item))))
        .path("repetition");
  }

  @Test
  void writesHowTheRepetitionStartedAndEnded()
      throws JsonProcessingException {
    assertEquals(json("{'runId':'r-1','step':'quote','stepName':'Cotar',"
        + "'mode':'parallel','instancesToGenerate':3}"),
        bodyOf(new RunFact.RepetitionStarted(BY_SYSTEM, "quote", "Cotar",
            "parallel", 3)));
    assertEquals(json("{'runId':'r-1','step':'quote','stepName':'Cotar',"
        + "'mode':'parallel','created':3,'completed':2,'terminated':1,"
        + "'ending':'completion_condition'}"),
        bodyOf(new RunFact.RepetitionEnded(BY_SYSTEM, "quote", "Cotar",
            "parallel", 3, 2, 1, "completion_condition")));
  }

  @Test
  void writesWhichExpressionWasNotReadAndWhy()
      throws JsonProcessingException {
    assertEquals(json("{'runId':'r-1','step':'quote','stepName':'Cotar',"
        + "'expression':'repeticao.total > x',"
        + "'message':'O nome x não existe.'}"),
        bodyOf(new RunFact.RepetitionProblem(BY_SYSTEM, "quote", "Cotar",
            "repeticao.total > x", "O nome x não existe.")));
  }

  @Test
  void writesTheTextTheNumberAndTheRowOfTheItem()
      throws JsonProcessingException {
    assertEquals(json("{'mode':'parallel','loopCounter':2,"
        + "'instancesToGenerate':3,'item':'Gráfica Sul'}"),
        instanceOf("Gráfica Sul"));
    assertEquals(2.5, instanceOf(2.5).path("item").asDouble());
    assertEquals(json("{'nome':'Gráfica Sul'}"),
        instanceOf(Map.of("nome", "Gráfica Sul")).path("item"));
  }

  @Test
  void leavesTheItemAndTheInstanceOutWhenTheyDoNotExist()
      throws JsonProcessingException {
    assertFalse(instanceOf(null).has("item"));
    assertFalse(bodyOf(dispatched(Optional.empty())).has("repetition"));
  }
}
