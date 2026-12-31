package dev.processplatform.assistance.core.domain.model;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A execução como o {@code run} a mostra agora. Os mapas são por endereço de
 * etapa, e há um só registro de dado por endereço: a passagem seguinte o
 * regrava.
 *
 * @param takenExits
 *          {@code <endereço>:<idSaída>}, sem repetição e sem ordem de passagem
 */
public record PathExplanationRun(String runId, String cardId, String processId,
    int processVersion, Map<String, StepData> data, List<String> takenExits,
    List<Activation> activations, Optional<Start> start,
    Optional<Closing> closing, Optional<String> parentRunId,
    Optional<String> migratedFrom) {

  /** O que a etapa gravou; o valor do JSON pode ser nulo. */
  public record StepData(Map<String, Object> values, Optional<String> exit,
      Optional<String> note, Map<String, Object> inputs,
      List<String> uncheckedFields) {

    public StepData {
      values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
      Objects.requireNonNull(exit, "exit");
      Objects.requireNonNull(note, "note");
      inputs = Collections.unmodifiableMap(new LinkedHashMap<>(inputs));
      uncheckedFields = List.copyOf(uncheckedFields);
    }
  }

  /**
   * Uma ativação aberta, com o que ela espera ({@code person},
   * {@code incident}, {@code child} e os demais nomes do {@code run}).
   */
  public record Activation(String activationId, Optional<String> taskId,
      String step, String stepName, String waiting,
      Optional<String> incidentId, Optional<String> childRunId) {

    public Activation {
      Objects.requireNonNull(activationId, "activationId");
      Objects.requireNonNull(taskId, "taskId");
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(stepName, "stepName");
      Objects.requireNonNull(waiting, "waiting");
      Objects.requireNonNull(incidentId, "incidentId");
      Objects.requireNonNull(childRunId, "childRunId");
    }
  }

  /** O Início por onde a execução começou. */
  public record Start(String step, String stepName) {

    public Start {
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(stepName, "stepName");
    }
  }

  public record Closing(String cause, Optional<String> reason,
      Instant closedAt) {

    public Closing {
      Objects.requireNonNull(cause, "cause");
      Objects.requireNonNull(reason, "reason");
      Objects.requireNonNull(closedAt, "closedAt");
    }
  }

  public PathExplanationRun {
    Objects.requireNonNull(runId, "runId");
    Objects.requireNonNull(cardId, "cardId");
    Objects.requireNonNull(processId, "processId");
    data = Map.copyOf(data);
    takenExits = List.copyOf(takenExits);
    activations = List.copyOf(activations);
    Objects.requireNonNull(start, "start");
    Objects.requireNonNull(closing, "closing");
    Objects.requireNonNull(parentRunId, "parentRunId");
    Objects.requireNonNull(migratedFrom, "migratedFrom");
  }
}
