package dev.processplatform.run.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition.Mode;
import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.TaskBriefing;
import dev.processplatform.run.core.domain.model.TaskForm;

/**
 * A instância da etapa que se repete, na ativação e no incidente gravados com
 * a execução: volta como foi e sai do JSON das outras etapas.
 */
class RepetitionPartsTest {

  private static final StepInstance PER_SUPPLIER = new StepInstance(
      Mode.PARALLEL, 2, 3, Map.of("nome", "Gráfica Sul", "limite", 1500));

  private static Activation taskOf(Optional<StepInstance> instance) {
    return new Activation(new ActivationId("token-1"), "quote", "Cotar",
        Activation.Waiting.PERSON, Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), instance);
  }

  private static Incident expired(Optional<StepInstance> instance) {
    TaskForm form = new TaskForm(TaskForm.StepKind.HUMAN_TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(),
        Map.of(), Optional.empty(), Optional.empty(), TaskBriefing.NONE,
        instance);
    return new Incident(new IncidentId("incident-1"),
        new ActivationId("token-1"), "quote", "Cotar",
        Incident.Cause.TASK_EXPIRED, Incident.State.OPEN,
        Instant.parse("2026-12-10T11:30:00Z"), Optional.empty(),
        Optional.of(form), Optional.empty());
  }

  @Test
  void readsBackTheTaskWithTheItemItResolves() {
    List<Activation> tasks = List.of(taskOf(Optional.of(PER_SUPPLIER)));

    assertEquals(tasks, RunParts.activations(RunParts.activations(tasks)));
  }

  @Test
  void leavesTheItemOutOfTheInstanceThatHasNone() {
    List<Activation> tasks = List.of(taskOf(
        Optional.of(new StepInstance(Mode.SEQUENTIAL, 1, 3, null))));
    String stored = RunParts.activations(tasks);

    assertTrue(stored.contains("{\"mode\":\"sequential\",\"loopCounter\":1,"
        + "\"instancesToGenerate\":3}"), stored);
    assertEquals(tasks, RunParts.activations(stored));
  }

  @Test
  void readsBackTheIncidentOfAnInstance() {
    Incident incident = expired(Optional.of(PER_SUPPLIER));

    assertEquals(incident, RunParts.incident(RunParts.incident(incident)));
  }

  @Test
  void leavesTheRepetitionOutOfTheStepThatHappensOnce() {
    assertFalse(RunParts.activations(List.of(taskOf(Optional.empty())))
        .contains("repetition"));
    assertFalse(RunParts.incident(expired(Optional.empty()))
        .contains("repetition"));
  }
}
