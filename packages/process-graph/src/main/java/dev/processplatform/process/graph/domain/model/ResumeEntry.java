package dev.processplatform.process.graph.domain.model;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A entrada de uma execução que começa numa etapa de espera, e não no Início
 * (migração entre versões, ADR 0029 e a 11). Leva o nó de destino, a ficha
 * que a execução anterior deixou parada ({@code activationId}), o limite do
 * próximo número de ficha, os dados e as saídas já remapeados para o destino,
 * as passagens dos Laços e a espera absoluta: o responsável da tarefa, o
 * vencimento do temporizador ou o evento do sinal.
 *
 * <p>
 * WHY: o responsável e o prazo são instantes absolutos. A etapa que reabre
 * não pode recalculá-los a partir do relógio, senão a migração deslocaria o
 * prazo que a pessoa já via.
 *
 * <p>
 * NOTE: {@code uncheckedFields} são, por etapa, as chaves dos campos que
 * passaram sem a conferência da API (ADR 0054). O interpretador não as lê, e
 * elas faltam ({@code null}) na entrada gravada antes delas. {@code keys} são
 * os valores das chaves de correlação da execução anterior, e também faltam na
 * entrada gravada antes deles.
 */
public record ResumeEntry(String step, String activationId, int nextToken,
    List<String> takenExits, Map<String, RunStepData> data,
    Map<String, Integer> passes, StepAssignee assignee, Instant dueAt,
    String eventName, Map<String, List<String>> uncheckedFields,
    List<RunKeyValue> keys) {

  /** A entrada sem chave de correlação. */
  public ResumeEntry(String step, String activationId, int nextToken,
      List<String> takenExits, Map<String, RunStepData> data,
      Map<String, Integer> passes, StepAssignee assignee, Instant dueAt,
      String eventName, Map<String, List<String>> uncheckedFields) {
    this(step, activationId, nextToken, takenExits, data, passes, assignee,
        dueAt, eventName, uncheckedFields, List.of());
  }

  /** A entrada sem campo que passou sem a conferência. */
  public ResumeEntry(String step, String activationId, int nextToken,
      List<String> takenExits, Map<String, RunStepData> data,
      Map<String, Integer> passes, StepAssignee assignee, Instant dueAt,
      String eventName) {
    this(step, activationId, nextToken, takenExits, data, passes, assignee,
        dueAt, eventName, Map.of());
  }

  public ResumeEntry {
    Objects.requireNonNull(step, "step");
    Objects.requireNonNull(activationId, "activationId");
    takenExits = List.copyOf(takenExits);
    data = Collections.unmodifiableMap(new LinkedHashMap<>(data));
    passes = Collections.unmodifiableMap(new LinkedHashMap<>(passes));
    uncheckedFields = uncheckedFields == null
        ? Map.of()
        : Collections.unmodifiableMap(new LinkedHashMap<>(uncheckedFields));
    keys = keys == null ? List.of() : List.copyOf(keys);
  }
}
